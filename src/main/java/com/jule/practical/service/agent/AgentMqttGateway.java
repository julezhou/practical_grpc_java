package com.jule.practical.service.agent;

import com.jule.practical.config.mqtt.MqttTopics;
import com.jule.proto.agent.AgentMessage;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * MQTT 下行网关：把 AgentMessage 发布到指定 Agent 的下行主题。
 *
 * 只负责“把字节送到 Broker”，不理解 protobuf 语义；
 * 消息构建由 {@link AgentMessageFactory} 完成。
 *
 * 线程模型（关键）：
 * paho 同步版 {@code MqttClient.publish} 会阻塞等待发送完成（QoS1 等 PUBACK），
 * 而完成回调在 MQTT 回调线程执行。若在回调线程（messageArrived → 业务处理）
 * 里直接调用阻塞 publish，会形成死锁：回调线程等 PUBACK，PUBACK 又等回调线程。
 *
 * 因此本类把真正的 publish 动作统一下放到独立的单线程执行器：
 * 1. 任何线程（含 MQTT 回调线程）调用 {@link #publish} 都立即返回，不阻塞；
 * 2. 单线程保证同一下行通道的消息顺序（Welcome 先于 HeartbeatAck 等）。
 */
@Slf4j
@Component
public class AgentMqttGateway {

    /** 命令 / 握手 / 状态类可靠消息的 QoS */
    public static final int QOS_RELIABLE = 1;

    /** 心跳 ACK 等高频轻量消息的 QoS */
    public static final int QOS_LIGHT = 0;

    @Resource
    private MqttClient mqttClient;

    /**
     * 下行发布线程：单线程 + 守护线程，保证顺序且不阻止进程退出。
     */
    private final ExecutorService publishExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mqtt-publish");
        t.setDaemon(true);
        return t;
    });

    /**
     * 发布一条下行 AgentMessage（异步入队，立即返回）。
     *
     * @param tenantId 租户 ID
     * @param agentId  Agent ID
     * @param message  完整 AgentMessage
     * @param qos      MQTT QoS（0 / 1）
     * @return 是否成功入队（true 不代表 Broker 已确认，失败原因见日志）
     */
    public boolean publish(String tenantId, String agentId, AgentMessage message, int qos) {
        String topic = MqttTopics.downTopic(tenantId, agentId);
        AgentMessage.BodyCase body = message.getBodyCase();
        byte[] payload = message.toByteArray();
        try {
            publishExecutor.execute(() -> doPublish(topic, body, payload, qos));
            return true;
        } catch (RejectedExecutionException e) {
            log.error("下行发布被拒绝（网关正在关闭） topic={} body={}", topic, body);
            return false;
        }
    }

    /**
     * 发送可靠下行消息（命令 / Welcome / Notice），QoS 1
     */
    public boolean sendReliable(String tenantId, String agentId, AgentMessage message) {
        return publish(tenantId, agentId, message, QOS_RELIABLE);
    }

    /**
     * 发送轻量下行消息（心跳 ACK），QoS 0
     */
    public boolean sendLight(String tenantId, String agentId, AgentMessage message) {
        return publish(tenantId, agentId, message, QOS_LIGHT);
    }

    // ==================================================================
    // 内部：真正的阻塞发布（仅在发布线程执行）
    // ==================================================================

    private void doPublish(String topic, AgentMessage.BodyCase body, byte[] payload, int qos) {
        try {
            MqttMessage mqttMessage = new MqttMessage(payload);
            mqttMessage.setQos(qos);
            mqttClient.publish(topic, mqttMessage);
            log.debug("下行已发布 topic={} body={} bytes={}", topic, body, payload.length);
        } catch (MqttException e) {
            log.error("下行发布失败 topic={} body={}", topic, body, e);
        }
    }

    /**
     * 关闭发布线程（最多等待 5 秒把队列里的消息发完）
     */
    @PreDestroy
    public void shutdown() {
        publishExecutor.shutdown();
        try {
            if (!publishExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                publishExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            publishExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
