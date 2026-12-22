package tools.bench;

import core.agent.ActionCatalog;
import core.app.Action;
import core.app.Param;
import core.bench.Bench;
import core.bench.BenchExport;
import core.bench.BenchModel;
import core.bench.BenchResult;
import core.bench.BenchStore;
import core.bench.BenchTask;
import core.bench.BenchTasks;
import core.bench.BenchText;
import core.bench.Contestant;
import core.bench.TaskRun;
import core.commands.CommandHandler;
import core.external.ExternalApps;
import tools.ActionApp;
import tools.ai.AiConfig;
import tools.ai.AiPage;
import tools.ai.ChatEndpoint;
import tools.ai.ChatModel;

import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public final class BenchApp extends ActionApp {

    static final URI OLLAMA = URI.create("http://localhost:11434");
    static final int DEFAULT_RUNS = 3;
    static final int MAX_RUNS = 20;
    static final int MAX_MODELS = 8;
    static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(120);

    public BenchApp() {
        super("bench", "Bench", "Compare AI models on the same tasks: accuracy, speed, tokens and memory");
    }

    @Override
    protected String intro() {
        return "Compare AI models on the same tasks. Example: bench.run qwen3:8b llama3.1:8b --runs 3";
    }

    @Override
    public List<Action> actions() {
        return List.of(new Action("run",
                "Run the built-in tasks on one or more models and show accuracy, time, tokens/s and memory."
                        + " Models are names from ai.list or Ollama models such as qwen3:8b. Options: --runs N (default 3), --tasks agent",
                List.of(Param.rest("models", "Models, then optional --runs N and --tasks agent")),
                args -> run(Request.parse(args.require("models")), System.out)).changing(),
                new Action("list", "Saved bench runs, newest last, with each model's accuracy", List.of(),
                        args -> list(ExternalApps.defaultHome())),
                new Action("export",
                        "Write a saved bench run as CSV (runs, summary, tasks), JSON and Markdown. Default: the latest run, all formats, into ./bench-<id>",
                        List.of(new Param("options", "[run id or latest] [--to folder] [--format csv,json,md or all]", false, true)),
                        args -> export(Export.parse(args.get("options").orElse("")), ExternalApps.defaultHome(),
                                Path.of("").toAbsolutePath())).changing());
    }

    record Export(String id, String to, Set<BenchExport.Format> formats) {

        static Export parse(String line) {
            List<String> words = line.isBlank() ? List.of() : List.of(line.strip().split("\\s+"));
            String id = null;
            String to = null;
            Set<BenchExport.Format> formats = EnumSet.allOf(BenchExport.Format.class);
            for (int i = 0; i < words.size(); i++) {
                String word = words.get(i);
                if (word.equals("--to") || word.equals("--format")) {
                    if (i + 1 >= words.size()) throw new IllegalArgumentException(word + " needs a value");
                    String value = words.get(++i);
                    if (word.equals("--to")) to = value;
                    else formats = BenchExport.formats(value);
                } else if (word.startsWith("--")) {
                    throw new IllegalArgumentException("Unknown option " + word + ". Use --to folder or --format csv,json,md");
                } else if (id == null) {
                    id = word;
                } else {
                    throw new IllegalArgumentException("Give one run id, got '" + id + "' and '" + word + "'");
                }
            }
            return new Export(id, to, formats);
        }
    }

    static String export(Export request, Path home, Path workingDirectory) throws IOException {
        Path source = BenchStore.folder(home, request.id());
        BenchResult result = BenchStore.load(source);
        Path target = request.to() == null ? workingDirectory.resolve("bench-" + result.id()) : expand(request.to(), workingDirectory);
        List<Path> written = BenchExport.write(target, result, request.formats());
        StringBuilder text = new StringBuilder("Exported bench " + result.id() + " to " + target + ":");
        written.forEach(file -> text.append("\n  ").append(file.getFileName()));
        return text.toString();
    }

    static Path expand(String folder, Path workingDirectory) {
        if (folder.equals("~")) return Path.of(System.getProperty("user.home"));
        if (folder.startsWith("~/")) return Path.of(System.getProperty("user.home")).resolve(folder.substring(2));
        return workingDirectory.resolve(folder).normalize();
    }

    static String list(Path home) throws IOException {
        List<String> ids = BenchStore.ids(home);
        if (ids.isEmpty()) return "No saved bench runs yet. Start one with bench.run qwen3:8b";
        StringBuilder text = new StringBuilder("Saved bench runs (" + home.resolve(BenchStore.FOLDER) + "):");
        for (String id : ids) {
            text.append("\n  ").append(id).append("  ");
            try {
                BenchResult result = BenchStore.load(home.resolve(BenchStore.FOLDER).resolve(id));
                text.append(result.tasks()).append(" × ").append(result.runs()).append("  ");
                text.append(String.join(", ", result.models().stream().map(model -> model.failed() ? model.name() + " failed"
                        : model.name() + " " + BenchText.number("%.0f%%", model.stats().accuracy())).toList()));
            } catch (IOException | RuntimeException e) {
                text.append("unreadable: ").append(e.getMessage());
            }
        }
        return text.toString();
    }

    record Request(List<String> models, int runs, String tasks) {

        static Request parse(String line) {
            List<String> words = List.of(line.strip().split("\\s+"));
            Set<String> models = new LinkedHashSet<>();
            int runs = DEFAULT_RUNS;
            String tasks = BenchTasks.BUILT_IN;
            for (int i = 0; i < words.size(); i++) {
                String word = words.get(i);
                if (word.isEmpty()) continue;
                if (word.equals("--runs") || word.equals("--tasks")) {
                    if (i + 1 >= words.size()) throw new IllegalArgumentException(word + " needs a value");
                    String value = words.get(++i);
                    if (word.equals("--runs")) runs = runs(value);
                    else tasks = value.toLowerCase(Locale.ROOT);
                } else if (word.startsWith("--")) {
                    throw new IllegalArgumentException("Unknown option " + word + ". Use --runs N or --tasks agent");
                } else {
                    models.add(word);
                }
            }
            if (models.isEmpty()) throw new IllegalArgumentException("Name at least one model, e.g. bench.run qwen3:8b");
            if (models.size() > MAX_MODELS) throw new IllegalArgumentException("At most " + MAX_MODELS + " models at a time");
            if (!tasks.equals(BenchTasks.BUILT_IN)) {
                throw new IllegalArgumentException("Unknown task set '" + tasks + "'. For now there is only: " + BenchTasks.BUILT_IN);
            }
            return new Request(List.copyOf(models), runs, tasks);
        }

        private static int runs(String value) {
            try {
                int runs = Integer.parseInt(value);
                if (runs >= 1 && runs <= MAX_RUNS) return runs;
            } catch (NumberFormatException ignored) {
            }
            throw new IllegalArgumentException("--runs must be a number from 1 to " + MAX_RUNS + ", got '" + value + "'");
        }
    }

    static String run(Request request, PrintStream out) throws IOException {
        AiConfig config = new AiConfig(ExternalApps.defaultHome().resolve(AiConfig.FILE_NAME));
        List<Contestant> contestants = new ArrayList<>();
        for (String wanted : request.models()) contestants.add(contestant(config, wanted));
        List<BenchTask> tasks = BenchTasks.builtIn();
        out.println("Running " + tasks.size() + " tasks × " + request.runs() + " on " + contestants.size()
                + (contestants.size() == 1 ? " model" : " models") + ". Actions are stubbed, nothing real runs.");
        Bench bench = Bench.agent(ActionCatalog.of(CommandHandler.createRegistry()));
        BenchResult result = bench.run(contestants, request.tasks(), tasks, request.runs(), new Printer(out, System.console() != null));
        Path folder = BenchStore.save(ExternalApps.defaultHome(), result);
        return BenchText.summary(result) + "\n\nSaved to " + folder;
    }

    static Contestant contestant(AiConfig config, String wanted) throws IOException {
        Optional<AiConfig.Model> configured;
        try {
            String name = config.resolve(wanted);
            configured = config.read().find(name);
        } catch (IllegalArgumentException e) {
            if (!e.getMessage().startsWith("No AI model")) throw e;
            configured = Optional.empty();
        }
        if (configured.isPresent()) {
            AiConfig.Model model = configured.get();
            ChatModel chat = model.toChatModel();
            if (chat instanceof ChatEndpoint endpoint) return endpointContestant(model.name(), endpoint);
            return commandContestant(model.name(), model.describe(), chat);
        }
        if (!wanted.matches("[A-Za-z0-9][A-Za-z0-9._/:-]*")) {
            throw new IllegalArgumentException("'" + wanted + "' is neither a model from ai.list nor an Ollama model name");
        }
        return endpointContestant(wanted, new ChatEndpoint(wanted, OLLAMA, wanted, ANSWER_TIMEOUT));
    }

    static Contestant endpointContestant(String name, ChatEndpoint endpoint) {
        BenchModel model = (messages, schema) -> {
            ChatEndpoint.Answer answer = endpoint.answer(messages.stream()
                    .map(message -> new ChatEndpoint.Message(message.role(), message.content())).toList(), schema, false, ANSWER_TIMEOUT);
            return new BenchModel.Reply(answer.text(), answer.usage());
        };
        return new Contestant() {
            @Override public String name() { return name; }
            @Override public String describe() { return endpoint.model() + " at " + endpoint.endpoint(); }
            @Override public BenchModel model() { return model; }
            @Override public void warmUp() throws IOException { endpoint.warmUp(AiPage.warmUpMessages()); }
            @Override public Optional<Memory> memory() {
                return endpoint.memory().map(memory -> new Memory(memory.bytes(), memory.vramBytes()));
            }
            @Override public void unload() { endpoint.unload(); }
        };
    }

    static Contestant commandContestant(String name, String describe, ChatModel chat) {
        BenchModel model = BenchModel.of(AiPage.chatFor(chat));
        return new Contestant() {
            @Override public String name() { return name; }
            @Override public String describe() { return describe; }
            @Override public BenchModel model() { return model; }
        };
    }

    record Printer(PrintStream out, boolean live) implements Bench.Progress {

        @Override
        public void modelStarted(Contestant contestant, int total) {
            out.println(contestant.name() + " (" + contestant.describe() + "): " + total + " runs");
        }

        @Override
        public void taskDone(Contestant contestant, int done, int total, TaskRun run) {
            String line = "  " + BenchText.progress(contestant.name(), done, total, run);
            if (live) {
                out.print("\r\033[2K" + line);
                if (!run.passed() || done == total) out.println();
            } else {
                out.println(line);
            }
            out.flush();
        }

        @Override
        public void modelFinished(BenchResult.ModelResult result) {
            if (result.failed()) out.println("  " + result.name() + " failed: " + result.error());
        }
    }
}
