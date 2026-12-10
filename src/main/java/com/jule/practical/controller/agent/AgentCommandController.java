package com.jule.practical.controller.agent;

import com.jule.practical.domain.R;
import com.jule.practical.domain.bo.agent.AgScanCommandBo;
import com.jule.practical.domain.bo.agent.AgNotifyBo;
import com.jule.practical.domain.bo.agent.AgWriteCharacteristicBo;
import com.jule.practical.domain.bo.agent.AgReadCharacteristicBo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

/**
 * AgentCommandController 类是控制器类，用于处理与代理命令相关的 HTTP 请求
 */
@Slf4j
@RestController
@RequestMapping("/agent/command")
public class AgentCommandController {
    /**
     * 开始扫描设备
     *
     * @param bo 扫描参数
     * @return 操作结果
     */
    @PostMapping("/startScan")
    public R<Void> startScan(
            @RequestBody
            AgScanCommandBo bo
    ) {
        log.info("开始扫描设备");
        return R.ok("开始扫描设备");
    }

    /**
     * 停止扫描
     *
     * @param scanId 扫描ID
     * @return 操作结果
     */
    @GetMapping("/stopScan")
    public R<Void> stopScan(String scanId) {
        log.info("停止扫描");
        return R.ok("停止扫描");
    }

    /**
     * 蓝牙设备-读取特征值
     *
     * @param bo 蓝牙设备读取特征值参数
     */
    @PostMapping("/readCharacteristic")
    public R<Void> readCharacteristic(
            @RequestBody
            AgReadCharacteristicBo bo
    ) {
        log.info("蓝牙设备-读取特征值");
        return R.ok("蓝牙设备-读取特征值");
    }

    /**
     * 蓝牙设备-写入特征值
     *
     * @param bo 蓝牙设备写入特征值参数
     */
    @PostMapping("/writeCharacteristic")
    public R<Void> writeCharacteristic(
            @RequestBody
            AgWriteCharacteristicBo bo
    ) {
        log.info("蓝牙设备-写入特征值");
        return R.ok("蓝牙设备-写入特征值");
    }

    /**
     * 蓝牙设备-开启通知
     *
     * @param bo 蓝牙设备开启通知参数
     */
    @PostMapping("/enableNotification")
    public R<Void> enableNotification(
            @RequestBody
            AgNotifyBo bo
    ) {
        log.info("蓝牙设备-开启通知");
        return R.ok("蓝牙设备-开启通知");
    }

    /**
     * 蓝牙设备-停止通知
     *
     * @param bo 蓝牙设备停止通知参数
     */
    @PostMapping("/disableNotification")
    public R<Void> disableNotification(
            @RequestBody
            AgNotifyBo bo
    ) {
        log.info("蓝牙设备-停止通知");
        return R.ok("蓝牙设备-停止通知");
    }

}
