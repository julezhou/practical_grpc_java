package com.jule.practical.config;

import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * 蓝牙配置类
 */
@Data
@Configuration
public class ApplicationConfig {
    /**
     * grpc 配置
     */
    @Value("${agent.gRpc.host}")
    private String grpcHost = "127.0.0.1";
    @Value("${agent.gRpc.port}")
    private int grpcPort = 50051;

    /**
     * WebSocket 配置
     */
    @Value("${app.websocket.prefix}")
    private String websocketPrefix = "/ws";
    @Value("${app.websocket.receive-address}")
    private String websocketReceiveAddress = "/receive";
    @Value("${app.websocket.send-address}")
    private String websocketSendAddress = "/send";
}
