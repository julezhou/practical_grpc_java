package com.jule.practical.util;

import com.jule.practical.domain.vo.login.BleUserInfo;

public class LoginUtil {
    /**
     * 获取用户信息
     *
     * @return 用户信息
     */
    public static BleUserInfo getUserInfo() {
        return new BleUserInfo()
                .setUserId(1L)
                .setUsername("admin")
                .setTenantId("default-tenant")
                .setClientId("agent-local-001")
                .setAgentId("agent-local-001");
    }
}
