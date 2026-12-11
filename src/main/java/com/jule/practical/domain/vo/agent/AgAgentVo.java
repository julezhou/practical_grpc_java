package com.jule.practical.domain.vo.agent;

import com.jule.practical.service.agent.AgentSession;
import lombok.Data;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Agent 会话查询 VO：对应 AgentSessionRegistry 中的一个 Agent 会话。
 */
@Data
public class AgAgentVo {

    /** 租户 ID */
    private String tenantId;

    /** Agent ID */
    private String agentId;

    /** 服务端分配的会话代数 */
    private Long sessionGeneration;

    /** 是否在线 */
    private Boolean online;

    /** Agent 软件版本 */
    private String agentVersion;

    /** 操作系统 */
    private String platform;

    /** 操作系统版本 */
    private String osVersion;

    /** CPU 架构 */
    private String architecture;

    /** 主机名 */
    private String hostname;

    /** Python 版本 */
    private String pythonVersion;

    /** 支持的能力 */
    private List<String> capabilities;

    /** 蓝牙适配器 */
    private List<Map<String, Object>> adapters;

    /** Agent 启动时间 */
    private Instant startedAt;

    /** 运行状态 */
    private String runState;

    /** 当前扫描任务数量 */
    private Integer activeScanCount;

    /** 当前连接设备数量 */
    private Integer connectedDeviceCount;

    /** 内存使用（字节） */
    private Long memoryUsageBytes;

    /** CPU 使用率 */
    private Float cpuUsagePercent;

    /** 当前扫描任务 ID */
    private List<String> activeScanIds;

    /** 当前已连接设备 */
    private List<Map<String, Object>> connectedDevices;

    /** 会话建立时间 */
    private Instant connectedAt;

    /** 最近活跃时间 */
    private Instant lastSeenAt;

    /**
     * 由会话实体转换
     */
    public static AgAgentVo from(AgentSession session) {
        AgAgentVo vo = new AgAgentVo();
        vo.setTenantId(session.getTenantId());
        vo.setAgentId(session.getAgentId());
        vo.setSessionGeneration(session.getSessionGeneration());
        vo.setOnline(session.isOnline());
        vo.setAgentVersion(session.getAgentVersion());
        vo.setPlatform(session.getPlatform());
        vo.setOsVersion(session.getOsVersion());
        vo.setArchitecture(session.getArchitecture());
        vo.setHostname(session.getHostname());
        vo.setPythonVersion(session.getPythonVersion());
        vo.setCapabilities(session.getCapabilities());
        vo.setAdapters(session.getAdapters());
        vo.setStartedAt(session.getStartedAt());
        vo.setRunState(session.getRunState());
        vo.setActiveScanCount(session.getActiveScanCount());
        vo.setConnectedDeviceCount(session.getConnectedDeviceCount());
        vo.setMemoryUsageBytes(session.getMemoryUsageBytes());
        vo.setCpuUsagePercent(session.getCpuUsagePercent());
        vo.setActiveScanIds(session.getActiveScanIds());
        vo.setConnectedDevices(session.getConnectedDevices());
        vo.setConnectedAt(session.getConnectedAt());
        vo.setLastSeenAt(session.getLastSeenAt());
        return vo;
    }
}
