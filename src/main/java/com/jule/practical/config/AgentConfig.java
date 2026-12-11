package com.jule.practical.config;

import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * Agent 交互配置（会话、心跳、命令下发相关参数）。
 *
 * 与 Python 端 config.yaml 的 app.tenant_id / app.agent_id 对应：
 * default-tenant-id / default-agent-id 是 REST 接口未显式指定目标 Agent 时的默认值。
 */
@Data
@Configuration
public class AgentConfig {

    /** 下发给 Agent 的心跳间隔（秒），随 Welcome 消息下发 */
    @Value("${app.agent.heartbeat-interval-seconds:30}")
    private int heartbeatIntervalSeconds;

    /** 命令默认有效期（秒）；超过后 Agent 拒绝执行（命令过期） */
    @Value("${app.agent.command-ttl-seconds:30}")
    private int commandTtlSeconds;

    /** 会话离线判定阈值（秒）；超过该时长未收到心跳视为离线 */
    @Value("${app.agent.offline-threshold-seconds:90}")
    private int offlineThresholdSeconds;
}
