package tools.weather;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.function.IntFunction;

import static core.ui.configs.ApiConfigs.getApiKey;
import static core.ui.configs.AppearanceConfigs.getWeatherSource;


public class WeatherService {

    static final String API_KEY_NAME = "OPEN_WEATHER_API_KEY";
    static final String OPEN_WEATHER = "OpenWeather";
    static final String WTTR = "wttr.in";
    private static final String BASE_URL = "https://api.openweathermap.org/data/2.5/weather?q=%s&units=metric&appid=%s";
    private static final String WTTR_URL = "https://wttr.in/%s?format=j1";
    private static final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private static final ObjectMapper mapper = new ObjectMapper();

    enum Source {
        AUTO("auto"), OPENWEATHER("openweather"), WTTR("wttr");

        final String word;

        Source(String word) {
            this.word = word;
        }

        static Optional<Source> of(String word) {
            String wanted = word == null ? "" : word.strip().toLowerCase(Locale.ROOT);
            return Arrays.stream(values()).filter(source -> source.word.equals(wanted)).findFirst();
        }

        static String words() {
            return String.join(", ", Arrays.stream(values()).map(source -> source.word).toList());
        }
    }

    private WeatherService() {}

    public static WeatherData fetch(String city) throws IOException {
        Optional<String> apiKey = getApiKey(API_KEY_NAME);
        Source source = chosen(Source.of(getWeatherSource()).orElse(Source.AUTO), apiKey.isPresent());
        String encodedCity = URLEncoder.encode(city, StandardCharsets.UTF_8);
        if (source == Source.WTTR) {
            return parseWttr(city, get(String.format(WTTR_URL, encodedCity), code -> wttrError(code, city)));
        }
        String key = apiKey.orElseThrow(() -> new IllegalStateException(API_KEY_NAME
                + " is not set. Add it in settings → api, or switch to wttr.in: weather.source wttr"));
        return parseWeather(city, get(String.format(BASE_URL, encodedCity, key), code -> weatherError(code, city)));
    }

    static Source chosen(Source setting, boolean hasKey) {
        if (setting != Source.AUTO) return setting;
        return hasKey ? Source.OPENWEATHER : Source.WTTR;
    }

    static String describeSource(Source setting, boolean hasKey) {
        Source used = chosen(setting, hasKey);
        String name = used == Source.WTTR ? WTTR : OPEN_WEATHER;
        if (setting == Source.AUTO) {
            return "auto: " + name + (hasKey ? ", because an OpenWeather key is set" : ", no key needed");
        }
        return name + (used == Source.OPENWEATHER && !hasKey ? ", but " + API_KEY_NAME + " is not set" : "");
    }

    static String currentSource() {
        return describeSource(Source.of(getWeatherSource()).orElse(Source.AUTO), getApiKey(API_KEY_NAME).isPresent());
    }

    static WeatherData parseWeather(String city, String json) throws IOException {
        JsonNode root = mapper.readTree(json);
        String name = root.path("name").asText("");
        String country = root.path("sys").path("country").asText("");
        return new WeatherData(
                city,
                required(root, "weather").get(0).get("description").asText(),
                required(root, "main").get("temp").asDouble(),
                required(root, "wind").get("speed").asDouble(),
                required(root, "main").get("humidity").asInt(),
                required(root, "main").get("pressure").asDouble(),
                place(name, country),
                OPEN_WEATHER);
    }

    static WeatherData parseWttr(String city, String json) throws IOException {
        JsonNode root = mapper.readTree(json);
        JsonNode now = required(root, "current_condition").get(0);
        if (now == null) throw new IOException("Unexpected response: empty 'current_condition'");
        JsonNode area = root.path("nearest_area").path(0);
        double windKmh = now.path("windspeedKmph").asDouble();
        return new WeatherData(
                city,
                now.path("weatherDesc").path(0).path("value").asText("").strip().toLowerCase(Locale.ROOT),
                now.path("temp_C").asDouble(),
                Math.round(windKmh / 3.6 * 10) / 10.0,
                now.path("humidity").asInt(),
                now.path("pressure").asDouble(),
                place(area.path("areaName").path(0).path("value").asText(""),
                        area.path("country").path(0).path("value").asText("")),
                WTTR);
    }

    private static String place(String name, String country) {
        String place = (name.strip() + (country.isBlank() ? "" : ", " + country.strip())).replaceFirst("^, ", "");
        return place.isBlank() ? null : place;
    }

    static String weatherError(int code, String city) {
        return switch (code) {
            case 401 -> "OpenWeather rejected " + API_KEY_NAME
                    + ". Replace it in settings → api. A new key can take a few hours to start working";
            case 404 -> "City '" + city + "' was not found";
            case 429 -> "OpenWeather request limit is reached. Try again later";
            default -> "Unable to fetch weather data. HTTP Code: " + code;
        };
    }

    static String wttrError(int code, String city) {
        return switch (code) {
            case 404, 500 -> "wttr.in could not find '" + city + "' (HTTP " + code + ")";
            case 429, 503 -> "wttr.in is busy (HTTP " + code + "). Try again later, or use OpenWeather: weather.source openweather";
            default -> "Unable to fetch weather data from wttr.in. HTTP Code: " + code;
        };
    }

    private static String get(String url, IntFunction<String> errorText) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .build();
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Weather request was interrupted", e);
        }
        if (response.statusCode() / 100 != 2) {
            throw new IOException(errorText.apply(response.statusCode()));
        }
        return response.body();
    }

    private static JsonNode required(JsonNode root, String field) throws IOException {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            throw new IOException("Unexpected response: missing '" + field + "'");
        }
        return node;
    }
}
