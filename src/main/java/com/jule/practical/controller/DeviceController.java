package com.jule.practical.controller;

import cn.hutool.json.JSONUtil;
import com.jule.practical.service.proto.DeviceServiceImpl;
import com.jule.proto.agent.*;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

/**
 * DeviceController 类是控制器类，用于处理 HTTP 请求，调用设备服务进行蓝牙操作
 */
@Slf4j
@RequestMapping("/agent/device")
@RestController
public class DeviceController {
    @Resource
    private DeviceServiceImpl deviceService;

    /**
     * 开始扫描设备
     *
     * @param timeout 扫描超时时间
     * @return DevicePage
     */
    @GetMapping("/startScan")
    public DevicePage startScan(Integer timeout) {
        DevicePage devicePage = deviceService.startScan(timeout);
        log.info("devicePage: {}", devicePage);
        return devicePage;
    }

    @PostMapping("/connectDevice")
    public BluetoothApiConnectVo connectDevice(
            @RequestBody
            ConnectBo bo
    ) {
        BluetoothApiConnectVo connectVo = deviceService.connectDevice(bo);
        log.info("connectVo: {}", connectVo);
        return connectVo;
    }

    @PostMapping("/disconnectDevice")
    public BluetoothApiConnectVo disconnectDevice(
            @RequestBody
            DisconnectBo bo
    ) {
        BluetoothApiConnectVo connectVo = deviceService.disconnectDevice(bo);
        log.info("disconnectVo: {}", connectVo);
        return connectVo;
    }

    @PostMapping("/writeCharacteristic")
    public BluetoothApiWriteVo writeCharacteristic(
            @RequestBody
            WriteCharacteristicBo bo) {
        BluetoothApiWriteVo writeVo = deviceService.writeCharacteristic(bo);
        log.info("writeVo: {}", writeVo);
        return writeVo;
    }

    @PostMapping("/subscribeCharacteristic")
    public BluetoothApiSubscribeVo subscribeCharacteristic(
            @RequestBody
            SubscribeBo bo
    ) {
        BluetoothApiSubscribeVo subscribeVo = deviceService.subscribeCharacteristic(bo);
        log.info("subscribeVo: {}", subscribeVo);
        return subscribeVo;
    }

    @PostMapping("/unsubscribeCharacteristic")
    public BluetoothApiSubscribeVo unsubscribeCharacteristic(
            @RequestBody
            SubscribeBo bo
    ) {
        BluetoothApiSubscribeVo subscribeVo = deviceService.unsubscribeCharacteristic(bo);
        log.info("unsubscribeVo: {}", subscribeVo);
        return subscribeVo;
    }
}
