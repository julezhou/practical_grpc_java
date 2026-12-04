package com.jule.practical.service.proto;

import com.google.protobuf.Empty;
import com.jule.proto.agent.AgentServiceGrpc;
import com.jule.proto.agent.BluetoothAgentHealthVo;
import com.jule.proto.agent.DeviceServiceGrpc;
import com.jule.proto.agent.EventServiceGrpc;
import io.grpc.ManagedChannel;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Agent服务内容类
 */
@Slf4j
@Component
public class AgentServiceContent {
    public AgentServiceGrpc.AgentServiceBlockingStub agentService;
    public DeviceServiceGrpc.DeviceServiceBlockingStub deviceService;
    public EventServiceGrpc.EventServiceBlockingStub eventService;

    public AgentServiceContent(ManagedChannel channel) {
        this.agentService = AgentServiceGrpc.newBlockingStub(channel);
        this.deviceService = DeviceServiceGrpc.newBlockingStub(channel);
        this.eventService = EventServiceGrpc.newBlockingStub(channel);
    }

    /**
     * 获取Agent健康状态
     */
    @PostConstruct
    public void getHealth() {
        BluetoothAgentHealthVo health = agentService.getHealth(Empty.getDefaultInstance());
        log.info("Agent Health: \n{}", health);
    }
}
