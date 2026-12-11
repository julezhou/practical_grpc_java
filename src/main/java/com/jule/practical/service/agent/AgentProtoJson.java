package com.jule.practical.service.agent;

import com.google.protobuf.ByteString;
import com.google.protobuf.Timestamp;
import com.jule.proto.agent.BluetoothAdapter;
import com.jule.proto.agent.BluetoothDevice;
import com.jule.proto.agent.ConnectedDevice;
import com.jule.proto.agent.ErrorInfo;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * protobuf 消息 → 普通 Map 转换工具。
 *
 * 用途：把 AgentMessage 中的领域对象转成 JSON 友好的 Map，
 * 供 WebSocket 事件推送（/receive/events）与 REST VO 使用。
 *
 * 转换约定：
 *   - 字段名使用 camelCase（与 Web 端 searchMac 的字段约定兼容：
 *     deviceId / address 等键可被前端识别）；
 *   - bytes → 十六进制字符串（如 0102FF）；
 *   - google.protobuf.Timestamp → ISO-8601 字符串（UTC）；
 *   - 枚举 → 枚举名字符串（如 AGENT_PLATFORM_WINDOWS）。
 */
public final class AgentProtoJson {

    private AgentProtoJson() {
    }

    // ==================================================================
    // 基础类型
    // ==================================================================

    /**
     * bytes → 小写十六进制字符串
     */
    public static String bytesToHex(ByteString bytes) {
        if (bytes == null || bytes.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(bytes.size() * 2);
        for (byte b : bytes.toByteArray()) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    /**
     * protobuf Timestamp → ISO-8601 字符串；未设置返回 null
     */
    public static String tsToIso(Timestamp ts) {
        if (ts == null || (ts.getSeconds() == 0 && ts.getNanos() == 0)) {
            return null;
        }
        return Instant.ofEpochSecond(ts.getSeconds(), ts.getNanos()).toString();
    }

    // ==================================================================
    // 领域对象
    // ==================================================================

    /**
     * BluetoothDevice → Map（扫描发现的设备信息）
     */
    public static Map<String, Object> deviceToMap(BluetoothDevice device) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("deviceId", device.getDeviceId());
        map.put("address", device.getAddress());
        map.put("addressType", device.getAddressType().name());
        map.put("name", device.getName());
        map.put("rssi", device.getRssi());
        if (device.hasTxPower()) {
            map.put("txPower", device.getTxPower());
        }
        map.put("serviceUuids", new ArrayList<>(device.getServiceUuidsList()));

        // 厂商数据：Company ID → 十六进制
        Map<String, String> manufacturerData = new LinkedHashMap<>();
        device.getManufacturerDataMap()
                .forEach((companyId, data) -> manufacturerData.put(String.valueOf(companyId), bytesToHex(data)));
        map.put("manufacturerData", manufacturerData);

        // Service Data：Service UUID → 十六进制
        Map<String, String> serviceData = new LinkedHashMap<>();
        device.getServiceDataMap()
                .forEach((uuid, data) -> serviceData.put(uuid, bytesToHex(data)));
        map.put("serviceData", serviceData);

        map.put("firstSeenAt", tsToIso(device.getFirstSeenAt()));
        map.put("lastSeenAt", tsToIso(device.getLastSeenAt()));
        map.put("connecting", device.getConnecting());
        map.put("connected", device.getConnected());
        return map;
    }

    /**
     * ConnectedDevice → Map（状态报告中的已连接设备）
     */
    public static Map<String, Object> connectedDeviceToMap(ConnectedDevice device) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("deviceId", device.getDeviceId());
        map.put("address", device.getAddress());
        map.put("name", device.getName());
        map.put("connectedAt", tsToIso(device.getConnectedAt()));
        return map;
    }

    /**
     * ConnectedDevice 列表 → Map 列表
     */
    public static List<Map<String, Object>> connectedDevicesToMaps(List<ConnectedDevice> devices) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (ConnectedDevice device : devices) {
            list.add(connectedDeviceToMap(device));
        }
        return list;
    }

    /**
     * BluetoothAdapter → Map
     */
    public static Map<String, Object> adapterToMap(BluetoothAdapter adapter) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("adapterId", adapter.getAdapterId());
        map.put("name", adapter.getName());
        map.put("available", adapter.getAvailable());
        map.put("powered", adapter.getPowered());
        map.put("address", adapter.getAddress());
        return map;
    }

    /**
     * BluetoothAdapter 列表 → Map 列表
     */
    public static List<Map<String, Object>> adaptersToMaps(List<BluetoothAdapter> adapters) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (BluetoothAdapter adapter : adapters) {
            list.add(adapterToMap(adapter));
        }
        return list;
    }

    /**
     * ErrorInfo → Map；未设置返回 null
     */
    public static Map<String, Object> errorToMap(ErrorInfo error) {
        if (error == null || error.getCodeValue() == 0
                && error.getMessage().isEmpty() && error.getDetailsCount() == 0) {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("code", error.getCode().name());
        map.put("message", error.getMessage());
        map.put("retryable", error.getRetryable());
        if (error.getDetailsCount() > 0) {
            map.put("details", new LinkedHashMap<>(error.getDetailsMap()));
        }
        return map;
    }
}
