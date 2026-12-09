package com.jule.practical.service.proto;


import com.jule.proto.agent.BluetoothEvent;
import com.jule.proto.agent.EventSubscribeRequest;
import io.grpc.stub.ClientCallStreamObserver;
import io.grpc.stub.ClientResponseObserver;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Component
@RequiredArgsConstructor
public class EventSubscriptionManager {
    private final GrpcClientManager grpcClientManager;
    /**
     * 是否已经启动订阅管理
     */
    private final AtomicBoolean started = new AtomicBoolean(false);
    /**
     * 是否正在等待重连
     */
    private final AtomicBoolean reconnecting = new AtomicBoolean(false);
    /**
     * 当前订阅请求
     */
    private volatile EventSubscribeRequest request;
    /**
     * 当前流的控制器
     */
    private volatile ClientCallStreamObserver<EventSubscribeRequest> subscription;
    /**
     * 重连线程池
     */
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "grpc-event-reconnect");
                thread.setDaemon(true);
                return thread;
            });

    private volatile ScheduledFuture<?> reconnectFuture;

    /**
     * 重连间隔
     */
    private static final long RECONNECT_DELAY = 5;


    @Resource
    private SimpMessagingTemplate messagingTemplate;

    /**
     * 启动订阅
     */
    public void start(EventSubscribeRequest request) {
        if (!started.compareAndSet(false, true)) {
            log.warn("事件订阅已经启动，忽略重复请求");
            return;
        }
        this.request = request;

        subscribe();
    }

    /**
     * 执行订阅
     */
    private void subscribe() {
        if (!started.get()) {
            return;
        }

        log.info("开始订阅 Python 蓝牙事件");

        grpcClientManager.getEventService().subscribeEvents(
                request,
                new ClientResponseObserver<EventSubscribeRequest, BluetoothEvent>() {
                    @Override
                    public void beforeStart(
                            ClientCallStreamObserver<EventSubscribeRequest> requestStream) {
                        subscription = requestStream;
                        // 关闭前一个重连等待任务
                        reconnecting.set(false);
                        log.info("蓝牙事件流连接已建立");
                    }

                    @Override
                    public void onNext(BluetoothEvent event) {
                        log.info("收到蓝牙事件：{}", event);
                        messagingTemplate.convertAndSend("/topic/events", event);
                    }

                    @Override
                    public void onError(Throwable throwable) {
                        subscription = null;
                        log.error("蓝牙事件流异常", throwable);
                        scheduleReconnect();
                    }

                    @Override
                    public void onCompleted() {
                        subscription = null;
                        log.warn("蓝牙事件流已结束");
                        scheduleReconnect();
                    }
                }
        );
    }

    /**
     * 安排重连
     */
    private void scheduleReconnect() {
        if (!started.get()) {
            return;
        }
        if (!reconnecting.compareAndSet(false, true)) {
            return;
        }
        log.info("{} 秒后重新订阅蓝牙事件", RECONNECT_DELAY);
        reconnectFuture = scheduler.schedule(() -> {
            reconnecting.set(false);
            if (started.get()) {
                subscribe();
            }
        }, RECONNECT_DELAY, TimeUnit.SECONDS);
    }

    /**
     * 停止订阅
     */
    public void stop() {
        started.set(false);
        reconnecting.set(false);
        ScheduledFuture<?> future = reconnectFuture;
        if (future != null) {
            future.cancel(false);
            reconnectFuture = null;
        }
        ClientCallStreamObserver<EventSubscribeRequest> current =
                subscription;

        subscription = null;

        if (current != null) {
            current.cancel("主动取消事件订阅", null);
        }

        log.info("蓝牙事件订阅已停止");
    }

    /**
     * Spring 容器关闭时停止订阅
     */
    @PreDestroy
    public void destroy() {
        stop();
        scheduler.shutdownNow();
    }
}
