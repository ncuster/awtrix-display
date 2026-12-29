# Pomme de Terre AWTRIX display (Java)

A small Java 25 application for displaying Pomme de Terre Lake water level, dam discharge, and outside temperature on an AWTRIX display through MQTT. The original Bash implementation is replaced on this branch. Maven builds a runnable JAR and, with GraalVM 25, a native Linux executable.

## USGS API migration

The original script called the discontinued/legacy WaterServices and experimental SensorThings endpoints. This implementation uses the modern USGS Water Data OGC API v1, [latest-continuous collection](https://api.waterdata.usgs.gov/ogcapi/v1/collections/latest-continuous?f=html) ([migration guide](https://api.waterdata.usgs.gov/docs/ogcapi/migration/)).

| Reading | Monitoring location | Parameter | Units |
| --- | --- | --- | --- |
| Lake level | [USGS-06921325](https://waterdata.usgs.gov/monitoring-location/USGS-06921325/) | `00065` | ft |
| Dam discharge | [USGS-06921350](https://waterdata.usgs.gov/monitoring-location/USGS-06921350/) | `00060` | ft³/s |

Requests (GET, HTTPS):

- [Lake level](https://api.waterdata.usgs.gov/ogcapi/v1/collections/latest-continuous/items?monitoring_location_id=USGS-06921325&parameter_code=00065&f=json)
- [Discharge](https://api.waterdata.usgs.gov/ogcapi/v1/collections/latest-continuous/items?monitoring_location_id=USGS-06921350&parameter_code=00060&f=json)

The response is GeoJSON. Read `features[].properties` and select the expected station, parameter, time-series ID, and units, then parse `value` (a numeric string) and `time` (RFC 3339). The original lake datastream ID `2fb29bf2793b472f978d02bdc5ed4ea0` matches the modern USGS series; discharge series ID is `7dc20dc2b4894fa89ba1f06ff913aad0`. The newest matching observation is used; provisional data may be revised. These endpoints and response fields were verified with live requests on 2026-12-29. The [USGS schema](https://api.waterdata.usgs.gov/ogcapi/v1/collections/latest-continuous/schema?f=html) documents the fields.

Outside temperature uses OpenWeather current weather `/data/2.5/weather`, `units=imperial`, and `main.temp` (°F). USGS and OpenWeather use TLS certificate validation. Optional USGS API keys go in the `X-Api-Key` header ([key docs](https://api.waterdata.usgs.gov/docs/ogcapi/keys/)); the OpenWeather key is required for weather and never logged. The caches refresh water hourly and temperature every 15 minutes; polling continues if an API is unavailable, retaining the last valid values. The display publishes the readings in a cycle, with the original `waterglass`, `water_leaked`, and `temperaturecenter` icons. An optional retirement countdown uses the `clock` icon, based on local calendar days.

## Configuration

Set these environment variables in your local terminal, IDE run configuration, systemd service, or container configuration. No real credentials should be committed. `MQTT_URL` should refer to your existing MQTT broker. Your AWTRIX device must already be subscribed to its notification topic.

| Environment variable | Default | Description |
| --- | --- | --- |
| `OPENWEATHER_API_KEY` | required | Your current weather API key |
| `USGS_API_KEY` | unset | Optional; increases rate limit |
| `MQTT_URL` | `tcp://localhost:1883` | Broker URI; use `ssl://` for validated TLS |
| `MQTT_TOPIC` | `awtrix/notify` | AWTRIX topic |
| `MQTT_USERNAME` / `MQTT_PASSWORD` | unset | Set if broker requires MQTT authentication |
| `WEATHER_LAT` / `WEATHER_LON` | `37.903` / `-93.3170555555556` | Lake monitoring site location; override for exact preferred weather location |
| `WATER_REFRESH_SECONDS` | `3600` | Lake and discharge refresh interval |
| `WEATHER_REFRESH_SECONDS` | `900` | Temperature refresh interval |
| `DISPLAY_SECONDS` | `5` | Duration for each AWTRIX notification |
| `RETIREMENT_DATE` | unset | Optional countdown target `YYYY-MM-DD` |
| `DISPLAY_TIMEZONE` | `America/Chicago` | Local timezone for retirement countdown |

The publisher sends one JSON message for each screen with `text`, `icon`, and `duration`, QoS 1 and not retained. For example, `{"text":"838.02","icon":"waterglass","duration":5}`. MQTT without TLS should only be used on a trusted local network. The publisher never needs to send raw API responses to MQTT.

## Build and run

Prerequisites: GraalVM for JDK 25 with `native-image`, Maven 3.9+, GCC/build-essential and zlib development headers on Linux. Verify `java -version`, `native-image --version`, and `mvn -version` all use the intended GraalVM 25. Native images are architecture-specific; build on each matching Linux host, not by merely passing a target flag to the x86 toolchain.

```text
mvn clean package
java -jar target/awtrix-display-1.0.0-SNAPSHOT-all.jar --help
mvn -Pnative clean package
target/awtrix-display --help
target/awtrix-display --self-test
target/awtrix-display --check-usgs
```

Run `target/awtrix-display` with configuration set to continuously publish. Use `--once` for one publishing cycle. `--check-usgs` is read-only and needs no MQTT broker or weather key. The `Native Linux builds` GitHub Actions workflow compiles on separate native x86-64 and aarch64 runners, runs tests, and uploads each executable as an artifact; download the appropriate architecture. Make an extracted binary executable on Linux if the artifact ZIP lost executable permissions. Ubuntu 22.04 runners are used for wider glibc compatibility; the Pi must be running a 64-bit OS and compatible glibc. No shell script is needed to run the application.
