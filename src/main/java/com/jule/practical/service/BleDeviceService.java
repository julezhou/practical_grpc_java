package com.jule.practical.service;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.github.yulichang.query.MPJLambdaQueryWrapper;
import com.jule.practical.domain.BleDevice;
import com.jule.practical.domain.BleDeviceUuid;
import com.jule.practical.domain.bo.bleDevice.BleDeviceBo;
import com.jule.practical.domain.bo.bleDevice.BleDeviceDetailBo;
import com.jule.practical.domain.bo.bleDevice.BleDevicePageBo;
import com.jule.practical.domain.vo.bleDevice.BleDeviceDetailVo;
import com.jule.practical.domain.vo.bleDevice.BleDeviceVo;
import com.jule.practical.domain.vo.bledeviceUuid.BleDeviceUuidVo;
import com.jule.practical.mapper.BleDeviceMapper;
import com.jule.practical.mapper.BleDeviceUuidMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 蓝牙设备服务类
 */
@Slf4j
@Service
public class BleDeviceService {
    @Resource
    private BleDeviceMapper baseMapper;
    @Resource
    private BleDeviceUuidMapper bleDeviceUuidMapper;

    /**
     * 查询蓝牙设备列表-分页
     *
     * @param pageBo 蓝牙设备分页查询参数
     * @return 蓝牙设备列表
     */
    public IPage<BleDeviceVo> selectPage(BleDevicePageBo pageBo) {
        MPJLambdaQueryWrapper<BleDevice> queryWrapper =
                new MPJLambdaQueryWrapper<BleDevice>()
                        .selectAll(BleDevice.class)
                        .like(StrUtil.isNotBlank(pageBo.getDeviceName()), BleDevice::getDeviceName, pageBo.getDeviceName())
                        .like(StrUtil.isNotBlank(pageBo.getDeviceMac()), BleDevice::getDeviceMac, pageBo.getDeviceMac())
                        .eq(pageBo.getIsAutoConnect() != null, BleDevice::getIsAutoConnect, pageBo.getIsAutoConnect());

        IPage<BleDeviceVo> page = new Page<>(pageBo.getPageNum(), pageBo.getPageSize());
        IPage<BleDeviceVo> bleDeviceIPage = baseMapper.selectJoinPage(
                page,
                BleDeviceVo.class,
                queryWrapper
        );
        log.info("查询蓝牙设备列表-分页: {}", bleDeviceIPage);
        return bleDeviceIPage;
    }

    /**
     * 查询蓝牙设备列表
     *
     * @param bo 蓝牙设备查询参数
     * @return 蓝牙设备列表
     */
    public List<BleDeviceVo> selectList(BleDeviceBo bo) {
        MPJLambdaQueryWrapper<BleDevice> queryWrapper = new MPJLambdaQueryWrapper<BleDevice>()
                .selectAll(BleDevice.class)
                .like(StrUtil.isNotBlank(bo.getDeviceName()), BleDevice::getDeviceName, bo.getDeviceName())
                .like(StrUtil.isNotBlank(bo.getDeviceMac()), BleDevice::getDeviceMac, bo.getDeviceMac())
                .eq(bo.getIsAutoConnect() != null, BleDevice::getIsAutoConnect, bo.getIsAutoConnect());
        List<BleDeviceVo> list = baseMapper.selectJoinList(
                BleDeviceVo.class,
                queryWrapper
        );
        log.info("查询蓝牙设备列表: {}", list);
        return list;
    }

    public BleDeviceDetailVo selectById(Long id) {
        BleDevice bleDevice = baseMapper.selectById(id);
        if (bleDevice == null) {
            return null;
        }
        BleDeviceDetailVo result = BeanUtil.copyProperties(bleDevice, BleDeviceDetailVo.class);
        List<BleDeviceUuidVo> uuids = bleDeviceUuidMapper.selectJoinList(
                BleDeviceUuidVo.class,
                new MPJLambdaQueryWrapper<BleDeviceUuid>()
                        .selectAll(BleDeviceUuid.class)
                        .eq(BleDeviceUuid::getDeviceId, id)
        );
        result.setBleDeviceUuidList(uuids);
        return result;
    }

    /**
     * 查询全部「自动连接」预设设备详情（含 UUID 列表）。
     *
     * 用途：Agent 上线（Welcome 阶段）时，服务端据此组装自动连接清单，
     * 按 mac + service UUID 唯一定位设备后下发给 Agent 自行连接。
     * 仅返回 isAutoConnect=true 且已登记 MAC 的设备。
     *
     * @return 自动连接预设设备详情列表
     */
    public List<BleDeviceDetailVo> listAutoConnectDevices() {
        MPJLambdaQueryWrapper<BleDevice> queryWrapper = new MPJLambdaQueryWrapper<BleDevice>()
                .selectAll(BleDevice.class)
                .eq(BleDevice::getIsAutoConnect, true)
                .isNotNull(BleDevice::getDeviceMac);
        List<BleDeviceVo> devices = baseMapper.selectJoinList(BleDeviceVo.class, queryWrapper);

        return devices.stream().map(device -> {
            BleDeviceDetailVo detail = BeanUtil.copyProperties(device, BleDeviceDetailVo.class);
            List<BleDeviceUuidVo> uuids = bleDeviceUuidMapper.selectJoinList(
                    BleDeviceUuidVo.class,
                    new MPJLambdaQueryWrapper<BleDeviceUuid>()
                            .selectAll(BleDeviceUuid.class)
                            .eq(BleDeviceUuid::getDeviceId, device.getId())
            );
            detail.setBleDeviceUuidList(uuids);
            return detail;
        }).toList();
    }

    public Boolean add(BleDeviceDetailBo bo) {
        BleDevice bleDevice = BeanUtil.copyProperties(bo, BleDevice.class);
        int result = baseMapper.insert(bleDevice);
        if (result <= 0) {
            return false;
        }
        List<BleDeviceUuid> uuidList = BeanUtil.copyToList(bo.getBleDeviceUuidList(), BleDeviceUuid.class);
        uuidList.forEach(uuid -> uuid.setDeviceId(bleDevice.getId()));
        bleDeviceUuidMapper.insert(uuidList);
        return true;
    }

    @Transactional
    public Boolean update(BleDeviceDetailBo bo) {
        Long deviceId = bo.getId();
        if (deviceId == null) {
            return false;
        }
        BleDevice bleDevice = BeanUtil.copyProperties(bo, BleDevice.class);
        int result = baseMapper.updateById(bleDevice);
        if (result <= 0) {
            return false;
        }
        bleDeviceUuidMapper.delete(
                Wrappers.lambdaQuery(BleDeviceUuid.class)
                        .eq(BleDeviceUuid::getDeviceId, deviceId)
        );
        List<BleDeviceUuid> uuidList = BeanUtil.copyToList(bo.getBleDeviceUuidList(), BleDeviceUuid.class);
        uuidList.forEach(uuid -> uuid.setDeviceId(deviceId));
        bleDeviceUuidMapper.insert(uuidList);
        return true;
    }

    @Transactional
    public Boolean delete(Long id) {
        int result = baseMapper.deleteById(id);
        if (result <= 0) {
            return false;
        }
        result = bleDeviceUuidMapper.delete(
                Wrappers.lambdaQuery(BleDeviceUuid.class)
                        .eq(BleDeviceUuid::getDeviceId, id)
        );
        return result > 0;
    }
}
