package com.jule.practical.domain.bo.agent;

import lombok.Data;

/**
 * AgConnectDeviceBo 类是用于表示代理连接设备的 BO 类
 */
@Data
public class AgConnectDeviceBo extends AgAgentTargetBo {
    /**
     * 设备id
     */
    private String deviceId;

    /**
     * 连接超时时间，单位毫秒
     */
    private Integer timeoutMs;

    /**
     * 连接后是否自动订阅已配置的通知
     */
    private Boolean autoSubscribeNotifications;
}
