package com.jule.practical.domain.vo.login;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 用户信息VO
 */
@Data
@Accessors(chain = true)
public class BleUserInfoVo {
    /**
     * 用户id
     */
    private Long userId;

    /**
     * 用户名
     */
    private String username;

    /**
     * 租户id
     */
    private String tenantId;

    /**
     * 客户端唯一编号
     */
    private String clientId;

    /**
     * Agent唯一id
     */
    private String agentId;
}
