package com.jule.practical.config.sql;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * SQLite 配置
 */
@Slf4j
@Configuration
@ConditionalOnProperty(
        prefix = "app.sqlite",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class SqliteConfig {

    /**
     * 创建 SQLite 数据源
     */
    @Bean
    @Primary
    public DataSource dataSource(SqliteProperties properties) throws Exception {
        // 数据库文件绝对路径
        Path databasePath = Path.of(properties.getPath())
                .toAbsolutePath()
                .normalize();

        // 创建数据库父目录
        Files.createDirectories(databasePath.getParent());

        log.info("SQLite 数据库路径: {}", databasePath);

        HikariConfig config = new HikariConfig();

        config.setPoolName("SQLiteHikariPool");
        config.setDriverClassName("org.sqlite.JDBC");

        config.setJdbcUrl("jdbc:sqlite:" + databasePath);

        config.setMaximumPoolSize(5);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(30000);

        config.setConnectionTestQuery("SELECT 1");

        // 开启 SQLite 外键约束
        config.setConnectionInitSql("PRAGMA foreign_keys = ON");

        return new HikariDataSource(config);
    }

    /**
     * SQLite 事务管理器
     */
    @Bean
    @Primary
    public DataSourceTransactionManager transactionManager(
            DataSource dataSource) {

        return new DataSourceTransactionManager(dataSource);
    }
}
