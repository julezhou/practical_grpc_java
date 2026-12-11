package com.jule.practical;

import cn.hutool.extra.spring.SpringUtil;
import lombok.extern.slf4j.Slf4j;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.ansi.AnsiColor;
import org.springframework.boot.ansi.AnsiOutput;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.metrics.buffering.BufferingApplicationStartup;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 启动类
 */
@Slf4j
@EnableScheduling
@MapperScan("com.jule.practical.mapper")
@SpringBootApplication
public class BluetoothApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(BluetoothApplication.class);
        application.setApplicationStartup(new BufferingApplicationStartup(2048));
        application.run(args);
        String msg = AnsiOutput.toString(
                AnsiColor.BRIGHT_GREEN,
                "\n--------------------------------------------\n",
                "\t\t\t项目启动成功！\n",
                "\t\t\t启动环境为：" + SpringUtil.getProperty("spring.profiles.active") + "\n",
                "\t\t\t端口号为：" + SpringUtil.getProperty("server.port") + "\n",
                "--------------------------------------------"
        );
        log.info(msg);
    }
}
