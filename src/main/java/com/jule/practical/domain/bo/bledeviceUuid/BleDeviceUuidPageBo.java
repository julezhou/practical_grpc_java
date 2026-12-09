package com.jule.practical.domain.bo.bledeviceUuid;

import com.jule.practical.domain.bo.PageBo;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 蓝牙设备UUID信息表
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class BleDeviceUuidPageBo extends PageBo {
    /**
     * UUID
     */
    @NotBlank(message = "UUID不能为空")
    private String uuid;

    /**
     * 设备ID
     */
    @NotBlank(message = "设备ID不能为空")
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
