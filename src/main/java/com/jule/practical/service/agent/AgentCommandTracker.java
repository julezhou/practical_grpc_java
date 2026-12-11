package com.jule.practical.service.agent;

import com.jule.proto.agent.CommandAck;
import com.jule.proto.agent.CommandResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 命令跟踪器：按 command_id 记录命令生命周期，供 REST 查询与 WebSocket 推送。
 *
 * 线程模型：ConcurrentHashMap，MQTT 回调线程写入、HTTP 线程读取。
 */
@Slf4j
@Component
public class AgentCommandTracker {

    /** 保留的最大命令记录数，超出后淘汰最旧的已终结记录 */
    private static final int MAX_RECORDS = 512;

    private final Map<String, AgentCommandRecord> records = new ConcurrentHashMap<>();

    // ==================================================================
    // 记录创建
    // ==================================================================

    /**
     * 命令下发时登记一条记录。
     *
     * @param commandId 命令 ID
     * @param tenantId  租户 ID
     * @param agentId   Agent ID
     * @param action    动作名
     * @param scanId    扫描 ID（非扫描命令传 null）
     * @param expiresAt 过期时间
     * @return 新建的记录
     */
    public AgentCommandRecord create(String commandId, String tenantId, String agentId,
                                     String action, String scanId, Instant expiresAt) {
        AgentCommandRecord record = new AgentCommandRecord();
        record.setCommandId(commandId);
        record.setTenantId(tenantId);
        record.setAgentId(agentId);
        record.setAction(action);
        record.setStatus("SENT");
        record.setScanId(scanId);
        record.setCreatedAt(Instant.now());
        record.setExpiresAt(expiresAt);
        records.put(commandId, record);
        evictIfNeeded();
        return record;
    }

    // ==================================================================
    // 状态更新
    // ==================================================================

    /**
     * 处理 CommandAck（接收确认）
     *
     * @param ack 命令接收确认
     * @return 更新后的记录；未知命令返回 null
     */
    public AgentCommandRecord onAck(CommandAck ack) {
        AgentCommandRecord record = records.get(ack.getCommandId());
        if (record == null) {
            log.warn("收到未知命令的 ACK: {}", ack.getCommandId());
            return null;
        }
        record.setStatus(ack.getStatus().name());
        record.setAckedAt(Instant.now());
        if (ack.hasError()) {
            record.setError(AgentProtoJson.errorToMap(ack.getError()));
        }
        log.debug("命令 ACK command_id={} status={}", record.getCommandId(), record.getStatus());
        return record;
    }

    /**
     * 处理 CommandResult（执行结果）
     *
     * @param result 命令执行结果
     * @return 更新后的记录；未知命令返回 null
     */
    public AgentCommandRecord onResult(CommandResult result) {
        AgentCommandRecord record = records.get(result.getCommandId());
        if (record == null) {
            log.warn("收到未知命令的 Result: {}", result.getCommandId());
            return null;
        }
        record.setStatus(result.getStatus().name());
        record.setFinishedAt(Instant.now());
        if (result.hasError()) {
            record.setError(AgentProtoJson.errorToMap(result.getError()));
        }
        record.setResult(extractResult(result));
        log.info("命令完成 command_id={} action={} status={}",
                record.getCommandId(), record.getAction(), record.getStatus());
        return record;
    }

    /**
     * 从 CommandResult 的 oneof result 中提取执行数据为 Map
     */
    private Map<String, Object> extractResult(CommandResult result) {
        Map<String, Object> map = new LinkedHashMap<>();
        switch (result.getResultCase()) {
            case DEVICE_OPERATION -> {
                map.put("type", "device_operation");
                map.put("deviceId", result.getDeviceOperation().getDeviceId());
                map.put("connected", result.getDeviceOperation().getConnected());
                map.put("message", result.getDeviceOperation().getMessage());
            }
            case CHARACTERISTIC_READ -> {
                map.put("type", "characteristic_read");
                map.put("deviceId", result.getCharacteristicRead().getDeviceId());
                map.put("serviceUuid", result.getCharacteristicRead().getServiceUuid());
                map.put("characteristicUuid", result.getCharacteristicRead().getCharacteristicUuid());
                map.put("dataHex", AgentProtoJson.bytesToHex(result.getCharacteristicRead().getData()));
            }
            case CHARACTERISTIC_WRITE -> {
                map.put("type", "characteristic_write");
                map.put("deviceId", result.getCharacteristicWrite().getDeviceId());
                map.put("serviceUuid", result.getCharacteristicWrite().getServiceUuid());
                map.put("characteristicUuid", result.getCharacteristicWrite().getCharacteristicUuid());
                map.put("bytesWritten", result.getCharacteristicWrite().getBytesWritten());
            }
            case RESULT_NOT_SET -> {
                return null;
            }
        }
        return map;
    }

    // ==================================================================
    // 查询
    // ==================================================================

    /**
     * 按命令 ID 查询记录
     */
    public AgentCommandRecord get(String commandId) {
        return records.get(commandId);
    }

    /**
     * 查询最近的命令记录（按创建时间倒序）
     *
     * @param limit 返回条数上限
     */
    public List<AgentCommandRecord> listRecent(int limit) {
        List<AgentCommandRecord> all = new ArrayList<>(records.values());
        all.sort((a, b) -> {
            Instant ca = a.getCreatedAt();
            Instant cb = b.getCreatedAt();
            if (ca == null || cb == null) {
                return 0;
            }
            return cb.compareTo(ca);
        });
        return all.size() > limit ? all.subList(0, limit) : all;
    }

    // ==================================================================
    // 容量控制
    // ==================================================================

    /**
     * 记录数超限时淘汰最旧的已终结记录
     */
    private void evictIfNeeded() {
        if (records.size() <= MAX_RECORDS) {
            return;
        }
        records.values().stream()
                .filter(AgentCommandRecord::isTerminal)
                .sorted((a, b) -> {
                    Instant ca = a.getCreatedAt();
                    Instant cb = b.getCreatedAt();
                    if (ca == null || cb == null) {
                        return 0;
                    }
                    return ca.compareTo(cb);
                })
                .limit(records.size() - MAX_RECORDS)
                .map(AgentCommandRecord::getCommandId)
                .toList()
                .forEach(records::remove);
    }
}
