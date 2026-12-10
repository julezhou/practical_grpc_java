package com.jule.practical.domain.vo.agent;

import lombok.Data;

/**
 * AgHeartbeat 类是用于表示代理心跳信息的 VO 类
 */
@Data
public class AgHeartbeatVo {



    /**
     * 当前正在运行的扫描任务数量
     */
    private Integer activeScanCount;

    /**
     * 当前连接的蓝牙设备数量
     */
    private Integer connectedDeviceCount;

    /**
     * Agent 当前内存使用量，单位字节
     */
    private Long memoryUsageBytes;

    /**
     * Agent 当前 CPU 使用率，0~100
     */
    private Float cpuUsagePercent;
}
