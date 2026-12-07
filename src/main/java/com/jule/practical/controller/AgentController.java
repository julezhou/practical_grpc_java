package com.jule.practical.controller;

import cn.hutool.json.JSONUtil;
import com.jule.practical.service.proto.AgentServiceImpl;
import com.jule.proto.agent.BluetoothAgentHealthVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AgentController 类是控制器类，用于处理 HTTP 请求，调用代理服务进行相关操作
 */
@Slf4j
@RequestMapping("/agent/info")
@RestController
public class AgentController {
    @Resource
    private AgentServiceImpl agentService;

    /**
     * 获取代理服务的健康信息
     *
     * @return 代理服务的健康信息
     */
    @GetMapping("/health")
    public BluetoothAgentHealthVo getHealth() {
        BluetoothAgentHealthVo health = agentService.getHealth();
        log.info("health: {}", health);
        return health;
    }
}
