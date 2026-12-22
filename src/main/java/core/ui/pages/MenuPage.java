package core.ui.pages;

import core.AppVersion;
import core.commands.CommandHandler;
import tools.ai.AiPage;

import lombok.Getter;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import static core.commands.CommandHandler.HELP_COMMAND;
import static core.commands.SearchingManager.search;
import static core.ui.configs.AppearanceConfigs.*;
import static core.ui.configs.DisplayManager.displayError;
import static core.ui.configs.DisplayManager.displayLogo;
import static core.ui.configs.TextConfigs.*;
import static java.lang.System.getProperty;
import static java.lang.System.out;

public class MenuPage {

    @Getter
    private static String dateAndTimeOfProgramLaunching;

    public static void displayMenu() {
        loadConfig();
        displayHeader();
        loadExternalApps();

        while (true) {
            try {
                search();
            } catch (Exception ex) {
                displayError(ex);
            }
        }
    }

    private static void loadExternalApps() {
        Runtime.getRuntime().addShutdownHook(new Thread(CommandHandler.externalApps()::stopAllNow));
        for (String problem : CommandHandler.externalApps().reloadAll()) {
            message(problem, getRejectionColor(), getDefaultTextAlignment(), 0, out::print);
        }
    }

    public static void displayHeader() {
        insertControlChars('n',1);
        displayLogo(getDefaultTextAlignment() + 4,
                MainLogo.lines(contentWidth(), AppVersion.number()).toArray(String[]::new));
        insertControlChars('n',1);

        message("Hi, "
                        + capitalizeMessage(getProperty("user.name"))
                        + getColor(getLayoutColor()) + "!",
                getLayoutColor(),
                getDefaultTextAlignment(),
                getDefaultDelay(),
                out::print);

        getCurrentDate();

        insertControlChars('n',1);
        message("Enter [" + getColor(getMainColor())
                        + HELP_COMMAND + getColor(getLayoutColor()) + "] to see all commands. Tab completes them.",
                getLayoutColor(),
                getDefaultTextAlignment(),
                getDefaultDelay(),out::println);

        marginBorder(0,1);

        displayStart();
        marginBorder(1,1);
    }

    private static void displayStart() {
        String main = getColor(getMainColor());
        String layout = getColor(getLayoutColor());
        String dot = layout + "  ·  " + main;
        message("Try:  " + main + "qr.make github.com" + dot + "calc.convert 5 km mi" + dot + "time.now Asia/Tokyo",
                getLayoutColor(), getDefaultTextAlignment(), getDefaultDelay(), out::print);

        Optional<String> model = AiPage.modelInUse();
        String ai;
        if (model.isPresent()) {
            ai = main + model.get() + layout + " is ready. Just type a question, like " + main + "what is 15% of 80?";
        } else {
            ai = AiPage.installedTool()
                    .map(tool -> tool + " is installed. Connect it: " + main + "ai" + layout + " → " + main + "add")
                    .orElse("Connect a model to ask in plain words: " + main + "ai" + layout + " → " + main + "add");
        }
        message("AI:   " + ai, getLayoutColor(), getDefaultTextAlignment(), getDefaultDelay(), out::print);
    }

    private static void getCurrentDate(){
        LocalDateTime localTime = LocalDateTime.now();
        DayOfWeek dayOfWeek = localTime.getDayOfWeek();
        if (dateAndTimeOfProgramLaunching == null) {
            DateTimeFormatter myFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");
            dateAndTimeOfProgramLaunching = localTime.format(myFormatter).toLowerCase();
        }
        message("Current session started: "
                        + getColor(getMainColor()) + capitalizeMessage(String.valueOf(dayOfWeek))
                        + " " + getColor(getLayoutColor()) + dateAndTimeOfProgramLaunching
                        + getColor(getLayoutColor()) + ".",
                getLayoutColor(),
                getDefaultTextAlignment(),
                getDefaultDelay(),
                out::print);
    }
}