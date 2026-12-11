package com.jule.practical.domain.bo.agent;

import lombok.Data;

/**
 * 读取特征值参数
 */
@Data
public class AgReadCharacteristicBo extends AgAgentTargetBo {
    /**
     * 设备ID
     */
    private String deviceId;

    /**
     * 服务UUID
     */
    private String serviceId;

    /**
     * 特征值UUID
     */
    private String characteristicUuid;

    /**
     * 超时时间（毫秒）
     */
    private Integer timeoutMs;
}
