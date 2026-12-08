package com.jule.practical.config;

import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * WebSocket配置类
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    @Resource
    private ApplicationConfig appConfig;

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        // 客户端订阅的前缀，例如 /receive
        config.enableSimpleBroker(appConfig.getWebsocketReceiveAddress());
        // 客户端发送消息的前缀，例如 /send
        config.setApplicationDestinationPrefixes(appConfig.getWebsocketSendAddress());
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // 前端连接地址为 /ws，并开启 SockJS 降级支持
        registry.addEndpoint(appConfig.getWebsocketPrefix());
    }
}
