package tools.weather;

import core.Page;
import core.app.Command;
import core.app.Action;
import core.app.Param;

import java.util.List;
import java.util.function.Consumer;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

import static core.ui.configs.DisplayManager.readLine;
import static core.CommandManager.*;
import static core.ui.configs.AppearanceConfigs.*;
import static core.ui.configs.DisplayManager.clearTerminal;
import static core.ui.configs.DisplayManager.displayLogo;
import static core.ui.configs.TextConfigs.*;
import static java.lang.System.out;

public class WeatherPage extends Page {

    public WeatherPage() {
        super("weather", "Weather", "Weather in any city");
    }

    @Override
    public List<Command> commands() {
        return List.of(
                Command.of("city", "Weather in a city", WeatherPage::askCityWeather),
                Command.of("source", "Choose where the weather comes from", WeatherPage::askSource));
    }

    private static void askSource() {
        insertControlChars('n', 1);
        out.print(alignment(getDefaultTextAlignment()) + getColor(getLayoutColor())
                + "Source (" + WeatherService.Source.words() + "): ");
        String word = readLine().trim();
        try {
            printLine(useSource(word), out::println);
        } catch (IllegalArgumentException e) {
            printError(e.getMessage());
        }
    }

    private static void askCityWeather() {
        insertControlChars('n', 1);
        out.print(alignment(getDefaultTextAlignment())
                + getColor(getLayoutColor()) + "Enter city name: ");

        String city = readLine().trim();
        if (!city.isEmpty()) {
            getWeather(city);
        } else {
            message("City name cannot be empty!",
                    getRejectionColor(),
                    getDefaultTextAlignment(),
                    getDefaultDelay(),
                    out::println);
        }
    }

    @Override
    public List<Action> actions() {
        return List.of(
                new Action(
                        "city",
                        "Current weather in a city",
                        List.of(Param.required("city", "City name")),
                        args -> describe(WeatherService.fetch(args.require("city")))),
                new Action(
                        "source",
                        "Choose where the weather comes from: auto (OpenWeather with a key, wttr.in without), openweather or wttr",
                        List.of(Param.required("source", WeatherService.Source.words())),
                        args -> useSource(args.require("source"))).changing());
    }

    static String useSource(String word) {
        WeatherService.Source source = WeatherService.Source.of(word).orElseThrow(() -> new IllegalArgumentException(
                "Unknown weather source '" + word + "'. Use one of: " + WeatherService.Source.words()));
        setWeatherSource(source.word);
        return "Weather source: " + WeatherService.currentSource();
    }

    static String describe(WeatherData weather) {
        return weather.city() + ": " + weather.description()
                + ", " + weather.temperature() + "°C"
                + ", wind " + weather.windSpeed() + " m/s"
                + ", humidity " + weather.humidity() + "%"
                + ", pressure " + weather.pressure() + " hPa"
                + " (" + (weather.place() == null ? "" : weather.place() + ", ") + "via " + weather.source() + ")";
    }

    private static final Path currentDirectory = Paths.get("").toAbsolutePath();

    private static final String[] WEATHER_ASCII_LOGO = {
            "╔═══════════════════════════════════════════════════════════════╗",
            "║                                                               ║",
            "║  ██╗    ██╗███████╗ █████╗ ████████╗██╗  ██╗███████╗██████╗   ║",
            "║  ██║    ██║██╔════╝██╔══██╗╚══██╔══╝██║  ██║██╔════╝██╔══██╗  ║",
            "║  ██║ █╗ ██║█████╗  ███████║   ██║   ███████║█████╗  ██████╔╝  ║",
            "║  ██║███╗██║██╔══╝  ██╔══██║   ██║   ██╔══██║██╔══╝  ██╔══██╗  ║",
            "║  ╚███╔███╔╝███████╗██║  ██║   ██║   ██║  ██║███████╗██║  ██║  ║",
            "║   ╚══╝╚══╝ ╚══════╝╚═╝  ╚═╝   ╚═╝   ╚═╝  ╚═╝╚══════╝╚═╝  ╚═╝  ║",
            "║                                                               ║",
            "╚═══════════════════════════════════════════════════════════════╝"
    };


    @Override
    protected void drawPage() {
        marginBorder(1, 2);
        clearTerminal();
        displayLogo(getDefaultTextAlignment(), WEATHER_ASCII_LOGO);
        insertControlChars('n', 1);
        printLine("Source: " + WeatherService.currentSource(), out::println);
        insertControlChars('n', 1);

        displayListOfCommands();
    }

    private static void getWeather(String city) {
        try {
            printWeather(WeatherService.fetch(city));
        } catch (IllegalStateException e) {
            printError(e.getMessage());
        } catch (IOException e) {
            insertControlChars('n', 1);
            printError("Error fetching weather data: " + e.getMessage());
        }
    }

    private static void printWeather(WeatherData weather) {
        insertControlChars('n', 1);
        printLine("🌤  Weather in " + weather.city() + ":", out::print);
        printLine("🌡  Temperature: " + weather.temperature() + "°C", out::print);
        printLine("💨  Wind Speed: " + weather.windSpeed() + " m/s", out::print);
        printLine("💧  Humidity: " + weather.humidity() + "%", out::print);
        printLine("🔽  Pressure: " + weather.pressure() + " hPa", out::print);
        printLine("📍  " + (weather.place() == null ? "" : weather.place() + " · ") + "via " + weather.source(), out::println);
    }

    private static void printLine(String text, Consumer<String> printMethod) {
        message(text, getLayoutColor(), getDefaultTextAlignment(), getDefaultDelay(), printMethod);
    }

    private static void printError(String text) {
        message(text, getRejectionColor(), getDefaultTextAlignment(), getDefaultDelay(), out::println);
    }
}