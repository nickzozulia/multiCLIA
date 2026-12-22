package core.bench;

import core.agent.Usage;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BenchTextTest {

    private static TaskRun run(String id, int number, boolean passed, long millis, Usage usage) {
        return new TaskRun(id, id.startsWith("hard-"), number, passed ? null : "wrong", millis, 2, usage);
    }

    private static BenchResult.ModelResult model(String name, List<TaskRun> runs, Contestant.Memory memory) {
        return new BenchResult.ModelResult(name, name + " at test", runs, BenchStats.of(runs), memory, null);
    }

    private static final Usage FAST = new Usage(6000, 90, 3_000_000_000L, 4_000_000_000L);
    private static final Usage SLOW = new Usage(6000, 90, 6_000_000_000L, 7_000_000_000L);

    private final BenchResult result = new BenchResult("20261222-234128", LocalDateTime.of(2026, 12, 22, 23, 41, 28), "agent", 2, 2, "A-steps", List.of(
            model("qwen3:8b", List.of(run("a", 1, true, 4000, FAST), run("a", 2, true, 5000, FAST),
                    run("hard-b", 1, true, 9000, FAST), run("hard-b", 2, false, 11000, FAST)), new Contestant.Memory(6_300_000_000L, 6_300_000_000L)),
            model("llama", List.of(run("a", 1, true, 2000, SLOW), run("a", 2, false, 2000, SLOW),
                    run("hard-b", 1, false, 3000, SLOW), run("hard-b", 2, false, 3000, SLOW)), null),
            new BenchResult.ModelResult("ghost", "ghost at test", List.of(), BenchStats.of(List.of()), null, "Model 'ghost' is not downloaded")));

    @Test
    void tableHasOneRowPerModel() {
        String table = BenchText.table(result.models());

        assertEquals("""
                Model     Accuracy  Simple  Hard  Median  p95     Tok/s  In/task  Out/task  Memory
                qwen3:8b  75%       2/2     1/2   5.0 s   11.0 s  30.0   6000     90        6.3 GB
                llama     25%       1/2     0/2   2.0 s   3.0 s   15.0   6000     90        –
                ghost     failed: Model 'ghost' is not downloaded
                """, table);
    }

    @Test
    void barsAreScaledToTheMaximum() {
        List<BenchResult.ModelResult> measured = result.models().subList(0, 2);

        String bars = BenchText.bars(measured, m -> m.stats().accuracy(), 100, "%.0f%%");

        assertEquals("qwen3:8b  " + "█".repeat(23) + "░".repeat(7) + "  75%\n"
                + "llama     " + "█".repeat(8) + "░".repeat(22) + "  25%\n", bars);
    }

    @Test
    void summaryNamesUnstableTasks() {
        String summary = BenchText.summary(result);

        assertTrue(summary.startsWith("Bench 20261222-234128 · agent · 2 tasks × 2 runs\n\n"), summary);
        assertTrue(summary.contains("\nAccuracy\n"), summary);
        assertTrue(summary.contains("\nSpeed, tokens/s\nqwen3:8b  " + "█".repeat(30)), summary);
        assertTrue(summary.contains("qwen3:8b sometimes fails: hard-b 1/2"), summary);
        assertTrue(summary.contains("llama sometimes fails: a 1/2"), summary);
        assertTrue(summary.contains("llama always fails: hard-b"), summary);
        assertFalse(summary.contains("ghost sometimes"), summary);
    }

    @Test
    void oneRunSaysFailedNotAlwaysFails() {
        List<TaskRun> runs = List.of(run("a", 1, false, 1000, FAST), run("b", 1, true, 1000, FAST));

        assertEquals("m failed: a\n", BenchText.unstable(List.of(model("m", runs, null))));
    }

    @Test
    void progressLineShowsTheVerdict() {
        assertEquals("qwen3:8b  [3/60] ✓ ping-dns 4.1 s", BenchText.progress("qwen3:8b", 3, 60, run("ping-dns", 1, true, 4100, FAST)));
        assertEquals("m  [4/60] ✗ hard-b 0.3 s", BenchText.progress("m", 4, 60, run("hard-b", 1, false, 300, FAST)));
    }

    @Test
    void savedJsonKeepsEveryRun() throws Exception {
        java.nio.file.Path home = java.nio.file.Files.createTempDirectory("bench");

        java.nio.file.Path folder = BenchStore.save(BenchStore.defaultRoot(home), result);

        assertEquals(home.resolve("bench").resolve("20261222-234128"), folder);
        com.fasterxml.jackson.databind.JsonNode json = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(folder.resolve(BenchStore.RESULT_FILE).toFile());
        assertEquals(1, json.path("version").asInt());
        assertEquals("2026-12-22T23:41:28", json.path("started").asText());
        assertEquals(3, json.path("models").size());
        assertEquals(4, json.path("models").get(0).path("taskRuns").size());
        assertEquals(75.0, json.path("models").get(0).path("stats").path("accuracy").asDouble());
        assertEquals("wrong", json.path("models").get(0).path("taskRuns").get(3).path("problem").asText());
        assertEquals(6_300_000_000L, json.path("models").get(0).path("memory").path("bytes").asLong());
        assertEquals("Model 'ghost' is not downloaded", json.path("models").get(2).path("error").asText());
        assertTrue(json.path("models").get(2).path("stats").path("accuracy").isNull());
    }
}
