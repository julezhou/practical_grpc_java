# Java ↔ Python 数据传输说明（agent.proto）

> 本文档描述 `practical_grpc_java`（Spring Boot 网关）与 `practical_grpc_python`（本地蓝牙 Agent）
> 之间如何通过 `agent.proto` 定义的 Protobuf 消息经 MQTT 完成数据传输。
> 目标：让阅读者仅凭本文件即可理解「数据长什么样、如何被编码、如何被送达、如何被处理」，从而打通平台。

---

## 目录

1. [总体架构](#1-总体架构)
2. [传输媒介：MQTT 主题约定](#2-传输媒介mqtt-主题约定)
3. [数据编码：Protobuf 信封 AgentMessage](#3-数据编码protobuf-信封-agentmessage)
4. [数据如何被传输（完整链路）](#4-数据如何被传输完整链路)
5. [消息类型总览](#5-消息类型总览)
6. [会话生命周期](#6-会话生命周期)
7. [命令交互与状态机](#7-命令交互与状态机)
8. [数据如何流向 Web（事件转换）](#8-数据如何流向-web事件转换)
9. [Java 侧模块调用关系与线程模型](#9-java-侧模块调用关系与线程模型)
10. [Python 侧模块调用关系](#10-python-侧模块调用关系)
11. [联调验证步骤](#11-联调验证步骤)

---

## 1. 总体架构

```
┌─────────┐   HTTP / WebSocket   ┌─────────────────┐    MQTT     ┌──────────────────┐
│  Web    │ ◄──────────────────► │  Java 网关       │ ◄────────► │  Python Agent    │
│ (Vue)   │   /agent/** /ws      │  (Spring Boot)   │  protobuf  │  (本地 BLE 执行) │
└─────────┘                      └─────────────────┘            └──────────────────┘
```

- **Web ↔ Java**：REST（`/agent/**`、`/bleDevice/**` 等）+ 原生 WebSocket（`/ws`，JSON 文本帧，不使用 STOMP）。
- **Java ↔ Python**：MQTT 承载 Protobuf 二进制消息，统一使用 `agent.proto` 的 `AgentMessage` 信封。
- 两份 `agent.proto` 完全一致（`practical_grpc_java/src/main/proto/agent.proto` 与 `practical_grpc_python/proto/agent.proto`），保证两端序列化/反序列化兼容。

---

## 2. 传输媒介：MQTT 主题约定

所有数据都以 MQTT 消息为载体，主题用「租户 + Agent」二级路由定位收发双方。

| 方向 | 主题模板 | QoS | 说明 |
|---|---|---|---|
| Python → Java（上行） | `agent/{tenant_id}/{agent_id}/up` | 1 | hello / heartbeat / 命令回执 / 蓝牙事件 / 状态报告 |
| Java → Python（下行） | `agent/{tenant_id}/{agent_id}/down` | 1 / 0 | welcome / heartbeat_ack / command / notice |

- **Java 订阅通配**：`agent/+/+/up`（`MqttSubscriber`），一次订阅即可收到所有租户、所有 Agent 的上行消息。
- **默认身份**：`tenant_id=default-tenant`、`agent_id=agent-local-001`
  （Java `application.yml` 的 `app.agent.*` 与 Python `config/config.yaml` 的 `app.*` 保持一致）。
- **QoS 区分**（Java 侧 `AgentMqttGateway`）：
  - `QOS_RELIABLE = 1`：命令 / Welcome / Notice 等不可丢失消息。
  - `QOS_LIGHT = 0`：心跳 ACK 等高频轻量消息。

### 主题构建与解析（`MqttTopics`）

```java
// 上行主题：Agent 用来发布消息（Python 侧同样按此格式发布）
public static String upTopic(String tenantId, String agentId) {
    return "agent/" + tenantId + "/" + agentId + "/up";
}

// 下行主题：Java 用来下发命令
public static String downTopic(String tenantId, String agentId) {
    return "agent/" + tenantId + "/" + agentId + "/down";
}

// 从上行主题反解出租户与 Agent 标识
// 期望结构：agent / {tenant} / {agent} / up
public static AgentTopic parseUpTopic(String topic) {
    String[] parts = topic.split("/");
    if (parts.length != 4 || !"agent".equals(parts[0]) || !"up".equals(parts[3])) {
        return null;                       // 格式非法
    }
    if (parts[1].isEmpty() || parts[2].isEmpty()) {
        return null;                       // 租户或 Agent 为空
    }
    return new AgentTopic(parts[1], parts[2]);   // 返回租户 + Agent
}
```

---

## 3. 数据编码：Protobuf 信封 AgentMessage

每条 MQTT 消息的 **Payload 就是 `AgentMessage` 序列化后的二进制字节**（`message.toByteArray()`）。
接收方用 `AgentMessage.parseFrom(payload)` 还原。

### 3.1 信封结构

`AgentMessage` 是所有消息的统一外壳，包含路由元信息 + 一个 `oneof body` 正文。

```proto
message AgentMessage {
  string protocol_version = 1;   // 协议版本，例如 "1.0"
  string message_id = 2;         // 消息唯一 ID，建议 UUID
  string tenant_id = 3;          // 租户 ID
  string agent_id = 4;           // Agent 唯一 ID
  uint64 session_generation = 5; // 会话代数（服务端分配）
  google.protobuf.Timestamp sent_at = 6;   // 发送时间
  string correlation_id = 7;     // 关联消息 ID（如命令 ACK 对应的 command_id）

  oneof body {                   // 正文：一次只能设置一种类型
    AgentHello hello = 20;              // Agent 上线握手
    AgentWelcome welcome = 21;          // 服务端上线响应
    AgentHeartbeat heartbeat = 22;      // Agent 心跳
    AgentHeartbeatAck heartbeat_ack = 23; // 服务端心跳响应
    AgentCommand command = 24;          // 服务端下发命令
    CommandAck command_ack = 25;        // Agent 命令接收确认
    CommandResult command_result = 26;  // Agent 命令执行结果
    DeviceEvent device_event = 27;      // 蓝牙设备事件
    ScanEvent scan_event = 28;          // 蓝牙扫描生命周期事件
    AgentStatusReport status_report = 29; // Agent 状态报告
    ServerNotice notice = 30;           // 服务端通知
  }
}
```

> `oneof` 语义：同一时刻 `body` 只会填充其中一种消息。接收方通过 `getBodyCase()` 判断当前是哪一种。

### 3.2 关键数据类型约定

| Proto 类型 | 含义 | 说明 |
|---|---|---|
| `google.protobuf.Timestamp` | 时间戳 | 秒 + 纳秒；Java/Python 侧转换为 ISO-8601 字符串或 `Instant` |
| `bytes` | 二进制 | 承载 GATT 读写数据；转 JSON 事件时统一转十六进制字符串（`dataHex`） |
| `map<k, v>` | 键值对 | 如 `manufacturer_data`、`service_data`、错误详情 `details` |
| `optional sint32` | 可选有符号整数 | `tx_power` 用 `optional` 区分「未设置」与「0」 |
| `oneof` | 互斥选择 | 信封的 `body`、命令的 `action`、事件的 `event`、结果的 `result` |

---

## 4. 数据如何被传输（完整链路）

### 4.1 上行（Python → Java）

```
Python 业务层产生数据
   │  组装为 AgentMessage（protobuf 对象）
   ▼
MqttTransport.publish(up_topic, message.toByteArray())   ← 序列化为二进制
   │  MQTT broker（QoS 1）
   ▼
Java MqttSubscriber（订阅 agent/+/+/up）
   │  AgentMessage.parseFrom(payload)                    ← 反序列化
   │  解析纯 CPU 操作，在 paho 回调线程快速完成
   ▼
下放到 agent-msg-handler 单线程
   │  AgentMessageService.handle(topic, msg)
   │  按 body 类型分发：会话管理 / 命令跟踪 / 事件转发
```

### 4.2 下行（Java → Python）

```
Java 业务层（AgentCommandService / AgentMessageService）
   │  AgentMessageFactory 组装 AgentMessage 信封
   ▼
AgentMqttGateway.publish(tenantId, agentId, message, qos)
   │  message.toByteArray()                              ← 序列化为二进制
   │  入队 mqtt-publish 单线程（立即返回，不阻塞调用方）
   ▼
mqtt-publish 线程真正执行 MqttClient.publish(down_topic, bytes)
   │  MQTT broker（QoS 1 / 0）
   ▼
Python MqttTransport 收到 down 消息
   │  AgentMessage.parseFrom(payload)                    ← 反序列化
   ▼
AgentService._on_downlink 按 body 类型分发
```

**核心要点**：传输在 MQTT 层是「字节流」，语义由两端的 `agent.proto` 共同约定。只要 proto 文件一致、主题规则一致、身份配置一致，即可互相理解。

---

## 5. 消息类型总览

### 5.1 上行（Python → Java）

| body | 触发时机 | Java 处理（`AgentMessageService`） |
|---|---|---|
| `hello` | Agent 连接 MQTT 成功后 | 注册会话（分配 `session_generation`）→ 回复 `welcome` → 推 `agent_online` |
| `heartbeat` | 每 `heartbeat_interval_seconds` 一次 | 刷新会话与指标 → 回复 `heartbeat_ack`（校验代数） |
| `command_ack` | 收到命令后立即 | 更新命令跟踪（SENT→ACCEPTED/REJECTED/DUPLICATE）→ 推 `command_ack` |
| `command_result` | 命令执行结束 | 更新命令跟踪（→SUCCEEDED/FAILED/…）→ 推 `command_result` |
| `device_event` | 扫描发现 / 连接 / 断开 / 通知 | 转发 WebSocket `device_*` 事件 |
| `scan_event` | 扫描开始 / 进度 / 完成 / 失败 | 转发 WebSocket `scan_*` 事件 |
| `status_report` | 每 N 次心跳附带一次 | 刷新会话完整状态 → 推 `agent_status` |

### 5.2 下行（Java → Python）

| body | 触发时机 | Python 处理（`AgentService`） |
|---|---|---|
| `welcome` | 回应 hello | 记录 `session_generation` 与心跳间隔 → 启动心跳循环 |
| `heartbeat_ack` | 回应 heartbeat | `session_valid=false` 时作废会话并重新 hello |
| `command` | REST 接口下发命令 | `CommandDispatcher`：过期/去重校验 → ACK → 异步执行 → CommandResult |
| `notice` | 服务端通知 | 会话替换 / 强制断开 / 配置变更 / 要求升级 |

---

## 6. 会话生命周期

```
Python                                  Java
  │ ── hello (generation=0) ──────────► │  registerHello：分配 generation=N
  │ ◄────────── welcome (generation=N) ─│
  │ ── heartbeat (generation=N) ──────► │  校验代数，刷新 lastSeenAt
  │ ◄────────── heartbeat_ack (valid) ──│
  │ ...                                 │  超过 offline-threshold 无心跳 → agent_offline
```

- **会话代数（session_generation）**：每次 `hello` 由 Java 递增分配（`AgentSessionRegistry`）。
  心跳携带的代数不匹配时，回 `session_valid=false`，Agent 重新握手。
- **离线判定**：`app.agent.offline-threshold-seconds`（默认 90s）未收到上行消息，
  由 `AgentSessionWatchdog` 定时标记离线并推送 `agent_offline` 事件。
- **Java 重启**：会话表在内存中，重启后 Agent 首次心跳被判无效 → 自动重新握手。

---

## 7. 命令交互与状态机

### 7.1 命令下发链路

```
REST 控制器 → AgentCommandService 构建 AgentCommand → MQTT down
→ Python CommandDispatcher 校验后执行 → command_ack + command_result 上行
```

### 7.2 8 类命令与 proto action 对应

| REST 接口 | proto action | 载荷 BO | 说明 |
|---|---|---|---|
| `POST /agent/command/startScan` | `start_scan` | AgScanCommandBo | 返回 commandId + **scanId** |
| `GET  /agent/command/stopScan` | `stop_scan` | scanId | 用 startScan 返回的 scanId |
| `POST /agent/device/connectDevice` | `connect_device` | AgConnectDeviceBo | 多设备可批量下发 |
| `GET  /agent/device/disconnectDevice` | `disconnect_device` | deviceId | |
| `POST /agent/command/readCharacteristic` | `read_characteristic` | AgReadCharacteristicBo | 结果含 dataHex |
| `POST /agent/command/writeCharacteristic` | `write_characteristic` | AgWriteCharacteristicBo | data 为字节数组 |
| `POST /agent/command/enableNotification` | `start_notify` | AgNotifyBo | |
| `POST /agent/command/disableNotification` | `stop_notify` | AgNotifyBo | |

要点：
- **命令过期**：Java 下发时设置 `expires_at`（`app.agent.command-ttl-seconds`，扫描类按扫描时长延长）；超时 Python 回 `REJECTED` + `ERROR_CODE_COMMAND_EXPIRED`。
- **命令去重**：Python 按 `command_id` 去重，重复回 `DUPLICATE`。
- **目标解析**：BO 可带 `tenantId` / `agentId`（`AgAgentTargetBo`）；不填时按「配置默认 → 唯一在线 Agent」解析。
- **执行进度**：凭返回的 `commandId` 调 `GET /agent/info/command` 查询，或订阅 WebSocket 实时事件。

### 7.3 命令状态机

```
SENT ──► ACCEPTED ──► RUNNING ──► SUCCEEDED / FAILED / CANCELLED / TIMEOUT
   └──► REJECTED / DUPLICATE（终止）
```

对应的 proto 枚举：
- `CommandAckStatus`：`RECEIVED` / `ACCEPTED` / `REJECTED` / `DUPLICATE`
- `CommandExecutionStatus`：`RUNNING` / `SUCCEEDED` / `FAILED` / `CANCELLED` / `TIMEOUT`

---

## 8. 数据如何流向 Web（事件转换）

Java 将所有上行消息转成 JSON 帧，经原生 WebSocket `/ws` 广播到 **`channel=events`** 通道（Web 端 `useWebSocket` 已监听）。

### 8.1 统一事件结构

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

### 8.2 事件类型清单

| type | 来源（proto body） | data 关键字段 |
|---|---|---|
| `agent_online` / `agent_offline` | 握手 / 离线判定 | sessionGeneration / reason |
| `agent_status` | status_report | state、connectedDevices、adapters |
| `scan_started` / `scan_progress` / `scan_completed` / `scan_failed` | scan_event | scanId、discoveredCount |
| `device_discovered` / `device_updated` | device_event | deviceId、address、name、rssi、serviceUuids |
| `device_connected` / `device_disconnected` | device_event | deviceId、address（用于 MAC 回填） |
| `device_notification` | device_event | deviceId、characteristicUuid、dataHex |
| `command_ack` / `command_result` | 命令回执 | commandId、status、error、result |

**转换约定（`AgentEventPublisher` + `AgentProtoJson`）**：
- 字段一律 **camelCase**。
- `bytes` → 十六进制字符串（`dataHex`）。
- `Timestamp` → ISO-8601 字符串。
- `deviceId` / `address` 键可被 Web 端 `searchMac` 自动识别为 MAC 回填值。

---

## 9. Java 侧模块调用关系与线程模型

### 9.1 模块调用关系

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

### 9.2 线程模型（关键，避免死锁）

paho 同步版 `MqttClient.publish` 会阻塞等待发送完成（QoS 1 等 PUBACK），而完成回调在 MQTT 回调线程执行。
若在消息监听器（`messageArrived`）里直接调用阻塞 publish，会形成死锁：回调线程等 PUBACK，PUBACK 又等回调线程——表现为心跳中断、事件丢失。

| 线程 | 职责 |
|---|---|
| MQTT 回调线程（paho） | 只做 protobuf 解析，立即把业务下放到 `agent-msg-handler` |
| `agent-msg-handler`（单线程） | 执行 `AgentMessageService.handle`：会话管理、命令跟踪、事件转发 |
| `mqtt-publish`（单线程） | 执行真正的 `MqttClient.publish`，任何线程调用 `AgentMqttGateway.publish` 均立即返回 |

单线程队列同时保证：上行消息按到达顺序处理、下行消息按入队顺序发送（Welcome 先于 HeartbeatAck 等）。

---

## 10. Python 侧模块调用关系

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

## 11. 联调验证步骤

1. 启动 MQTT Broker（`127.0.0.1:1883`，账号见两端配置）。
2. 启动 Java 网关（`practical_grpc_java`，端口 8000）。
3. 启动 Python Agent（`practical_grpc_python`：`./start_app.sh`）。
4. 观察 Python 日志出现 `Welcome 已接受 session_generation=N`。
5. 调用 `GET /agent/info/selectList` 确认 Agent 在线。
6. 调用 `POST /agent/command/startScan`，凭返回 scanId / commandId 查看 `/agent/info/command` 与 WebSocket 事件。

---

## 附：两端身份与传输配置对照

| 配置项 | Java（application.yml） | Python（config/config.yaml） |
|---|---|---|
| 默认租户 | `app.agent.default-tenant-id: default-tenant` | `app.tenant_id: "default-tenant"` |
| 默认 Agent | `app.agent.default-agent-id: agent-local-001` | `app.agent_id: "agent-local-001"` |
| MQTT Broker | `app.mqtt.broker-url: tcp://127.0.0.1:1883` | `mqtt.host: 127.0.0.1` / `mqtt.port: 1883` |
| 上行 QoS | 订阅 QoS 1 | `mqtt.qos_up: 1` |
| 下行 QoS | 命令/握手=1，心跳 ACK=0 | `mqtt.qos_down: 1` |
| 心跳间隔 | `app.agent.heartbeat-interval-seconds: 30` | `heartbeat.interval_seconds: 30` |
| 离线阈值 | `app.agent.offline-threshold-seconds: 90` | （Java 侧判定） |
| 命令有效期 | `app.agent.command-ttl-seconds: 30` | （随命令 `expires_at` 下发） |
