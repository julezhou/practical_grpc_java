package com.jule.practical.service.proto;

import com.jule.proto.agent.AgentServiceGrpc;
import com.jule.proto.agent.DeviceServiceGrpc;
import com.jule.proto.agent.EventServiceGrpc;
import io.grpc.ManagedChannel;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * gRPC 客户端管理器
 */
@Slf4j
@Getter
@Component
public class GrpcClientManager {

    private final ManagedChannel channel;

    /**
     * Agent 普通 RPC 客户端
     */
    private final AgentServiceGrpc.AgentServiceBlockingStub agentService;

    /**
     * Device 普通 RPC 客户端
     */
    private final DeviceServiceGrpc.DeviceServiceBlockingStub deviceService;

    /**
     * Event 异步流式 RPC 客户端
     */
    private final EventServiceGrpc.EventServiceStub eventService;

    public GrpcClientManager(ManagedChannel channel) {
        this.channel = channel;
        this.agentService = AgentServiceGrpc.newBlockingStub(channel);
        this.deviceService = DeviceServiceGrpc.newBlockingStub(channel);
        this.eventService = EventServiceGrpc.newStub(channel);
        log.info("gRPC Client Manager initialized");
    }

    /**
     * 判断 gRPC 通道是否已关闭
     */
    public boolean isShutdown() {
        return channel.isShutdown();
    }

    /**
     * 判断 gRPC 通道是否已终止
     */
    public boolean isTerminated() {
        return channel.isTerminated();
    }
}
