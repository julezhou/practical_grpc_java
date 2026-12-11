package com.jule.practical.domain.bo.agent;

import lombok.Data;

/**
 * AgNotifyBo 类是用于表示代理通知的业务对象
 */
@Data
public class AgNotifyBo extends AgAgentTargetBo {

    /**
     * 通知的设备ID
     */
    private String deviceId;

    /**
     * 服务的UUID
     */
    private String serviceUuid;

    /**
     * 特征值的UUID
     */
    private String characteristicUuid;
}
