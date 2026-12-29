package com.ncuster.awtrix;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

final class WeatherApi {
    private final HttpClient http;
    private final Config config;
    WeatherApi(HttpClient http, Config config) { this.http = http; this.config = config; }
    BigDecimal temperature() throws IOException, InterruptedException {
        URI uri = URI.create("https://api.openweathermap.org/data/2.5/weather?lat=" + config.latitude() + "&lon=" + config.longitude()
                + "&units=imperial&appid=" + URLEncoder.encode(config.openWeatherKey(), StandardCharsets.UTF_8));
        HttpResponse<String> response;
        try {
            response = http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException | IllegalArgumentException e) {
            // Request URIs can contain the OpenWeather key; never log them or raw exception details.
            throw new IOException("OpenWeather request failed");
        }
        if (response.statusCode() != 200) throw new IOException("OpenWeather status " + response.statusCode());
        return parse(response.body());
    }
    static BigDecimal parse(String body) throws IOException {
        try { return JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("main").get("temp").getAsBigDecimal(); }
        catch (RuntimeException e) { throw new IOException("Invalid OpenWeather temperature response"); }
    }
}
