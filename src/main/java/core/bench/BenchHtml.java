package core.bench;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

public final class BenchHtml {

    static final int WIDTH = 760;
    static final int ROW = 34;
    static final int BAR = 16;
    static final int TOP = 8;
    static final int AXIS = 28;
    static final int VALUE_SPACE = 64;
    static final int HEAT_ROW = 22;
    static final int HEAT_COLUMN = 84;
    private static final DateTimeFormatter STARTED = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private BenchHtml() {}

    public static String render(BenchResult result) {
        List<BenchResult.ModelResult> measured = result.models().stream()
                .filter(model -> !model.failed() && model.stats().runs() > 0).toList();
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("<title>Bench ").append(escape(result.id())).append("</title>\n<style>\n").append(STYLE).append("</style>\n</head>\n");
        html.append("<body>\n<main class=\"viz-root\">\n");
        html.append("<header><h1>Bench ").append(escape(result.id())).append("</h1>\n<p class=\"sub\">")
                .append(escape(result.tasks())).append(" · ").append(result.taskCount()).append(" tasks × ").append(result.runs())
                .append(result.runs() == 1 ? " run" : " runs").append(" · started ").append(escape(result.started().format(STARTED)))
                .append(" · ").append(result.models().size()).append(result.models().size() == 1 ? " model" : " models")
                .append(". Actions are stubbed, so nothing real ran.</p>\n</header>\n");

        List<BenchResult.ModelResult> failed = result.models().stream().filter(BenchResult.ModelResult::failed).toList();
        if (!failed.isEmpty()) {
            html.append("<section class=\"card\"><h2>Models that did not run</h2><ul class=\"errors\">\n");
            for (BenchResult.ModelResult model : failed) {
                html.append("<li><strong>").append(escape(model.name())).append("</strong>: ").append(escape(model.error())).append("</li>\n");
            }
            html.append("</ul></section>\n");
        }

        if (!measured.isEmpty()) {
            card(html, "Accuracy", "Share of runs where the model took exactly the expected actions.",
                    bars(measured, model -> model.stats().accuracy(), 100, true, "%.0f%%", "Accuracy"));
            card(html, "Simple and hard tasks", "Accuracy on the simple tasks and on the hard (multi-step, Russian, conditional) ones.",
                    groupedBars(measured));
            if (measured.stream().anyMatch(model -> !Double.isNaN(model.stats().tokensPerSecond()))) {
                double fastest = measured.stream().mapToDouble(model -> zero(model.stats().tokensPerSecond())).max().orElse(0);
                card(html, "Generation speed", "Output tokens per second while generating, all runs together.",
                        bars(measured, model -> model.stats().tokensPerSecond(), fastest, false, "%.1f", "Tokens per second"));
            }
            card(html, "Time per task, seconds", "Each dot is one run. The tick marks the median; the right column gives median and p95.",
                    strip(measured));
            card(html, "Where models fail", "Share of failed runs per task. Darker means it failed more often; numbers show passed runs.",
                    heatmap(result, measured));
        }
        html.append("<section class=\"card\"><h2>Summary</h2>\n").append(summaryTable(result)).append("</section>\n");
        if (!measured.isEmpty()) {
            String failures = failureTable(measured);
            if (!failures.isEmpty()) html.append("<section class=\"card\"><h2>Failed runs</h2>\n").append(failures).append("</section>\n");
        }
        html.append("<div id=\"tip\" role=\"status\" hidden></div>\n</main>\n<script>\n").append(SCRIPT).append("</script>\n</body>\n</html>\n");
        return html.toString();
    }

    private static void card(StringBuilder html, String title, String subtitle, String body) {
        html.append("<section class=\"card\"><h2>").append(escape(title)).append("</h2><p class=\"sub\">").append(escape(subtitle))
                .append("</p>\n").append(body).append("</section>\n");
    }

    static String bars(List<BenchResult.ModelResult> models, ToDoubleFunction<BenchResult.ModelResult> value, double max,
                       boolean percent, String format, String measure) {
        int label = labelWidth(models.stream().map(BenchResult.ModelResult::name).toList());
        int plot = WIDTH - label - VALUE_SPACE;
        int height = TOP + models.size() * ROW + AXIS;
        StringBuilder svg = svgStart(height, measure + " by model");
        double step = percent ? 25 : step(max);
        max = percent ? 100 : axisMax(max, step);
        axis(svg, label, plot, TOP, models.size() * ROW, max, step, percent);
        for (int i = 0; i < models.size(); i++) {
            BenchResult.ModelResult model = models.get(i);
            double number = value.applyAsDouble(model);
            int y = TOP + i * ROW;
            svg.append(text(label - 10, y + ROW / 2.0 + 4, "end", "label", model.name()));
            if (Double.isNaN(number)) {
                svg.append(text(label + 4, y + ROW / 2.0 + 4, "start", "muted", "no data"));
                continue;
            }
            double length = max <= 0 ? 0 : Math.min(number / max, 1.0) * plot;
            String tip = model.name() + ": " + BenchText.number(format, number) + " " + measure.toLowerCase(Locale.ROOT);
            svg.append(bar(label, y + (ROW - BAR) / 2.0, length, BAR, "s1", tip));
            svg.append(text(label + length + 6, y + ROW / 2.0 + 4, "start", "value", BenchText.number(format, number)));
        }
        return svg.append("</svg>\n").toString();
    }

    static String groupedBars(List<BenchResult.ModelResult> models) {
        int label = labelWidth(models.stream().map(BenchResult.ModelResult::name).toList());
        int plot = WIDTH - label - VALUE_SPACE;
        int group = 2 * 14 + 2 + 14;
        int height = TOP + models.size() * group + AXIS;
        StringBuilder svg = new StringBuilder("<div class=\"legend\"><span><i class=\"s1\"></i>Simple</span><span><i class=\"s2\"></i>Hard</span></div>\n");
        svg.append(svgStart(height, "Accuracy on simple and hard tasks by model"));
        axis(svg, label, plot, TOP, models.size() * group, 100, 25, true);
        for (int i = 0; i < models.size(); i++) {
            BenchResult.ModelResult model = models.get(i);
            BenchStats stats = model.stats();
            int y = TOP + i * group + 7;
            svg.append(text(label - 10, y + 15, "end", "label", model.name()));
            double[] values = {share(stats.simplePassed(), stats.simpleRuns()), share(stats.hardPassed(), stats.hardRuns())};
            String[] names = {"simple", "hard"};
            String[] counts = {stats.simplePassed() + "/" + stats.simpleRuns(), stats.hardPassed() + "/" + stats.hardRuns()};
            for (int j = 0; j < 2; j++) {
                double top = y + j * 16;
                if (Double.isNaN(values[j])) {
                    svg.append(text(label + 4, top + 11, "start", "muted", "no " + names[j] + " tasks"));
                    continue;
                }
                double length = values[j] / 100 * plot;
                svg.append(bar(label, top, length, 14, "s" + (j + 1),
                        model.name() + ", " + names[j] + ": " + BenchText.number("%.0f%%", values[j]) + " (" + counts[j] + ")"));
                svg.append(text(label + length + 6, top + 11, "start", "value", BenchText.number("%.0f%%", values[j])));
            }
        }
        return svg.append("</svg>\n").toString();
    }

    static String strip(List<BenchResult.ModelResult> models) {
        int label = labelWidth(models.stream().map(BenchResult.ModelResult::name).toList());
        int right = 150;
        int plot = WIDTH - label - right;
        long slowest = models.stream().flatMap(model -> model.runs().stream()).mapToLong(TaskRun::millis).max().orElse(0);
        double step = step(slowest / 1000.0);
        double max = axisMax(slowest / 1000.0, step);
        int height = TOP + models.size() * ROW + AXIS;
        StringBuilder svg = svgStart(height, "Time per task run by model, in seconds");
        axis(svg, label, plot, TOP, models.size() * ROW, max, step, false);
        for (int i = 0; i < models.size(); i++) {
            BenchResult.ModelResult model = models.get(i);
            double middle = TOP + i * ROW + ROW / 2.0;
            svg.append(text(label - 10, middle + 4, "end", "label", model.name()));
            List<TaskRun> runs = model.runs();
            for (int j = 0; j < runs.size(); j++) {
                TaskRun run = runs.get(j);
                double x = label + (max <= 0 ? 0 : Math.min(run.millis() / 1000.0 / max, 1.0) * plot);
                double y = middle + jitter(j);
                String tip = model.name() + " · " + run.taskId() + " run " + run.run() + ": " + BenchText.seconds(run.millis())
                        + (run.passed() ? ", passed" : ", failed");
                svg.append(String.format(Locale.ROOT,
                        "<g class=\"hit\" tabindex=\"0\" data-tip=\"%s\"><circle cx=\"%.1f\" cy=\"%.1f\" r=\"10\" class=\"target\"/>"
                                + "<circle cx=\"%.1f\" cy=\"%.1f\" r=\"4\" class=\"dot%s\"/></g>\n",
                        escape(tip), x, y, x, y, run.passed() ? "" : " failed"));
            }
            double median = label + (max <= 0 ? 0 : Math.min(model.stats().medianMillis() / 1000.0 / max, 1.0) * plot);
            svg.append(String.format(Locale.ROOT, "<line x1=\"%.1f\" x2=\"%.1f\" y1=\"%.1f\" y2=\"%.1f\" class=\"median\"/>\n",
                    median, median, middle - 13, middle + 13));
            svg.append(text(WIDTH - 4, middle + 4, "end", "value", "median " + BenchText.seconds(model.stats().medianMillis())
                    + " · p95 " + BenchText.seconds(model.stats().p95Millis())));
        }
        String legend = "<div class=\"legend\"><span><i class=\"dotkey\"></i>Passed run</span><span><i class=\"dotkey failed\"></i>Failed run</span>"
                + "<span><i class=\"tickkey\"></i>Median</span></div>\n";
        return legend + svg.append("</svg>\n");
    }

    static String heatmap(BenchResult result, List<BenchResult.ModelResult> models) {
        Map<String, Boolean> tasks = new LinkedHashMap<>();
        models.forEach(model -> model.runs().forEach(run -> tasks.putIfAbsent(run.taskId(), run.hard())));
        List<Map<String, int[]>> counts = models.stream().map(model -> BenchText.passCounts(model.runs())).toList();
        int label = Math.min(260, Math.max(120, tasks.keySet().stream().mapToInt(String::length).max().orElse(0) * 7 + 16));
        int head = 30;
        int width = label + models.size() * HEAT_COLUMN;
        int height = head + tasks.size() * HEAT_ROW + 4;
        StringBuilder svg = new StringBuilder("<div class=\"legend scale\">");
        String[] names = {"all passed", "failed up to 1/3", "failed up to 2/3", "failed more", "always failed"};
        for (int bin = 0; bin < names.length; bin++) {
            svg.append("<span><i class=\"h").append(bin).append("\"></i>").append(names[bin]).append("</span>");
        }
        svg.append("</div>\n<div class=\"scroll\">");
        svg.append(String.format(Locale.ROOT, "<svg viewBox=\"0 0 %d %d\" width=\"%d\" role=\"img\" aria-label=\"%s\">\n", width, height, width,
                escape("Failed runs per task and model; the task table below has every value")));
        for (int m = 0; m < models.size(); m++) {
            svg.append(text(label + m * HEAT_COLUMN + HEAT_COLUMN / 2.0, head - 10, "middle", "label", shorten(models.get(m).name(), 11)));
        }
        int row = 0;
        for (Map.Entry<String, Boolean> task : tasks.entrySet()) {
            double y = head + row * HEAT_ROW;
            svg.append(text(label - 10, y + HEAT_ROW / 2.0 + 4, "end", task.getValue() ? "label hard" : "label", task.getKey()));
            for (int m = 0; m < models.size(); m++) {
                int[] count = counts.get(m).get(task.getKey());
                double x = label + m * HEAT_COLUMN;
                if (count == null || count[1] == 0) continue;
                int bin = bin(count[0], count[1]);
                String tip = models.get(m).name() + " · " + task.getKey() + ": passed " + count[0] + " of " + count[1];
                svg.append(String.format(Locale.ROOT,
                        "<g class=\"hit\" tabindex=\"0\" data-tip=\"%s\"><rect x=\"%.1f\" y=\"%.1f\" width=\"%d\" height=\"%d\" rx=\"3\" class=\"h%d\"/>",
                        escape(tip), x + 1, y + 1, HEAT_COLUMN - 2, HEAT_ROW - 2, bin));
                if (count[0] < count[1]) {
                    svg.append(text(x + HEAT_COLUMN / 2.0, y + HEAT_ROW / 2.0 + 4, "middle", "ink" + bin, count[0] + "/" + count[1]));
                }
                svg.append("</g>\n");
            }
            row++;
        }
        svg.append("</svg></div>\n<p class=\"note\">Hard tasks are in <em>italics</em>.</p>\n");
        return svg.toString();
    }

    static int bin(int passed, int runs) {
        if (runs <= 0 || passed >= runs) return 0;
        if (passed == 0) return 4;
        double failed = (double) (runs - passed) / runs;
        if (failed <= 1.0 / 3 + 1e-9) return 1;
        if (failed <= 2.0 / 3 + 1e-9) return 2;
        return 3;
    }

    static String summaryTable(BenchResult result) {
        StringBuilder table = new StringBuilder("<div class=\"scroll\"><table>\n<thead><tr><th>Model</th><th>Accuracy</th><th>Simple</th><th>Hard</th>"
                + "<th>Median</th><th>p95</th><th>Mean</th><th>Tokens/s</th><th>Tokens in / task</th><th>Tokens out / task</th>"
                + "<th>Model calls / task</th><th>Memory</th><th>Endpoint</th></tr></thead>\n<tbody>\n");
        for (BenchResult.ModelResult model : result.models()) {
            table.append("<tr><th scope=\"row\">").append(escape(model.name())).append("</th>");
            if (model.failed()) {
                table.append("<td colspan=\"11\">did not run: ").append(escape(model.error())).append("</td>");
            } else {
                BenchStats stats = model.stats();
                cells(table, BenchText.number("%.0f%%", stats.accuracy()), stats.simplePassed() + "/" + stats.simpleRuns(),
                        stats.hardPassed() + "/" + stats.hardRuns(), BenchText.seconds(stats.medianMillis()), BenchText.seconds(stats.p95Millis()),
                        BenchText.number("%.1f s", stats.avgMillis() / 1000.0), BenchText.number("%.1f", stats.tokensPerSecond()),
                        BenchText.number("%.0f", stats.avgPromptTokens()), BenchText.number("%.0f", stats.avgOutputTokens()),
                        BenchText.number("%.1f", stats.avgModelCalls()), BenchText.memory(model.memory()));
            }
            table.append("<td class=\"text\">").append(escape(model.describe())).append("</td></tr>\n");
        }
        table.append("</tbody></table></div>\n");
        return table.toString();
    }

    static String failureTable(List<BenchResult.ModelResult> models) {
        StringBuilder table = new StringBuilder();
        for (BenchResult.ModelResult model : models) {
            for (TaskRun run : model.runs()) {
                if (run.passed()) continue;
                table.append("<tr><td>").append(escape(model.name())).append("</td><td>").append(escape(run.taskId())).append("</td><td>")
                        .append(run.run()).append("</td><td class=\"text\">").append(escape(shorten(run.problem().replace('\n', ' '), 220)))
                        .append("</td></tr>\n");
            }
        }
        if (table.isEmpty()) return "";
        return "<div class=\"scroll\"><table>\n<thead><tr><th>Model</th><th>Task</th><th>Run</th><th>What went wrong</th></tr></thead>\n<tbody>\n"
                + table + "</tbody></table></div>\n";
    }

    private static void cells(StringBuilder table, String... values) {
        for (String value : values) table.append("<td>").append(escape(value)).append("</td>");
    }

    private static StringBuilder svgStart(int height, String label) {
        return new StringBuilder(String.format(Locale.ROOT,
                "<svg viewBox=\"0 0 %d %d\" role=\"img\" aria-label=\"%s\">\n", WIDTH, height, escape(label + "; the summary table has every value")));
    }

    private static void axis(StringBuilder svg, int left, int plot, int top, int height, double max, double step, boolean percent) {
        int steps = (int) Math.round(max / step);
        for (int i = 0; i <= steps; i++) {
            double value = step * i;
            double x = left + plot * (double) i / steps;
            svg.append(String.format(Locale.ROOT, "<line x1=\"%.1f\" x2=\"%.1f\" y1=\"%d\" y2=\"%d\" class=\"%s\"/>\n",
                    x, x, top, top + height, i == 0 ? "baseline" : "grid"));
            String tick = percent ? String.format(Locale.ROOT, "%.0f%%", value)
                    : value == Math.rint(value) ? String.format(Locale.ROOT, "%.0f", value) : String.format(Locale.ROOT, "%.1f", value);
            svg.append(text(x, top + height + 16, "middle", "tick", tick));
        }
    }

    static String bar(double x, double y, double length, double thickness, String series, String tip) {
        String shape;
        if (length < 0.5) {
            shape = String.format(Locale.ROOT, "<rect x=\"%.1f\" y=\"%.1f\" width=\"1\" height=\"%.1f\" class=\"%s\"/>", x, y, thickness, series);
        } else {
            double r = Math.min(4, length);
            shape = String.format(Locale.ROOT, "<path d=\"M%.1f %.1fH%.1fQ%.1f %.1f %.1f %.1fV%.1fQ%.1f %.1f %.1f %.1fH%.1fZ\" class=\"%s\"/>",
                    x, y, x + length - r, x + length, y, x + length, y + r, y + thickness - r, x + length, y + thickness,
                    x + length - r, y + thickness, x, series);
        }
        return String.format(Locale.ROOT, "<g class=\"hit\" tabindex=\"0\" data-tip=\"%s\"><rect x=\"%.1f\" y=\"%.1f\" width=\"%.1f\" height=\"%.1f\" class=\"target\"/>%s</g>\n",
                escape(tip), x, y - 5, Math.max(length, 24), thickness + 10, shape);
    }

    private static String text(double x, double y, String anchor, String kind, String value) {
        return String.format(Locale.ROOT, "<text x=\"%.1f\" y=\"%.1f\" text-anchor=\"%s\" class=\"%s\">%s</text>\n", x, y, anchor, kind, escape(value));
    }

    static double step(double max) {
        if (max <= 0 || Double.isNaN(max)) return 1;
        double rough = max / 4;
        double magnitude = Math.pow(10, Math.floor(Math.log10(rough)));
        for (double step : new double[]{1, 2, 5, 10}) {
            if (step * magnitude >= rough) return step * magnitude;
        }
        return 10 * magnitude;
    }

    static double axisMax(double max, double step) {
        if (max <= 0 || Double.isNaN(max)) return step;
        return Math.ceil(max / step - 1e-9) * step;
    }

    static double jitter(int index) {
        int[] offsets = {0, -6, 6, -3, 3, -8, 8, -1, 1, -5, 5};
        return offsets[Math.floorMod(index * 7, offsets.length)];
    }

    private static int labelWidth(List<String> names) {
        return Math.min(220, Math.max(90, names.stream().mapToInt(String::length).max().orElse(0) * 8 + 20));
    }

    private static double share(int passed, int runs) {
        return runs == 0 ? Double.NaN : 100.0 * passed / runs;
    }

    private static double zero(double value) {
        return Double.isNaN(value) ? 0 : value;
    }

    private static String shorten(String text, int length) {
        return text.length() <= length ? text : text.substring(0, length - 1) + "…";
    }

    static String escape(String text) {
        if (text == null) return "";
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static final String STYLE = """
            .viz-root {
              color-scheme: light;
              --plane: #f9f9f9; --surface: #ffffff; --ink: #191919; --ink-2: #666666;
              --grid: #e7e7e7; --axis: #c2c2c2; --border: rgba(11,11,11,0.10);
              --s1: #257de0; --s2: #f47230; --fail: #191919;
              --h0: #f2f2f2; --h1: #b6d5f8; --h2: #6aabf1; --h3: #2370cd; --h4: #0e3d7e;
              --i0: #666666; --i1: #0b0b0b; --i2: #0b0b0b; --i3: #ffffff; --i4: #ffffff;
            }
            @media (prefers-color-scheme: dark) {
              .viz-root {
                color-scheme: dark;
                --plane: #0b0b0b; --surface: #191919; --ink: #efefef; --ink-2: #9c9c9c;
                --grid: #303030; --axis: #474747; --border: rgba(255,255,255,0.10);
                --s1: #338ced; --s2: #e76624; --fail: #efefef;
                --h0: #262626; --h1: #1b64be; --h2: #519ced; --h3: #84b9f3; --h4: #cce3fd;
                --i0: #9c9c9c; --i1: #ffffff; --i2: #0b0b0b; --i3: #0b0b0b; --i4: #0b0b0b;
              }
            }
            html, body { margin: 0; background: #f9f9f9; }
            @media (prefers-color-scheme: dark) { html, body { background: #0b0b0b; } }
            .viz-root { background: var(--plane); color: var(--ink); font: 14px/1.45 system-ui, -apple-system, "Segoe UI", sans-serif;
              max-width: 860px; margin: 0 auto; padding: 24px 16px 48px; }
            h1 { font-size: 22px; font-weight: 600; margin: 0 0 4px; }
            h2 { font-size: 16px; font-weight: 600; margin: 0 0 2px; }
            .sub, .note { color: var(--ink-2); margin: 0 0 12px; }
            .note { margin: 8px 0 0; font-size: 12px; }
            .card { background: var(--surface); border: 1px solid var(--border); border-radius: 10px; padding: 16px 18px; margin: 16px 0; }
            svg { display: block; width: 100%; height: auto; overflow: visible; }
            .scroll { overflow-x: auto; }
            .scroll svg { width: auto; max-width: none; }
            text { font: 12px system-ui, -apple-system, "Segoe UI", sans-serif; fill: var(--ink); }
            text.tick { fill: var(--ink-2); font-variant-numeric: tabular-nums; font-size: 11px; }
            text.muted { fill: var(--ink-2); }
            text.value { fill: var(--ink); font-variant-numeric: tabular-nums; }
            text.hard { font-style: italic; }
            text.ink0 { fill: var(--i0); } text.ink1 { fill: var(--i1); } text.ink2 { fill: var(--i2); }
            text.ink3 { fill: var(--i3); } text.ink4 { fill: var(--i4); }
            line.grid { stroke: var(--grid); stroke-width: 1; }
            line.baseline { stroke: var(--axis); stroke-width: 1; }
            line.median { stroke: var(--ink); stroke-width: 2; stroke-linecap: round; }
            .s1 { fill: var(--s1); } .s2 { fill: var(--s2); }
            .h0 { fill: var(--h0); } .h1 { fill: var(--h1); } .h2 { fill: var(--h2); } .h3 { fill: var(--h3); } .h4 { fill: var(--h4); }
            circle.dot { fill: var(--s1); stroke: var(--surface); stroke-width: 2; }
            circle.dot.failed { fill: var(--surface); stroke: var(--fail); stroke-width: 1.5; }
            .target { fill: transparent; }
            .hit { outline: none; cursor: default; }
            .hit:focus-visible .target, .hit:hover .target { fill: var(--grid); fill-opacity: 0.5; }
            .legend { display: flex; flex-wrap: wrap; gap: 6px 16px; color: var(--ink-2); font-size: 12px; margin: 0 0 8px; }
            .legend span { display: inline-flex; align-items: center; gap: 6px; }
            .legend i { display: inline-block; width: 12px; height: 12px; border-radius: 3px; }
            .legend i.s1 { background: var(--s1); } .legend i.s2 { background: var(--s2); }
            .legend i.h0 { background: var(--h0); } .legend i.h1 { background: var(--h1); } .legend i.h2 { background: var(--h2); }
            .legend i.h3 { background: var(--h3); } .legend i.h4 { background: var(--h4); }
            .legend i.dotkey { width: 8px; height: 8px; border-radius: 50%; background: var(--s1); }
            .legend i.dotkey.failed { background: transparent; border: 1.5px solid var(--fail); width: 6px; height: 6px; }
            .legend i.tickkey { width: 2px; height: 14px; border-radius: 1px; background: var(--ink); }
            table { border-collapse: collapse; width: 100%; font-variant-numeric: tabular-nums; font-size: 13px; }
            th, td { text-align: right; padding: 6px 10px; border-bottom: 1px solid var(--grid); white-space: nowrap; }
            th:first-child, td:first-child, td.text { text-align: left; }
            td.text { white-space: normal; color: var(--ink-2); }
            thead th { color: var(--ink-2); font-weight: 500; }
            ul.errors { margin: 4px 0 0; padding-left: 18px; }
            #tip { position: fixed; pointer-events: none; background: var(--surface); color: var(--ink); border: 1px solid var(--border);
              border-radius: 6px; padding: 6px 8px; font-size: 12px; box-shadow: 0 2px 8px rgba(0,0,0,0.12); max-width: 320px; }
            @media (forced-colors: active) { .s1, .s2, circle.dot { fill: CanvasText; } }
            @media print { .card { break-inside: avoid; } #tip { display: none; } }
            """;

    private static final String SCRIPT = """
            (function () {
              var tip = document.getElementById('tip');
              function show(target, x, y) {
                tip.textContent = target.getAttribute('data-tip');
                tip.hidden = false;
                var w = tip.offsetWidth, h = tip.offsetHeight;
                tip.style.left = Math.min(x + 12, window.innerWidth - w - 8) + 'px';
                tip.style.top = Math.max(8, y - h - 10) + 'px';
              }
              function hide() { tip.hidden = true; }
              document.querySelectorAll('[data-tip]').forEach(function (mark) {
                mark.addEventListener('pointermove', function (e) { show(mark, e.clientX, e.clientY); });
                mark.addEventListener('pointerleave', hide);
                mark.addEventListener('focus', function () {
                  var box = mark.getBoundingClientRect();
                  show(mark, box.left + box.width / 2, box.top);
                });
                mark.addEventListener('blur', hide);
              });
            })();
            """;
}
