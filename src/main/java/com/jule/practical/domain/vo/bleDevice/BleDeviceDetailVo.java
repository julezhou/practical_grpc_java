package com.jule.practical.domain.vo.bleDevice;

import com.jule.practical.domain.vo.bledeviceUuid.BleDeviceUuidVo;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 蓝牙设备信息表
 */
@Data
public class BleDeviceDetailVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
    /**
     * 设备ID
     */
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

    /**
     * 设备UUID列表
     */
    private List<BleDeviceUuidVo> bleDeviceUuidList;
}
