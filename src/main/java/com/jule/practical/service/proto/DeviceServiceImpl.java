package com.jule.practical.service.proto;

import com.jule.proto.agent.*;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * DeviceServiceImpl 类是服务实现类，用于处理业务逻辑
 */
@Slf4j
@Service
public class DeviceServiceImpl {
    @Resource
    private GrpcClientManager grpcClientManager;
    private final DeviceServiceGrpc.DeviceServiceBlockingStub deviceService;
    @Resource
    private EventSubscriptionManager eventSubscriptionManager;

    public DeviceServiceImpl(GrpcClientManager grpcClientManager){
        deviceService = grpcClientManager.getDeviceService();
    }

    public DevicePage startScan(Integer timeout) {
        return deviceService.startScan(IntegerBo.newBuilder().setTimeout(timeout).build());
    }

    public BluetoothApiConnectVo connectDevice(ConnectBo bo) {
        BluetoothApiConnectVo connectVo = deviceService.connectDevice(bo);
        return connectVo;
    }

    public BluetoothApiConnectVo disconnectDevice(DisconnectBo bo) {
        BluetoothApiConnectVo connectVo = deviceService.disconnectDevice(bo);
        log.info("disconnectVo: {}", connectVo);
        return connectVo;
    }

    public BluetoothApiWriteVo writeCharacteristic(WriteCharacteristicBo bo) {
        BluetoothApiWriteVo writeVo = deviceService.writeCharacteristic(bo);
        log.info("writeVo: {}", writeVo);
        return writeVo;
    }

    public BluetoothApiSubscribeVo subscribeCharacteristic(SubscribeBo bo) {
        eventSubscriptionManager.start(EventSubscribeRequest.newBuilder().setClientId(bo.getAddress()).build());
        BluetoothApiSubscribeVo subscribeVo = deviceService.subscribeCharacteristic(bo);
        log.info("subscribeVo: {}", subscribeVo);
        return subscribeVo;
    }

    public BluetoothApiSubscribeVo unsubscribeCharacteristic(SubscribeBo bo) {
        eventSubscriptionManager.stop();
        BluetoothApiSubscribeVo subscribeVo = deviceService.unsubscribeCharacteristic(bo);
        log.info("unsubscribeVo: {}", subscribeVo);
        return subscribeVo;
    }
}
