package core.bench;

import core.agent.Usage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BenchStatsTest {

    private static TaskRun run(String id, int run, boolean passed, long millis, int calls, Usage usage) {
        return new TaskRun(id, id.startsWith("hard-"), run, passed ? null : "wrong", millis, calls, usage);
    }

    private static final Usage FAST = new Usage(100, 20, 1_000_000_000L, 2_000_000_000L);
    private static final Usage SLOW = new Usage(300, 40, 4_000_000_000L, 5_000_000_000L);

    private final List<TaskRun> runs = List.of(
            run("a", 1, true, 1000, 2, FAST),
            run("a", 2, true, 2000, 2, FAST),
            run("b", 1, true, 3000, 3, SLOW),
            run("b", 2, false, 4000, 3, SLOW),
            run("hard-c", 1, false, 10000, 4, SLOW),
            run("hard-c", 2, false, 6000, 4, Usage.NONE));

    @Test
    void countsPassesOverall() {
        BenchStats stats = BenchStats.of(runs);

        assertEquals(6, stats.runs());
        assertEquals(3, stats.passed());
        assertEquals(50.0, stats.accuracy(), 1e-9);
        assertEquals(4, stats.simpleRuns());
        assertEquals(3, stats.simplePassed());
        assertEquals(2, stats.hardRuns());
        assertEquals(0, stats.hardPassed());
    }

    @Test
    void separatesFlakyFromAlwaysFailing() {
        BenchStats stats = BenchStats.of(runs);

        assertEquals(List.of("b"), stats.flaky());
        assertEquals(List.of("hard-c"), stats.alwaysFailed());
    }

    @Test
    void timesUseMedianAndNearestRankP95() {
        BenchStats stats = BenchStats.of(runs);

        assertEquals(26000 / 6.0, stats.avgMillis(), 1e-9);
        assertEquals(3000, stats.medianMillis());
        assertEquals(10000, stats.p95Millis());
        assertEquals(3.0, stats.avgModelCalls(), 1e-9);
    }

    @Test
    void tokensPerSecondComesFromAllGenerationTime() {
        BenchStats stats = BenchStats.of(runs);

        assertEquals(1100 / 6.0, stats.avgPromptTokens(), 1e-9);
        assertEquals(160 / 6.0, stats.avgOutputTokens(), 1e-9);
        assertEquals(160 / 14.0, stats.tokensPerSecond(), 1e-9);
    }

    @Test
    void emptyRunsGiveNoNumbers() {
        BenchStats stats = BenchStats.of(List.of());

        assertEquals(0, stats.runs());
        assertTrue(Double.isNaN(stats.accuracy()));
        assertTrue(Double.isNaN(stats.tokensPerSecond()));
        assertEquals(0, stats.p95Millis());
    }

    @Test
    void percentileOfOneValueIsThatValue() {
        assertEquals(7, BenchStats.percentile(List.of(7L), 50));
        assertEquals(7, BenchStats.percentile(List.of(7L), 95));
        assertEquals(2, BenchStats.percentile(List.of(4L, 1L, 3L, 2L), 50));
    }

    @Test
    void meterCountsCallsAndAddsUsage() throws Exception {
        Meter meter = new Meter((messages, schema) -> new BenchModel.Reply("ok", FAST));

        meter.reply(List.of(), null);
        meter.reply(List.of(), null);

        assertEquals(2, meter.calls());
        assertEquals(FAST.plus(FAST), meter.usage());
    }
}
