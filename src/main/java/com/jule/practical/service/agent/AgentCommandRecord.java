package com.jule.practical.service.agent;

import lombok.Data;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 命令跟踪记录：记录一条 AgentCommand 从下发到执行完成的完整生命周期。
 *
 * 状态流转：
 *   SENT（已下发）
 *     → ACCEPTED / REJECTED / DUPLICATE（CommandAck）
 *     → RUNNING / SUCCEEDED / FAILED / CANCELLED / TIMEOUT（CommandResult）
 */
@Data
public class AgentCommandRecord {

    /** 命令 ID（UUID） */
    private String commandId;

    /** 目标租户 */
    private String tenantId;

    /** 目标 Agent */
    private String agentId;

    /** 命令动作名（start_scan / connect_device / read_characteristic ...） */
    private String action;

    /** 当前状态（SENT / ACCEPTED / REJECTED / DUPLICATE / RUNNING / SUCCEEDED / FAILED / CANCELLED / TIMEOUT） */
    private String status;

    /** 扫描类命令的扫描任务 ID（仅 start_scan 有值） */
    private String scanId;

    /** 错误信息（失败 / 拒绝时填充） */
    private Map<String, Object> error;

    /** 命令创建时间（Java 侧） */
    private Instant createdAt;

    /** 命令过期时间 */
    private Instant expiresAt;

    /** 收到 CommandAck 的时间 */
    private Instant ackedAt;

    /** 收到 CommandResult 的时间 */
    private Instant finishedAt;

    /** 执行结果（读取数据、写入字节数等，已转成 JSON 友好结构） */
    private Map<String, Object> result;

    /** 命令是否已经终结（有 CommandResult 或被拒绝 / 重复） */
    public boolean isTerminal() {
        return switch (status) {
            case "REJECTED", "DUPLICATE", "SUCCEEDED", "FAILED", "CANCELLED", "TIMEOUT" -> true;
            default -> false;
        };
    }
}
