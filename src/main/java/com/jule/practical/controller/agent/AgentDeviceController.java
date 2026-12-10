package com.jule.practical.controller.agent;

import com.jule.practical.domain.R;
import com.jule.practical.domain.bo.agent.AgConnectDeviceBo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

/**
 * AgentDeviceController 类是控制器类，用于处理与代理设备相关的 HTTP 请求
 */
@Slf4j
@RestController
@RequestMapping("/agent/device")
public class AgentDeviceController {

    /**
     * 蓝牙设备-连接设备
     *
     * @param bo 蓝牙设备连接参数
     */
    @PostMapping("/connectDevice")
    public R<Void> connectDevice(
            @RequestBody
            AgConnectDeviceBo bo
    ) {
        log.info("蓝牙设备-连接设备");
        return R.ok("蓝牙设备-连接设备");
    }

    /**
     * 蓝牙设备-断开设备
     */
    @GetMapping("/disconnectDevice")
    public R<Void> disconnectDevice(
            String deviceId
    ) {
        log.info("蓝牙设备-断开设备");
        return R.ok("蓝牙设备-断开设备");
    }

}
