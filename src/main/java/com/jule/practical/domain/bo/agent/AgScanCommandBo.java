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

}
