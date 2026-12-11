package com.jule.practical.config.mqtt;

/**
 * MQTT 主题工具。
 *
 * 与 Python Agent 的主题约定（agent.proto 信封配套）：
 * <pre>
 *   上行（Python → Java）：agent/{tenant_id}/{agent_id}/up
 *   下行（Java → Python）：agent/{tenant_id}/{agent_id}/down
 *   Java 订阅通配：        agent/+/+/up
 * </pre>
 */
public final class MqttTopics {

    /** Java 订阅的上行主题通配符 */
    public static final String UP_TOPIC_FILTER = "agent/+/+/up";

    private MqttTopics() {
    }

    /**
     * 构建上行主题（Agent → Java）
     *
     * @param tenantId 租户 ID
     * @param agentId  Agent ID
     * @return 形如 agent/{tenant}/{agent}/up 的主题
     */
    public static String upTopic(String tenantId, String agentId) {
        return "agent/" + tenantId + "/" + agentId + "/up";
    }

    /**
     * 构建下行主题（Java → Agent）
     *
     * @param tenantId 租户 ID
     * @param agentId  Agent ID
     * @return 形如 agent/{tenant}/{agent}/down 的主题
     */
    public static String downTopic(String tenantId, String agentId) {
        return "agent/" + tenantId + "/" + agentId + "/down";
    }

    /**
     * 上行主题解析结果
     *
     * @param tenantId 租户 ID
     * @param agentId  Agent ID
     */
    public record AgentTopic(String tenantId, String agentId) {
    }

    /**
     * 从上行主题中解析租户与 Agent 标识。
     *
     * @param topic 形如 agent/{tenant}/{agent}/up 的主题
     * @return 解析结果；主题格式非法时返回 null
     */
    public static AgentTopic parseUpTopic(String topic) {
        if (topic == null) {
            return null;
        }
        String[] parts = topic.split("/");
        // 期望结构：agent / {tenant} / {agent} / up
        if (parts.length != 4 || !"agent".equals(parts[0]) || !"up".equals(parts[3])) {
            return null;
        }
        if (parts[1].isEmpty() || parts[2].isEmpty()) {
            return null;
        }
        return new AgentTopic(parts[1], parts[2]);
    }
}
