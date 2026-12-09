package com.jule.practical.domain.bo.bleDevice;

import com.jule.practical.domain.bo.PageBo;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Date;

/**
 * 蓝牙设备信息表
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class BleDevicePageBo extends PageBo {
    /**
     * 设备ID
     */
    private Integer id;

    /**
     * 设备名称
     */
    @NotBlank(message = "设备名称不能为空")
    private String deviceName;

    /**
     * 设备MAC地址
     */
    @NotBlank(message = "设备MAC地址不能为空")
    private String deviceMac;

    /**
     * 是否自动连接
     */
    @NotNull(message = "是否自动连接不能为空")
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
