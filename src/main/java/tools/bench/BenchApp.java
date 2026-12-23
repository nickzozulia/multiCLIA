package tools.bench;

import core.agent.ActionCatalog;
import core.app.Action;
import core.app.Param;
import core.bench.Bench;
import core.bench.BenchCompare;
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
import core.ui.configs.AppearanceConfigs;

import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class BenchApp extends ActionApp {

    static final URI OLLAMA = URI.create("http://localhost:11434");
    static final int DEFAULT_RUNS = 3;
    static final int MAX_RUNS = 20;
    static final int MAX_MODELS = 8;
    static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(120);
    static final String DEFAULT_TASKS_FILE = "bench-tasks.json";
    static final String TASKS_COPY = "tasks.json";
    static final long MAX_TASKS_FILE = 5_000_000;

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
                        + " Models are names from ai.list or Ollama models such as qwen3:8b. Options: --runs N (default 3), --tasks agent or a tasks file from bench.init",
                List.of(Param.rest("models", "Models, then optional --runs N and --tasks agent|file.json")),
                args -> run(Request.parse(args.require("models")), System.out)).changing(),
                new Action("init", "Write a tasks file with examples to edit for bench.run --tasks. Default: ./bench-tasks.json",
                        List.of(Param.optional("file", "File to create")),
                        args -> init(args.get("file").orElse(DEFAULT_TASKS_FILE), Path.of("").toAbsolutePath())).changing(),
                new Action("list", "Saved bench runs, newest last, with each model's accuracy", List.of(),
                        args -> list(root())),
                new Action("compare",
                        "Compare two saved bench runs: accuracy, time and speed per model, and which tasks got better or worse."
                                + " No ids: the last two runs. One id: that run against the latest",
                        List.of(new Param("runs", "[older run id] [newer run id]", false, true)),
                        args -> compare(args.get("runs").orElse(""), root())),
                new Action("folder",
                        "Show or change the folder where bench.run saves its reports. Give a path such as ~/Documents/bench, or default for ~/.multiclia/bench",
                        List.of(Param.optional("folder", "New folder, or default")),
                        args -> folder(args.get("folder").orElse(null), Path.of("").toAbsolutePath())).changing(),
                new Action("export",
                        "Write a saved bench run as CSV (runs, summary, tasks), JSON, Markdown and an HTML report with charts. Default: the latest run, all formats, into ./bench-<id>",
                        List.of(new Param("options", "[run id or latest] [--to folder] [--format csv,json,md,html or all]", false, true)),
                        args -> export(Export.parse(args.get("options").orElse("")), root(),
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
                    throw new IllegalArgumentException("Unknown option " + word + ". Use --to folder or --format csv,json,md,html");
                } else if (id == null) {
                    id = word;
                } else {
                    throw new IllegalArgumentException("Give one run id, got '" + id + "' and '" + word + "'");
                }
            }
            return new Export(id, to, formats);
        }
    }

    static Path root() {
        return root(AppearanceConfigs.getBenchFolder(), ExternalApps.defaultHome());
    }

    static Path root(String chosen, Path home) {
        return chosen == null || chosen.isBlank() ? BenchStore.defaultRoot(home) : Path.of(chosen);
    }

    static String folder(String wanted, Path workingDirectory) throws IOException {
        Path before = root();
        if (wanted == null || wanted.isBlank()) {
            return "Bench reports are saved to " + before + (AppearanceConfigs.getBenchFolder() == null ? " (default)" : "")
                    + ". Change it with bench.folder ~/Documents/bench";
        }
        String chosen = choose(wanted, workingDirectory);
        AppearanceConfigs.setBenchFolder(chosen);
        Path after = root();
        String text = "Bench reports will be saved to " + after;
        if (!before.equals(after) && !BenchStore.ids(before).isEmpty()) {
            text += "\nEarlier runs stay in " + before + ". Move them there by hand if you want bench.list to show them";
        }
        return text;
    }

    static String choose(String wanted, Path workingDirectory) throws IOException {
        if (wanted.strip().equalsIgnoreCase("default")) return null;
        Path folder = expand(wanted.strip(), workingDirectory).toAbsolutePath().normalize();
        if (Files.exists(folder) && !Files.isDirectory(folder)) throw new IllegalArgumentException(folder + " is a file, not a folder");
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            throw new IOException("Cannot create " + folder + ": " + e.getMessage());
        }
        if (!Files.isWritable(folder)) throw new IllegalArgumentException("Cannot write to " + folder);
        return folder.toString();
    }

    static String compare(String line, Path root) throws IOException {
        List<String> words = line.isBlank() ? List.of() : List.of(line.strip().split("\\s+"));
        if (words.size() > 2) throw new IllegalArgumentException("Give at most two run ids, e.g. bench.compare 20261222-235403 latest");
        List<String> ids = BenchStore.ids(root);
        if (ids.size() < 2) {
            throw new IllegalArgumentException("Need two saved runs to compare, found " + ids.size() + ". Run bench.run again, e.g. after changing the model");
        }
        Path older = BenchStore.folder(root, words.isEmpty() ? ids.get(ids.size() - 2) : words.get(0));
        Path newer = BenchStore.folder(root, words.size() < 2 ? "latest" : words.get(1));
        if (older.equals(newer)) throw new IllegalArgumentException("That is the same run twice. Name another one: bench.list shows them");
        return BenchCompare.text(BenchStore.load(older), BenchStore.load(newer));
    }

    static String export(Export request, Path root, Path workingDirectory) throws IOException {
        Path source = BenchStore.folder(root, request.id());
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

    static String list(Path root) throws IOException {
        List<String> ids = BenchStore.ids(root);
        if (ids.isEmpty()) return "No saved bench runs in " + root + " yet. Start one with bench.run qwen3:8b";
        StringBuilder text = new StringBuilder("Saved bench runs (" + root + "):");
        for (String id : ids) {
            text.append("\n  ").append(id).append("  ");
            try {
                BenchResult result = BenchStore.load(root.resolve(id));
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
                    else tasks = value.equalsIgnoreCase(BenchTasks.BUILT_IN) ? BenchTasks.BUILT_IN : value;
                } else if (word.startsWith("--")) {
                    throw new IllegalArgumentException("Unknown option " + word + ". Use --runs N or --tasks agent|file.json");
                } else {
                    models.add(word);
                }
            }
            if (models.isEmpty()) throw new IllegalArgumentException("Name at least one model, e.g. bench.run qwen3:8b");
            if (models.size() > MAX_MODELS) throw new IllegalArgumentException("At most " + MAX_MODELS + " models at a time");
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
        ActionCatalog catalog = ActionCatalog.of(CommandHandler.createRegistry());
        TaskSet set = TaskSet.load(request.tasks(), Path.of("").toAbsolutePath(), catalog);
        List<BenchTask> tasks = set.tasks();
        out.println("Running " + set.name() + ": " + tasks.size() + " tasks × " + request.runs() + " on " + contestants.size()
                + (contestants.size() == 1 ? " model" : " models") + ". Actions are stubbed, nothing real runs.");
        Bench bench = Bench.agent(catalog);
        BenchResult result = bench.run(contestants, set.name(), tasks, request.runs(), new Printer(out, System.console() != null));
        Path folder = BenchStore.save(root(), result);
        if (set.json() != null) Files.writeString(folder.resolve(TASKS_COPY), set.json());
        return BenchText.summary(result) + "\n\nSaved to " + folder;
    }

    record TaskSet(String name, List<BenchTask> tasks, String json) {

        static TaskSet load(String wanted, Path workingDirectory, ActionCatalog catalog) throws IOException {
            if (wanted.equals(BenchTasks.BUILT_IN)) return new TaskSet(BenchTasks.BUILT_IN, BenchTasks.builtIn(), null);
            Path file = expand(wanted, workingDirectory);
            if (!Files.isRegularFile(file)) {
                throw new IllegalArgumentException("No tasks file " + file + ". Use --tasks agent, or create one with bench.init");
            }
            if (Files.size(file) > MAX_TASKS_FILE) throw new IllegalArgumentException(file + " is larger than 5 MB");
            String json = Files.readString(file);
            List<BenchTask> tasks;
            try {
                tasks = BenchTasks.parse(json);
            } catch (IOException e) {
                throw new IllegalArgumentException(file.getFileName() + ": " + e.getMessage());
            }
            String unknown = BenchTasks.unknownActions(tasks, catalog.names());
            if (unknown != null) throw new IllegalArgumentException(file.getFileName() + ": " + unknown);
            String base = file.getFileName().toString().replaceFirst("\\.json$", "");
            return new TaskSet(BenchTasks.name(json, base), tasks, json);
        }
    }

    static String init(String wanted, Path workingDirectory) throws IOException {
        Path file = expand(wanted.strip(), workingDirectory);
        if (Files.exists(file)) {
            throw new IllegalArgumentException(file + " already exists. Pick another name: bench.init my-tasks.json");
        }
        String template;
        try (var in = BenchApp.class.getResourceAsStream("/bench/template.json")) {
            if (in == null) throw new IllegalStateException("The tasks template is missing");
            template = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        Files.writeString(file, template);
        return "Wrote " + file + " with " + BenchTasks.parse(template).size() + " example tasks."
                + "\nEdit it, then run: bench.run qwen3:8b --tasks " + wanted.strip();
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
