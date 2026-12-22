package com.jule.practical.config;

import com.jule.practical.controller.WebSocketController;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 原生 WebSocket 配置（明确不启用 STOMP 子协议）。
 *
 * <p>Web 与 Java 之间所有蓝牙实时通信（设备发现、连接/断开、GATT 通知、
 * 扫描生命周期、命令回执与会话状态）统一通过端点 {@code /ws} 收发 JSON 文本帧：
 * <ul>
 *   <li>不使用 {@code @EnableWebSocketMessageBroker} / {@code SimpMessagingTemplate}；</li>
 *   <li>不使用 CONNECT / SUBSCRIBE / SEND 等 STOMP 帧；</li>
 *   <li>由 {@link WebSocketController} 直接处理文本帧，由 WebSocketSessionRegistry
 *       向已连接客户端广播 JSON 事件。</li>
 * </ul>
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    @Resource
    private ApplicationConfig appConfig;

    @Resource
    private WebSocketController webSocketController;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(webSocketController, appConfig.getWebsocketPrefix())
                // 允许前端开发服务器（Vite 3000）及同源页面直接建立 WebSocket 连接
                .setAllowedOriginPatterns("*");
    }
}
