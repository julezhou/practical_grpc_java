# Java ↔ Web 交互功能清单

> 本文档描述 `practical_grpc_java`（Spring Boot 网关）与 `practical_grpc_web`（Vue 控制台）
> 之间的全部交互接口，包含接口路径、请求方法、参数与返回结构。
> 与 Web 端 `src/api/*` 一一对应，是打通平台前端 ↔ 网关的权威依据。

---

## 目录

1. [统一约定](#1-统一约定)
2. [登录](#2-登录)
3. [预设设备台账（BleDeviceController）](#3-预设设备台账bledevicecontroller)
4. [预设设备 UUID（BleDeviceUuidController）](#4-预设设备-uuidbledeviceuuidcontroller)
5. [Agent 命令（AgentCommandController）](#5-agent-命令agentcommandcontroller)
6. [Agent 设备连接（AgentDeviceController）](#6-agent-设备连接agentdevicecontroller)
7. [Agent 信息查询（AgentInfoController）](#7-agent-信息查询agentinfocontroller)
8. [WebSocket 实时事件](#8-websocket-实时事件)

---

## 1. 统一约定

### 1.1 统一响应结构 `R<T>`

除分页接口外，所有 REST 接口返回统一信封 `R<T>`：

```json
{
  "code": 200,          // 状态码：200 成功，500 失败
  "message": "操作成功", // 提示信息
  "data": { ... }       // 业务数据（各接口不同）
}
```

### 1.2 分页响应结构 `PageVo<T>`

分页接口（`/bleDevice/selectPage`）返回：

```json
{
  "code": 200,
  "total": 12,          // 总条数（Long，Web 端 Number() 归一化）
  "message": null,
  "data": [ ... ]       // 当前页数据列表
}
```

### 1.3 关键类型约定

- **Long 精度**：后端 `JacksonLongSupport` 把所有 `Long` 序列化为 JSON **字符串**；
  前端 `id` / `deviceId` 一律按 `string` 处理，禁止 `Number(id)`（19 位雪花 ID 会丢精度）。
- **命名风格**：字段一律 camelCase（如 `deviceName`、`isAutoConnect`）。
- **时间**：`Date` 序列化为 ISO-8601 或时间戳字符串；Agent VO 中 `Instant` 为 ISO-8601。
- **二进制**：写入特征值的 `data` 为字节数组（JSON 中为 number[] 或 Base64，以 http 层序列化实现为准）。

### 1.4 目标 Agent 定位（`AgAgentTargetBo` 基类）

所有 Agent 命令 BO 继承 `AgAgentTargetBo`，含两个**选填**字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `tenantId` | string | 目标租户 ID；缺省用配置默认租户（`default-tenant`） |
| `agentId` | string | 目标 Agent ID；缺省用配置默认 Agent 或唯一在线 Agent |

---

## 2. 登录

### POST `/login/login`

**说明**：密码登录（当前为占位实现，固定返回默认租户/Agent，TODO 待补充真实鉴权）。

**请求体（JSON）`BleAuthLoginPasswordBo`**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `username` | string | 是 | 用户名 |
| `password` | string | 是 | 密码 |

**返回 `R<BleUserInfoVo>`**，`data` 字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `userId` | string | 用户 ID（Long 字符串化） |
| `username` | string | 用户名 |
| `tenantId` | string | 租户 ID（当前固定 `default-tenant`） |
| `clientId` | string | 客户端唯一编号 |
| `agentId` | string | Agent 唯一 ID（当前固定 `agent-local-001`） |

---

## 3. 预设设备台账（BleDeviceController）

> 前缀 `/bleDevice`。操作对象是「预设设备」台账（与扫描发现的「蓝牙设备」是两个概念）。

### 3.1 GET `/bleDevice/selectPage` — 分页查询

**查询参数 `BleDevicePageBo`（继承 PageBo）**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `pageNum` | int | 否 | 页码，默认 1 |
| `pageSize` | int | 否 | 每页大小，默认 10 |
| `id` | string | 否 | 设备 ID 精确过滤 |
| `deviceName` | string | 否 | 设备名称过滤 |
| `deviceMac` | string | 否 | MAC 地址过滤 |
| `isAutoConnect` | boolean | 否 | 是否自动连接过滤（不传查全部） |
| `deviceDescription` | string | 否 | 描述过滤 |

**返回** `PageVo<BleDeviceVo>`（见 1.2）。`BleDeviceVo` 字段见 3.7。

### 3.2 GET `/bleDevice/selectList` — 查询列表（不分页）

**查询参数 `BleDeviceBo`**：同 3.1（不含 pageNum/pageSize）。

**返回** `R<List<BleDeviceVo>>`。

### 3.3 GET `/bleDevice/selectById` — 查询详情

**查询参数**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | string | 是 | 设备 ID |

**返回** `R<BleDeviceDetailVo>`（含 UUID 列表，见 3.8）。

### 3.4 GET `/bleDevice/insert` — 新增预设设备

> 注意：虽为 `@GetMapping`，但 Web 端 `deviceApi.insert` 同样走 GET（UUID 列表序列化为查询参数）。

**参数 `BleDeviceDetailBo`**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `deviceName` | string | 是 | 设备名称 |
| `deviceMac` | string | 否 | MAC 地址（选填） |
| `isAutoConnect` | boolean | 是 | 是否自动连接 |
| `deviceDescription` | string | 否 | 设备描述 |
| `bleDeviceUuidList` | array | 是 | UUID 列表（必填，至少一条） |

`bleDeviceUuidList` 元素（`BleDeviceUuidBo`，由 http 层按索引展开为 `bleDeviceUuidList[0].uuid` 等查询参数）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `uuid` | string | 是 | UUID |
| `uuidType` | string | 是 | UUID 类型（read/write） |
| `uuidDescription` | string | 否 | UUID 描述 |

**返回** `R<Boolean>`（新增成功后主键已回填到各 UUID 行）。

### 3.5 GET `/bleDevice/update` — 修改预设设备

**参数**：同 3.4 `BleDeviceDetailBo`，但 `id` 必填（为空直接返回 `false`）。

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | string | 是 | 设备 ID（为空返回 false） |
| ... | ... | ... | 其余同 3.4 |

**返回** `R<Boolean>`（后端先删旧 UUID 再整批插入）。

### 3.6 GET `/bleDevice/delete` — 删除预设设备

**查询参数**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | string | 是 | 设备 ID |

**返回** `R<Boolean>`（UUID 表无记录时可能返回 false）。

### 3.7 `BleDeviceVo` 字段（列表项）

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | string | 设备 ID |
| `deviceName` | string | 设备名称 |
| `deviceMac` | string | MAC 地址 |
| `isAutoConnect` | boolean | 是否自动连接 |
| `deviceDescription` | string | 设备描述 |
| `createTime` | string | 创建时间 |
| `updateTime` | string | 更新时间 |

### 3.8 `BleDeviceDetailVo` 字段（详情）

在 `BleDeviceVo` 基础上增加：

| 字段 | 类型 | 说明 |
|---|---|---|
| `bleDeviceUuidList` | array | UUID 列表（`BleDeviceUuidVo[]`） |

`BleDeviceUuidVo` 字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `uuid` | string | UUID |
| `deviceId` | string | 设备 ID |
| `uuidType` | string | UUID 类型 |
| `uuidDescription` | string | UUID 描述 |

---

## 4. 预设设备 UUID（BleDeviceUuidController）

> 前缀 `/bleDeviceUuid`。

### 4.1 GET `/bleDeviceUuid/selectByDeviceAndType` — 按设备与类型查询

**查询参数**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `deviceId` | string | 是 | 设备 ID |
| `uuidType` | string | 是 | UUID 类型（read/write） |

**返回** `R<BleDeviceUuidVo>`（同设备+类型存在多条会抛异常，界面应保证组合唯一）。

---

## 5. Agent 命令（AgentCommandController）

> 前缀 `/agent/command`。命令下发链路：REST → protobuf → MQTT → Python Agent。
> 返回 `data` 中携带 `commandId`（扫描另含 `scanId`），可凭此查询执行进度或订阅 WebSocket 事件。

### 5.1 POST `/agent/command/startScan` — 开始扫描

**请求体 `AgScanCommandBo`（继承 AgAgentTargetBo）**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string | 否 | 目标租户 |
| `agentId` | string | 否 | 目标 Agent |
| `durationSeconds` | long | 否 | 扫描时长（秒），0 用默认策略 |
| `serviceUuids` | string[] | 否 | 要扫描的 Service UUID 列表 |
| `namePrefix` | string | 否 | 设备名称前缀过滤 |
| `allowDuplicates` | boolean | 否 | 是否允许重复发现事件 |
| `adapterId` | string | 否 | 指定蓝牙适配器 |
| `targetMac` | string | 否 | 目标 MAC 过滤（配合 serviceUuids 精准定位） |
| `autoConnect` | boolean | 否 | 扫描结束后自动连接 RSSI 最高设备 |

**返回** `R<Map<String,String>>`，`data` 含：

| 字段 | 说明 |
|---|---|
| `commandId` | 命令 ID |
| `scanId` | 扫描任务 ID（用于 stopScan） |

### 5.2 GET `/agent/command/stopScan` — 停止扫描

**查询参数**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `scanId` | string | 是 | 扫描任务 ID（startScan 返回） |

**返回** `R<String>`，`data` = commandId。

### 5.3 POST `/agent/command/readCharacteristic` — 读取特征值

**请求体 `AgReadCharacteristicBo`（继承 AgAgentTargetBo）**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string | 否 | 目标租户 |
| `agentId` | string | 否 | 目标 Agent |
| `deviceId` | string | 是 | 设备 ID |
| `serviceId` | string | 是 | 服务 UUID |
| `characteristicUuid` | string | 是 | 特征值 UUID |
| `timeoutMs` | int | 否 | 超时时间（毫秒） |

**返回** `R<String>`（commandId），结果经 WebSocket `command_result` 回传（含 `dataHex`）。

### 5.4 POST `/agent/command/writeCharacteristic` — 写入特征值

**请求体 `AgWriteCharacteristicBo`（继承 AgAgentTargetBo）**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string | 否 | 目标租户 |
| `agentId` | string | 否 | 目标 Agent |
| `deviceId` | string | 是 | 设备 ID |
| `serviceId` | string | 是 | 服务 UUID |
| `characteristicId` | string | 是 | 特征值 UUID |
| `data` | byte[] | 是 | 要写入的二进制数据 |
| `withResponse` | boolean | 否 | 是否 Write With Response（默认 false） |
| `timeoutMs` | int | 否 | 超时时间（毫秒） |

**返回** `R<String>`（commandId）。

### 5.5 POST `/agent/command/enableNotification` — 开启通知

**请求体 `AgNotifyBo`（继承 AgAgentTargetBo）**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string | 否 | 目标租户 |
| `agentId` | string | 否 | 目标 Agent |
| `deviceId` | string | 是 | 设备 ID |
| `serviceUuid` | string | 是 | 服务 UUID |
| `characteristicUuid` | string | 是 | 特征值 UUID |

**返回** `R<String>`（commandId）。

### 5.6 POST `/agent/command/disableNotification` — 关闭通知

**请求体**：同 5.5 `AgNotifyBo`。

**返回** `R<String>`（commandId）。

---

## 6. Agent 设备连接（AgentDeviceController）

> 前缀 `/agent/device`。操作对象是扫描发现的「蓝牙设备」（真实周边设备）。

### 6.1 POST `/agent/device/connectDevice` — 连接设备

**请求体 `AgConnectDeviceBo`（继承 AgAgentTargetBo）**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string | 否 | 目标租户 |
| `agentId` | string | 否 | 目标 Agent |
| `deviceId` | string | 是 | 设备 ID |
| `timeoutMs` | int | 否 | 连接超时（毫秒） |
| `autoSubscribeNotifications` | boolean | 否 | 连接后是否自动订阅通知 |

**返回** `R<String>`（commandId）。

### 6.2 GET `/agent/device/disconnectDevice` — 断开设备

**查询参数**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `deviceId` | string | 是 | 设备 ID |

**返回** `R<String>`（commandId）。

---

## 7. Agent 信息查询（AgentInfoController）

> 前缀 `/agent/info`。数据来自 Java 内存（会话注册表 / 命令跟踪器），不落库。

### 7.1 GET `/agent/info/selectList` — Agent 会话列表

**查询参数**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `onlineOnly` | boolean | 否 | 是否只看在线（默认 false 查全部） |

**返回** `R<List<AgAgentVo>>`（按最近活跃时间倒序）。`AgAgentVo` 字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `tenantId` | string | 租户 ID |
| `agentId` | string | Agent ID |
| `sessionGeneration` | string | 会话代数（Long 字符串化） |
| `online` | boolean | 是否在线 |
| `agentVersion` | string | Agent 软件版本 |
| `platform` | string | 操作系统 |
| `osVersion` | string | 操作系统版本 |
| `architecture` | string | CPU 架构 |
| `hostname` | string | 主机名 |
| `pythonVersion` | string | Python 版本 |
| `capabilities` | string[] | 支持的能力 |
| `adapters` | object[] | 蓝牙适配器列表 |
| `startedAt` | string | Agent 启动时间 |
| `runState` | string | 运行状态 |
| `activeScanCount` | int | 当前扫描任务数 |
| `connectedDeviceCount` | int | 当前连接设备数 |
| `memoryUsageBytes` | string | 内存使用（字节，Long 字符串化） |
| `cpuUsagePercent` | float | CPU 使用率 |
| `activeScanIds` | string[] | 当前扫描任务 ID |
| `connectedDevices` | object[] | 已连接设备 |
| `connectedAt` | string | 会话建立时间 |
| `lastSeenAt` | string | 最近活跃时间 |

### 7.2 GET `/agent/info/selectById` — 单个 Agent 会话

**查询参数**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `tenantId` | string | 否 | 缺省用默认 |
| `agentId` | string | 否 | 缺省用默认 |

**返回** `R<AgAgentVo>`（不存在返回 null）。

### 7.3 GET `/agent/info/commandList` — 最近的命令记录

**查询参数**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `limit` | int | 否 | 返回条数上限（默认 50，最大 200） |

**返回** `R<List<AgCommandRecordVo>>`。`AgCommandRecordVo` 字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `commandId` | string | 命令 ID |
| `tenantId` | string | 租户 ID |
| `agentId` | string | Agent ID |
| `action` | string | 命令动作名 |
| `status` | string | 当前状态 |
| `scanId` | string | 扫描 ID（仅扫描命令） |
| `error` | object | 错误信息 |
| `createdAt` | string | 创建时间 |
| `expiresAt` | string | 过期时间 |
| `ackedAt` | string | ACK 时间 |
| `finishedAt` | string | 完成时间 |
| `result` | object | 执行结果 |

### 7.4 GET `/agent/info/command` — 单条命令记录

**查询参数**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `commandId` | string | 是 | 命令 ID |

**返回** `R<AgCommandRecordVo>`（不存在返回 null）。

---

## 8. WebSocket 实时事件

> 连接端点 `/ws`，**原生 WebSocket JSON 文本帧（不使用 STOMP 协议）**。Java 侧由 `WebSocketController` 处理上行帧、`WebSocketSessionRegistry` 广播下行帧。

### 8.1 帧与通道

| 通道 / 类型 | 方向 | 说明 |
|---|---|---|
| `channel=events` | Java → Web | Agent 上行事件的实时广播（核心，连接后自动推送，无需订阅帧） |
| `channel=echo`，`type=echo` | Java → Web | 文本回声（`WebSocketController`） |
| `channel=system` | Java → Web | 连接确认 `connected`、心跳响应 `pong`、错误 `error` |
| `type=message` | Web → Java | 客户端发送文本，例如 `{"type":"message","data":"hello"}` |
| `type=ping` | Web → Java | 心跳探测，服务端回 `pong` |

### 8.2 事件统一结构

```json
{
  "channel": "events",
  "type": "device_connected",
  "tenantId": "default-tenant",
  "agentId": "agent-local-001",
  "messageId": "",
  "sentAt": "2026-12-11T06:54:00Z",
  "data": { ... }
}
```

### 8.3 事件类型清单

| type | data 关键字段 |
|---|---|
| `agent_online` | sessionGeneration |
| `agent_offline` | reason |
| `agent_status` | state、connectedDevices、adapters |
| `scan_started` | scanId、startedAt、adapterId |
| `scan_progress` | scanId、discoveredCount、reportedAt |
| `scan_completed` | scanId、discoveredCount、startedAt、finishedAt |
| `scan_failed` | scanId、error、failedAt |
| `device_discovered` | deviceId、address、name、rssi、serviceUuids |
| `device_updated` | deviceId、address、changedFields |
| `device_connected` | deviceId、address、connectedAt |
| `device_disconnected` | deviceId、address、disconnectedAt、reason |
| `device_notification` | deviceId、serviceUuid、characteristicUuid、dataHex、receivedAt |
| `command_ack` | commandId、status、error、receivedAt |
| `command_result` | commandId、status、error、startedAt、finishedAt、result |

---

## 附：Web 端 API 封装对照（src/api/*）

| 文件 | 封装对象 | 对应 Controller |
|---|---|---|
| `deviceApi.ts` | `deviceApi`（预设设备 CRUD） | BleDeviceController |
| `uuidApi.ts` | `uuidApi`（UUID 单项查询） | BleDeviceUuidController |
| `agentApi.ts` | `agentApi`（命令）、`agentInfoApi`（信息查询） | AgentCommandController / AgentDeviceController / AgentInfoController |

> 注：登录接口在当前 Web 端无对应 api 封装（后端 `/login/login` 为占位实现）。
