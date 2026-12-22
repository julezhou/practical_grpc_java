package com.jule.practical.service.agent;

import com.jule.practical.config.AgentConfig;
import com.jule.practical.domain.BleDevice;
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
import com.jule.practical.mapper.BleDeviceMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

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

    @Resource
    private BleDeviceMapper bleDeviceMapper;

    /**
     * BLE MAC 地址格式：AA:BB:CC:DD:EE:FF、AA-BB-CC-DD-EE-FF 或 AABBCCDDEEFF。
     */
    private static final Pattern MAC_PATTERN =
            Pattern.compile("^[0-9A-Fa-f]{2}([:-]?[0-9A-Fa-f]{2}){5}$");

    /**
     * 预设设备数据库主键格式（Long 雪花 ID，最多 19 位十进制数字）。
     */
    private static final Pattern NUMERIC_ID_PATTERN = Pattern.compile("^\\d{1,19}$");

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

        // 目标 MAC 若已提供，统一格式，避免大小写 / 分隔符差异导致匹配失败
        String targetMac = nullToEmpty(bo.getTargetMac()).trim();
        if (MAC_PATTERN.matcher(targetMac).matches()) {
            targetMac = normalizeMac(targetMac);
        }

        StartScanCommand.Builder action = StartScanCommand.newBuilder()
                .setScanId(scanId)
                .setDurationSeconds(bo.getDurationSeconds() == null ? 0 : bo.getDurationSeconds().intValue())
                .setNamePrefix(nullToEmpty(bo.getNamePrefix()))
                .setTargetMac(targetMac)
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
                .setDeviceId(resolveBleAddress(bo.getDeviceId()))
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
                .setDeviceId(resolveBleAddress(deviceId))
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
                .setDeviceId(resolveBleAddress(bo.getDeviceId()))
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
                .setDeviceId(resolveBleAddress(bo.getDeviceId()))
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
                .setDeviceId(resolveBleAddress(bo.getDeviceId()))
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
                .setDeviceId(resolveBleAddress(bo.getDeviceId()))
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

    /**
     * 将 Web 传入的设备标识统一解析为 BLE MAC 地址。
     *
     * <p>Agent 连接池以 BLE MAC 为键（例如 {@code AA:BB:CC:DD:EE:FF}），
     * 而 Web「预设设备」的主键是数据库雪花 ID（Long）。若直接把主键下发给
     * Agent，会在 GATT 读写时触发 {@code RuntimeError: 设备 xxx 没有连接}。
     *
     * <p>解析顺序：
     * <ol>
     *   <li>已是 MAC 地址 → 标准化为大写冒号格式后返回；</li>
     *   <li>纯数字（预设设备主键）→ 查询 ble_device 表取 deviceMac；</li>
     *   <li>其他格式 → 抛出可读异常，阻止无效命令下发。</li>
     * </ol>
     *
     * @param deviceId BLE MAC 地址或预设设备主键
     * @return 标准化后的 BLE MAC 地址（AA:BB:CC:DD:EE:FF）
     */
    private String resolveBleAddress(String deviceId) {
        String raw = nullToEmpty(deviceId).trim();
        if (raw.isEmpty()) {
            throw new IllegalArgumentException("蓝牙设备标识不能为空，请提供 MAC 地址或预设设备 ID");
        }

        // 情况 1：已经是 MAC 地址，统一格式后下发
        if (MAC_PATTERN.matcher(raw).matches()) {
            return normalizeMac(raw);
        }

        // 情况 2：预设设备数据库主键，查表转换为已绑定的 MAC
        if (NUMERIC_ID_PATTERN.matcher(raw).matches()) {
            BleDevice preset = bleDeviceMapper.selectById(Long.parseLong(raw));
            if (preset == null) {
                throw new IllegalArgumentException("预设设备不存在：id=" + raw);
            }
            String mac = nullToEmpty(preset.getDeviceMac()).trim();
            if (!MAC_PATTERN.matcher(mac).matches()) {
                throw new IllegalArgumentException(
                        "预设设备「" + nullToEmpty(preset.getDeviceName()) + "」(id=" + raw
                                + ") 尚未绑定有效 MAC 地址，请先在设备管理中连接蓝牙设备回填 MAC");
            }
            return normalizeMac(mac);
        }

        // 情况 3：无法识别的标识
        throw new IllegalArgumentException(
                "无法识别的设备标识：" + raw + "（应为 BLE MAC 地址或预设设备 ID）");
    }

    /**
     * 标准化 MAC 地址：去掉分隔符并统一为大写冒号格式。
     */
    private static String normalizeMac(String mac) {
        String hex = mac.replaceAll("[:-]", "").toUpperCase(Locale.ROOT);
        return String.join(":", hex.split("(?<=\\G.{2})"));
    }
}
