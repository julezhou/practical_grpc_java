package com.jule.practical.service.agent;

import com.google.protobuf.Timestamp;
import com.jule.proto.agent.AgentCommand;
import com.jule.proto.agent.AgentHeartbeatAck;
import com.jule.proto.agent.AgentMessage;
import com.jule.proto.agent.AgentWelcome;
import com.jule.proto.agent.AutoConnectTarget;
import com.jule.proto.agent.ServerNotice;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 下行 AgentMessage 信封工厂。
 *
 * 与 Python 端 main/protocol/envelope.py 的 EnvelopeBuilder 对应：
 * 所有 Java → Python 的消息（Welcome / HeartbeatAck / Command / Notice）
 * 统一经本类封装，保证 protocol_version、message_id、tenant_id、
 * agent_id、session_generation、sent_at 等公共字段格式一致。
 */
@Component
public class AgentMessageFactory {

    /** 协议版本，与 agent.proto 及 Python 端 PROTOCOL_VERSION 保持一致 */
    public static final String PROTOCOL_VERSION = "1.0";

    @Resource
    private com.jule.practical.config.AgentConfig agentConfig;

    // ==================================================================
    // 公共信封
    // ==================================================================

    /**
     * 构建下行信封公共部分。
     *
     * @param tenantId           租户 ID
     * @param agentId            Agent ID
     * @param sessionGeneration  当前会话代数（0 表示尚未分配）
     * @return 填好公共字段的信封构建器
     */
    public AgentMessage.Builder base(String tenantId, String agentId, long sessionGeneration) {
        return AgentMessage.newBuilder()
                .setProtocolVersion(PROTOCOL_VERSION)
                .setMessageId(UUID.randomUUID().toString())
                .setTenantId(tenantId == null ? "" : tenantId)
                .setAgentId(agentId == null ? "" : agentId)
                .setSessionGeneration(sessionGeneration)
                .setSentAt(now());
    }

    // ==================================================================
    // 各类下行消息
    // ==================================================================

    /**
     * 构建 AgentWelcome（握手响应）。
     *
     * @param tenantId           租户 ID
     * @param agentId            Agent ID
     * @param sessionGeneration  服务端分配的会话代数
     * @param accepted           是否接受接入
     * @param message            说明文案
     * @return 完整 AgentMessage
     */
    public AgentMessage welcome(String tenantId, String agentId, long sessionGeneration,
                                boolean accepted, String message) {
        return welcome(tenantId, agentId, sessionGeneration, accepted, message, List.of());
    }

    /**
     * 构建 AgentWelcome（握手响应），并携带自动连接清单。
     *
     * @param tenantId            租户 ID
     * @param agentId             Agent ID
     * @param sessionGeneration   服务端分配的会话代数
     * @param accepted            是否接受接入
     * @param message             说明文案
     * @param autoConnectTargets  自动连接清单（mac + service UUID）
     * @return 完整 AgentMessage
     */
    public AgentMessage welcome(String tenantId, String agentId, long sessionGeneration,
                                boolean accepted, String message,
                                List<AutoConnectTarget> autoConnectTargets) {
        AgentWelcome.Builder bodyBuilder = AgentWelcome.newBuilder()
                .setAccepted(accepted)
                .setSessionGeneration(sessionGeneration)
                .setServerTime(now())
                .setHeartbeatIntervalSeconds(agentConfig.getHeartbeatIntervalSeconds())
                .setMessage(message == null ? "" : message);
        if (autoConnectTargets != null) {
            bodyBuilder.addAllAutoConnectTargets(autoConnectTargets);
        }
        AgentWelcome body = bodyBuilder.build();
        return base(tenantId, agentId, sessionGeneration)
                .setWelcome(body)
                .build();
    }

    /**
     * 构建 AgentHeartbeatAck（心跳响应）。
     *
     * @param tenantId          租户 ID
     * @param agentId           Agent ID
     * @param sessionGeneration 回带的会话代数（会话无效时传 0）
     * @param sessionValid      会话是否仍然有效
     * @param message           说明文案
     * @return 完整 AgentMessage
     */
    public AgentMessage heartbeatAck(String tenantId, String agentId, long sessionGeneration,
                                     boolean sessionValid, String message) {
        AgentHeartbeatAck body = AgentHeartbeatAck.newBuilder()
                .setServerTime(now())
                .setSessionValid(sessionValid)
                .setMessage(message == null ? "" : message)
                .build();
        return base(tenantId, agentId, sessionGeneration)
                .setHeartbeatAck(body)
                .build();
    }

    /**
     * 构建 AgentCommand（服务端下发命令）。
     *
     * @param tenantId          租户 ID
     * @param agentId           Agent ID
     * @param sessionGeneration 当前会话代数
     * @param command           具体命令（含 command_id 与 action）
     * @return 完整 AgentMessage（correlation_id = command_id，便于链路追踪）
     */
    public AgentMessage command(String tenantId, String agentId, long sessionGeneration,
                                AgentCommand command) {
        return base(tenantId, agentId, sessionGeneration)
                .setCorrelationId(command.getCommandId())
                .setCommand(command)
                .build();
    }

    /**
     * 构建 ServerNotice（服务端通知）。
     *
     * @param tenantId          租户 ID
     * @param agentId           Agent ID
     * @param sessionGeneration 当前会话代数
     * @param notice            具体通知
     * @return 完整 AgentMessage
     */
    public AgentMessage notice(String tenantId, String agentId, long sessionGeneration,
                               ServerNotice notice) {
        return base(tenantId, agentId, sessionGeneration)
                .setNotice(notice)
                .build();
    }

    // ==================================================================
    // 工具
    // ==================================================================

    /**
     * 当前 UTC 时间的 protobuf Timestamp
     */
    public static Timestamp now() {
        Instant instant = Instant.now();
        return Timestamp.newBuilder()
                .setSeconds(instant.getEpochSecond())
                .setNanos(instant.getNano())
                .build();
    }

    /**
     * 由 epoch 毫秒构建 protobuf Timestamp
     *
     * @param epochMillis epoch 毫秒（可为 null）
     * @return Timestamp；入参为 null 时返回默认实例
     */
    public static Timestamp ofEpochMilli(Long epochMillis) {
        if (epochMillis == null) {
            return Timestamp.getDefaultInstance();
        }
        return Timestamp.newBuilder()
                .setSeconds(epochMillis / 1000)
                .setNanos((int) ((epochMillis % 1000) * 1_000_000))
                .build();
    }
}
