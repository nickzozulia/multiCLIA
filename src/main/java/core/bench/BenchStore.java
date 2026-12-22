package core.bench;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import core.agent.Usage;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Stream;

public final class BenchStore {

    public static final String FOLDER = "bench";
    public static final String RESULT_FILE = "result.json";
    static final int VERSION = 1;
    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private BenchStore() {}

    public static Path defaultRoot(Path home) {
        return home.resolve(FOLDER);
    }

    public static Path save(Path root, BenchResult result) throws IOException {
        Path folder = root.resolve(result.id());
        BenchExport.write(folder, result, EnumSet.allOf(BenchExport.Format.class));
        return folder;
    }

    public static List<String> ids(Path root) throws IOException {
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> folders = Files.list(root)) {
            return folders.filter(folder -> Files.isRegularFile(folder.resolve(RESULT_FILE)))
                    .map(folder -> folder.getFileName().toString()).sorted().toList();
        }
    }

    public static Path folder(Path root, String id) throws IOException {
        List<String> ids = ids(root);
        if (ids.isEmpty()) throw new IllegalArgumentException("No saved bench runs yet. Start one with bench.run qwen3:8b");
        String wanted = id == null || id.isBlank() || id.equalsIgnoreCase("latest") ? ids.get(ids.size() - 1) : id.strip();
        if (!ids.contains(wanted)) {
            throw new IllegalArgumentException("No bench run '" + wanted + "'. Saved runs: " + String.join(", ", ids.subList(Math.max(0, ids.size() - 5), ids.size())));
        }
        return root.resolve(wanted);
    }

    public static BenchResult load(Path folder) throws IOException {
        JsonNode root;
        try {
            root = MAPPER.readTree(folder.resolve(RESULT_FILE).toFile());
        } catch (JsonProcessingException e) {
            throw new IOException(folder.resolve(RESULT_FILE) + " is not valid JSON: " + e.getOriginalMessage());
        }
        if (root.path("version").asInt() != VERSION) {
            throw new IOException(folder.resolve(RESULT_FILE) + " has version " + root.path("version").asText("?") + ", expected " + VERSION);
        }
        List<BenchResult.ModelResult> models = new ArrayList<>();
        for (JsonNode node : root.path("models")) {
            List<TaskRun> runs = new ArrayList<>();
            for (JsonNode item : node.path("taskRuns")) {
                runs.add(new TaskRun(item.path("task").asText(), item.path("hard").asBoolean(), item.path("run").asInt(),
                        item.hasNonNull("problem") ? item.path("problem").asText() : null, item.path("millis").asLong(),
                        item.path("modelCalls").asInt(), new Usage(item.path("promptTokens").asLong(), item.path("outputTokens").asLong(),
                        item.path("generationNanos").asLong(), item.path("totalNanos").asLong())));
            }
            JsonNode memory = node.path("memory");
            models.add(new BenchResult.ModelResult(node.path("name").asText(), node.path("describe").asText(), runs, BenchStats.of(runs),
                    memory.isObject() ? new Contestant.Memory(memory.path("bytes").asLong(), memory.path("vramBytes").asLong()) : null,
                    node.hasNonNull("error") ? node.path("error").asText() : null));
        }
        return new BenchResult(root.path("id").asText(), LocalDateTime.parse(root.path("started").asText()), root.path("tasks").asText(),
                root.path("taskCount").asInt(), root.path("runs").asInt(), root.path("runner").asText(), models);
    }

    static String json(BenchResult result) throws IOException {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("version", VERSION);
        root.put("id", result.id());
        root.put("started", result.started().toString());
        root.put("tasks", result.tasks());
        root.put("taskCount", result.taskCount());
        root.put("runs", result.runs());
        root.put("runner", result.runner());
        ArrayNode models = root.putArray("models");
        for (BenchResult.ModelResult model : result.models()) {
            ObjectNode node = models.addObject();
            node.put("name", model.name());
            node.put("describe", model.describe());
            if (model.error() != null) node.put("error", model.error());
            if (model.memory() != null) {
                node.putObject("memory").put("bytes", model.memory().bytes()).put("vramBytes", model.memory().vramBytes());
            }
            BenchStats stats = model.stats();
            ObjectNode summary = node.putObject("stats");
            summary.put("runs", stats.runs()).put("passed", stats.passed());
            number(summary, "accuracy", stats.accuracy());
            summary.put("simpleRuns", stats.simpleRuns()).put("simplePassed", stats.simplePassed())
                    .put("hardRuns", stats.hardRuns()).put("hardPassed", stats.hardPassed());
            number(summary, "avgMillis", stats.avgMillis());
            summary.put("medianMillis", stats.medianMillis()).put("p95Millis", stats.p95Millis());
            number(summary, "avgModelCalls", stats.avgModelCalls());
            number(summary, "avgPromptTokens", stats.avgPromptTokens());
            number(summary, "avgOutputTokens", stats.avgOutputTokens());
            number(summary, "tokensPerSecond", stats.tokensPerSecond());
            stats.flaky().forEach(summary.putArray("flaky")::add);
            stats.alwaysFailed().forEach(summary.putArray("alwaysFailed")::add);
            ArrayNode runs = node.putArray("taskRuns");
            for (TaskRun run : model.runs()) {
                ObjectNode item = runs.addObject();
                item.put("task", run.taskId()).put("hard", run.hard()).put("run", run.run()).put("passed", run.passed());
                if (run.problem() != null) item.put("problem", run.problem());
                item.put("millis", run.millis()).put("modelCalls", run.modelCalls())
                        .put("promptTokens", run.usage().promptTokens()).put("outputTokens", run.usage().outputTokens())
                        .put("generationNanos", run.usage().generationNanos()).put("totalNanos", run.usage().totalNanos());
            }
        }
        return MAPPER.writeValueAsString(root);
    }

    private static void number(ObjectNode node, String field, double value) {
        if (Double.isNaN(value)) node.putNull(field);
        else node.put(field, value);
    }
}
