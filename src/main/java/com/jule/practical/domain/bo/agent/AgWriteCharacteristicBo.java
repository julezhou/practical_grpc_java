package com.jule.practical.domain.bo.agent;

import lombok.Data;

/**
 * 蓝牙设备-写入特征值参数
 */
@Data
public class AgWriteCharacteristicBo extends AgAgentTargetBo {

    /**
     * 设备ID
     */
    private String deviceId;

    /**
     * 服务UUID
     */
    private String serviceId;

    /**
     * 特征值ID
     */
    private String characteristicId;

    /**
     * 要写入的二进制数据
     */
    private byte[] data;

    /**
     * 是否要求 Write With Response
     */
    private Boolean withResponse = false;

    /**
     * 超时时间（毫秒）
     */
    private Integer timeoutMs;
}
