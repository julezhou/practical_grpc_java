package com.jule.practical.config;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

/**
 * gRPC客户端配置
 */
@Slf4j
@Component
public class GrpcClientConfig {

    /**
     * 创建gRPC通道
     *
     * @param host 主机地址
     * @param port 端口号
     * @return ManagedChannel
     */
    @Bean(destroyMethod = "shutdown")
    public ManagedChannel createChannel(
            @Value("${bluetooth.grpc.host:127.0.0.1}")
            String host,
            @Value("${bluetooth.grpc.port:50051}")
            int port
    ) {
        log.info("创建gRPC通道，主机地址：{}，端口号：{}", host, port);
        return ManagedChannelBuilder.forAddress(host, port)
                .usePlaintext()
                .build();
    }
}
