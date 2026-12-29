package com.ncuster.awtrix;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.eclipse.paho.client.mqttv3.MqttException;

public final class Main {
    private Main() {}
    public static void main(String[] args) {
        if (args.length == 1 && args[0].equals("--help")) {
            System.out.println("AWTRIX PDT Java publisher. Set MQTT_URL and OPENWEATHER_API_KEY; see README. Options: --once, --check-usgs, --self-test, --help");
            return;
        }
        if (args.length == 1 && args[0].equals("--self-test")) {
            // No network access: exercise initialization of Gson, HTTP and Paho in the native image.
            try (var mqtt = new AwtrixPublisher(Config.from(Map.of("OPENWEATHER_API_KEY", "placeholder")))) {
                http();
                if (!AwtrixPublisher.json("838.02", "waterglass", 5).contains("838.02")) throw new IllegalStateException("JSON failed");
                System.out.println("Offline initialization self-test passed");
            } catch (Exception e) { System.err.println("Self-test failed: " + e); System.exit(1); }
            return;
        }
        if (args.length == 1 && args[0].equals("--check-usgs")) {
            try {
                var water = new WaterApi(http(), System.getenv().getOrDefault("USGS_API_KEY", ""));
                System.out.println("Lake level: " + water.latest(WaterApi.LAKE) + " ft");
                System.out.println("Discharge: " + water.latest(WaterApi.DISCHARGE) + " ft^3/s");
                return;
            } catch (IOException e) { System.err.println("USGS check failed: " + e.getMessage()); System.exit(1); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); System.exit(1); }
            return;
        }
        if (args.length > 1 || (args.length == 1 && !args[0].equals("--once"))) {
            System.err.println("Unknown option. See --help."); System.exit(2); return;
        }
        Config cfg;
        try { cfg = Config.from(System.getenv()); }
        catch (RuntimeException e) { System.err.println("Invalid configuration: check README and environment variables."); System.exit(2); return; }
        boolean once = args.length == 1;
        try { run(cfg, once); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        catch (MqttException e) { System.err.println("MQTT setup/close failed (reason " + e.getReasonCode() + ")"); System.exit(1); }
    }
    private static HttpClient http() { return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(); }
    private static void run(Config config, boolean once) throws InterruptedException, MqttException {
        HttpClient http = http();
        var water = new WaterApi(http, config.usgsKey());
        var weather = new WeatherApi(http, config);
        var lake = new Cached<>(() -> water.latest(WaterApi.LAKE).value(), config.waterRefresh());
        var discharge = new Cached<>(() -> water.latest(WaterApi.DISCHARGE).value(), config.waterRefresh());
        var temperature = new Cached<>(weather::temperature, config.weatherRefresh());
        try (var mqtt = new AwtrixPublisher(config)) {
            do {
                int screens = 0;
                try {
                    screens += publish(mqtt, lake.get(), "waterglass", config.displaySeconds());
                    screens += publish(mqtt, discharge.get(), "water_leaked", config.displaySeconds());
                    screens += publish(mqtt, temperature.get(), "temperaturecenter", config.displaySeconds());
                    if (config.retirementDate() != null) {
                        long days = ChronoUnit.DAYS.between(LocalDate.now(config.zoneId()), config.retirementDate());
                        mqtt.publish(Long.toString(days), "clock", config.displaySeconds());
                        screens++;
                    }
                } catch (MqttException e) {
                    System.err.println("MQTT publish failed (reason " + e.getReasonCode() + "); retrying next cycle");
                    if (once) throw e;
                }
                if (once) break;
                Thread.sleep(Duration.ofSeconds((long)Math.max(1, screens) * config.displaySeconds()));
            } while (!Thread.currentThread().isInterrupted());
        }
    }
    private static int publish(AwtrixPublisher mqtt, BigDecimal value, String icon, int seconds) throws MqttException {
        if (value == null) return 0;
        mqtt.publish(value.toPlainString(), icon, seconds);
        return 1;
    }
    @FunctionalInterface interface Fetch<T> { T get() throws IOException, InterruptedException; }
    static final class Cached<T> {
        private final Fetch<T> fetch;
        private final Duration interval;
        private Instant next = Instant.MIN;
        private T value;
        Cached(Fetch<T> fetch, Duration interval) { this.fetch = fetch; this.interval = interval; }
        T get() throws InterruptedException {
            Instant now = Instant.now();
            if (now.isBefore(next)) return value;
            try { value = fetch.get(); next = now.plus(interval); }
            catch (IOException e) {
                // Never replace a previously valid value with null or invalid text.
                System.err.println("Data refresh failed; retaining last known good value if available. " + e.getMessage());
                next = now.plus(Duration.ofSeconds(300));
            }
            return value;
        }
    }
}
