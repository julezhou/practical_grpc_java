package com.jule.practical.domain.vo.bledeviceUuid;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 蓝牙设备UUID信息表
 */
@Data
public class BleDeviceUuidVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
    /**
     * UUID
     */
    private String uuid;

    /**
     * 设备ID
     */
    private Integer deviceId;

    /**
     * UUID类型
     */
    private String uuidType;

    /**
     * UUID描述
     */
    private String uuidDescription;
}
