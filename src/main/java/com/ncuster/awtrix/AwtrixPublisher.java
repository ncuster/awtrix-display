package com.ncuster.awtrix;

import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

final class AwtrixPublisher implements AutoCloseable {
    private final MqttClient client;
    private final MqttConnectOptions options;
    private final String topic;
    AwtrixPublisher(Config config) throws MqttException {
        client = new MqttClient(config.mqttUrl(), MqttClient.generateClientId(), new MemoryPersistence());
        options = new MqttConnectOptions();
        options.setCleanSession(true);
        options.setConnectionTimeout(10);
        options.setKeepAliveInterval(30);
        if (!config.mqttUsername().isBlank()) {
            options.setUserName(config.mqttUsername());
            options.setPassword(config.mqttPassword().toCharArray());
        }
        topic = config.mqttTopic();
    }
    void publish(String text, String icon, int seconds) throws MqttException {
        if (!client.isConnected()) client.connect(options);
        client.publish(topic, json(text, icon, seconds).getBytes(StandardCharsets.UTF_8), 1, false);
    }
    static String json(String text, String icon, int seconds) {
        JsonObject o = new JsonObject();
        o.addProperty("text", text); o.addProperty("icon", icon); o.addProperty("duration", seconds);
        return o.toString();
    }
    @Override public void close() throws MqttException {
        try { if (client.isConnected()) client.disconnect(); }
        finally { client.close(); }
    }
}
