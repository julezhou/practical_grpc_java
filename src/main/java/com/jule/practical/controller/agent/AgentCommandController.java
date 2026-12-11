package com.jule.practical.controller.agent;

import com.jule.practical.domain.R;
import com.jule.practical.domain.bo.agent.AgNotifyBo;
import com.jule.practical.domain.bo.agent.AgReadCharacteristicBo;
import com.jule.practical.domain.bo.agent.AgScanCommandBo;
import com.jule.practical.domain.bo.agent.AgWriteCharacteristicBo;
import com.jule.practical.domain.vo.login.BleUserInfo;
import com.jule.practical.service.agent.AgentCommandService;
import com.jule.practical.util.LoginUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Agent 命令控制器：把 Web 端的蓝牙命令转换为 AgentCommand（protobuf）经 MQTT 下发。
 *
 * 命令链路：
 *   Web → 本控制器 → AgentCommandService → MQTT down
 *   → Python CommandDispatcher → CommandAck / CommandResult（MQTT up）
 *   → WebSocket /receive/events 实时回推前端。
 *
 * 返回值：data 中携带 commandId（扫描另含 scanId），可凭此在
 * /agent/info/command 中查询执行进度。
 */
@Slf4j
@RestController
@RequestMapping("/agent/command")
public class AgentCommandController {

    @Resource
    private AgentCommandService agentCommandService;

    /**
     * 开始扫描设备
     *
     * @param bo 扫描参数（可含 tenantId / agentId）
     * @return commandId 与 scanId
     */
    @PostMapping("/startScan")
    public R<Map<String, String>> startScan(@RequestBody AgScanCommandBo bo) {
        log.info("开始扫描设备 tenant={} agent={} duration={}s",
                bo.getTenantId(), bo.getAgentId(), bo.getDurationSeconds());
        Map<String, String> result = agentCommandService.startScan(bo);
        return R.ok("扫描命令已下发 command_id=" + result.get("commandId")
                + " scan_id=" + result.get("scanId"), result);
    }

    /**
     * 停止扫描
     *
     * @param scanId   扫描任务 ID（startScan 返回的 scanId）
     * @return commandId
     */
    @GetMapping("/stopScan")
    public R<String> stopScan(
            @RequestParam String scanId
    ) {
        log.info("停止扫描 scanId={}", scanId);
        BleUserInfo userInfo = LoginUtil.getUserInfo();
        String commandId = agentCommandService.stopScan(scanId, userInfo.getTenantId(), userInfo.getAgentId());
        return R.ok("停止扫描命令已下发 command_id=" + commandId, commandId);
    }

    /**
     * 蓝牙设备-读取特征值
     *
     * @param bo 读取参数
     * @return commandId
     */
    @PostMapping("/readCharacteristic")
    public R<String> readCharacteristic(@RequestBody AgReadCharacteristicBo bo) {
        log.info("蓝牙设备-读取特征值 device={} service={} characteristic={}",
                bo.getDeviceId(), bo.getServiceId(), bo.getCharacteristicUuid());
        String commandId = agentCommandService.readCharacteristic(bo);
        return R.ok("读取命令已下发 command_id=" + commandId, commandId);
    }

    /**
     * 蓝牙设备-写入特征值
     *
     * @param bo 写入参数
     * @return commandId
     */
    @PostMapping("/writeCharacteristic")
    public R<String> writeCharacteristic(@RequestBody AgWriteCharacteristicBo bo) {
        log.info("蓝牙设备-写入特征值 device={} service={} characteristic={}",
                bo.getDeviceId(), bo.getServiceId(), bo.getCharacteristicId());
        String commandId = agentCommandService.writeCharacteristic(bo);
        return R.ok("写入命令已下发 command_id=" + commandId, commandId);
    }

    /**
     * 蓝牙设备-开启通知
     *
     * @param bo 通知参数
     * @return commandId
     */
    @PostMapping("/enableNotification")
    public R<String> enableNotification(@RequestBody AgNotifyBo bo) {
        log.info("蓝牙设备-开启通知 device={} characteristic={}",
                bo.getDeviceId(), bo.getCharacteristicUuid());
        String commandId = agentCommandService.startNotify(bo);
        return R.ok("开启通知命令已下发 command_id=" + commandId, commandId);
    }

    /**
     * 蓝牙设备-停止通知
     *
     * @param bo 通知参数
     * @return commandId
     */
    @PostMapping("/disableNotification")
    public R<String> disableNotification(@RequestBody AgNotifyBo bo) {
        log.info("蓝牙设备-停止通知 device={} characteristic={}",
                bo.getDeviceId(), bo.getCharacteristicUuid());
        String commandId = agentCommandService.stopNotify(bo);
        return R.ok("停止通知命令已下发 command_id=" + commandId, commandId);
    }
}
