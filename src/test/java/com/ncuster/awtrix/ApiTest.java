package com.ncuster.awtrix;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ApiTest {
    @Test void parsesVerifiedLakeResponseShape() throws IOException {
        String fixture = """
          {"type":"FeatureCollection","features":[{"type":"Feature","properties":{
          "monitoring_location_id":"USGS-06921325","parameter_code":"00065","time_series_id":"2fb29bf2793b472f978d02bdc5ed4ea0",
          "unit_of_measure":"ft","time":"2026-12-29T15:30:00+00:00","value":"838.02"}}]}
          """;
        var observation = WaterApi.parse(fixture, WaterApi.LAKE);
        assertEquals(new BigDecimal("838.02"), observation.value());
        assertEquals(Instant.parse("2026-12-29T15:30:00Z"), observation.observedAt());
        assertThrows(IOException.class, () -> WaterApi.parse(fixture, WaterApi.DISCHARGE));
    }
    @Test void dischargeUsesModernApiAndCorrectUnits() throws IOException {
        String fixture = """
           {"type":"FeatureCollection","features":[{"properties":{"monitoring_location_id":"USGS-06921350",
           "parameter_code":"00060","time_series_id":"7dc20dc2b4894fa89ba1f06ff913aad0","unit_of_measure":"ft^3/s",
           "time":"2026-12-29T15:45:00+00:00","value":"47.7"}}]}
           """;
        assertEquals(new BigDecimal("47.7"), WaterApi.parse(fixture, WaterApi.DISCHARGE).value());
        assertTrue(WaterApi.uri(WaterApi.DISCHARGE).toString().contains("parameter_code=00060"));
        assertThrows(IOException.class, () -> WaterApi.parse("{\"features\":[]}", WaterApi.LAKE));
    }
    @Test void parsesWeatherAndEncodesAwtrix() throws IOException {
        assertEquals(new BigDecimal("31.5"), WeatherApi.parse("{\"main\":{\"temp\":31.5}}"));
        assertThrows(IOException.class, () -> WeatherApi.parse("{\"cod\":401}"));
        String text = "a\"b";
        var json = JsonParser.parseString(AwtrixPublisher.json(text, "waterglass", 5)).getAsJsonObject();
        assertEquals(text, json.get("text").getAsString());
        assertEquals(5, json.get("duration").getAsInt());
    }
    @Test void cacheDoesNotFetchEveryScreenCycle() throws InterruptedException {
        var count = new AtomicInteger();
        var cache = new Main.Cached<>(count::incrementAndGet, Duration.ofHours(1));
        assertEquals(1, cache.get()); assertEquals(1, cache.get()); assertEquals(1, count.get());
    }
    @Test void validatesConfig() {
        assertThrows(IllegalArgumentException.class, () -> Config.from(Map.of()));
        var config = Config.from(Map.of("OPENWEATHER_API_KEY", "test-key"));
        assertEquals("awtrix/notify", config.mqttTopic());
        assertEquals(Duration.ofHours(1), config.waterRefresh());
        assertNull(config.retirementDate());
    }
}
