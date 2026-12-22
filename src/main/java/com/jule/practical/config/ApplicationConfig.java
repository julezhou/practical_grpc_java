package com.jule.practical.config;

import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * 应用连接配置。
 *
 * <p>WebSocket 采用原生 JSON 文本帧（不启用 STOMP），因此只需要一个连接端点前缀；
 * 原有的 STOMP 发送 / 接收主题前缀已移除。
 */
@Data
@Configuration
public class ApplicationConfig {
    /** 原生 WebSocket 端点前缀，默认 /ws */
    @Value("${app.websocket.prefix}")
    private String websocketPrefix = "/ws";
}
