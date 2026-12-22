package com.jule.practical.service.agent;

import com.jule.practical.config.AgentConfig;
import com.jule.proto.agent.AgentHeartbeat;
import com.jule.proto.agent.AgentHello;
import com.jule.proto.agent.AgentStatusReport;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent 会话注册表：管理在线 Agent 的会话信息。
 *
 * 交互语义（与 agent.proto 对齐）：
 *   1. 每收到一次 AgentHello，分配新的 sessionGeneration（递增）；
 *   2. Heartbeat 携带的 sessionGeneration 必须匹配当前代数（0 视为兼容放行），
 *      否则判定会话无效，Agent 会重新握手；
 *   3. 超过 offline-threshold-seconds 未收到任何上行消息，视为离线。
 *
 * 线程模型：内部使用 ConcurrentHashMap，MQTT 回调线程与定时任务可并发访问。
 */
@Slf4j
@Component
public class AgentSessionRegistry {

    /** key = tenantId + "/" + agentId */
    private final Map<String, AgentSession> sessions = new ConcurrentHashMap<>();

    @Resource
    private AgentConfig agentConfig;

    // ==================================================================
    // 握手注册
    // ==================================================================

    /**
     * 注册（或重新注册）一个 Agent 会话。
     *
     * @param tenantId 租户 ID
     * @param agentId  Agent ID
     * @param hello    AgentHello 载荷
     * @return 注册后的会话（已分配新的会话代数）
     */
    public AgentSession registerHello(String tenantId, String agentId, AgentHello hello) {
        String key = tenantId + "/" + agentId;
        Instant now = Instant.now();

        AgentSession session = sessions.compute(key, (k, existing) -> {
            AgentSession s = existing != null ? existing : newAgentSession(tenantId, agentId);
            // 每次握手递增会话代数（对应 proto：每次成功建立新会话由服务端分配新代数）
            s.setSessionGeneration(s.getSessionGeneration() + 1);
            s.setOnline(true);
            s.setConnectedAt(now);
            s.setLastSeenAt(now);

            // 会话静态信息
            s.setAgentVersion(hello.getAgentVersion());
            s.setOsVersion(hello.getOsVersion());
            s.setHostname(hello.getHostname());
            s.setPythonVersion(hello.getPythonVersion());
            s.setStartedAt(hello.getStartedAt().getSeconds() > 0
                    ? Instant.ofEpochSecond(hello.getStartedAt().getSeconds(), hello.getStartedAt().getNanos())
                    : now);
            return s;
        });

        log.info("Agent 会话已注册 tenant={} agent={} generation={} version={} host={}",
                tenantId, agentId, session.getSessionGeneration(),
                session.getAgentVersion(), session.getHostname());
        return session;
    }

    // ==================================================================
    // 心跳与状态
    // ==================================================================

    /**
     * 记录心跳并校验会话有效性。
     *
     * @param tenantId           租户 ID
     * @param agentId            Agent ID
     * @param sessionGeneration  心跳携带的会话代数
     * @param heartbeat          AgentHeartbeat 载荷
     * @return true = 会话有效；false = 会话无效（Agent 应重新握手）
     */
    public boolean recordHeartbeat(String tenantId, String agentId,
                                   long sessionGeneration, AgentHeartbeat heartbeat) {
        AgentSession session = sessions.get(tenantId + "/" + agentId);
        if (session == null || !session.isOnline()) {
            log.warn("收到未知会话心跳 tenant={} agent={} generation={}", tenantId, agentId, sessionGeneration);
            return false;
        }

        // 代数校验：0 兼容放行，不匹配视为旧会话
        if (sessionGeneration != 0 && sessionGeneration != session.getSessionGeneration()) {
            log.warn("心跳会话代数不匹配 tenant={} agent={} 收到={} 当前={}",
                    tenantId, agentId, sessionGeneration, session.getSessionGeneration());
            return false;
        }

        session.setLastSeenAt(Instant.now());
        session.setRunState(heartbeat.getState().name());
        session.setActiveScanCount(heartbeat.getActiveScanCount());
        session.setConnectedDeviceCount(heartbeat.getConnectedDeviceCount());
        session.setCpuUsagePercent(heartbeat.getCpuUsagePercent());
        return true;
    }

    /**
     * 记录完整状态报告（每 N 次心跳由 Agent 主动上报）。
     *
     * @param tenantId 租户 ID
     * @param agentId  Agent ID
     * @param report   AgentStatusReport 载荷
     */
    public void recordStatusReport(String tenantId, String agentId, AgentStatusReport report) {
        AgentSession session = sessions.get(tenantId + "/" + agentId);
        if (session == null) {
            return;
        }
        session.setLastSeenAt(Instant.now());
        session.setRunState(report.getState().name());
        session.setActiveScanIds(new ArrayList<>(report.getActiveScanIdsList()));
        session.setConnectedDevices(new ArrayList<>(
                AgentProtoJson.connectedDevicesToMaps(report.getConnectedDevicesList())));
        session.setAdapters(new ArrayList<>(
                AgentProtoJson.adaptersToMaps(report.getAdaptersList())));
        session.setActiveScanCount(report.getActiveScanIdsCount());
        session.setConnectedDeviceCount(report.getConnectedDevicesCount());
        if (report.getStartedAt().getSeconds() > 0) {
            session.setStartedAt(Instant.ofEpochSecond(
                    report.getStartedAt().getSeconds(), report.getStartedAt().getNanos()));
        }
    }

    /**
     * 实时登记单台已连接设备（来自 Agent 上行 DeviceEvent.connected）。
     *
     * <p>Agent 并不周期性发送完整状态报告，仅靠心跳无法维护设备明细；
     * 因此在连接事件到达时同步更新会话快照，保证 REST 查询与 WebSocket
     * 事件一致，扫描重置后前端也能通过快照补回已连接设备。
     *
     * @param tenantId 租户 ID
     * @param agentId  Agent ID
     * @param deviceId BLE 设备地址
     */
    public void recordDeviceConnected(String tenantId, String agentId, String deviceId) {
        AgentSession session = sessions.get(tenantId + "/" + agentId);
        if (session == null || deviceId == null || deviceId.isEmpty()) {
            return;
        }

        List<Map<String, Object>> devices = new ArrayList<>(
                session.getConnectedDevices() == null ? List.of() : session.getConnectedDevices());
        boolean exists = devices.stream().anyMatch(
                item -> deviceId.equals(String.valueOf(item.get("deviceId"))));
        if (!exists) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("deviceId", deviceId);
            entry.put("address", deviceId);
            entry.put("name", "");
            entry.put("connectedAt", Instant.now().toString());
            devices.add(entry);
            session.setConnectedDevices(devices);
            session.setConnectedDeviceCount(devices.size());
        }
    }

    /**
     * 实时移除已断开设备（来自 Agent 上行 DeviceEvent.disconnected）。
     *
     * @param tenantId 租户 ID
     * @param agentId  Agent ID
     * @param deviceId BLE 设备地址
     */
    public void removeConnectedDevice(String tenantId, String agentId, String deviceId) {
        AgentSession session = sessions.get(tenantId + "/" + agentId);
        if (session == null || session.getConnectedDevices() == null
                || deviceId == null || deviceId.isEmpty()) {
            return;
        }

        List<Map<String, Object>> devices = new ArrayList<>(session.getConnectedDevices());
        devices.removeIf(item -> deviceId.equals(String.valueOf(item.get("deviceId")))
                || deviceId.equals(String.valueOf(item.get("address"))));
        session.setConnectedDevices(devices);
        session.setConnectedDeviceCount(devices.size());
    }

    /**
     * 刷新最近活跃时间（收到任意上行消息时调用）。
     */
    public void touch(String tenantId, String agentId) {
        AgentSession session = sessions.get(tenantId + "/" + agentId);
        if (session != null) {
            session.setLastSeenAt(Instant.now());
        }
    }

    // ==================================================================
    // 查询与下线
    // ==================================================================

    /**
     * 查询指定 Agent 会话
     */
    public AgentSession get(String tenantId, String agentId) {
        return sessions.get(tenantId + "/" + agentId);
    }

    /**
     * 查询全部会话（按最近活跃时间倒序）
     */
    public List<AgentSession> list() {
        List<AgentSession> all = new ArrayList<>(sessions.values());
        all.sort(Comparator.comparing(AgentSession::getLastSeenAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return all;
    }

    /**
     * 查询当前在线的 Agent
     */
    public List<AgentSession> listOnline() {
        return list().stream().filter(AgentSession::isOnline).toList();
    }

    /**
     * 标记 Agent 离线
     *
     * @param tenantId 租户 ID
     * @param agentId  Agent ID
     * @param reason   下线原因（写日志）
     * @return 被标记的会话；不存在返回 null
     */
    public AgentSession markOffline(String tenantId, String agentId, String reason) {
        AgentSession session = sessions.get(tenantId + "/" + agentId);
        if (session == null || !session.isOnline()) {
            return session;
        }
        session.setOnline(false);
        log.info("Agent 已离线 tenant={} agent={} 原因={}", tenantId, agentId, reason);
        return session;
    }

    /**
     * 离线超时扫描：由 AgentSessionWatchdog 定时调用。
     *
     * @return 本次判定为超时离线的会话列表（供上层推送离线事件）
     */
    public List<AgentSession> sweepExpired() {
        List<AgentSession> expired = new ArrayList<>();
        Instant deadline = Instant.now().minusSeconds(agentConfig.getOfflineThresholdSeconds());
        for (AgentSession session : sessions.values()) {
            if (session.isOnline()
                    && session.getLastSeenAt() != null
                    && session.getLastSeenAt().isBefore(deadline)) {
                session.setOnline(false);
                expired.add(session);
                log.info("Agent 心跳超时离线 tenant={} agent={} lastSeen={}",
                        session.getTenantId(), session.getAgentId(), session.getLastSeenAt());
            }
        }
        return expired;
    }

    // ==================================================================
    // 内部
    // ==================================================================

    private AgentSession newAgentSession(String tenantId, String agentId) {
        AgentSession session = new AgentSession();
        session.setTenantId(tenantId);
        session.setAgentId(agentId);
        return session;
    }
}
