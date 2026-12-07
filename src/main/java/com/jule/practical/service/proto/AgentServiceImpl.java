package com.jule.practical.service.proto;

import com.google.protobuf.Empty;
import com.jule.proto.agent.AgentServiceGrpc;
import com.jule.proto.agent.BluetoothAgentHealthVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;

/**
 * AgentServiceImpl 类是服务实现类，用于处理业务逻辑
 */
@Slf4j
@Service
public class AgentServiceImpl {

    @Resource
    private AgentServiceContent agentServiceContent;
    private AgentServiceGrpc.AgentServiceBlockingStub agentService;

    @PostConstruct
    public void init() {
        agentService = agentServiceContent.agentService;
    }

    public AgentServiceImpl(AgentServiceContent agentServiceContent) {
        this.agentService = agentServiceContent.agentService;
    }

    /**
     * 获取Agent健康状态
     *
     * @return BluetoothAgentHealthVo
     */
    public BluetoothAgentHealthVo getHealth() {
        BluetoothAgentHealthVo health = agentService.getHealth(Empty.getDefaultInstance());
        log.info("Agent Health: \n{}", health);
        return health;
    }
}
