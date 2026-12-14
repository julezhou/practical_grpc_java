# 项目信息

| 类型    | 信息         |
|-------|------------|
| 项目名称  | 蓝牙管理终端Java |
| 项目版本号 | V2.0 End   |

# 项目架构

![img.png](files/img.png)

# 核心技术选型

| 技术                  | 	用途                  |
|---------------------|----------------------|
| Python 3.12	        | Agent 运行环境           |
| Bleak	              | 	BLE 蓝牙扫描与连接         |
| MQTT 5.0	           | Agent 	与中心服务器之间的消息传输 |
| Protobuf	           | 	统一消息结构及二进制序列化       |
| EMQX		              | MQTT Broker 集群       |
| Java 17	            | 	中心业务服务              |
| Spring Boot	        | 	后端服务框架              |
| Vue 3		             | Web 管理界面             |
| WebSocket	          | 	Java 与前端实时通信        |
| Redis	              | 	Agent 在线状态、会话及缓存    |
| MySQL / PostgreSQL	 | 	业务数据持久化             |
| Kafka	              | 	可选的高吞吐事件处理组件        |

# 通信协议设计

1. 传输协议
   采用 MQTT 5.0 作为 Python Agent 与 Java 服务之间的统一通信通道。
   Agent 主动连接 MQTT Broker，避免公网服务器直接访问用户本地计算机，适用于 NAT、家庭网络和企业内网环境。
2. 消息格式
   采用 Protobuf 定义统一消息协议，Python 和 Java 使用同一份 .proto 文件生成对应语言的消息类。
   统一消息结构为 AgentMessage，使用 oneof 区分不同业务消息。

**主要消息类型**：

- AgentHello：Agent 上线握手。
- AgentWelcome：服务端握手响应。
- AgentHeartbeat：Agent 心跳。
- AgentCommand：服务端命令下发。
- CommandAck：命令接收确认。
- CommandResult：命令执行结果。
- DeviceEvent：蓝牙设备事件。
- ScanEvent：蓝牙扫描生命周期事件。
- AgentStatusReport：Agent 状态报告。

3. MQTT Topic 规划

```text
prod/{tenantId}/agent/{agentId}/up
prod/{tenantId}/agent/{agentId}/down
prod/{tenantId}/agent/{agentId}/presence
```

| Topic    | 方向             | 功能           |
|----------|----------------|--------------|
| up       | Agent → Server | 心跳、设备事件、命令结果 |
| down     | Server → Agent | 命令下发、服务端通知   |
| presence | Agent → Server | 在线状态辅助管理     |

通过租户隔离和 Broker ACL 实现不同 Agent 之间的消息权限隔离。

# 核心业务功能

1. Agent 管理

- Agent 注册、认证和上线。
- Agent 在线、离线状态监控。
- 心跳检测和异常断线识别。
- Agent 版本、操作系统及蓝牙适配器信息管理。
- Agent 自动重连。
- 多 Agent 并发接入。

2. 蓝牙设备管理

- BLE 设备扫描。
- 蓝牙设备发现后实时上报。
- 设备信息更新及重复设备去重。
- 蓝牙设备连接和断开。
- GATT Service 和 Characteristic 查询。
- 特征值读取和写入。
- 蓝牙 Notification 订阅及数据接收。

3. 远程命令管理

- Java 服务远程下发命令。
- Python Agent 接收并执行命令。
- 命令接收确认和执行结果反馈。
- 命令超时、失败及取消处理。
- 命令唯一 ID 和幂等控制。
- 基于会话代数防止旧会话命令误执行。

4. 实时数据展示

- Agent 在线状态实时更新。
- 蓝牙扫描结果逐个推送至 Web 页面。
- 设备 RSSI 实时更新。
- 蓝牙连接状态实时展示。
- 命令执行进度和结果实时展示。
- WebSocket 断线重连及状态恢复。

# 非功能性设计

| 设计方向  | 目标                               |
|-------|----------------------------------|
| 并发规模  | 支持 10,000+ Agent 同时在线，实际容量通过压测确定 |
| 通信安全  | MQTT over TLS、身份认证、Topic ACL     |
| 消息可靠性 | QoS、业务 ACK、命令幂等及结果补偿             |
| 服务扩展  | MQTT Broker 集群、Java 无状态服务横向扩容    |
| 故障恢复  | Agent 自动重连、会话恢复、异常状态检测           |
| 数据一致性 | 命令状态跟踪、设备状态同步                    |
| 版本兼容  | Protobuf 向前兼容和协议版本管理             |
| 可观测性  | 日志、指标、连接数、消息吞吐及异常监控              |

# 项目核心设计原则

1. 边缘自治：Python Agent 独立运行，负责本地蓝牙操作，不依赖 Java 服务直接访问本地蓝牙硬件。
2. 主动接入：Agent 主动连接公网服务，解决 NAT 和内网访问问题。
3. 通信与业务解耦：MQTT 负责消息传输，Protobuf 负责数据结构，Java 负责业务处理。
4. 事件驱动：设备发现、连接状态和执行结果采用事件方式实时上报。
5. 多租户隔离：通过租户标识、Agent 身份认证和 Topic ACL 隔离数据。
6. 可水平扩展：Broker 和 Java 服务可以独立扩容。
7. 协议统一：Python 和 Java 共用 .proto 定义，避免两端数据结构不一致。

# 项目建设目标

最终建设一个支持大规模 Python Agent 接入的远程蓝牙管理平台，实现：

- 用户启动 Python Agent，即可接入平台。
- Java 服务可以实时掌握 Agent 在线状态。
- 用户可以通过 Web 页面远程控制指定 Agent。
- 蓝牙扫描设备发现一个、页面显示一个。
- 支持多 Agent、多蓝牙设备并发管理。
- 支持蓝牙设备连接、断开、数据读写和通知订阅。
- 具备可靠消息传输、异常恢复和横向扩展能力。
- 为后续增加串口、USB、其他硬件设备代理预留扩展空间。

