package com.jule.practical.config.sql;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * SQLite 配置属性
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.sqlite")
public class SqliteProperties {

    /**
     * 是否启用 SQLite
     */
    private boolean enabled = true;

    /**
     * 数据库文件路径
     */
    private String path = "./data/bluetooth.db";

    /**
     * 数据库备份目录
     */
    private String backupDir = "./data/backup";
}
