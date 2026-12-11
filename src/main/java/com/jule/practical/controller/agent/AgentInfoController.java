package com.jule.practical.controller.agent;

import com.jule.practical.domain.R;
import com.jule.practical.domain.vo.agent.AgAgentVo;
import com.jule.practical.domain.vo.agent.AgCommandRecordVo;
import com.jule.practical.domain.vo.login.BleUserInfo;
import com.jule.practical.service.agent.AgentCommandRecord;
import com.jule.practical.service.agent.AgentCommandTracker;
import com.jule.practical.service.agent.AgentSession;
import com.jule.practical.service.agent.AgentSessionRegistry;
import com.jule.practical.util.LoginUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Agent 信息查询控制器：查看在线 Agent 会话与命令执行记录。
 *
 * 数据全部来自内存（会话注册表 / 命令跟踪器），不落库：
 * 会话随 Python Agent 握手与心跳实时更新。
 */
@Slf4j
@RestController
@RequestMapping("/agent/info")
public class AgentInfoController {

    @Resource
    private AgentSessionRegistry sessionRegistry;

    @Resource
    private AgentCommandTracker commandTracker;

    /**
     * 查询 Agent 会话列表
     *
     * @param onlineOnly 是否只看在线（默认 false 查全部）
     * @return 会话列表（按最近活跃时间倒序）
     */
    @GetMapping("/selectList")
    public R<List<AgAgentVo>> selectList(
            @RequestParam(required = false, defaultValue = "false") Boolean onlineOnly
    ) {
        List<AgentSession> sessions = Boolean.TRUE.equals(onlineOnly)
                ? sessionRegistry.listOnline()
                : sessionRegistry.list();
        return R.ok(sessions.stream().map(AgAgentVo::from).toList());
    }

    /**
     * 查询单个 Agent 会话
     *
     * @param tenantId 租户 ID（选填，缺省用默认）
     * @param agentId  Agent ID（选填，缺省用默认）
     * @return 会话详情；不存在返回 null
     */
    @GetMapping("/selectById")
    public R<AgAgentVo> selectById(
            @RequestParam(required = false) String tenantId,
            @RequestParam(required = false) String agentId
    ) {
        BleUserInfo userInfo = LoginUtil.getUserInfo();
        AgentSession session = sessionRegistry.get(userInfo.getTenantId(), userInfo.getAgentId());
        return R.ok(session == null ? null : AgAgentVo.from(session));
    }

    /**
     * 查询最近的命令执行记录
     *
     * @param limit 返回条数上限（默认 50）
     */
    @GetMapping("/commandList")
    public R<List<AgCommandRecordVo>> commandList(
            @RequestParam(required = false, defaultValue = "50") Integer limit
    ) {
        List<AgentCommandRecord> records = commandTracker.listRecent(
                limit == null || limit <= 0 ? 50 : Math.min(limit, 200));
        return R.ok(records.stream().map(AgCommandRecordVo::from).toList());
    }

    /**
     * 查询单条命令执行记录
     *
     * @param commandId 命令 ID
     */
    @GetMapping("/command")
    public R<AgCommandRecordVo> command(@RequestParam String commandId) {
        AgentCommandRecord record = commandTracker.get(commandId);
        return R.ok(record == null ? null : AgCommandRecordVo.from(record));
    }
}
