package tools.weather;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class WeatherServiceTest {

    private static String fixture(String path) throws IOException {
        try (InputStream in = WeatherServiceTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "missing test resource " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void parsesOpenWeatherResponse() throws IOException {
        WeatherData weather = WeatherService.parseWeather("Kyiv", fixture("/weather/openweather-kyiv.json"));

        assertEquals(new WeatherData("Kyiv", "overcast clouds", -1.5, 3.4, 86, 1018.0, "Kyiv, UA", "OpenWeather"), weather);
    }

    @Test
    void missingFieldIsReportedByName() {
        IOException e = assertThrows(IOException.class,
                () -> WeatherService.parseWeather("Kyiv", "{\"weather\":[{\"description\":\"rain\"}]}"));

        assertTrue(e.getMessage().contains("'main'"), e.getMessage());
    }

    @Test
    void httpErrorsExplainWhatToDo() {
        assertTrue(WeatherService.weatherError(401, "Kyiv").contains("OPEN_WEATHER_API_KEY"));
        assertTrue(WeatherService.weatherError(401, "Kyiv").contains("settings"));
        assertTrue(WeatherService.weatherError(404, "Kyivv").contains("'Kyivv'"));
        assertTrue(WeatherService.weatherError(429, "Kyiv").contains("limit"));
        assertTrue(WeatherService.weatherError(500, "Kyiv").contains("500"));
    }

    @Test
    void parsesWttrResponseInTheSameUnits() throws IOException {
        WeatherData weather = WeatherService.parseWttr("Prague", fixture("/weather/wttr-prague.json"));

        assertEquals(new WeatherData("Prague", "mist", 3.0, 5.0, 91, 1015.0, "Mala Strana, Czech Republic", "wttr.in"), weather);
    }

    @Test
    void wttrWithoutCurrentConditionIsReported() {
        IOException e = assertThrows(IOException.class, () -> WeatherService.parseWttr("Prague", "{}"));

        assertTrue(e.getMessage().contains("'current_condition'"), e.getMessage());
    }

    @Test
    void autoUsesOpenWeatherOnlyWithAKey() {
        assertEquals(WeatherService.Source.OPENWEATHER, WeatherService.chosen(WeatherService.Source.AUTO, true));
        assertEquals(WeatherService.Source.WTTR, WeatherService.chosen(WeatherService.Source.AUTO, false));
    }

    @Test
    void aChosenSourceIsKeptWhateverTheKey() {
        assertEquals(WeatherService.Source.WTTR, WeatherService.chosen(WeatherService.Source.WTTR, true));
        assertEquals(WeatherService.Source.OPENWEATHER, WeatherService.chosen(WeatherService.Source.OPENWEATHER, false));
    }

    @Test
    void sourceWordsAreForgiving() {
        assertEquals(java.util.Optional.of(WeatherService.Source.WTTR), WeatherService.Source.of(" WTTR "));
        assertEquals(java.util.Optional.empty(), WeatherService.Source.of("wttr.in"));
        assertEquals(java.util.Optional.empty(), WeatherService.Source.of(null));
    }

    @Test
    void theSourceLineSaysWhatIsUsedAndWhy() {
        assertEquals("auto: wttr.in, no key needed", WeatherService.describeSource(WeatherService.Source.AUTO, false));
        assertEquals("auto: OpenWeather, because an OpenWeather key is set", WeatherService.describeSource(WeatherService.Source.AUTO, true));
        assertEquals("OpenWeather, but OPEN_WEATHER_API_KEY is not set", WeatherService.describeSource(WeatherService.Source.OPENWEATHER, false));
        assertEquals("wttr.in", WeatherService.describeSource(WeatherService.Source.WTTR, true));
    }

    @Test
    void wttrErrorsExplainWhatToDo() {
        assertTrue(WeatherService.wttrError(500, "Nowhere").contains("'Nowhere'"));
        assertTrue(WeatherService.wttrError(503, "Kyiv").contains("weather.source openweather"));
    }
}
