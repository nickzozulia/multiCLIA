package core.bench;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

public final class BenchText {

    static final int BAR = 30;
    private static final String[] HEADER = {"Model", "Accuracy", "Simple", "Hard", "Median", "p95", "Tok/s", "In/task", "Out/task", "Memory"};

    private BenchText() {}

    public static String summary(BenchResult result) {
        StringBuilder text = new StringBuilder();
        text.append("Bench ").append(result.id()).append(" · ").append(result.tasks()).append(" · ")
                .append(result.taskCount()).append(" tasks × ").append(result.runs()).append(result.runs() == 1 ? " run" : " runs").append("\n\n");
        text.append(table(result.models()));
        List<BenchResult.ModelResult> measured = result.models().stream().filter(model -> !model.failed() && model.stats().runs() > 0).toList();
        if (!measured.isEmpty()) {
            text.append("\nAccuracy\n").append(bars(measured, model -> model.stats().accuracy(), 100, "%.0f%%"));
            if (measured.stream().anyMatch(model -> !Double.isNaN(model.stats().tokensPerSecond()))) {
                double fastest = measured.stream().mapToDouble(model -> zero(model.stats().tokensPerSecond())).max().orElse(0);
                text.append("\nSpeed, tokens/s\n").append(bars(measured, model -> model.stats().tokensPerSecond(), fastest, "%.1f"));
            }
            text.append("\nMedian time per task, s\n").append(bars(measured, model -> model.stats().medianMillis() / 1000.0,
                    measured.stream().mapToDouble(model -> model.stats().medianMillis() / 1000.0).max().orElse(0), "%.1f"));
            String unstable = unstable(measured);
            if (!unstable.isEmpty()) text.append('\n').append(unstable);
        }
        return text.toString().stripTrailing();
    }

    static String table(List<BenchResult.ModelResult> models) {
        List<String[]> rows = new ArrayList<>();
        rows.add(HEADER);
        for (BenchResult.ModelResult model : models) {
            if (model.failed()) {
                rows.add(new String[]{model.name(), "failed: " + model.error()});
                continue;
            }
            BenchStats stats = model.stats();
            rows.add(new String[]{model.name(), number("%.0f%%", stats.accuracy()),
                    stats.simplePassed() + "/" + stats.simpleRuns(), stats.hardPassed() + "/" + stats.hardRuns(),
                    seconds(stats.medianMillis()), seconds(stats.p95Millis()), number("%.1f", stats.tokensPerSecond()),
                    number("%.0f", stats.avgPromptTokens()), number("%.0f", stats.avgOutputTokens()), memory(model.memory())});
        }
        int[] widths = new int[HEADER.length];
        for (String[] row : rows) {
            if (row.length != HEADER.length) {
                widths[0] = Math.max(widths[0], row[0].length());
                continue;
            }
            for (int i = 0; i < row.length; i++) widths[i] = Math.max(widths[i], row[i].length());
        }
        StringBuilder text = new StringBuilder();
        for (String[] row : rows) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < row.length; i++) {
                line.append(i == row.length - 1 ? row[i] : pad(row[i], widths[i] + 2));
            }
            text.append(line.toString().stripTrailing()).append('\n');
        }
        return text.toString();
    }

    static String bars(List<BenchResult.ModelResult> models, ToDoubleFunction<BenchResult.ModelResult> value, double max, String format) {
        int width = models.stream().mapToInt(model -> model.name().length()).max().orElse(0) + 2;
        StringBuilder text = new StringBuilder();
        for (BenchResult.ModelResult model : models) {
            double number = value.applyAsDouble(model);
            int filled = Double.isNaN(number) || max <= 0 ? 0 : (int) Math.round(Math.min(number / max, 1.0) * BAR);
            text.append(pad(model.name(), width)).append("█".repeat(filled)).append("░".repeat(BAR - filled))
                    .append("  ").append(number(format, number)).append('\n');
        }
        return text.toString();
    }

    static String unstable(List<BenchResult.ModelResult> models) {
        StringBuilder text = new StringBuilder();
        for (BenchResult.ModelResult model : models) {
            Map<String, int[]> counts = passCounts(model.runs());
            List<String> flaky = new ArrayList<>();
            List<String> failed = new ArrayList<>();
            counts.forEach((id, count) -> {
                if (count[0] == 0) failed.add(id);
                else if (count[0] < count[1]) flaky.add(id + " " + count[0] + "/" + count[1]);
            });
            if (!flaky.isEmpty()) text.append(model.name()).append(" sometimes fails: ").append(String.join(", ", flaky)).append('\n');
            boolean once = counts.values().stream().allMatch(count -> count[1] == 1);
            if (!failed.isEmpty()) {
                text.append(model.name()).append(once ? " failed: " : " always fails: ").append(String.join(", ", failed)).append('\n');
            }
        }
        return text.toString();
    }

    static Map<String, int[]> passCounts(List<TaskRun> runs) {
        Map<String, int[]> counts = new LinkedHashMap<>();
        for (TaskRun run : runs) {
            int[] count = counts.computeIfAbsent(run.taskId(), id -> new int[2]);
            count[1]++;
            if (run.passed()) count[0]++;
        }
        return counts;
    }

    public static String progress(String model, int done, int total, TaskRun run) {
        return String.format(Locale.ROOT, "%s  [%d/%d] %s %s %s", model, done, total, run.passed() ? "✓" : "✗", run.taskId(), seconds(run.millis()));
    }

    static String memory(Contestant.Memory memory) {
        if (memory == null) return "–";
        return String.format(Locale.ROOT, "%.1f GB", memory.bytes() / 1e9);
    }

    static String seconds(long millis) {
        return String.format(Locale.ROOT, "%.1f s", millis / 1000.0);
    }

    public static String number(String format, double value) {
        return Double.isNaN(value) ? "–" : String.format(Locale.ROOT, format, value);
    }

    private static double zero(double value) {
        return Double.isNaN(value) ? 0 : value;
    }

    private static String pad(String text, int width) {
        return text.length() >= width ? text + " " : text + " ".repeat(width - text.length());
    }
}
