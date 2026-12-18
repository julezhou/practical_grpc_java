package com.jule.practical.service.agent;

import com.jule.practical.config.AgentConfig;
import com.jule.practical.domain.bo.agent.AgConnectDeviceBo;
import com.jule.practical.domain.bo.agent.AgNotifyBo;
import com.jule.practical.domain.bo.agent.AgReadCharacteristicBo;
import com.jule.practical.domain.bo.agent.AgScanCommandBo;
import com.jule.practical.domain.bo.agent.AgWriteCharacteristicBo;
import com.jule.proto.agent.AgentCommand;
import com.jule.proto.agent.AgentMessage;
import com.jule.proto.agent.ConnectDeviceCommand;
import com.jule.proto.agent.DisconnectDeviceCommand;
import com.jule.proto.agent.ReadCharacteristicCommand;
import com.jule.proto.agent.StartNotifyCommand;
import com.jule.proto.agent.StartScanCommand;
import com.jule.proto.agent.StopNotifyCommand;
import com.jule.proto.agent.StopScanCommand;
import com.jule.proto.agent.WriteCharacteristicCommand;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Agent 命令下发服务：把 REST 请求转换成 AgentCommand（protobuf）经 MQTT 下发。
 *
 * 完整链路：
 *   REST 控制器 → 本服务（构建命令 + 登记跟踪）→ AgentMessageFactory（信封）
 *   → AgentMqttGateway（发布到 agent/{tenant}/{agent}/down）
 *   → Python CommandDispatcher 执行 → CommandAck / CommandResult 上行
 *
 * 目标 Agent 解析顺序：
 *   1. 请求显式指定的 tenantId / agentId；
 *   2. 配置的默认 Agent（app.agent.default-tenant-id / default-agent-id）；
 *   3. 当前唯一在线的 Agent（只有一个在线时直接选中）。
 */
@Slf4j
@Service
public class AgentCommandService {

    @Resource
    private AgentConfig agentConfig;

    @Resource
    private AgentSessionRegistry sessionRegistry;

    @Resource
    private AgentMessageFactory messageFactory;

    @Resource
    private AgentMqttGateway mqttGateway;

    @Resource
    private AgentCommandTracker commandTracker;

    // ==================================================================
    // 扫描命令
    // ==================================================================

    /**
     * 开始扫描。
     *
     * @param bo 扫描参数（可含 tenantId / agentId）
     * @return commandId 与 scanId
     */
    public Map<String, String> startScan(AgScanCommandBo bo) {
        bo.setTenantId("default-tenant");
        bo.setAgentId("agent-local-001");
        Target target = resolveTarget(bo.getTenantId(), bo.getAgentId());

        // 扫描 ID：由 Java 生成并随命令下发，stopScan 与扫描事件都用它关联
        String scanId = UUID.randomUUID().toString();

        StartScanCommand.Builder action = StartScanCommand.newBuilder()
                .setScanId(scanId)
                .setDurationSeconds(bo.getDurationSeconds() == null ? 0 : bo.getDurationSeconds().intValue())
                .setNamePrefix(nullToEmpty(bo.getNamePrefix()))
                .setAllowDuplicates(Boolean.TRUE.equals(bo.getAllowDuplicates()))
                .setAdapterId(nullToEmpty(bo.getAdapterId()))
                .setTargetMac(nullToEmpty(bo.getTargetMac()))
                .setAutoConnect(Boolean.TRUE.equals(bo.getAutoConnect()));
        if (bo.getServiceUuids() != null) {
            action.addAllServiceUuids(bo.getServiceUuids());
        }

        // 扫描命令的有效期需覆盖整个扫描过程
        long duration = bo.getDurationSeconds() == null ? 0 : bo.getDurationSeconds();
        long ttlSeconds = Math.max(agentConfig.getCommandTtlSeconds(), duration + 30);

        String commandId = sendAction(target, "start_scan", scanId, ttlSeconds,
                builder -> builder.setStartScan(action));

        Map<String, String> result = new LinkedHashMap<>();
        result.put("commandId", commandId);
        result.put("scanId", scanId);
        return result;
    }

    /**
     * 停止扫描。
     *
     * @param scanId   扫描任务 ID
     * @param tenantId 租户 ID（可选）
     * @param agentId  Agent ID（可选）
     * @return commandId
     */
    public String stopScan(String scanId, String tenantId, String agentId) {
        Target target = resolveTarget(tenantId, agentId);
        StopScanCommand action = StopScanCommand.newBuilder()
                .setScanId(nullToEmpty(scanId))
                .build();
        return sendAction(target, "stop_scan", null,
                agentConfig.getCommandTtlSeconds(), builder -> builder.setStopScan(action));
    }

    // ==================================================================
    // 连接管理命令
    // ==================================================================

    /**
     * 连接蓝牙设备。
     */
    public String connectDevice(AgConnectDeviceBo bo) {
        Target target = resolveTarget(bo.getTenantId(), bo.getAgentId());
        ConnectDeviceCommand.Builder action = ConnectDeviceCommand.newBuilder()
                .setDeviceId(nullToEmpty(bo.getDeviceId()))
                .setTimeoutMs(bo.getTimeoutMs() == null ? 0 : bo.getTimeoutMs())
                .setAutoSubscribeNotifications(Boolean.TRUE.equals(bo.getAutoSubscribeNotifications()));

        // 连接超时应纳入命令有效期
        long ttlSeconds = agentConfig.getCommandTtlSeconds();
        if (bo.getTimeoutMs() != null && bo.getTimeoutMs() > 0) {
            ttlSeconds = Math.max(ttlSeconds, bo.getTimeoutMs() / 1000 + 15);
        }
        long finalTtl = ttlSeconds;
        return sendAction(target, "connect_device", null, finalTtl,
                builder -> builder.setConnectDevice(action));
    }

    /**
     * 断开蓝牙设备。
     */
    public String disconnectDevice(String deviceId, String tenantId, String agentId) {
        Target target = resolveTarget(tenantId, agentId);
        DisconnectDeviceCommand action = DisconnectDeviceCommand.newBuilder()
                .setDeviceId(nullToEmpty(deviceId))
                .build();
        return sendAction(target, "disconnect_device", null,
                agentConfig.getCommandTtlSeconds(), builder -> builder.setDisconnectDevice(action));
    }

    // ==================================================================
    // GATT 命令
    // ==================================================================

    /**
     * 读取特征值。
     */
    public String readCharacteristic(AgReadCharacteristicBo bo) {
        Target target = resolveTarget(bo.getTenantId(), bo.getAgentId());
        ReadCharacteristicCommand.Builder action = ReadCharacteristicCommand.newBuilder()
                .setDeviceId(nullToEmpty(bo.getDeviceId()))
                .setServiceUuid(nullToEmpty(bo.getServiceId()))
                .setCharacteristicUuid(nullToEmpty(bo.getCharacteristicUuid()))
                .setTimeoutMs(bo.getTimeoutMs() == null ? 0 : bo.getTimeoutMs());

        long ttlSeconds = gattTtl(bo.getTimeoutMs());
        return sendAction(target, "read_characteristic", null, ttlSeconds,
                builder -> builder.setReadCharacteristic(action));
    }

    /**
     * 写入特征值。
     */
    public String writeCharacteristic(AgWriteCharacteristicBo bo) {
        Target target = resolveTarget(bo.getTenantId(), bo.getAgentId());
        WriteCharacteristicCommand.Builder action = WriteCharacteristicCommand.newBuilder()
                .setDeviceId(nullToEmpty(bo.getDeviceId()))
                .setServiceUuid(nullToEmpty(bo.getServiceId()))
                .setCharacteristicUuid(nullToEmpty(bo.getCharacteristicId()))
                .setData(bo.getData() == null
                        ? com.google.protobuf.ByteString.EMPTY
                        : com.google.protobuf.ByteString.copyFrom(bo.getData()))
                .setWithResponse(Boolean.TRUE.equals(bo.getWithResponse()))
                .setTimeoutMs(bo.getTimeoutMs() == null ? 0 : bo.getTimeoutMs());

        long ttlSeconds = gattTtl(bo.getTimeoutMs());
        return sendAction(target, "write_characteristic", null, ttlSeconds,
                builder -> builder.setWriteCharacteristic(action));
    }

    /**
     * 开启通知。
     */
    public String startNotify(AgNotifyBo bo) {
        Target target = resolveTarget(bo.getTenantId(), bo.getAgentId());
        StartNotifyCommand action = StartNotifyCommand.newBuilder()
                .setDeviceId(nullToEmpty(bo.getDeviceId()))
                .setServiceUuid(nullToEmpty(bo.getServiceUuid()))
                .setCharacteristicUuid(nullToEmpty(bo.getCharacteristicUuid()))
                .build();
        return sendAction(target, "start_notify", null,
                agentConfig.getCommandTtlSeconds(), builder -> builder.setStartNotify(action));
    }

    /**
     * 停止通知。
     */
    public String stopNotify(AgNotifyBo bo) {
        Target target = resolveTarget(bo.getTenantId(), bo.getAgentId());
        StopNotifyCommand action = StopNotifyCommand.newBuilder()
                .setDeviceId(nullToEmpty(bo.getDeviceId()))
                .setServiceUuid(nullToEmpty(bo.getServiceUuid()))
                .setCharacteristicUuid(nullToEmpty(bo.getCharacteristicUuid()))
                .build();
        return sendAction(target, "stop_notify", null,
                agentConfig.getCommandTtlSeconds(), builder -> builder.setStopNotify(action));
    }

    // ==================================================================
    // 统一下发
    // ==================================================================

    /**
     * action 填充器：往 AgentCommand.Builder 里设置具体的 oneof action
     */
    @FunctionalInterface
    private interface ActionFiller {
        void fill(AgentCommand.Builder builder);
    }

    /**
     * 构建并下发一条命令。
     *
     * @param target     目标租户 / Agent
     * @param actionName 动作名（用于跟踪记录）
     * @param scanId     扫描 ID（非扫描命令传 null）
     * @param ttlSeconds 命令有效期（秒）
     * @param filler     oneof action 填充器
     * @return commandId
     */
    private String sendAction(Target target, String actionName, String scanId,
                              long ttlSeconds, ActionFiller filler) {
        String commandId = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plusSeconds(ttlSeconds);

        AgentCommand.Builder commandBuilder = AgentCommand.newBuilder()
                .setCommandId(commandId)
                .setExpiresAt(AgentMessageFactory.ofEpochMilli(expiresAt.toEpochMilli()))
                .setPriority(0);
        filler.fill(commandBuilder);
        AgentCommand command = commandBuilder.build();

        AgentMessage envelope = messageFactory.command(
                target.tenantId(), target.agentId(), target.sessionGeneration(), command);

        commandTracker.create(commandId, target.tenantId(), target.agentId(),
                actionName, scanId, expiresAt);

        boolean sent = mqttGateway.sendReliable(target.tenantId(), target.agentId(), envelope);
        log.info("命令已下发 command_id={} action={} tenant={} agent={} sent={} expires_at={}",
                commandId, actionName, target.tenantId(), target.agentId(), sent, expiresAt);

        return commandId;
    }

    // ==================================================================
    // 目标解析
    // ==================================================================

    /**
     * 目标 Agent（含当前会话代数）
     */
    private record Target(String tenantId, String agentId, long sessionGeneration) {
    }

    /**
     * 解析命令目标：显式指定 → 配置默认 → 唯一在线 Agent
     */
    private Target resolveTarget(String tenant, String agent) {
        // 默认 Agent 不在线且当前只有一个在线 Agent 时，自动选中在线的那个
        AgentSession session = sessionRegistry.get(tenant, agent);
        if (session == null || !session.isOnline()) {
            List<AgentSession> online = sessionRegistry.listOnline();
            if (online.size() == 1) {
                AgentSession only = online.get(0);
                tenant = only.getTenantId();
                agent = only.getAgentId();
                session = only;
            }
        }

        long generation = session != null ? session.getSessionGeneration() : 0;
        return new Target(tenant, agent, generation);
    }

    // ==================================================================
    // 工具
    // ==================================================================

    private long gattTtl(Integer timeoutMs) {
        long ttl = agentConfig.getCommandTtlSeconds();
        if (timeoutMs != null && timeoutMs > 0) {
            ttl = Math.max(ttl, timeoutMs / 1000 + 15);
        }
        return ttl;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
