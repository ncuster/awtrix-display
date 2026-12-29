package com.ncuster.awtrix;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

record Config(String mqttUrl, String mqttTopic, String mqttUsername, String mqttPassword,
              String openWeatherKey, String usgsKey, double latitude, double longitude,
              Duration waterRefresh, Duration weatherRefresh, int displaySeconds,
              LocalDate retirementDate, ZoneId zoneId) {
    static Config from(Map<String, String> env) {
        String weatherKey = env.getOrDefault("OPENWEATHER_API_KEY", "");
        if (weatherKey.isBlank()) throw new IllegalArgumentException("Set OPENWEATHER_API_KEY");
        String url = env.getOrDefault("MQTT_URL", "tcp://localhost:1883");
        if (!(url.startsWith("tcp://") || url.startsWith("ssl://"))) {
            throw new IllegalArgumentException("MQTT_URL must start with tcp:// or ssl://");
        }
        String user = env.getOrDefault("MQTT_USERNAME", "");
        String pass = env.getOrDefault("MQTT_PASSWORD", "");
        if (user.isBlank() && !pass.isEmpty()) throw new IllegalArgumentException("Set MQTT_USERNAME with MQTT_PASSWORD");
        String topic = env.getOrDefault("MQTT_TOPIC", "awtrix/notify");
        if (topic.isBlank() || topic.contains("#") || topic.contains("+")) throw new IllegalArgumentException("Invalid publish topic");
        double lat = coordinate(env.getOrDefault("WEATHER_LAT", "37.903"), 90, "WEATHER_LAT");
        double lon = coordinate(env.getOrDefault("WEATHER_LON", "-93.3170555555556"), 180, "WEATHER_LON");
        String retire = env.getOrDefault("RETIREMENT_DATE", "");
        return new Config(url, topic, user, pass, weatherKey, env.getOrDefault("USGS_API_KEY", ""), lat, lon,
                Duration.ofSeconds(positive(env, "WATER_REFRESH_SECONDS", 3600)),
                Duration.ofSeconds(positive(env, "WEATHER_REFRESH_SECONDS", 900)),
                positive(env, "DISPLAY_SECONDS", 5), retire.isBlank() ? null : LocalDate.parse(retire),
                ZoneId.of(env.getOrDefault("DISPLAY_TIMEZONE", "America/Chicago")));
    }
    private static int positive(Map<String, String> env, String key, int fallback) {
        int value = Integer.parseInt(env.getOrDefault(key, Integer.toString(fallback)));
        if (value <= 0) throw new IllegalArgumentException(key + " must be positive");
        return value;
    }
    private static double coordinate(String input, int max, String key) {
        double value = Double.parseDouble(input);
        if (!Double.isFinite(value) || Math.abs(value) > max) throw new IllegalArgumentException("Invalid " + key);
        return value;
    }
}
