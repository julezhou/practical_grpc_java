package com.jule.practical.service.agent;

import com.jule.proto.agent.AgentMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Agent消息服务
 */
@Slf4j
@Service
public class AgentMessageService {
    public void handleHello(String topic, AgentMessage msg) {
        log.info("Received hello: {} from topic: {}", msg, topic);
    }

    public void handleHeartbeat(AgentMessage msg) {
        log.info("Received heartbeat: {}", msg);
    }

    public void handleCommandResult(AgentMessage msg) {
        log.info("Received command result: {}", msg);
    }

    public void handleDeviceEvent(AgentMessage msg) {
        log.info("Received device event: {}", msg);
    }
}
