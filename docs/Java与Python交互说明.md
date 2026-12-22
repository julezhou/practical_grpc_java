# Java ↔ Python 交互说明

本文档描述 `practical_grpc_java`（服务端网关）与 `practical_grpc_python`（本地蓝牙 Agent）
之间的完整交互机制。总体架构：

```
┌─────────┐   HTTP / WebSocket   ┌─────────────────┐    MQTT     ┌──────────────────┐
│  Web    │ ◄──────────────────► │  Java 网关       │ ◄────────► │  Python Agent    │
│ (Vue)   │   /agent/** /ws      │  (Spring Boot)   │  protobuf  │  (本地 BLE 执行) │
└─────────┘                      └─────────────────┘            └──────────────────┘
```

消息契约统一使用 `agent.proto` 的 **AgentMessage 信封**（protobuf 二进制 over MQTT）。

---

## 1. MQTT 主题

| 方向 | 主题 | QoS | 说明 |
|---|---|---|---|
| Python → Java | `agent/{tenant_id}/{agent_id}/up` | 1 | 上行：hello / heartbeat / 命令回执 / 蓝牙事件 |
| Java → Python | `agent/{tenant_id}/{agent_id}/down` | 1 / 0 | 下行：welcome / heartbeat_ack / command / notice |

- Java 订阅通配 `agent/+/+/up`（`MqttSubscriber`）。
- 默认身份：`tenant_id=default-tenant`、`agent_id=agent-local-001`
  （Java `application.yml` 的 `app.agent.*` 与 Python `config/config.yaml` 的 `app.*` 保持一致）。

---

## 2. 消息类型总览（AgentMessage.body oneof）

### 2.1 上行（Python → Java）

| body | 触发时机 | Java 处理（`AgentMessageService`） |
|---|---|---|
| `hello` | Agent 连接 MQTT 成功后 | 注册会话（分配 `session_generation`）→ 回复 `welcome` → WebSocket 推 `agent_online` |
| `heartbeat` | 每 `heartbeat_interval_seconds` 一次 | 刷新会话与指标 → 回复 `heartbeat_ack`（`session_valid` 校验代数） |
| `command_ack` | 收到命令后立即 | 更新命令跟踪（SENT→ACCEPTED/REJECTED/DUPLICATE）→ 推 `command_ack` 事件 |
| `command_result` | 命令执行结束 | 更新命令跟踪（→SUCCEEDED/FAILED/...）→ 推 `command_result` 事件 |
| `device_event` | 扫描发现 / 连接 / 断开 / 通知 | 转发 WebSocket `device_*` 事件 |
| `scan_event` | 扫描开始 / 进度 / 完成 / 失败 | 转发 WebSocket `scan_*` 事件 |
| `status_report` | 每 N 次心跳附带一次 | 刷新会话完整状态 → 推 `agent_status` 事件 |

### 2.2 下行（Java → Python）

| body | 触发时机 | Python 处理（`AgentService`） |
|---|---|---|
| `welcome` | 回应 hello | 记录 `session_generation` 与心跳间隔 → 启动心跳循环 |
| `heartbeat_ack` | 回应 heartbeat | `session_valid=false` 时作废会话并重新 hello |
| `command` | REST 接口下发命令 | `CommandDispatcher`：过期/去重校验 → ACK → 异步执行 → CommandResult |
| `notice` | 服务端通知 | 会话替换 / 强制断开 / 配置变更 / 要求升级 |

---

## 3. 会话生命周期

```
Python                                  Java
  │ ── hello (generation=0) ──────────► │  registerHello：分配 generation=N
  │ ◄────────── welcome (generation=N) ─│
  │ ── heartbeat (generation=N) ──────► │  校验代数，刷新 lastSeenAt
  │ ◄────────── heartbeat_ack (valid) ──│
  │ ...                                 │  超过 offline-threshold 无心跳 → agent_offline
```

- **会话代数**：每次 `hello` 由 Java 递增分配（`AgentSessionRegistry`）。
  心跳携带的代数不匹配时回 `session_valid=false`，Agent 重新握手。
- **离线判定**：`app.agent.offline-threshold-seconds`（默认 90s）未收到上行消息，
  由 `AgentSessionWatchdog` 定时标记离线并推送事件。
- **Java 重启**：会话表在内存中，重启后 Agent 首次心跳被判无效 → 自动重新握手。

---

## 4. 命令交互（8 类）

REST 控制器 → `AgentCommandService` 构建 `AgentCommand` → MQTT down
→ Python `CommandDispatcher` 校验后执行 → `command_ack` + `command_result` 上行。

| REST 接口 | proto action | 载荷 BO | 说明 |
|---|---|---|---|
| `POST /agent/command/startScan` | `start_scan` | AgScanCommandBo | 返回 commandId + **scanId** |
| `GET  /agent/command/stopScan` | `stop_scan` | scanId | 用 startScan 返回的 scanId |
| `POST /agent/device/connectDevice` | `connect_device` | AgConnectDeviceBo | |
| `GET  /agent/device/disconnectDevice` | `disconnect_device` | deviceId | |
| `POST /agent/command/readCharacteristic` | `read_characteristic` | AgReadCharacteristicBo | 结果含 dataHex |
| `POST /agent/command/writeCharacteristic` | `write_characteristic` | AgWriteCharacteristicBo | data 为字节数组 |
| `POST /agent/command/enableNotification` | `start_notify` | AgNotifyBo | |
| `POST /agent/command/disableNotification` | `stop_notify` | AgNotifyBo | |

要点：

- **命令过期**：Java 下发时设置 `expires_at`（`app.agent.command-ttl-seconds`，
  扫描类按扫描时长延长）；超时 Python 回 `REJECTED` + `ERROR_CODE_COMMAND_EXPIRED`。
- **命令去重**：Python 按 `command_id` 去重，重复回 `DUPLICATE`。
- **目标解析**：BO 可带 `tenantId` / `agentId`（`AgAgentTargetBo`）；
  不填时按「配置默认 → 唯一在线 Agent」解析。
- **执行进度**：凭返回的 `commandId` 调 `GET /agent/info/command?commandId=...` 查询，
  或订阅 WebSocket 实时事件。

### 命令状态机

```
SENT ──► ACCEPTED ──► RUNNING ──► SUCCEEDED / FAILED / CANCELLED / TIMEOUT
   └──► REJECTED / DUPLICATE（终止）
```

---

## 5. WebSocket 事件（/ws，channel=events）

Java 将所有上行消息转成 JSON 文本帧，经原生 WebSocket 端点 `/ws` 广播到 **`channel=events`** 通道
（不使用 STOMP，Web 端 `useWebSocket` 已监听）。统一结构：

```json
{
  "channel": "events",
  "type": "device_connected",
  "tenantId": "default-tenant",
  "agentId": "agent-local-001",
  "messageId": "…",
  "sentAt": "2026-12-11T06:54:00Z",
  "data": {
    "scanId": "…",
    "deviceId": "AA:BB:CC:DD:EE:FF",
    "address": "AA:BB:CC:DD:EE:FF",
    "connectedAt": "2026-12-11T06:54:00Z"
  }
}
```

事件类型：

| type | 来源 | data 关键字段 |
|---|---|---|
| `agent_online` / `agent_offline` | 握手 / 离线判定 | sessionGeneration / reason |
| `agent_status` | status_report | state、connectedDevices、adapters |
| `scan_started` / `scan_progress` / `scan_completed` / `scan_failed` | scan_event | scanId、discoveredCount |
| `device_discovered` / `device_updated` | device_event | deviceId、address、name、rssi、serviceUuids |
| `device_connected` / `device_disconnected` | device_event | deviceId、address（用于 MAC 回填） |
| `device_notification` | device_event | deviceId、characteristicUuid、dataHex |
| `command_ack` / `command_result` | 命令回执 | commandId、status、error、result |

约定：字段一律 **camelCase**；bytes 转十六进制字符串（`dataHex`）；
Timestamp 转 ISO-8601。`deviceId` / `address` 键可被 Web 端
`searchMac` 自动识别为 MAC 回填值。

---

## 6. Java 侧模块调用关系

```
AgentCommandController / AgentDeviceController   ← Web REST
        │
        ▼
AgentCommandService ──构建 AgentCommand──► AgentMessageFactory（信封）
        │                                       │
        │（登记）                               ▼
AgentCommandTracker                       AgentMqttGateway ──publish──► MQTT down
        ▲                                       │
        │ 更新 ACK / Result                     │
AgentMessageService ◄── AgentMessage.parseFrom ◄── MqttSubscriber（agent/+/+/up）
        │
        ├──► AgentSessionRegistry（hello / heartbeat / status 会话管理）
        ├──► AgentCommandTracker（命令生命周期）
        └──► AgentEventPublisher ──► WebSocketSessionRegistry ──► /ws (channel=events)
                 ▲
AgentSessionWatchdog（定时超时下线）──┘
```

### 线程模型（重要）

paho 同步版 `MqttClient.publish` 会阻塞等待发送完成（QoS 1 等 PUBACK），
而完成回调在 MQTT 回调线程执行。若在消息监听器（`messageArrived`）里直接
调用阻塞 publish，会形成死锁：回调线程等 PUBACK，PUBACK 又等回调线程——
表现为心跳中断、事件丢失。因此两端都遵守「回调线程不做业务、不做阻塞发布」：

| 线程 | 职责 |
|---|---|
| MQTT 回调线程（paho） | 只做 protobuf 解析，立即把业务下放到 `agent-msg-handler` |
| `agent-msg-handler`（单线程） | 执行 `AgentMessageService.handle`：会话管理、命令跟踪、事件转发 |
| `mqtt-publish`（单线程） | 执行真正的 `MqttClient.publish`，任何线程调用 `AgentMqttGateway.publish` 均立即返回 |

单线程队列同时保证：上行消息按到达顺序处理、下行消息按入队顺序发送
（Welcome 先于 HeartbeatAck 等）。

---

## 7. Python 侧模块调用关系

```
MQTT down ──► MqttTransport ──► AgentService._on_downlink（信封解析）
                                    ├─ welcome       → 更新会话代数 → HeartbeatScheduler
                                    ├─ heartbeat_ack → 保活 / 重新握手
                                    ├─ command       → CommandDispatcher
                                    │                     ├─ 校验 → CommandAck 上行
                                    │                     └─ handlers → BluetoothManager（bleak）
                                    └─ notice        → 会话处理

bleak 事件 ──► BluetoothManager.events ──► EventBridge ──► AgentMessage ──► MQTT up
HeartbeatScheduler ──► heartbeat / status_report 上行
```

---

## 8. 联调验证步骤

1. 启动 MQTT Broker（`127.0.0.1:1883`，账号见两端配置）。
2. 启动 Java 网关（`practical_grpc_java`，端口 8000）。
3. 启动 Python Agent（`practical_grpc_python`：`./start_app.sh`）。
4. 观察 Python 日志出现 `Welcome 已接受 session_generation=N`。
5. 调用 `GET /agent/info/selectList` 确认 Agent 在线。
6. 调用 `POST /agent/command/startScan`，凭返回 scanId / commandId
   查看 `/agent/info/command` 与 WebSocket 事件。
