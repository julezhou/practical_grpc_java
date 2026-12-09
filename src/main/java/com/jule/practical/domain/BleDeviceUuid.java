package com.jule.practical.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 蓝牙设备UUID信息表
 */
@Data
@TableName("ble_device_uuid")
public class BleDeviceUuid {
    /**
     * UUID
     */
    @TableField("uuid")
    private String uuid;

    /**
     * 设备ID
     */
    @TableField("device_id")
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
