package com.jule.practical.config.mqtt;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MQTT配置类
 */
@Configuration
public class MqttConfig {
    @Value("${app.mqtt.broker-url}")
    private String brokerUrl;
    @Value("${app.mqtt.client-id}")
    private String clientId;
    @Value("${app.mqtt.username}")
    private String username;
    @Value("${app.mqtt.password}")
    private String password;
    @Value("${app.mqtt.default-topic}")
    private String defaultTopic;

    @Bean
    public MqttClient mqttClient() throws MqttException {
        MqttClient client = new MqttClient(brokerUrl, clientId, new MemoryPersistence());
        MqttConnectOptions options = new MqttConnectOptions();
        options.setUserName(username);
        options.setPassword(password.toCharArray());
        options.setCleanSession(false);          // 持久会话，服务重启后保留订阅
        options.setAutomaticReconnect(true);     // 断线自动重连
        options.setKeepAliveInterval(60);
        client.connect(options);
        return client;
    }
}
