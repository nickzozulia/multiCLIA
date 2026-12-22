package core.commands;

import core.app.App;
import core.app.AppRegistry;
import core.app.Command;
import core.external.ExternalApp;
import tools.ai.AiPage;
import core.ui.Navigation;
import core.ui.configs.DisplayManager;
import core.ui.input.Suggestion;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
        } else {
            Optional<String> meant = closestCommand(input, commandNames());
            if (hasAiModel()) {
                displayResult(actionRunner.run(ASK + " " + askText(input, meant)), actionRunner.outputOf(ASK));
            } else {
                displayUnknownCommand(input, meant.map(DisplayManager::didYouMean).orElse(aiHint()));
            }
        }
    }

    static String askText(String input, Optional<String> meant) {
        String text = input.strip();
        return meant.map(command -> text + "\n(MultiCLIA note: this is probably the command \"" + command
                + "\", mistyped or typed in another keyboard layout. Do not run any action. Reply done with: Did you mean "
                + command + "?)").orElse(text);
    }

    static Optional<String> closestCommand(String input, List<String> names) {
        String typed = input.strip().toLowerCase(Locale.ROOT);
        if (typed.isEmpty() || typed.endsWith("?") || typed.chars().anyMatch(Character::isWhitespace)) {
            return Optional.empty();
        }
        for (String variant : KeyboardLayouts.otherLatin(typed)) {
            Optional<String> exact = exact(variant, names);
            if (exact.isPresent()) return exact;
        }
        for (String variant : KeyboardLayouts.otherScript(typed)) {
            Optional<String> near = nearest(variant, names, variant.length() >= 4 ? 2 : 0);
            if (near.isPresent()) return near;
        }
        return nearest(typed, names, typed.length() >= 7 ? 2 : typed.length() >= 4 ? 1 : -1);
    }

    private static Optional<String> exact(String word, List<String> names) {
        return names.stream().filter(name -> name.equalsIgnoreCase(word)).findFirst();
    }

    private static Optional<String> nearest(String word, List<String> names, int allowed) {
        String best = null;
        int bestDistance = allowed + 1;
        for (String name : names) {
            int distance = distance(word, name.toLowerCase(Locale.ROOT));
            if (distance < bestDistance) {
                best = name;
                bestDistance = distance;
            }
        }
        return Optional.ofNullable(best);
    }

    static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }

    private static List<String> commandNames() {
        return menuSuggestions().stream().map(Suggestion::text).toList();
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
