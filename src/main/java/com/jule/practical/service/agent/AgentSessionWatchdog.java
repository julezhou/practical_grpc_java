package com.jule.practical.service.agent;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 会话看门狗：定时把心跳超时的 Agent 标记离线并推送离线事件。
 */
@Slf4j
@Component
public class AgentSessionWatchdog {

    @Resource
    private AgentSessionRegistry sessionRegistry;

    @Resource
    private AgentEventPublisher eventPublisher;

    /**
     * 每 15 秒扫描一次超时会话（阈值由 app.agent.offline-threshold-seconds 控制）
     */
    @Scheduled(fixedDelay = 15_000, initialDelay = 15_000)
    public void sweep() {
        sessionRegistry.sweepExpired().forEach(session ->
                eventPublisher.publishAgentOffline(
                        session.getTenantId(), session.getAgentId(), "心跳超时"));
    }
}
