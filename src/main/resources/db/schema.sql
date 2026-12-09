-- 蓝牙设备信息表
CREATE TABLE IF NOT EXISTS ble_device
(
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,  -- 设备ID
    device_name        TEXT     NOT NULL,                  -- 设备名称
    device_mac         TEXT     DEFAULT NULL,              -- 设备MAC地址
    is_auto_connect    BOOLEAN  NOT NULL DEFAULT 0,        -- 是否自动连接
    device_description TEXT     DEFAULT NULL,              -- 设备描述
    create_time        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,  -- 创建时间
    update_time        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP   -- 更新时间
);

-- 蓝牙设备UUID信息表
CREATE TABLE IF NOT EXISTS ble_device_uuid
(
    uuid             TEXT    NOT NULL,  -- UUID
    device_id        INTEGER NOT NULL,  -- 设备ID
    uuid_type        TEXT    NOT NULL,  -- UUID类型
    uuid_description TEXT    DEFAULT NULL,  -- UUID描述
    UNIQUE (uuid, device_id) ON CONFLICT IGNORE  -- 联合唯一
);