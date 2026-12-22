package core.commands;

import core.app.App;
import core.app.AppRegistry;
import core.app.Command;
import core.external.ExternalApp;
import tools.ai.AiPage;
import core.ui.Navigation;
import core.ui.input.Suggestion;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static core.ui.configs.DisplayManager.*;

public class SearchingManager {
    private static final AppRegistry registry = CommandHandler.registry();
    private static final ActionRunner actionRunner = new ActionRunner(registry);
    private static final String ASK = "ai.ask";

    public static void search() throws Exception {
        execute(readInput());
    }

    public static String readInput() {
        displayPrompt();
        return readCommand(suggestions(registry.all())).trim();
    }

    public static void execute(String input) throws Exception {
        if (input.isBlank()) return;

        Optional<App> app = registry.find(input);
        if (app.isPresent()) {
            app.get().run();
        } else if (ActionRunner.isActionCall(input)) {
            Optional<Command> command = actionRunner.command(input);
            if (command.isEmpty()) {
                displayResult(actionRunner.run(input), actionRunner.outputOf(input));
            } else if (command.get().run()) {
                Navigation.get().back();
            }
        } else if (isPlainText(input) && hasAiModel()) {
            displayResult(actionRunner.run(ASK + " " + input.strip()), actionRunner.outputOf(ASK));
        } else {
            displayUnknownCommand(input);
            if (isPlainText(input)) displayAiHint();
        }
    }

    static boolean isPlainText(String input) {
        String text = input.strip();
        return text.endsWith("?") || text.chars().anyMatch(Character::isWhitespace);
    }

    private static boolean hasAiModel() {
        return registry.find("ai").filter(app -> app instanceof AiPage).map(app -> ((AiPage) app).hasModel()).orElse(false);
    }

    public static List<Suggestion> menuSuggestions() {
        return suggestions(registry.all());
    }

    static List<Suggestion> suggestions(List<App> apps) {
        List<Suggestion> suggestions = new ArrayList<>();
        for (App app : apps) {
            suggestions.add(new Suggestion(app.id(), AppEntries.summary(app.description()), false));
            if (app instanceof ExternalApp external && !external.isRunning()) continue;
            for (AppEntries.Entry entry : AppEntries.of(app)) {
                suggestions.add(new Suggestion(app.id() + "." + entry.name(), entry.description(),
                        entry.needsArguments()));
            }
        }
        return suggestions;
    }
}
