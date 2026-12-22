package com.jule.practical.service.agent;

import com.jule.practical.config.mqtt.MqttTopics;
import com.jule.proto.agent.AgentCommand;
import com.jule.proto.agent.AgentHeartbeat;
import com.jule.proto.agent.AgentHello;
import com.jule.proto.agent.AgentMessage;
import com.jule.proto.agent.AgentStatusReport;
import com.jule.proto.agent.AutoConnectTarget;
import com.jule.proto.agent.CommandAck;
import com.jule.proto.agent.CommandResult;
import com.jule.proto.agent.DeviceEvent;
import com.jule.proto.agent.ScanEvent;
import com.jule.proto.agent.ServerNotice;
import com.jule.proto.agent.ServerNoticeType;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Agent 上行消息服务：处理 Python Agent 经 MQTT 上报的全部消息类型。
 *
 * 处理矩阵（与 agent.proto 的 AgentMessage.body oneof 一一对应）：
 * <pre>
 *   hello          → 注册会话 → 回复 Welcome
 *   heartbeat      → 刷新会话 → 回复 HeartbeatAck
 *   command_ack    → 更新命令跟踪 → 推送 WebSocket 事件
 *   command_result → 更新命令跟踪 → 推送 WebSocket 事件
 *   device_event   → 推送 WebSocket 事件（channel=events）
 *   scan_event     → 推送 WebSocket 事件
 *   status_report  → 更新会话状态 → 推送 WebSocket 事件
 * </pre>
 *
 * 下行回复（Welcome / HeartbeatAck）经 {@link AgentMessageFactory} 构建、
 * {@link AgentMqttGateway} 发布，主题为 agent/{tenant}/{agent}/down。
 */
@Slf4j
@Service
public class AgentMessageService {

    @Resource
    private AgentSessionRegistry sessionRegistry;

    @Resource
    private AgentMessageFactory messageFactory;

    @Resource
    private AgentMqttGateway mqttGateway;

    @Resource
    private AgentCommandTracker commandTracker;

    @Resource
    private AgentEventPublisher eventPublisher;

    @Resource
    private com.jule.practical.service.BleDeviceService bleDeviceService;

    // ==================================================================
    // 入口：按 body 类型分发（由 MqttSubscriber 调用）
    // ==================================================================

    /**
     * 处理一条上行 AgentMessage。
     *
     * @param topic   上行主题（agent/{tenant}/{agent}/up）
     * @param message 已解析的 AgentMessage
     */
    public void handle(String topic, AgentMessage message) {
        // 租户 / Agent 以主题为准（主题是路由依据），信封字段兜底
        String tenantId = resolveTenantId(topic, message);
        String agentId = resolveAgentId(topic, message);

        // 收到任意上行消息即刷新活跃时间（离线判定更宽松）
        sessionRegistry.touch(tenantId, agentId);

        switch (message.getBodyCase()) {
            case HELLO -> handleHello(tenantId, agentId, message);
            case HEARTBEAT -> handleHeartbeat(tenantId, agentId, message);
            case COMMAND_ACK -> handleCommandAck(tenantId, agentId, message);
            case COMMAND_RESULT -> handleCommandResult(tenantId, agentId, message);
            case DEVICE_EVENT -> handleDeviceEvent(tenantId, agentId, message);
            case SCAN_EVENT -> handleScanEvent(tenantId, agentId, message);
            case STATUS_REPORT -> handleStatusReport(tenantId, agentId, message);
            default -> log.warn("未处理的上行消息类型 topic={} body={} message_id={}",
                    topic, message.getBodyCase(), message.getMessageId());
        }
    }

    // ==================================================================
    // 握手：hello → welcome
    // ==================================================================

    /**
     * 处理 AgentHello：注册会话并回复 Welcome（携带自动连接清单）。
     */
    public void handleHello(String tenantId, String agentId, AgentMessage message) {
        AgentHello hello = message.getHello();
        AgentSession session = sessionRegistry.registerHello(tenantId, agentId, hello);

        // 组装自动连接清单：isAutoConnect=true 的预设设备，按 mac + service UUID 唯一定位
        List<AutoConnectTarget> autoConnectTargets = buildAutoConnectTargets();

        AgentMessage welcome = messageFactory.welcome(
                tenantId,
                agentId,
                session.getSessionGeneration(),
                true,
                "接入成功",
                autoConnectTargets);
        mqttGateway.sendReliable(tenantId, agentId, welcome);

        eventPublisher.publishAgentOnline(tenantId, agentId, session.getSessionGeneration());
        log.info("Hello 处理完成 tenant={} agent={} generation={} autoConnectTargets={}",
                tenantId, agentId, session.getSessionGeneration(), autoConnectTargets.size());
    }

    /**
     * 从台账组装自动连接清单。
     *
     * 每台 isAutoConnect=true 的预设设备，按「MAC + service UUID」展开为一条目标：
     * 一个 MAC 若登记了多个 service UUID，会拆成多条，Agent 端据此逐条定位连接。
     * 未登记 MAC 或缺少 service UUID 的设备被跳过（无法唯一定位）。
     */
    private List<AutoConnectTarget> buildAutoConnectTargets() {
        List<com.jule.practical.domain.vo.bleDevice.BleDeviceDetailVo> devices =
                bleDeviceService.listAutoConnectDevices();

        List<AutoConnectTarget> targets = new java.util.ArrayList<>();
        for (com.jule.practical.domain.vo.bleDevice.BleDeviceDetailVo device : devices) {
            String mac = device.getDeviceMac();
            if (mac == null || mac.isBlank()) {
                continue;
            }
            // 只取 service 类型的 UUID 作为定位依据
            for (com.jule.practical.domain.vo.bledeviceUuid.BleDeviceUuidVo uuid : device.getBleDeviceUuidList()) {
                if ("service".equalsIgnoreCase(uuid.getUuidType()) && uuid.getUuid() != null && !uuid.getUuid().isBlank()) {
                    targets.add(AutoConnectTarget.newBuilder()
                            .setDeviceMac(mac.trim())
                            .setServiceUuid(uuid.getUuid().trim())
                            .setAutoSubscribeNotifications(Boolean.TRUE.equals(device.getIsAutoConnect()))
                            .build());
                }
            }
        }
        return targets;
    }

    // ==================================================================
    // 心跳：heartbeat → heartbeat_ack
    // ==================================================================

    /**
     * 处理 AgentHeartbeat：校验会话并回复 HeartbeatAck。
     */
    public void handleHeartbeat(String tenantId, String agentId, AgentMessage message) {
        AgentHeartbeat heartbeat = message.getHeartbeat();
        boolean valid = sessionRegistry.recordHeartbeat(
                tenantId, agentId, message.getSessionGeneration(), heartbeat);

        AgentSession session = sessionRegistry.get(tenantId, agentId);
        long ackGeneration = valid && session != null ? session.getSessionGeneration() : 0;

        AgentMessage ack = messageFactory.heartbeatAck(
                tenantId,
                agentId,
                ackGeneration,
                valid,
                valid ? "ok" : "会话无效，请重新握手");
        mqttGateway.sendLight(tenantId, agentId, ack);

        if (!valid) {
            log.warn("心跳会话无效 tenant={} agent={} generation={}",
                    tenantId, agentId, message.getSessionGeneration());
        }
    }

    // ==================================================================
    // 命令回执
    // ==================================================================

    /**
     * 处理 CommandAck：更新跟踪记录并推送事件。
     */
    public void handleCommandAck(String tenantId, String agentId, AgentMessage message) {
        CommandAck ack = message.getCommandAck();
        AgentCommandRecord record = commandTracker.onAck(ack);
        eventPublisher.publishCommandAck(tenantId, agentId, message.getMessageId(), ack);

        if (record == null) {
            log.debug("ACK 对应的命令已不在跟踪窗口 command_id={}", ack.getCommandId());
        }
    }

    /**
     * 处理 CommandResult：更新跟踪记录并推送事件。
     */
    public void handleCommandResult(String tenantId, String agentId, AgentMessage message) {
        CommandResult result = message.getCommandResult();
        AgentCommandRecord record = commandTracker.onResult(result);
        Map<String, Object> resultMap = record != null ? record.getResult() : null;
        eventPublisher.publishCommandResult(tenantId, agentId, message.getMessageId(), result, resultMap);
    }

    // ==================================================================
    // 蓝牙事件
    // ==================================================================

    /**
     * 处理 DeviceEvent：转发到 WebSocket。
     */
    public void handleDeviceEvent(String tenantId, String agentId, AgentMessage message) {
        DeviceEvent event = message.getDeviceEvent();
        // 先同步会话连接快照，再向 Web 广播，保证前端随后拉取的快照也是实时的
        switch (event.getEventCase()) {
            case CONNECTED -> sessionRegistry.recordDeviceConnected(
                    tenantId, agentId, event.getConnected().getDeviceId());
            case DISCONNECTED -> sessionRegistry.removeConnectedDevice(
                    tenantId, agentId, event.getDisconnected().getDeviceId());
            default -> {
                // 发现 / 通知事件不改变连接快照
            }
        }
        eventPublisher.publishDeviceEvent(tenantId, agentId, message.getMessageId(), event);
    }

    /**
     * 处理 ScanEvent：转发到 WebSocket。
     */
    public void handleScanEvent(String tenantId, String agentId, AgentMessage message) {
        ScanEvent event = message.getScanEvent();
        eventPublisher.publishScanEvent(tenantId, agentId, message.getMessageId(), event);
    }

    // ==================================================================
    // 状态报告
    // ==================================================================

    /**
     * 处理 AgentStatusReport：刷新会话状态并推送事件。
     */
    public void handleStatusReport(String tenantId, String agentId, AgentMessage message) {
        AgentStatusReport report = message.getStatusReport();
        sessionRegistry.recordStatusReport(tenantId, agentId, report);

        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("state", report.getState().name());
        data.put("activeScanIds", report.getActiveScanIdsList());
        data.put("connectedDevices",
                AgentProtoJson.connectedDevicesToMaps(report.getConnectedDevicesList()));
        data.put("adapters", AgentProtoJson.adaptersToMaps(report.getAdaptersList()));
        data.put("reportedAt", AgentProtoJson.tsToIso(report.getReportedAt()));
        eventPublisher.publishAgentStatus(tenantId, agentId, message.getMessageId(), data);
    }

    // ==================================================================
    // 服务端通知
    // ==================================================================

    /**
     * 下发服务端通知（会话替换 / 强制断开等）。
     *
     * @param tenantId   租户 ID
     * @param agentId    Agent ID
     * @param type       通知类型
     * @param message    通知文案
     * @return 是否发送成功
     */
    public boolean sendNotice(String tenantId, String agentId, ServerNoticeType type, String message) {
        AgentSession session = sessionRegistry.get(tenantId, agentId);
        long generation = session != null ? session.getSessionGeneration() : 0;

        ServerNotice notice = ServerNotice.newBuilder()
                .setType(type)
                .setMessage(message == null ? "" : message)
                .build();
        AgentMessage envelope = messageFactory.notice(tenantId, agentId, generation, notice);
        return mqttGateway.sendReliable(tenantId, agentId, envelope);
    }

    // ==================================================================
    // 内部工具
    // ==================================================================

    private String resolveTenantId(String topic, AgentMessage message) {
        MqttTopics.AgentTopic parsed = MqttTopics.parseUpTopic(topic);
        if (parsed != null && parsed.tenantId() != null && !parsed.tenantId().isEmpty()) {
            return parsed.tenantId();
        }
        return message.getTenantId();
    }

    private String resolveAgentId(String topic, AgentMessage message) {
        MqttTopics.AgentTopic parsed = MqttTopics.parseUpTopic(topic);
        if (parsed != null && parsed.agentId() != null && !parsed.agentId().isEmpty()) {
            return parsed.agentId();
        }
        return message.getAgentId();
    }
}
