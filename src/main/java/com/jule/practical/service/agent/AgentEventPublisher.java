package com.jule.practical.service.agent;

import com.jule.proto.agent.*;
import com.jule.practical.service.websocket.WebSocketSessionRegistry;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * WebSocket 事件转发器：把 Python Agent 上行消息转换成 JSON 帧推送给 Web 端。
 *
 * <p>推送通道：原生 WebSocket 端点 {@code /ws}，帧的 {@code channel = "events"}，
 * 不使用 STOMP 主题与 SimpMessagingTemplate。
 *
 * <p>事件 JSON 统一结构：
 * <pre>
 * {
 *   "channel":   "events",
 *   "type":      "device_discovered | device_connected | scan_started | command_ack | ...",
 *   "tenantId":  "...",
 *   "agentId":   "...",
 *   "messageId": "...",        // 对应 AgentMessage.message_id（可能为空）
 *   "sentAt":    "...",        // ISO-8601
 *   "data":      { ... }       // 事件负载（camelCase，bytes 已转 hex）
 * }
 * </pre>
 *
 * <p>字段命名与 Web 端 useDeviceConnection.searchMac 兼容：
 * 事件里包含 deviceId / address 键即可被前端自动提取为 MAC 回填值。
 */
@Slf4j
@Component
public class AgentEventPublisher {

    /** Web 端实时事件通道（原生 WebSocket 帧的 channel 字段） */
    public static final String EVENT_CHANNEL = "events";

    @Resource
    private WebSocketSessionRegistry sessionRegistry;

    // ==================================================================
    // 蓝牙设备事件
    // ==================================================================

    /**
     * 转发 DeviceEvent（发现 / 连接 / 断开 / 通知）。
     *
     * <p>DEVICES 载荷包含本次扫描发现的多台设备，逐台发送一条
     * {@code device_discovered} 事件，保证 Web 端能够分别 upsert 每台设备，
     * 而不是合并到同一个 data 对象中互相覆盖。
     *
     * @param tenantId  租户 ID
     * @param agentId   Agent ID
     * @param messageId 消息 ID
     * @param event     DeviceEvent 载荷
     */
    public void publishDeviceEvent(String tenantId, String agentId, String messageId, DeviceEvent event) {
        if (event.getEventCase() == DeviceEvent.EventCase.DEVICES) {
            for (AgeBleDevice ageBleDevice : event.getDevices().getDevicesList()) {
                Map<String, Object> deviceData = AgentProtoJson.deviceToMap(ageBleDevice);
                // 保留 scanId，便于前端把发现设备与扫描任务关联
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("scanId", event.getScanId());
                data.putAll(deviceData);
                publish("device_discovered", tenantId, agentId, messageId, data);
            }
            return;
        }

        String type;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scanId", event.getScanId());

        switch (event.getEventCase()) {
            case CONNECTED -> {
                type = "device_connected";
                data.put("deviceId", event.getConnected().getDeviceId());
                // Agent 范围内 device_id 即 BLE 地址；显式补一份 address 便于前端提取 MAC
                data.put("address", event.getConnected().getDeviceId());
                data.put("connectedAt", AgentProtoJson.tsToIso(event.getConnected().getConnectedAt()));
            }
            case DISCONNECTED -> {
                type = "device_disconnected";
                data.put("deviceId", event.getDisconnected().getDeviceId());
                data.put("address", event.getDisconnected().getDeviceId());
                data.put("disconnectedAt", AgentProtoJson.tsToIso(event.getDisconnected().getDisconnectedAt()));
                data.put("reason", event.getDisconnected().getReason());
            }
            case NOTIFICATION -> {
                type = "device_notification";
                data.put("deviceId", event.getNotification().getDeviceId());
                data.put("serviceUuid", event.getNotification().getServiceUuid());
                data.put("characteristicUuid", event.getNotification().getCharacteristicUuid());
                data.put("dataHex", AgentProtoJson.bytesToHex(event.getNotification().getData()));
                data.put("receivedAt", AgentProtoJson.tsToIso(event.getNotification().getReceivedAt()));
            }
            default -> {
                return;
            }
        }
        publish(type, tenantId, agentId, messageId, data);
    }

    // ==================================================================
    // 扫描生命周期事件
    // ==================================================================

    /**
     * 转发 ScanEvent（开始 / 进度 / 完成 / 失败）
     *
     * @param tenantId  租户 ID
     * @param agentId   Agent ID
     * @param messageId 消息 ID
     * @param event     ScanEvent 载荷
     */
    public void publishScanEvent(String tenantId, String agentId, String messageId, ScanEvent event) {
        String type;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scanId", event.getScanId());

        switch (event.getEventCase()) {
            case STARTED -> {
                type = "scan_started";
                data.put("startedAt", AgentProtoJson.tsToIso(event.getStarted().getStartedAt()));
                data.put("adapterId", event.getStarted().getAdapterId());
            }
            case PROGRESS -> {
                type = "scan_progress";
                data.put("discoveredCount", event.getProgress().getDiscoveredCount());
                data.put("reportedAt", AgentProtoJson.tsToIso(event.getProgress().getReportedAt()));
            }
            case COMPLETED -> {
                type = "scan_completed";
                data.put("discoveredCount", event.getCompleted().getDiscoveredCount());
                data.put("startedAt", AgentProtoJson.tsToIso(event.getCompleted().getStartedAt()));
                data.put("finishedAt", AgentProtoJson.tsToIso(event.getCompleted().getFinishedAt()));
            }
            case FAILED -> {
                type = "scan_failed";
                data.put("error", AgentProtoJson.errorToMap(event.getFailed().getError()));
                data.put("failedAt", AgentProtoJson.tsToIso(event.getFailed().getFailedAt()));
            }
            default -> {
                return;
            }
        }
        publish(type, tenantId, agentId, messageId, data);
    }

    // ==================================================================
    // 命令生命周期事件
    // ==================================================================

    /**
     * 转发 CommandAck 事件
     */
    public void publishCommandAck(String tenantId, String agentId, String messageId, CommandAck ack) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("commandId", ack.getCommandId());
        data.put("status", ack.getStatus().name());
        data.put("error", AgentProtoJson.errorToMap(ack.getError()));
        data.put("receivedAt", AgentProtoJson.tsToIso(ack.getReceivedAt()));
        publish("command_ack", tenantId, agentId, messageId, data);
    }

    /**
     * 转发 CommandResult 事件
     *
     * @param resultMap 已转换好的执行结果 Map（来自 AgentCommandTracker）
     */
    public void publishCommandResult(String tenantId, String agentId, String messageId,
                                     CommandResult result, Map<String, Object> resultMap) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("commandId", result.getCommandId());
        data.put("status", result.getStatus().name());
        data.put("error", AgentProtoJson.errorToMap(result.getError()));
        data.put("startedAt", AgentProtoJson.tsToIso(result.getStartedAt()));
        data.put("finishedAt", AgentProtoJson.tsToIso(result.getFinishedAt()));
        if (resultMap != null) {
            data.put("result", resultMap);
        }
        publish("command_result", tenantId, agentId, messageId, data);
    }

    // ==================================================================
    // 会话事件
    // ==================================================================

    /**
     * Agent 上线事件（握手成功）
     */
    public void publishAgentOnline(String tenantId, String agentId, long sessionGeneration) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionGeneration", sessionGeneration);
        publish("agent_online", tenantId, agentId, null, data);
    }

    /**
     * Agent 离线事件（心跳超时 / 主动下线）
     */
    public void publishAgentOffline(String tenantId, String agentId, String reason) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reason", reason);
        publish("agent_offline", tenantId, agentId, null, data);
    }

    /**
     * Agent 状态报告事件（AgentStatusReport）
     *
     * @param tenantId  租户 ID
     * @param agentId   Agent ID
     * @param messageId 消息 ID
     * @param data      已转换好的状态负载
     */
    public void publishAgentStatus(String tenantId, String agentId, String messageId, Map<String, Object> data) {
        publish("agent_status", tenantId, agentId, messageId, data);
    }

    // ==================================================================
    // 统一发送
    // ==================================================================

    /**
     * 组装事件 JSON 并通过原生 WebSocket 广播给所有已连接的 Web 客户端。
     *
     * @param type      事件类型
     * @param tenantId  租户 ID
     * @param agentId   Agent ID
     * @param messageId 消息 ID（可为空）
     * @param data      事件负载
     */
    private void publish(String type, String tenantId, String agentId,
                         String messageId, Map<String, Object> data) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("channel", EVENT_CHANNEL);
        event.put("type", type);
        event.put("tenantId", tenantId);
        event.put("agentId", agentId);
        event.put("messageId", messageId == null ? "" : messageId);
        event.put("sentAt", Instant.now().toString());
        event.put("data", data);

        sessionRegistry.broadcast(event);
        log.debug("事件已广播 channel={} type={} tenant={} agent={}",
                EVENT_CHANNEL, type, tenantId, agentId);
    }
}
