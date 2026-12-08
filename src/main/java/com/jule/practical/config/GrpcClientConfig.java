package com.jule.practical.config;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

/**
 * gRPC客户端配置
 */
@Slf4j
@Component
public class GrpcClientConfig {
    @Resource
    private ApplicationConfig appConfig;

    /**
     * 创建gRPC通道
     *
     * @return ManagedChannel
     */
    @Bean(destroyMethod = "shutdown")
    public ManagedChannel createChannel() {
        String grpcHost = appConfig.getGrpcHost();
        int grpcPort = appConfig.getGrpcPort();
        log.info("创建gRPC通道，主机地址：{}，端口号：{}", grpcHost, grpcPort);
        return ManagedChannelBuilder.forAddress(grpcHost, grpcPort)
                .usePlaintext()
                .build();
    }
}
