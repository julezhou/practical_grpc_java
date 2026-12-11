package com.jule.practical.config.mqtt;

import com.google.protobuf.InvalidProtocolBufferException;
import com.jule.practical.service.agent.AgentMessageService;
import com.jule.proto.agent.AgentMessage;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * MQTT 订阅者：接收 Python Agent 的全部上行消息并转交业务层。
 *
 * 订阅主题：agent/+/+/up（所有租户 / 所有 Agent 的上行通道）。
 * Payload 为 AgentMessage（protobuf 二进制），解析后统一交给
 * {@link AgentMessageService#handle(String, AgentMessage)} 按 body 类型分发。
 *
 * 线程模型（关键）：
 * 本类的消息监听器运行在 paho 的 MQTT 回调线程上。业务处理中可能包含
 * 阻塞调用（如旧实现的同步 publish 等待 PUBACK），若直接在回调线程执行，
 * 会卡死回调循环导致所有后续上行消息（包括心跳）全部丢失。
 * 因此：解析（纯 CPU、快）在回调线程完成，业务处理统一下发到独立单线程，
 * 既不阻塞回调，又保证同一 Agent 的消息按到达顺序处理。
 *
 * 下行发送不在本类：由 {@link com.jule.practical.service.agent.AgentMqttGateway} 负责。
 */
@Slf4j
@Component
public class MqttSubscriber {

    /**
     * 上行消息业务处理服务。
     *
     * 注意：必须使用构造器注入而非 @Resource 字段注入。
     * 本类构造器在注册 MQTT 回调后，broker（cleanSession=false）可能立即
     * 重放持久会话中的 hello / heartbeat 消息，若此时 agentMessageService
     * 尚未完成字段注入，会触发 NullPointerException 导致上行事件丢失。
     */
    private final AgentMessageService agentMessageService;

    /**
     * 上行业务处理线程：单线程保证消息处理顺序与会话状态一致性。
     */
    private final ExecutorService handlerExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "agent-msg-handler");
        t.setDaemon(true);
        return t;
    });

    public MqttSubscriber(MqttClient mqttClient, AgentMessageService agentMessageService) throws MqttException {
        this.agentMessageService = agentMessageService;
        // 订阅所有 Agent 的上行消息（QoS 1，保证命令回执不丢）
        mqttClient.subscribe(MqttTopics.UP_TOPIC_FILTER, 1, (topic, message) -> {
            byte[] payload = message.getPayload();
            if (payload == null || payload.length == 0) {
                log.warn("收到空 MQTT 消息 topic={}", topic);
                return;
            }

            // 1) 解析：纯 protobuf 反序列化，快速完成，不碰业务
            AgentMessage msg;
            try {
                msg = AgentMessage.parseFrom(payload);
            } catch (InvalidProtocolBufferException e) {
                log.error("Protobuf 解析失败 topic={} bytes={}", topic, payload.length, e);
                return;
            }

            // 2) 业务处理：下发到独立线程，MQTT 回调线程立即返回继续收包
            try {
                handlerExecutor.execute(() -> {
                    try {
                        agentMessageService.handle(topic, msg);
                    } catch (Exception e) {
                        // 单条消息处理失败不影响订阅通道
                        log.error("上行消息处理失败 topic={} body={} message_id={}",
                                topic, msg.getBodyCase(), msg.getMessageId(), e);
                    }
                });
            } catch (RejectedExecutionException e) {
                log.warn("上行消息被丢弃（订阅者正在关闭） topic={}", topic);
            }
        });
        log.info("MQTT 已订阅上行主题: {}", MqttTopics.UP_TOPIC_FILTER);
    }

    /**
     * 关闭处理线程
     */
    @PreDestroy
    public void shutdown() {
        handlerExecutor.shutdown();
        try {
            if (!handlerExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                handlerExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            handlerExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

}
