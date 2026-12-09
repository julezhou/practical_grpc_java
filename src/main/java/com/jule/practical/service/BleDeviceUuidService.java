package com.jule.practical.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.github.yulichang.query.MPJLambdaQueryWrapper;
import com.jule.practical.domain.BleDeviceUuid;
import com.jule.practical.domain.vo.bledeviceUuid.BleDeviceUuidVo;
import com.jule.practical.mapper.BleDeviceUuidMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 蓝牙设备UUID服务类
 */
@Slf4j
@Service
public class BleDeviceUuidService {
    @Resource
    private BleDeviceUuidMapper baseMapper;

    public BleDeviceUuidVo selectByDeviceAndType(Long deviceId, String uuidType) {
        BleDeviceUuidVo result = baseMapper.selectJoinOne(
                BleDeviceUuidVo.class,
                new MPJLambdaQueryWrapper<BleDeviceUuid>()
                        .eq(BleDeviceUuid::getDeviceId, deviceId)
                        .eq(BleDeviceUuid::getUuidType, uuidType)
        );
        log.info("result: {}", result);
        return result;
    }
}
