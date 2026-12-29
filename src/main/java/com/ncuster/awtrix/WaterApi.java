package com.ncuster.awtrix;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

final class WaterApi {
    static final String ENDPOINT = "https://api.waterdata.usgs.gov/ogcapi/v1/collections/latest-continuous/items";
    static final Series LAKE = new Series("USGS-06921325", "00065", "ft", "2fb29bf2793b472f978d02bdc5ed4ea0");
    static final Series DISCHARGE = new Series("USGS-06921350", "00060", "ft^3/s", "7dc20dc2b4894fa89ba1f06ff913aad0");
    record Series(String station, String parameter, String unit, String id) {}
    record Reading(BigDecimal value, Instant observedAt) {}
    private final HttpClient http;
    private final String apiKey;
    WaterApi(HttpClient http, String apiKey) { this.http = http; this.apiKey = apiKey; }

    Reading latest(Series series) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(uri(series)).timeout(Duration.ofSeconds(20)).header("Accept", "application/geo+json");
        if (!apiKey.isBlank()) request.header("X-Api-Key", apiKey);
        var response = http.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("USGS status " + response.statusCode());
        return parse(response.body(), series);
    }
    static URI uri(Series series) {
        return URI.create(ENDPOINT + "?monitoring_location_id=" + series.station + "&parameter_code=" + series.parameter + "&limit=20&f=json");
    }
    static Reading parse(String body, Series series) throws IOException {
        try {
            Reading newest = null;
            for (JsonElement feature : JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("features")) {
                JsonObject p = feature.getAsJsonObject().getAsJsonObject("properties");
                if (!equals(p, "monitoring_location_id", series.station) || !equals(p, "parameter_code", series.parameter)
                        || !equals(p, "time_series_id", series.id) || !equals(p, "unit_of_measure", series.unit)) continue;
                if (!p.has("value") || p.get("value").isJsonNull()) continue;
                try {
                    var reading = new Reading(new BigDecimal(p.get("value").getAsString()), Instant.parse(p.get("time").getAsString()));
                    if (newest == null || reading.observedAt.isAfter(newest.observedAt)) newest = reading;
                } catch (RuntimeException invalidObservation) { /* skip non-numeric or malformed observations */ }
            }
            if (newest == null) throw new IOException("USGS returned no usable observation for " + series.station + "/" + series.parameter);
            return newest;
        } catch (RuntimeException invalidResponse) { throw new IOException("Invalid USGS GeoJSON response"); }
    }
    private static boolean equals(JsonObject o, String key, String expected) {
        return o.has(key) && o.get(key).isJsonPrimitive() && expected.equals(o.get(key).getAsString());
    }
}
