package com.jule.practical.service.proto;

import com.google.protobuf.Empty;
import com.jule.proto.agent.EventServiceGrpc;
import com.jule.proto.agent.EventSubscribeRequest;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * EventServiceImpl 类是服务实现类，用于处理业务逻辑
 */
@Slf4j
@Service
public class EventServiceImpl {
    @Resource
    private AgentServiceContent agentServiceContent;
    public EventServiceGrpc.EventServiceBlockingStub eventService;

    @PostConstruct
    public void init() {
        eventService = agentServiceContent.eventService;
        log.info("EventService initialized");
    }

    public void subscribeEvents(EventSubscribeRequest request) {
        eventService.subscribeEvents(request).forEachRemaining(event -> {
            log.info("Received event: {}", event);
        });
    }
}
