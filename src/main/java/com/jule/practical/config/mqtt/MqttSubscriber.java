package com.jule.practical.config.mqtt;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.google.protobuf.InvalidProtocolBufferException;
import com.jule.practical.service.agent.AgentMessageService;
import com.jule.proto.agent.AgentCommand;
import com.jule.proto.agent.AgentMessage;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.springframework.stereotype.Component;

/**
 * MQTT 订阅者
 */
@Slf4j
@Component
public class MqttSubscriber {
    private final MqttClient mqttClient;
    @Resource
    private AgentMessageService agentMessageService;

    public MqttSubscriber(MqttClient mqttClient) throws MqttException {
        this.mqttClient = mqttClient;
        // 订阅所有 Agent 的上行消息
        mqttClient.subscribe("agent/+/+/up", 1, (topic, message) -> {
            try {
                AgentMessage msg = AgentMessage.parseFrom(message.getPayload());
                switch (msg.getBodyCase()) {
                    case HELLO:
                        agentMessageService.handleHello(topic, msg);
                        break;
                    case HEARTBEAT:
                        agentMessageService.handleHeartbeat(msg);
                        break;
                    case COMMAND_RESULT:
                        agentMessageService.handleCommandResult(msg);
                        break;
                    case DEVICE_EVENT:
                        agentMessageService.handleDeviceEvent(msg);
                        break;
                    // ... 其他类型
                }
            } catch (InvalidProtocolBufferException e) {
                log.error("Protobuf 解析失败, topic={}", topic, e);
            }
        });
    }

    /**
     * 发送命令
     * 避免因网络波动导致命令丢失
     *
     * @param payload  命令 payload
     * @param tenantId 租户 ID
     * @param agentId  设备 ID
     * @throws MqttException MQTT 异常
     */
    public void sendCommand(byte[] payload, String tenantId, String agentId) throws MqttException {
        MqttMessage mqttMsg = new MqttMessage(payload);
        mqttMsg.setQos(1);
        mqttClient.publish("agent/" + tenantId + "/" + agentId + "/down", mqttMsg);
    }

    /**
     * 发送心跳
     * 高频消息
     *
     * @param payload  心跳 payload
     * @param tenantId 租户 ID
     * @param agentId  设备 ID
     * @throws MqttException MQTT 异常
     */
    public void sendHeart(byte[] payload, String tenantId, String agentId) throws MqttException {
        MqttMessage mqttMsg = new MqttMessage(payload);
        mqttMsg.setQos(0);
        mqttClient.publish("agent/" + tenantId + "/" + agentId + "/down", mqttMsg);
    }

    public static void main(String[] args) throws MqttException {
        // 仅展示书写格式
        MqttSubscriber subscriber = new MqttSubscriber(null);
        AgentMessage msg = AgentMessage.newBuilder()
                .setProtocolVersion("1.0")
                .setMessageId(IdWorker.get32UUID())
                .setTenantId("tenantId")
                .setAgentId("agentId")
                .setCommand(AgentCommand.newBuilder().setCommandId("commandId").build())
                .build();
        subscriber.sendCommand(msg.toByteArray(), "tenantId", "agentId");
    }
}
