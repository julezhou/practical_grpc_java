package com.jule.practical.domain.bo.login;

import lombok.Data;

/**
 * 密码登录参数
 */
@Data
public class BleAuthLoginPasswordBo {
    /**
     * 用户名
     */
    private String username;

    /**
     * 密码
     */
    private String password;
}
