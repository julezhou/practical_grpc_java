-- =====================================================================
-- practical_grpc 平台 MySQL 建表语句
-- ---------------------------------------------------------------------
-- 用途：Java 网关（Spring Boot + MyBatis-Plus）需要持久化的数据表。
-- 对应实体：com.jule.practical.domain.BleDevice / BleDeviceUuid
--
-- 与原 SQLite（src/main/resources/db/schema.sql）的差异：
--   1. 主键 id 改为 BIGINT，对应 Java 端雪花算法（assign_id）生成的 Long，
--      最高可达 19 位，超出 JS Number 安全范围，因此 Web 端统一按字符串传递。
--   2. BOOLEAN 改为 TINYINT(1)（MySQL 没有原生 BOOLEAN）。
--   3. TEXT 改为 VARCHAR，并补充注释、索引、外键与字符集。
--
-- 说明：device_id 在本表中是「预设设备台账」的自增主键，
--       与 proto 中 Agent 范围内 device_id（= BLE 地址）是两套不同标识，
--       两者通过 device_mac（MAC 地址）做业务关联。
-- =====================================================================

-- 建库（可选，按需执行）
CREATE DATABASE IF NOT EXISTS practical_grpc
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_general_ci;

USE practical_grpc;

-- ---------------------------------------------------------------------
-- 1. 蓝牙预设设备信息表
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ble_device
(
    -- 主键：雪花算法生成的 Long，19 位（MyBatis-Plus id-type = assign_id）
    id                 BIGINT       NOT NULL COMMENT '设备ID（雪花ID，前端按字符串传递）',
    -- 设备名称（必填）
    device_name        VARCHAR(128) NOT NULL COMMENT '设备名称',
    -- 设备 MAC 地址（选填，用于与扫描发现的真实蓝牙设备关联）
    device_mac         VARCHAR(32)  DEFAULT NULL COMMENT '设备MAC地址（BIG-ENDIAN格式）',
    -- 是否自动连接：Agent 上线后是否自动连接该设备（1 是 / 0 否）
    is_auto_connect    TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否自动连接（1是/0否）',
    -- 设备描述（选填）
    device_description VARCHAR(512) DEFAULT NULL COMMENT '设备描述',
    -- 创建时间（数据库自动填充）
    create_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    -- 更新时间（数据库自动填充，业务更新时需显式刷新）
    update_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    -- 主键约束
    PRIMARY KEY (id),
    -- MAC 地址索引：加速按 MAC 关联查询与精准定位
    KEY idx_device_mac (device_mac),
    -- 自动连接过滤索引：加速查询 isAutoConnect=true 的设备清单（Welcome 下发用）
    KEY idx_is_auto_connect (is_auto_connect)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='蓝牙预设设备信息表';

-- ---------------------------------------------------------------------
-- 2. 蓝牙设备 UUID 信息表
-- ---------------------------------------------------------------------
-- 说明：一台预设设备可配置多条 UUID（读取型 / 写入型），
--       通过 (uuid, device_id) 联合唯一，避免重复配置。
CREATE TABLE IF NOT EXISTS ble_device_uuid
(
    -- 无独立主键，主键使用联合唯一索引（与原 SQLite 的 UNIQUE(uuid, device_id) 对齐）
    uuid              VARCHAR(64)  NOT NULL COMMENT '服务/特征UUID',
    -- 所属设备ID，关联 ble_device.id
    device_id         BIGINT       NOT NULL COMMENT '设备ID（关联 ble_device.id）',
    -- UUID 类型：read（读取） / write（写入）等，见 Web 端「字段字典」页
    uuid_type         VARCHAR(32)  NOT NULL COMMENT 'UUID类型（read读取/write写入等）',
    -- UUID 描述（选填）
    uuid_description  VARCHAR(512) DEFAULT NULL COMMENT 'UUID描述',
    -- 联合唯一：同一台设备下同一 UUID 只允许一条
    UNIQUE KEY uk_uuid_device (uuid, device_id),
    -- 设备ID索引：按设备批量查询 UUID 列表（selectByDeviceAndType / 详情查询）
    KEY idx_device_id (device_id),
    -- 外键约束：删除预设设备时级联删除其 UUID 配置
    CONSTRAINT fk_ble_device_uuid_device
        FOREIGN KEY (device_id) REFERENCES ble_device (id)
        ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='蓝牙设备UUID信息表';

-- =====================================================================
-- 附：实体字段 ↔ 表字段对照
-- ---------------------------------------------------------------------
-- BleDevice:
--   id(Long)             -> id BIGINT
--   deviceName(String)   -> device_name VARCHAR(128)
--   deviceMac(String)    -> device_mac VARCHAR(32)
--   isAutoConnect(Bool)  -> is_auto_connect TINYINT(1)
--   deviceDescription    -> device_description VARCHAR(512)
--   createTime(Date)     -> create_time DATETIME
--   updateTime(Date)     -> update_time DATETIME
--
-- BleDeviceUuid:
--   uuid(String)         -> uuid VARCHAR(64)
--   deviceId(Long)       -> device_id BIGINT
--   uuidType(String)     -> uuid_type VARCHAR(32)
--   uuidDescription      -> uuid_description VARCHAR(512)
--
-- 注意：
--   - MyBatis-Plus 已开启 map-underscore-to-camel-case，下划线自动映射驼峰。
--   - 若沿用 SQLite 开发、MySQL 上线，需同步修改 application.yml 的
--     spring.datasource（driver / url）与 mybatis-plus.id-type（保持 assign_id）。
-- =====================================================================
