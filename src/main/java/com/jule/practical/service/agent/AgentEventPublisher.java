package com.jule.practical.service.agent;

import com.jule.proto.agent.CommandAck;
import com.jule.proto.agent.CommandResult;
import com.jule.proto.agent.DeviceEvent;
import com.jule.proto.agent.ScanEvent;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * WebSocket 事件转发器：把 Agent 上行消息转换成 JSON 事件推送给 Web 端。
 *
 * 推送主题：/receive/events（Web 端 useStomp 已订阅）。
 *
 * 事件 JSON 统一结构：
 * <pre>
 * {
 *   "type":      "device_connected | scan_started | command_ack | ...",
 *   "tenantId":  "...",
 *   "agentId":   "...",
 *   "messageId": "...",        // 对应 AgentMessage.message_id（可能为空）
 *   "sentAt":    "...",        // ISO-8601
 *   "data":      { ... }       // 事件负载（camelCase，bytes 已转 hex）
 * }
 * </pre>
 *
 * 字段命名与 Web 端 useDeviceConnection.searchMac 兼容：
 * 事件里包含 deviceId / address 键即可被前端自动提取为 MAC 回填值。
 */
@Slf4j
@Component
public class AgentEventPublisher {

    /** Web 端订阅的事件主题 */
    public static final String EVENT_TOPIC = "/receive/events";

    @Resource
    private SimpMessagingTemplate messagingTemplate;

    // ==================================================================
    // 蓝牙设备事件
    // ==================================================================

    /**
     * 转发 DeviceEvent（发现 / 更新 / 连接 / 断开 / 通知）
     *
     * @param tenantId  租户 ID
     * @param agentId   Agent ID
     * @param messageId 消息 ID
     * @param event     DeviceEvent 载荷
     */
    public void publishDeviceEvent(String tenantId, String agentId, String messageId, DeviceEvent event) {
        String type;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scanId", event.getScanId());

        switch (event.getEventCase()) {
            case DISCOVERED -> {
                type = "device_discovered";
                data.putAll(AgentProtoJson.deviceToMap(event.getDiscovered().getDevice()));
            }
            case UPDATED -> {
                type = "device_updated";
                data.putAll(AgentProtoJson.deviceToMap(event.getUpdated().getDevice()));
                data.put("changedFields", event.getUpdated().getChangedFieldsList());
            }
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
     * 组装事件 JSON 并推送到 /receive/events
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
        event.put("type", type);
        event.put("tenantId", tenantId);
        event.put("agentId", agentId);
        event.put("messageId", messageId == null ? "" : messageId);
        event.put("sentAt", Instant.now().toString());
        event.put("data", data);

        try {
            // 显式转 Object，避免与 convertAndSend(payload, headers) 重载歧义
            messagingTemplate.convertAndSend(EVENT_TOPIC, (Object) event);
            log.debug("事件已推送 type={} tenant={} agent={}", type, tenantId, agentId);
        } catch (Exception e) {
            log.warn("事件推送失败 type={} tenant={} agent={}", type, tenantId, agentId, e);
        }
    }
}
