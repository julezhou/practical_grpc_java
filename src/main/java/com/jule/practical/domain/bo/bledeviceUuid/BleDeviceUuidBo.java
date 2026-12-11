package com.jule.practical.domain.bo.bledeviceUuid;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 蓝牙设备UUID信息表
 */
@Data
public class BleDeviceUuidBo {
    /**
     * UUID
     */
    @NotBlank(message = "UUID不能为空")
    private String uuid;

    /**
     * 设备ID
     */
    private Long deviceId;

    /**
     * UUID类型
     */
    @NotBlank(message = "UUID类型不能为空")
    private String uuidType;

    /**
     * UUID描述
     */
    private String uuidDescription;
}
