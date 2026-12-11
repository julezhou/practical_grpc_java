package com.jule.practical.domain.bo.agent;

import lombok.Data;

import java.util.List;

/**
 * AgScanCommandBo 类是用于表示代理扫描命令的 BO 类
 */
@Data
public class AgScanCommandBo extends AgAgentTargetBo {

    /**
     * Agent 当前运行状态
     */
    private String state;

    /**
     * 扫描策略
     */
    private Long durationSeconds = 0L;

    /**
     * 要扫描的Service UUID
     */
    private List<String> serviceUuids;

    /**
     * 要过滤的设备名称前缀
     */
    private String namePrefix;

    /**
     * 是否允许重复发现事件
     */
    private Boolean allowDuplicates;

    /**
     * 指定蓝牙适配器
     */
    private String adapterId;

    /**
     * 目标设备 MAC 地址过滤：非空时只上报 MAC 匹配的设备
     * （配合 serviceUuids 实现「mac + 服务 UUID」精准定位扫描）
     */
    private String targetMac;

    /**
     * 扫描结束后是否自动连接信号强度（RSSI）最高的设备
     */
    private Boolean autoConnect;

}
