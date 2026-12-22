package tools.weather;

import org.junit.jupiter.api.Test;

import static core.ui.configs.AppearanceConfigs.getWeatherSource;
import static core.ui.configs.AppearanceConfigs.setWeatherSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeatherPageTest {

    @Test
    void describesWeatherInOneLine() {
        WeatherData weather = new WeatherData("Kyiv", "clear sky", 12.5, 3.4, 60, 1015.0, "Kyiv, UA", "OpenWeather");

        assertEquals("Kyiv: clear sky, 12.5°C, wind 3.4 m/s, humidity 60%, pressure 1015.0 hPa (Kyiv, UA, via OpenWeather)",
                WeatherPage.describe(weather));
    }

    @Test
    void describesWeatherWithoutAPlace() {
        WeatherData weather = new WeatherData("Kyiv", "clear sky", 12.5, 3.4, 60, 1015.0, null, "wttr.in");

        assertTrue(WeatherPage.describe(weather).endsWith("hPa (via wttr.in)"), WeatherPage.describe(weather));
    }

    @Test
    void useSourceSavesTheChoice() {
        String before = getWeatherSource();
        try {
            String reply = WeatherPage.useSource("WTTR");

            assertEquals("wttr", getWeatherSource());
            assertEquals("Weather source: wttr.in", reply);
        } finally {
            setWeatherSource(before);
        }
    }

    @Test
    void useSourceRefusesAnUnknownWord() {
        String before = getWeatherSource();

        Exception error = assertThrows(IllegalArgumentException.class, () -> WeatherPage.useSource("yandex"));

        assertTrue(error.getMessage().contains("auto, openweather, wttr"), error.getMessage());
        assertEquals(before, getWeatherSource());
    }
}
