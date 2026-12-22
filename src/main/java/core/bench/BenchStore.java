package core.bench;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class BenchStore {

    public static final String FOLDER = "bench";
    public static final String RESULT_FILE = "result.json";
    static final int VERSION = 1;
    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private BenchStore() {}

    public static Path save(Path home, BenchResult result) throws IOException {
        Path folder = home.resolve(FOLDER).resolve(result.id());
        Files.createDirectories(folder);
        Files.writeString(folder.resolve(RESULT_FILE), json(result) + "\n", StandardCharsets.UTF_8);
        return folder;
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
