package com.jule.practical.controller.agent;

import com.jule.practical.domain.R;
import com.jule.practical.domain.bo.agent.AgConnectDeviceBo;
import com.jule.practical.domain.vo.login.BleUserInfo;
import com.jule.practical.service.agent.AgentCommandService;
import com.jule.practical.util.LoginUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Agent 设备控制器：蓝牙设备连接 / 断开命令下发。
 *
 * 操作对象是 Agent 扫描发现的「蓝牙设备」（真实周边设备），
 * 与 BleDeviceController 管理的「预设设备」台账是两个概念。
 */
@Slf4j
@RestController
@RequestMapping("/agent/device")
public class AgentDeviceController {

    @Resource
    private AgentCommandService agentCommandService;

    /**
     * 蓝牙设备-连接设备
     *
     * @param bo 连接参数（deviceId、timeoutMs、autoSubscribeNotifications，可含 tenantId / agentId）
     * @return commandId
     */
    @PostMapping("/connectDevice")
    public R<String> connectDevice(@RequestBody AgConnectDeviceBo bo) {
        log.info("蓝牙设备-连接设备 device={} timeout={}ms",
                bo.getDeviceId(), bo.getTimeoutMs());
        String commandId = agentCommandService.connectDevice(bo);
        return R.ok("连接命令已下发 command_id=" + commandId, commandId);
    }

    /**
     * 蓝牙设备-断开设备
     *
     * @param deviceId 蓝牙设备 ID
     * @return commandId
     */
    @GetMapping("/disconnectDevice")
    public R<String> disconnectDevice(
            @RequestParam String deviceId
    ) {
        log.info("蓝牙设备-断开设备 device={}", deviceId);
        BleUserInfo userInfo = LoginUtil.getUserInfo();
        String commandId = agentCommandService.disconnectDevice(deviceId, userInfo.getTenantId(), userInfo.getAgentId());
        return R.ok("断开命令已下发 command_id=" + commandId, commandId);
    }
}
