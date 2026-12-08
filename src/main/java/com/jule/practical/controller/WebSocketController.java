package com.jule.practical.controller;

import com.jule.practical.config.ApplicationConfig;
import jakarta.annotation.Resource;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;

/**
 * WebSocket控制器
 */
@Controller
public class WebSocketController {

    @MessageMapping("/messages")
    @SendTo("/receive/messages")
    public String sendMessage(String info) {
        // 这里可以处理业务逻辑，然后返回消息给所有订阅 /topic/messages 的客户端
        return "服务器已收到: " + info;
    }
}
