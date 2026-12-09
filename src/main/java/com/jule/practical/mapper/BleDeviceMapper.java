package com.jule.practical.mapper;

import com.github.yulichang.base.MPJBaseMapper;
import com.jule.practical.domain.BleDevice;
import org.apache.ibatis.annotations.Mapper;

/**
 * 蓝牙设备信息表
 */
@Mapper
public interface BleDeviceMapper extends MPJBaseMapper<BleDevice> {
}
