package com.jule.practical.controller;

import com.jule.practical.service.websocket.WebSocketSessionRegistry;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Controller;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 原生 WebSocket 文本帧处理器（不采用 STOMP 协议）。
 *
 * <p>端点：{@code /ws}（由 WebSocketConfig 注册）。
 *
 * <p>客户端上行 JSON 帧格式：
 * <pre>
 * {"type": "ping",    "data": "可选回显内容"}
 * {"type": "message", "data": "要发送的文本"}
 * </pre>
 *
 * <p>服务端下行 JSON 帧格式：
 * <pre>
 * {
 *   "channel": "system | echo",
 *   "type":    "connected | pong | echo | error",
 *   "sentAt":  "ISO-8601",
 *   "data":    ...
 * }
 * </pre>
 *
 * <p>蓝牙设备实时事件（{@code channel = "events"}）由 AgentEventPublisher
 * 通过 {@link WebSocketSessionRegistry#broadcast(Object)} 推送，与本处理器共享同一连接。
 */
@Slf4j
@Controller
public class WebSocketController extends TextWebSocketHandler {

    @Resource
    private WebSocketSessionRegistry sessionRegistry;

    @Resource
    private ObjectMapper objectMapper;

    /**
     * 连接建立：登记会话并下发一条 connected 系统帧，便于前端确认链路就绪。
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessionRegistry.register(session);
        Map<String, Object> frame = new LinkedHashMap<>();
        frame.put("channel", "system");
        frame.put("type", "connected");
        frame.put("sentAt", Instant.now().toString());
        sessionRegistry.send(session, frame);
    }

    /**
     * 接收客户端文本帧，按 type 分发处理。
     *
     * <p>为兼容简单调试工具，非 JSON 的纯文本一律按 {@code message} 回声处理。
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String payload = message.getPayload();
        JsonNode node;
        try {
            node = objectMapper.readTree(payload);
        } catch (Exception e) {
            sendEcho(session, "服务器已收到: " + payload);
            return;
        }

        // 纯字符串 JSON（如 "hello"）同样按回声处理
        if (node == null || !node.isObject()) {
            sendEcho(session, "服务器已收到: " + (node == null ? payload : node.asString()));
            return;
        }

        String type = node.path("type").asString("");
        JsonNode dataNode = node.get("data");
        Object data = toPlainValue(dataNode);

        switch (type) {
            case "ping" -> sessionRegistry.send(session, buildFrame("system", "pong", data));
            case "message", "echo" -> sendEcho(session, "服务器已收到: " + (data == null ? "" : data));
            default -> sessionRegistry.send(
                    session,
                    buildFrame("system", "error", Map.of("message", "未知消息类型: " + type)));
        }
    }

    /**
     * 连接关闭：注销会话。
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessionRegistry.unregister(session);
    }

    /**
     * 传输异常：注销会话，让前端重连。
     */
    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.warn("[WebSocket] 传输异常 sessionId={}: {}", session.getId(), exception.getMessage());
        sessionRegistry.unregister(session);
    }

    /**
     * 把 JsonNode 转成适合放入帧 data 的普通 Java 值。
     * 数组与对象直接保留 JsonNode，序列化时同样输出标准 JSON。
     */
    private Object toPlainValue(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isTextual()) {
            return node.asString();
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        if (node.isIntegralNumber()) {
            return node.asLong();
        }
        if (node.isNumber()) {
            return node.asDouble();
        }
        return node;
    }

    /** 发送回声帧 */
    private void sendEcho(WebSocketSession session, String text) {
        sessionRegistry.send(session, buildFrame("echo", "echo", text));
    }

    /** 构造统一的下行帧 */
    private Map<String, Object> buildFrame(String channel, String type, Object data) {
        Map<String, Object> frame = new LinkedHashMap<>();
        frame.put("channel", channel);
        frame.put("type", type);
        frame.put("sentAt", Instant.now().toString());
        frame.put("data", data);
        return frame;
    }
}
