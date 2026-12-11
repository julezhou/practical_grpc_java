package com.jule.practical.domain.vo.agent;

import com.jule.practical.service.agent.AgentCommandRecord;
import lombok.Data;

import java.time.Instant;
import java.util.Map;

/**
 * 命令跟踪记录 VO：供 REST 查询命令执行进度与结果。
 */
@Data
public class AgCommandRecordVo {

    /** 命令 ID */
    private String commandId;

    /** 租户 ID */
    private String tenantId;

    /** Agent ID */
    private String agentId;

    /** 命令动作名 */
    private String action;

    /** 当前状态 */
    private String status;

    /** 扫描 ID（仅扫描命令） */
    private String scanId;

    /** 错误信息 */
    private Map<String, Object> error;

    /** 创建时间 */
    private Instant createdAt;

    /** 过期时间 */
    private Instant expiresAt;

    /** ACK 时间 */
    private Instant ackedAt;

    /** 完成时间 */
    private Instant finishedAt;

    /** 执行结果 */
    private Map<String, Object> result;

    /**
     * 由跟踪记录转换
     */
    public static AgCommandRecordVo from(AgentCommandRecord record) {
        AgCommandRecordVo vo = new AgCommandRecordVo();
        vo.setCommandId(record.getCommandId());
        vo.setTenantId(record.getTenantId());
        vo.setAgentId(record.getAgentId());
        vo.setAction(record.getAction());
        vo.setStatus(record.getStatus());
        vo.setScanId(record.getScanId());
        vo.setError(record.getError());
        vo.setCreatedAt(record.getCreatedAt());
        vo.setExpiresAt(record.getExpiresAt());
        vo.setAckedAt(record.getAckedAt());
        vo.setFinishedAt(record.getFinishedAt());
        vo.setResult(record.getResult());
        return vo;
    }
}
