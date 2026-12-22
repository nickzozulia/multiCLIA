package core.bench;

import core.agent.Usage;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class BenchHtmlTest {

    private static BenchResult single(String name, List<TaskRun> runs) {
        return new BenchResult("20261223-120000", LocalDateTime.of(2026, 12, 23, 12, 0), "agent", 1, runs.size(), "A-steps",
                List.of(new BenchResult.ModelResult(name, name + " at test", runs, BenchStats.of(runs), null, null)));
    }

    private static int count(String text, String part) {
        int found = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + 1)) found++;
        return found;
    }

    @Test
    void reportIsOneOfflineDocumentWithEveryChart() {
        String html = BenchHtml.render(BenchExportTest.sample());

        assertTrue(html.startsWith("<!DOCTYPE html>"));
        assertTrue(html.trim().endsWith("</html>"));
        assertFalse(html.contains("http://") && html.contains("src=\"http"));
        assertFalse(html.contains("<script src"));
        assertFalse(html.contains("<link"));
        for (String title : List.of("Accuracy", "Simple and hard tasks", "Generation speed", "Time per task, seconds",
                "Where models fail", "Summary", "Failed runs", "Models that did not run")) {
            assertTrue(html.contains("<h2>" + title + "</h2>"), title);
        }
        assertEquals(count(html, "<svg"), count(html, "</svg>"));
        assertEquals(5, count(html, "<svg"));
    }

    @Test
    void darkModeHasItsOwnColors() {
        String html = BenchHtml.render(BenchExportTest.sample());

        assertTrue(html.contains("@media (prefers-color-scheme: dark)"));
        assertTrue(html.contains("--s1: #257de0"));
        assertTrue(html.contains("--s1: #338ced"));
        assertTrue(html.contains("--surface: #191919"));
    }

    @Test
    void modelThatDidNotRunIsListedButNotCharted() {
        String html = BenchHtml.render(BenchExportTest.sample());

        assertTrue(html.contains("<strong>ghost</strong>: Model &#39;ghost&#39; is not downloaded"));
        assertTrue(html.contains("did not run: Model &#39;ghost&#39; is not downloaded"));
        assertFalse(html.contains("data-tip=\"ghost"));
    }

    @Test
    void namesAndProblemsAreEscaped() {
        List<TaskRun> runs = List.of(new TaskRun("<task>", false, 1, "said <b>\"hi\"</b> & left", 1000, 1, Usage.NONE));
        String html = BenchHtml.render(single("evil<script>alert(1)</script>", runs));

        assertFalse(html.contains("<script>alert"));
        assertFalse(html.contains("<b>\"hi\"</b>"));
        assertTrue(html.contains("evil&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertTrue(html.contains("said &lt;b&gt;&quot;hi&quot;&lt;/b&gt; &amp; left"));
        assertTrue(html.contains("&lt;task&gt;"));
    }

    @Test
    void everyTooltipAttributeIsClosedProperly() {
        List<TaskRun> runs = List.of(new TaskRun("quote\"task", false, 1, null, 1000, 1, Usage.NONE));
        String html = BenchHtml.render(single("m\"odel", runs));

        Matcher tips = Pattern.compile("data-tip=\"([^\"]*)\"").matcher(html);
        int found = 0;
        while (tips.find()) {
            found++;
            assertFalse(tips.group(1).contains("<"), tips.group(1));
        }
        assertTrue(found > 0);
        assertTrue(html.contains("m&quot;odel · quote&quot;task run 1: 1.0 s, passed"));
    }

    @Test
    void speedChartIsLeftOutWithoutTokenCounts() {
        List<TaskRun> runs = List.of(new TaskRun("a", false, 1, null, 1000, 1, Usage.NONE));
        String html = BenchHtml.render(single("claude", runs));

        assertFalse(html.contains("<h2>Generation speed</h2>"));
        assertTrue(html.contains("<h2>Accuracy</h2>"));
    }

    @Test
    void noFailedRunsMeansNoFailureTable() {
        List<TaskRun> runs = List.of(new TaskRun("a", false, 1, null, 1000, 1, Usage.NONE));
        String html = BenchHtml.render(single("good", runs));

        assertFalse(html.contains("<h2>Failed runs</h2>"));
    }

    @Test
    void missingHardTasksAreSaidNotDrawnAsZero() {
        List<TaskRun> runs = List.of(new TaskRun("a", false, 1, null, 1000, 1, Usage.NONE));
        String html = BenchHtml.render(single("m", runs));

        assertTrue(html.contains(">no hard tasks</text>"));
        assertFalse(html.contains("m, hard: 0%"));
    }

    @Test
    void onlyFailedModelsGiveATableWithoutCharts() {
        BenchResult result = new BenchResult("x", LocalDateTime.of(2026, 1, 1, 0, 0), "agent", 1, 1, "A-steps",
                List.of(new BenchResult.ModelResult("ghost", "ghost at test", List.of(), BenchStats.of(List.of()), null, "offline")));
        String html = BenchHtml.render(result);

        assertEquals(0, count(html, "<svg"));
        assertTrue(html.contains("<h2>Summary</h2>"));
        assertTrue(html.contains("did not run: offline"));
    }

    @Test
    void heatmapCellShowsPassedRunsAndBin() {
        String html = BenchHtml.render(BenchExportTest.sample());

        assertTrue(html.contains("data-tip=\"qwen3:8b · hard-b: passed 1 of 2\""));
        assertTrue(html.contains("data-tip=\"llama · a: passed 0 of 2\""));
        assertTrue(html.contains("class=\"h4\"/><text"));
        assertTrue(html.contains(">0/2</text>"));
        assertTrue(html.contains(">1/2</text>"));
        assertTrue(html.contains("data-tip=\"qwen3:8b · a: passed 2 of 2\""));
        assertFalse(html.contains(">2/2</text>"));
    }

    @Test
    void binsSplitFailureShareIntoThirds() {
        assertEquals(0, BenchHtml.bin(3, 3));
        assertEquals(1, BenchHtml.bin(2, 3));
        assertEquals(2, BenchHtml.bin(1, 3));
        assertEquals(4, BenchHtml.bin(0, 3));
        assertEquals(1, BenchHtml.bin(9, 10));
        assertEquals(3, BenchHtml.bin(1, 10));
        assertEquals(2, BenchHtml.bin(1, 2));
        assertEquals(0, BenchHtml.bin(0, 0));
    }

    @Test
    void axisStepsAreRoundNumbers() {
        assertEquals(10, BenchHtml.step(21.3));
        assertEquals(30, BenchHtml.axisMax(21.3, 10));
        assertEquals(20, BenchHtml.step(48));
        assertEquals(60, BenchHtml.axisMax(48, 20));
        assertEquals(5, BenchHtml.step(14));
        assertEquals(15, BenchHtml.axisMax(14, 5));
        assertEquals(20, BenchHtml.axisMax(20, 5));
        assertEquals(1, BenchHtml.step(0));
        assertEquals(1, BenchHtml.step(Double.NaN));
    }

    @Test
    void escapeCoversAllFiveCharacters() {
        assertEquals("&lt;a href=&quot;x&quot;&gt;&#39;&amp;", BenchHtml.escape("<a href=\"x\">'&"));
        assertEquals("", BenchHtml.escape(null));
    }

    @Test
    void zeroLengthBarIsStillAVisibleSliver() {
        String bar = BenchHtml.bar(100, 10, 0, 16, "s1", "m: 0%");

        assertTrue(bar.contains("width=\"1\""));
        assertTrue(bar.contains("data-tip=\"m: 0%\""));
    }
}
