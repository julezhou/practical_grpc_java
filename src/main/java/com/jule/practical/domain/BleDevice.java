package com.jule.practical.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * 蓝牙设备信息表
 */
@Data
@TableName("ble_device")
public class BleDevice {
    /**
     * 设备ID
     */
    @TableId
    private Integer id;

    /**
     * 设备名称
     */
    private String deviceName;

    /**
     * 设备MAC地址
     */
    private String deviceMac;

    /**
     * 是否自动连接
     */
    private Boolean isAutoConnect;

    /**
     * 设备描述
     */
    private String deviceDescription;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;
}
