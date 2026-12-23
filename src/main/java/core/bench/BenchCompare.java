package core.bench;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class BenchCompare {

    public static final String LEGEND = "✓ better, ✗ worse, = no change";
    private static final String[] HEADER = {"Model", "Accuracy", "Median", "p95", "Tok/s", "Out/task"};

    private BenchCompare() {}

    public static String text(BenchResult before, BenchResult after) {
        StringBuilder text = new StringBuilder("Compare " + describe(before) + " → " + describe(after) + "\n");
        Set<String> common = commonTasks(before, after);
        if (!before.tasks().equals(after.tasks())) {
            text.append("Different task sets (").append(before.tasks()).append(" and ").append(after.tasks())
                    .append("): only tasks with the same id are compared, and they may not be the same tasks.\n");
        }
        if (common.isEmpty()) {
            return text.append("The runs have no tasks in common, nothing to compare.").toString();
        }
        int all = Math.max(tasksOf(before).size(), tasksOf(after).size());
        if (common.size() < all) text.append("Only the ").append(common.size()).append(" tasks found in both runs are compared.\n");

        List<String[]> rows = new ArrayList<>();
        rows.add(HEADER);
        List<String> changes = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        for (String name : modelNames(before, after)) {
            Optional<BenchResult.ModelResult> old = find(before, name);
            Optional<BenchResult.ModelResult> now = find(after, name);
            if (old.isEmpty() || now.isEmpty()) {
                BenchResult.ModelResult present = old.orElseGet(now::get);
                String where = old.isPresent() ? before.id() : after.id();
                notes.add(name + (present.failed() ? " did not run in " + where + ": " + present.error() : " is only in " + where));
                continue;
            }
            if (old.get().failed() || now.get().failed()) {
                notes.add(name + " did not run in " + (old.get().failed() ? before.id() : after.id())
                        + ": " + (old.get().failed() ? old.get().error() : now.get().error()));
                continue;
            }
            List<TaskRun> oldRuns = only(old.get().runs(), common);
            List<TaskRun> newRuns = only(now.get().runs(), common);
            BenchStats a = BenchStats.of(oldRuns);
            BenchStats b = BenchStats.of(newRuns);
            rows.add(new String[]{name,
                    change("%.0f%%", a.accuracy(), b.accuracy(), "%+.0f", Boolean.TRUE),
                    change("%.1f s", a.medianMillis() / 1000.0, b.medianMillis() / 1000.0, "%+.1f", Boolean.FALSE),
                    change("%.1f s", a.p95Millis() / 1000.0, b.p95Millis() / 1000.0, "%+.1f", Boolean.FALSE),
                    change("%.1f", a.tokensPerSecond(), b.tokensPerSecond(), "%+.1f", Boolean.TRUE),
                    change("%.0f", a.avgOutputTokens(), b.avgOutputTokens(), "%+.0f", null)});
            taskChanges(name, oldRuns, newRuns, changes);
        }
        if (rows.size() > 1) text.append('\n').append(table(rows)).append(LEGEND).append('\n');
        if (!changes.isEmpty()) text.append('\n').append(String.join("\n", changes)).append('\n');
        else if (rows.size() > 1) text.append("\nNo task changed its pass rate.\n");
        if (!notes.isEmpty()) text.append('\n').append(String.join("\n", notes)).append('\n');
        if (rows.size() > 1) text.append('\n').append(noise(common.size(), before.runs(), after.runs()));
        return text.toString().stripTrailing();
    }

    static String describe(BenchResult result) {
        return result.id() + " (" + result.tasks() + ", " + result.taskCount() + " tasks × " + result.runs() + ")";
    }

    static Set<String> tasksOf(BenchResult result) {
        Set<String> ids = new LinkedHashSet<>();
        result.models().forEach(model -> model.runs().forEach(run -> ids.add(run.taskId())));
        return ids;
    }

    static Set<String> commonTasks(BenchResult before, BenchResult after) {
        Set<String> common = tasksOf(before);
        common.retainAll(tasksOf(after));
        return common;
    }

    private static Set<String> modelNames(BenchResult before, BenchResult after) {
        Set<String> names = new LinkedHashSet<>();
        before.models().forEach(model -> names.add(model.name()));
        after.models().forEach(model -> names.add(model.name()));
        return names;
    }

    private static Optional<BenchResult.ModelResult> find(BenchResult result, String name) {
        return result.models().stream().filter(model -> model.name().equals(name)).findFirst();
    }

    private static List<TaskRun> only(List<TaskRun> runs, Set<String> tasks) {
        return runs.stream().filter(run -> tasks.contains(run.taskId())).toList();
    }

    static String change(String format, double before, double after, String deltaFormat, Boolean higherIsBetter) {
        String text = BenchText.number(format, before) + " → " + BenchText.number(format, after);
        if (Double.isNaN(before) || Double.isNaN(after)) return text;
        double delta = after - before;
        String shown = String.format(Locale.ROOT, deltaFormat, delta);
        if (shown.matches("[+-]0(\\.0)?")) return text + "  =";
        if (higherIsBetter == null) return text + "  " + shown;
        boolean better = higherIsBetter ? delta > 0 : delta < 0;
        return text + "  " + shown + (better ? " ✓" : " ✗");
    }

    static void taskChanges(String model, List<TaskRun> before, List<TaskRun> after, List<String> out) {
        Map<String, int[]> a = BenchText.passCounts(before);
        Map<String, int[]> b = BenchText.passCounts(after);
        List<String> better = new ArrayList<>();
        List<String> worse = new ArrayList<>();
        for (Map.Entry<String, int[]> entry : a.entrySet()) {
            int[] old = entry.getValue();
            int[] now = b.get(entry.getKey());
            if (now == null) continue;
            double oldRate = (double) old[0] / old[1];
            double newRate = (double) now[0] / now[1];
            if (oldRate == newRate) continue;
            String line = entry.getKey() + " " + old[0] + "/" + old[1] + " → " + now[0] + "/" + now[1];
            (newRate > oldRate ? better : worse).add(line);
        }
        if (!better.isEmpty()) out.add(model + " better on: " + String.join(", ", better));
        if (!worse.isEmpty()) out.add(model + " worse on: " + String.join(", ", worse));
    }

    static String noise(int tasks, int runsBefore, int runsAfter) {
        double before = 100.0 / (tasks * (double) runsBefore);
        double after = 100.0 / (tasks * (double) runsAfter);
        String worth = runsBefore == runsAfter
                ? BenchText.number("%.1f", before) + " points of accuracy"
                : BenchText.number("%.1f", before) + " points of accuracy in the older run and " + BenchText.number("%.1f", after) + " in the newer one";
        String advice = Math.min(runsBefore, runsAfter) < 3 ? " Use --runs 3 or more to tell real changes from chance." : "";
        return "With " + tasks + " tasks one run is worth " + worth + "; a change of a few runs can be chance." + advice;
    }

    private static String table(List<String[]> rows) {
        int[] widths = new int[HEADER.length];
        for (String[] row : rows) for (int i = 0; i < row.length; i++) widths[i] = Math.max(widths[i], row[i].length());
        StringBuilder text = new StringBuilder();
        for (String[] row : rows) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < row.length; i++) {
                String cell = row[i];
                line.append(i == row.length - 1 ? cell : cell + " ".repeat(widths[i] - cell.length() + 3));
            }
            text.append(line.toString().stripTrailing()).append('\n');
        }
        return text.toString();
    }
}
