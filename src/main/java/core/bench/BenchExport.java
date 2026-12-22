package core.bench;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class BenchExport {

    public enum Format {
        CSV("csv"), JSON("json"), MD("md"), HTML("html");

        public final String word;

        Format(String word) {
            this.word = word;
        }
    }

    public static final String RUNS = "runs.csv";
    public static final String SUMMARY = "summary.csv";
    public static final String TASKS = "tasks.csv";
    public static final String MARKDOWN = "report.md";
    public static final String HTML = "report.html";
    private static final java.time.format.DateTimeFormatter STARTED = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private BenchExport() {}

    public static List<Path> write(Path folder, BenchResult result, Set<Format> formats) throws IOException {
        Files.createDirectories(folder);
        List<Path> written = new ArrayList<>();
        if (formats.contains(Format.JSON)) written.add(write(folder.resolve(BenchStore.RESULT_FILE), BenchStore.json(result) + "\n"));
        if (formats.contains(Format.CSV)) {
            written.add(write(folder.resolve(RUNS), runs(result)));
            written.add(write(folder.resolve(SUMMARY), summary(result)));
            written.add(write(folder.resolve(TASKS), tasks(result)));
        }
        if (formats.contains(Format.MD)) written.add(write(folder.resolve(MARKDOWN), markdown(result)));
        if (formats.contains(Format.HTML)) written.add(write(folder.resolve(HTML), BenchHtml.render(result)));
        return written;
    }

    private static Path write(Path file, String text) throws IOException {
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }

    static String runs(BenchResult result) {
        StringBuilder csv = new StringBuilder();
        row(csv, "bench_id", "model", "task", "hard", "run", "passed", "millis", "model_calls",
                "prompt_tokens", "output_tokens", "generation_ms", "tokens_per_second", "problem");
        for (BenchResult.ModelResult model : result.models()) {
            for (TaskRun run : model.runs()) {
                row(csv, result.id(), model.name(), run.taskId(), String.valueOf(run.hard()), String.valueOf(run.run()),
                        String.valueOf(run.passed()), String.valueOf(run.millis()), String.valueOf(run.modelCalls()),
                        String.valueOf(run.usage().promptTokens()), String.valueOf(run.usage().outputTokens()),
                        String.valueOf(run.usage().generationNanos() / 1_000_000), number(run.usage().tokensPerSecond(), 2),
                        run.problem() == null ? "" : run.problem());
            }
        }
        return csv.toString();
    }

    static String summary(BenchResult result) {
        StringBuilder csv = new StringBuilder();
        row(csv, "bench_id", "model", "describe", "runs", "passed", "accuracy", "simple_passed", "simple_runs", "hard_passed",
                "hard_runs", "avg_ms", "median_ms", "p95_ms", "avg_model_calls", "avg_prompt_tokens", "avg_output_tokens",
                "tokens_per_second", "memory_gb", "vram_gb", "flaky", "always_failed", "error");
        for (BenchResult.ModelResult model : result.models()) {
            BenchStats stats = model.stats();
            row(csv, result.id(), model.name(), model.describe(), String.valueOf(stats.runs()), String.valueOf(stats.passed()),
                    number(stats.accuracy(), 1), String.valueOf(stats.simplePassed()), String.valueOf(stats.simpleRuns()),
                    String.valueOf(stats.hardPassed()), String.valueOf(stats.hardRuns()), number(stats.avgMillis(), 0),
                    String.valueOf(stats.medianMillis()), String.valueOf(stats.p95Millis()), number(stats.avgModelCalls(), 2),
                    number(stats.avgPromptTokens(), 0), number(stats.avgOutputTokens(), 0), number(stats.tokensPerSecond(), 2),
                    model.memory() == null ? "" : number(model.memory().bytes() / 1e9, 2),
                    model.memory() == null ? "" : number(model.memory().vramBytes() / 1e9, 2),
                    String.join(";", stats.flaky()), String.join(";", stats.alwaysFailed()), model.error() == null ? "" : model.error());
        }
        return csv.toString();
    }

    static String tasks(BenchResult result) {
        Map<String, Boolean> ids = taskIds(result);
        StringBuilder csv = new StringBuilder();
        List<String> header = new ArrayList<>(List.of("task", "hard"));
        result.models().forEach(model -> header.add(model.name()));
        row(csv, header.toArray(String[]::new));
        List<Map<String, int[]>> counts = result.models().stream().map(model -> BenchText.passCounts(model.runs())).toList();
        for (Map.Entry<String, Boolean> task : ids.entrySet()) {
            List<String> cells = new ArrayList<>(List.of(task.getKey(), String.valueOf(task.getValue())));
            for (Map<String, int[]> modelCounts : counts) {
                int[] count = modelCounts.get(task.getKey());
                cells.add(count == null || count[1] == 0 ? "" : number((double) count[0] / count[1], 3));
            }
            row(csv, cells.toArray(String[]::new));
        }
        return csv.toString();
    }

    static String markdown(BenchResult result) {
        StringBuilder md = new StringBuilder();
        md.append("# Bench ").append(result.id()).append("\n\n");
        md.append("Tasks: **").append(result.tasks()).append("**, ").append(result.taskCount()).append(" tasks × ")
                .append(result.runs()).append(result.runs() == 1 ? " run" : " runs").append(" · started ")
                .append(result.started().format(STARTED)).append("\n\n");
        md.append("| Model | Accuracy | Simple | Hard | Median | p95 | Tokens/s | Tokens in / out per task | Memory |\n");
        md.append("|---|---:|---:|---:|---:|---:|---:|---:|---:|\n");
        for (BenchResult.ModelResult model : result.models()) {
            if (model.failed()) {
                md.append("| ").append(cell(model.name())).append(" | failed: ").append(cell(model.error())).append(" ||||||||\n");
                continue;
            }
            BenchStats stats = model.stats();
            md.append("| ").append(cell(model.name())).append(" | ").append(BenchText.number("%.0f%%", stats.accuracy()))
                    .append(" | ").append(stats.simplePassed()).append('/').append(stats.simpleRuns())
                    .append(" | ").append(stats.hardPassed()).append('/').append(stats.hardRuns())
                    .append(" | ").append(BenchText.seconds(stats.medianMillis())).append(" | ").append(BenchText.seconds(stats.p95Millis()))
                    .append(" | ").append(BenchText.number("%.1f", stats.tokensPerSecond()))
                    .append(" | ").append(BenchText.number("%.0f", stats.avgPromptTokens())).append(" / ")
                    .append(BenchText.number("%.0f", stats.avgOutputTokens()))
                    .append(" | ").append(BenchText.memory(model.memory())).append(" |\n");
        }
        List<BenchResult.ModelResult> measured = result.models().stream().filter(model -> !model.failed()).toList();
        if (!measured.isEmpty()) {
            md.append("\n## Tasks\n\n| Task |");
            measured.forEach(model -> md.append(' ').append(cell(model.name())).append(" |"));
            md.append("\n|---|");
            measured.forEach(model -> md.append("---:|"));
            md.append('\n');
            List<Map<String, int[]>> counts = measured.stream().map(model -> BenchText.passCounts(model.runs())).toList();
            for (String id : taskIds(result).keySet()) {
                md.append("| ").append(cell(id)).append(" |");
                for (Map<String, int[]> modelCounts : counts) {
                    int[] count = modelCounts.get(id);
                    md.append(' ').append(count == null ? "–" : (count[0] == count[1] ? "✅ " : count[0] == 0 ? "❌ " : "⚠️ ")
                            + count[0] + "/" + count[1]).append(" |");
                }
                md.append('\n');
            }
            String unstable = BenchText.unstable(measured);
            if (!unstable.isEmpty()) {
                md.append("\n## Unstable and failing tasks\n\n");
                for (String line : unstable.strip().split("\n")) md.append("- ").append(line).append('\n');
            }
        }
        return md.toString();
    }

    private static Map<String, Boolean> taskIds(BenchResult result) {
        Map<String, Boolean> ids = new LinkedHashMap<>();
        for (BenchResult.ModelResult model : result.models()) {
            for (TaskRun run : model.runs()) ids.putIfAbsent(run.taskId(), run.hard());
        }
        return ids;
    }

    static void row(StringBuilder csv, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) csv.append(',');
            csv.append(quote(cells[i]));
        }
        csv.append("\r\n");
    }

    static String quote(String cell) {
        String value = cell == null ? "" : cell;
        boolean needs = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")
                || !value.equals(value.strip());
        return needs ? "\"" + value.replace("\"", "\"\"") + "\"" : value;
    }

    static String number(double value, int digits) {
        return Double.isNaN(value) ? "" : String.format(Locale.ROOT, "%." + digits + "f", value);
    }

    private static String cell(String text) {
        return text.replace("|", "\\|").replace("\n", " ");
    }

    public static Set<Format> formats(String word) {
        String wanted = word.strip().toLowerCase(Locale.ROOT);
        Set<Format> formats = new LinkedHashSet<>();
        for (String part : wanted.split(",")) {
            switch (part.strip()) {
                case "all" -> formats.addAll(List.of(Format.values()));
                case "csv" -> formats.add(Format.CSV);
                case "json" -> formats.add(Format.JSON);
                case "md", "markdown" -> formats.add(Format.MD);
                case "html" -> formats.add(Format.HTML);
                default -> throw new IllegalArgumentException("Unknown format '" + part.strip() + "'. Use csv, json, md, html or all");
            }
        }
        return formats;
    }
}
