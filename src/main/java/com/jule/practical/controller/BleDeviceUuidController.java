package com.jule.practical.controller;

import com.jule.practical.domain.R;
import com.jule.practical.domain.vo.bledeviceUuid.BleDeviceUuidVo;
import com.jule.practical.service.BleDeviceUuidService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 蓝牙设备UUID控制器
 */
@Slf4j
@RequestMapping("/bleDeviceUuid")
@RestController
public class BleDeviceUuidController {
    @Resource
    private BleDeviceUuidService bleDeviceUuidService;

    /**
     * 根据设备ID和UUID类型查询UUID信息
     *
     * @param deviceId 设备ID
     * @param uuidType UUID类型
     * @return 蓝牙设备UUID信息
     */
    @GetMapping("/selectByDeviceAndType")
    public R<BleDeviceUuidVo> selectByDeviceAndType(Long deviceId, String uuidType) {
        BleDeviceUuidVo result = bleDeviceUuidService.selectByDeviceAndType(deviceId, uuidType);
        return R.ok(result);
    }
}
