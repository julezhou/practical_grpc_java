package com.jule.practical.service.websocket;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * 原生 WebSocket 会话注册表（不依赖 STOMP / SimpMessagingTemplate）。
 *
 * <p>职责：
 * <ol>
 *   <li>保存所有已连接的 Web 端 {@link WebSocketSession}；</li>
 *   <li>把 Java 侧事件 Map 序列化为 UTF-8 JSON 文本帧；</li>
 *   <li>向单个会话或全部会话广播 JSON 文本帧。</li>
 * </ol>
 *
 * <p>并发说明：
 * <ul>
 *   <li>会话集合使用 {@link CopyOnWriteArraySet}，支持 MQTT 回调线程与 WebSocket
 *       I/O 线程同时增删会话；</li>
 *   <li>同一个 {@link WebSocketSession} 的 {@code sendMessage} 不是线程安全的，
 *       因此对单个会话加 {@code synchronized} 锁，避免多方并发推送时抛
 *       {@code IllegalStateException}；</li>
 *   <li>发送失败或会话已关闭时只移除该会话，不影响其他客户端。</li>
 * </ul>
 */
@Slf4j
@Component
public class WebSocketSessionRegistry {

    /** 当前在线的 Web 端会话集合 */
    private final Set<WebSocketSession> sessions = new CopyOnWriteArraySet<>();

    /** Spring Boot 自动配置的 Jackson ObjectMapper（已注册 Long → 字符串等全局规则） */
    private final ObjectMapper objectMapper;

    public WebSocketSessionRegistry(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 注册新建立的会话。
     *
     * @param session WebSocket 会话
     */
    public void register(WebSocketSession session) {
        if (session != null) {
            sessions.add(session);
            log.info("[WebSocket] 客户端已接入 sessionId={} 当前在线={}", session.getId(), sessions.size());
        }
    }

    /**
     * 移除已断开或发送失败的会话。
     *
     * @param session WebSocket 会话
     */
    public void unregister(WebSocketSession session) {
        if (session != null && sessions.remove(session)) {
            log.info("[WebSocket] 客户端已断开 sessionId={} 当前在线={}", session.getId(), sessions.size());
        }
    }

    /**
     * 当前在线会话数量。
     */
    public int size() {
        return sessions.size();
    }

    /**
     * 向指定会话发送一帧 JSON 消息。
     *
     * @param session WebSocket 会话
     * @param frame   待发送的帧对象（Map 或普通 Java Bean）
     */
    public void send(WebSocketSession session, Object frame) {
        if (session == null) {
            return;
        }
        String json = toJson(frame);
        if (json != null) {
            sendText(session, json);
        }
    }

    /**
     * 向所有在线会话广播一帧 JSON 消息。
     *
     * @param frame 待发送的帧对象（Map 或普通 Java Bean）
     */
    public void broadcast(Object frame) {
        String json = toJson(frame);
        if (json == null) {
            return;
        }
        for (WebSocketSession session : sessions) {
            sendText(session, json);
        }
    }

    /**
     * 广播一条精简的系统/回声帧。
     *
     * @param channel 通道：events / echo / system
     * @param type    消息类型：pong / echo / error / connected 等
     * @param data    负载，可为 null
     */
    public void broadcast(String channel, String type, Object data) {
        Map<String, Object> frame = new LinkedHashMap<>();
        frame.put("channel", channel);
        frame.put("type", type);
        frame.put("sentAt", java.time.Instant.now().toString());
        frame.put("data", data);
        broadcast(frame);
    }

    /**
     * 把对象序列化为 JSON 字符串；序列化失败时返回 null 并记录告警。
     */
    private String toJson(Object frame) {
        try {
            return objectMapper.writeValueAsString(frame);
        } catch (Exception e) {
            log.warn("[WebSocket] JSON 序列化失败: {}", e.getMessage(), e);
            return null;
        }
    }

    /**
     * 发送一帧 UTF-8 文本消息；失败时注销该会话。
     */
    private void sendText(WebSocketSession session, String json) {
        if (session == null || !session.isOpen()) {
            unregister(session);
            return;
        }
        try {
            // Spring WebSocket 的会话同一时刻只允许一个线程写消息
            synchronized (session) {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage(json));
                }
            }
        } catch (IOException | IllegalStateException e) {
            log.warn("[WebSocket] 消息发送失败 sessionId={}: {}", session.getId(), e.getMessage());
            unregister(session);
        }
    }
}
