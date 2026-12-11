package com.jule.practical.service.agent;

import lombok.Data;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 会话实体：记录一个在线（或曾经在线）的 Python Agent。
 *
 * 生命周期：
 *   Hello 到达 → 注册 / 重连（sessionGeneration 递增）
 *   Heartbeat  → 刷新 lastSeenAt 与运行指标
 *   超时 / 停机 → 标记离线
 */
@Data
public class AgentSession {

    /** 租户 ID */
    private String tenantId;

    /** Agent ID */
    private String agentId;

    /** 服务端分配的会话代数；每次成功握手递增 */
    private long sessionGeneration;

    /** 是否在线 */
    private boolean online;

    // ---------- 来自 AgentHello 的静态信息 ----------
    /** Agent 软件版本 */
    private String agentVersion;
    /** 操作系统（枚举名，如 AGENT_PLATFORM_WINDOWS） */
    private String platform;
    /** 操作系统版本 */
    private String osVersion;
    /** CPU 架构 */
    private String architecture;
    /** 主机名 */
    private String hostname;
    /** Python 版本 */
    private String pythonVersion;
    /** 支持的能力列表 */
    private List<String> capabilities = new ArrayList<>();
    /** 蓝牙适配器信息（已转成普通 Map，便于 JSON 序列化） */
    private List<Map<String, Object>> adapters = new ArrayList<>();
    /** Agent 启动时间 */
    private Instant startedAt;

    // ---------- 运行时状态（来自心跳 / 状态报告） ----------
    /** 运行状态（枚举名，如 AGENT_RUN_STATE_RUNNING） */
    private String runState;
    /** 当前扫描任务数量 */
    private int activeScanCount;
    /** 当前连接的设备数量 */
    private int connectedDeviceCount;
    /** 内存使用（字节） */
    private long memoryUsageBytes;
    /** CPU 使用率（0~100） */
    private float cpuUsagePercent;
    /** 当前扫描任务 ID 列表 */
    private List<String> activeScanIds = new ArrayList<>();
    /** 当前已连接设备列表（普通 Map） */
    private List<Map<String, Object>> connectedDevices = new ArrayList<>();

    // ---------- 时间线 ----------
    /** 本次会话建立时间 */
    private Instant connectedAt;
    /** 最近一次收到心跳 / 任意上行消息的时间 */
    private Instant lastSeenAt;

    /**
     * 键名：租户 + Agent，作为会话注册表主键
     */
    public String key() {
        return tenantId + "/" + agentId;
    }
}
