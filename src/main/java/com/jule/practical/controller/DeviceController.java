package com.jule.practical.controller;

import cn.hutool.json.JSONUtil;
import com.jule.practical.service.proto.DeviceServiceImpl;
import com.jule.practical.service.proto.EventSubscriptionManager;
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
    @Resource
    private EventSubscriptionManager eventSubscriptionManager;

    /**
     * 开始扫描设备
     *
     * @param timeout 扫描超时时间
     * @return DevicePage
     */
    @GetMapping("/startScan")
    public DevicePage startScan(Integer timeout) {
        DevicePage devicePage = deviceService.startScan(timeout);
        log.info("扫描到的设备数量: {}", devicePage.getDevicesCount());
        return devicePage;
    }

    /**
     * 连接设备
     *
     * @param bo 连接设备参数
     * @return 连接设备结果
     */
    @PostMapping("/connectDevice")
    public BluetoothApiConnectVo connectDevice(
            @RequestBody
            ConnectBo bo
    ) {
        BluetoothApiConnectVo connectVo = deviceService.connectDevice(bo);
        return connectVo;
    }

    /**
     * 断开设备连接
     *
     * @param bo 断开设备参数
     * @return 断开设备结果
     */
    @PostMapping("/disconnectDevice")
    public BluetoothApiConnectVo disconnectDevice(
            @RequestBody
            DisconnectBo bo
    ) {
        BluetoothApiConnectVo connectVo = deviceService.disconnectDevice(bo);
        return connectVo;
    }

    /**
     * 写入特征值
     *
     * @param bo 写入特征值参数
     * @return 写入特征值结果
     */
    @PostMapping("/writeCharacteristic")
    public BluetoothApiWriteVo writeCharacteristic(
            @RequestBody
            WriteCharacteristicBo bo) {
        BluetoothApiWriteVo writeVo = deviceService.writeCharacteristic(bo);
        return writeVo;
    }

    /**
     * 订阅特征值
     *
     * @param bo 订阅特征值参数
     * @return 订阅特征值结果
     */
    @PostMapping("/subscribeCharacteristic")
    public BluetoothApiSubscribeVo subscribeCharacteristic(
            @RequestBody
            SubscribeBo bo
    ) {
        BluetoothApiSubscribeVo subscribeVo = deviceService.subscribeCharacteristic(bo);
        return subscribeVo;
    }

    /**
     * 取消订阅特征值
     *
     * @param bo 取消订阅特征值参数
     * @return 取消订阅特征值结果
     */
    @PostMapping("/unsubscribeCharacteristic")
    public BluetoothApiSubscribeVo unsubscribeCharacteristic(
            @RequestBody
            SubscribeBo bo
    ) {
        BluetoothApiSubscribeVo subscribeVo = deviceService.unsubscribeCharacteristic(bo);
        return subscribeVo;
    }
}
