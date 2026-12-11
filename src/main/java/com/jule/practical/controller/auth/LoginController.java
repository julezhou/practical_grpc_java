package com.jule.practical.controller.auth;

import com.jule.practical.domain.R;
import com.jule.practical.domain.bo.login.BleAuthLoginPasswordBo;
import com.jule.practical.domain.vo.login.BleUserInfoVo;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;

/**
 * 登录控制器
 */
@Service
@RestController
@RequestMapping("/login")
public class LoginController {

    /**
     * 登录方法
     */
    @PostMapping("/login")
    public R<BleUserInfoVo> login(
            @RequestBody
            BleAuthLoginPasswordBo bo
    ) {
        // TODO 后续会进行补充相关交互逻辑
        BleUserInfoVo infoVo = new BleUserInfoVo()
                .setUsername(bo.getUsername())
                .setTenantId("default-tenant")
                .setClientId("agent-local-001")
                .setAgentId("agent-local-001");
        return R.ok(infoVo);
    }
}
