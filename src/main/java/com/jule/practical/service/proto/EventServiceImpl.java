package com.jule.practical.service.proto;

import com.jule.proto.agent.BluetoothEvent;
import com.jule.proto.agent.EventServiceGrpc;
import com.jule.proto.agent.EventSubscribeRequest;
import io.grpc.stub.StreamObserver;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * EventServiceImpl 类是服务实现类，用于处理业务逻辑
 */
@Slf4j
@Service
public class EventServiceImpl {
    @Resource
    private GrpcClientManager grpcClientManager;
    private final EventServiceGrpc.EventServiceStub eventService;

    public EventServiceImpl(GrpcClientManager grpcClientManager) {
        eventService = grpcClientManager.getEventService();
    }

    public void subscribeEvents(EventSubscribeRequest request) {
        eventService.subscribeEvents(
                request,
                new StreamObserver<BluetoothEvent>() {
                    @Override
                    public void onNext(BluetoothEvent event) {
                        // 收到 Python 推送的蓝牙事件
                        System.out.println(event);
                    }

                    @Override
                    public void onError(Throwable throwable) {
                        // 连接异常
                        throwable.printStackTrace();
                    }

                    @Override
                    public void onCompleted() {
                        // 服务端结束事件流
                        System.out.println("事件订阅结束");
                    }
                }
        );
    }
}
