package com.jule.practical.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.jule.practical.domain.bo.bleDevice.BleDeviceDetailBo;
import com.jule.practical.domain.vo.PageVo;
import com.jule.practical.domain.R;
import com.jule.practical.domain.bo.bleDevice.BleDeviceBo;
import com.jule.practical.domain.bo.bleDevice.BleDevicePageBo;
import com.jule.practical.domain.vo.bleDevice.BleDeviceDetailVo;
import com.jule.practical.domain.vo.bleDevice.BleDeviceVo;
import com.jule.practical.service.BleDeviceService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 蓝牙设备控制器
 */
@Slf4j
@RequestMapping("/bleDevice")
@RestController
public class BleDeviceController {
    @Resource
    private BleDeviceService bleDeviceService;

    /**
     * 获取蓝牙设备列表-分页
     *
     * @param pageBo 分页参数
     * @return 分页结果
     */
    @GetMapping("/selectPage")
    public PageVo<BleDeviceVo> selectPage(BleDevicePageBo pageBo) {
        IPage<BleDeviceVo> result = bleDeviceService.selectPage(pageBo);
        return PageVo.of(result.getTotal(), result.getRecords());
    }

    /**
     * 获取蓝牙设备列表
     *
     * @param bo 查询参数
     * @return 查询结果
     */
    @GetMapping("/selectList")
    public R<List<BleDeviceVo>> selectList(BleDeviceBo bo) {
        List<BleDeviceVo> result = bleDeviceService.selectList(bo);
        return R.ok(result);
    }

    /**
     * 获取蓝牙设备详情
     *
     * @param id 设备ID
     * @return 设备详情
     */
    @GetMapping("/selectById")
    public R<BleDeviceDetailVo> selectById(Long id) {
        BleDeviceDetailVo result = bleDeviceService.selectById(id);
        return R.ok(result);
    }

    /**
     * 新增蓝牙预设蓝牙设备
     *
     * @param bo 新增参数
     * @return 新增结果
     */
    @GetMapping("/insert")
    public R<Boolean> insert(BleDeviceDetailBo bo) {
        Boolean result = bleDeviceService.add(bo);
        return R.ok(result);
    }

    /**
     * 修改蓝牙设备信息
     *
     * @param bo 修改参数
     * @return 修改结果
     */
    @GetMapping("/update")
    public R<Boolean> update(BleDeviceDetailBo bo) {
        Boolean result = bleDeviceService.update(bo);
        return R.ok(result);
    }

    /**
     * 删除蓝牙设备
     *
     * @param id 设备ID
     * @return 删除结果
     */
    @GetMapping("/delete")
    public R<Boolean> delete(Long id) {
        Boolean result = bleDeviceService.delete(id);
        return R.ok(result);
    }
}
