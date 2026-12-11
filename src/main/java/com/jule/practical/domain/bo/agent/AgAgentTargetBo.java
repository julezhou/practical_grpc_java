package com.jule.practical.domain.bo.agent;

import lombok.Data;

/**
 * Agent 命令目标基类：所有 Agent 命令 BO 共用的目标 Agent 定位字段。
 *
 * 两个字段均可不填（Web 端旧调用无需改动）：
 * 不填时后端按「配置的默认 Agent → 唯一在线 Agent」顺序自动解析。
 */
@Data
public class AgAgentTargetBo {

    /**
     * 目标租户 ID（选填；缺省使用配置的默认租户）
     */
    private String tenantId;

    /**
     * 目标 Agent ID（选填；缺省使用配置的默认 Agent 或唯一在线 Agent）
     */
    private String agentId;
}
