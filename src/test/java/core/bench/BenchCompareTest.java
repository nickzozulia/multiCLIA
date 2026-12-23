package core.bench;

import core.agent.Usage;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BenchCompareTest {

    private static final Usage USAGE = new Usage(100, 50, 2_000_000_000L, 3_000_000_000L);

    private static List<TaskRun> runs(String passes) {
        List<TaskRun> runs = new ArrayList<>();
        String[] tasks = {"a", "b", "hard-c"};
        for (int i = 0; i < passes.length(); i++) {
            String task = tasks[i / 2];
            boolean passed = passes.charAt(i) == '1';
            runs.add(new TaskRun(task, task.startsWith("hard-"), i % 2 + 1, passed ? null : "wrong", 4000 + i * 1000L, 2, USAGE));
        }
        return runs;
    }

    private static BenchResult.ModelResult model(String name, String passes) {
        List<TaskRun> runs = runs(passes);
        return new BenchResult.ModelResult(name, name + " at test", runs, BenchStats.of(runs), null, null);
    }

    private static BenchResult result(String id, String tasks, BenchResult.ModelResult... models) {
        return new BenchResult(id, LocalDateTime.of(2026, 12, 23, 10, 0), tasks, 3, 2, "A-steps", List.of(models));
    }

    @Test
    void showsAccuracyChangeAndWhichTasksMoved() {
        BenchResult before = result("r1", "agent", model("qwen", "110100"));
        BenchResult after = result("r2", "agent", model("qwen", "111111"));

        String text = BenchCompare.text(before, after);

        assertTrue(text.startsWith("Compare r1 (agent, 3 tasks × 2) → r2 (agent, 3 tasks × 2)\n\nModel"), text);
        assertTrue(text.contains("qwen    50% → 100%  +50 ✓"), text);
        assertTrue(text.contains("qwen better on: b 1/2 → 2/2, hard-c 0/2 → 2/2"), text);
        assertFalse(text.contains("worse on"));
        assertTrue(text.contains(BenchCompare.LEGEND));
        assertTrue(text.endsWith("With 3 tasks one run is worth 16.7 points of accuracy; a change of a few runs can be chance."
                + " Use --runs 3 or more to tell real changes from chance."), text);
    }

    @Test
    void worseTasksAreListedToo() {
        String text = BenchCompare.text(result("r1", "agent", model("m", "111111")), result("r2", "agent", model("m", "101111")));

        assertTrue(text.contains("m worse on: a 2/2 → 1/2"), text);
        assertTrue(text.contains("100% → 83%  -17 ✗"), text);
    }

    @Test
    void identicalPassRatesSaySo() {
        String text = BenchCompare.text(result("r1", "agent", model("m", "100111")), result("r2", "agent", model("m", "010111")));

        assertTrue(text.contains("No task changed its pass rate."), text);
        assertTrue(text.contains("67% → 67%  ="), text);
    }

    @Test
    void modelsMissingOrFailedAreNotedNotCompared() {
        BenchResult.ModelResult ghost = new BenchResult.ModelResult("ghost", "ghost at test", List.of(), BenchStats.of(List.of()), null, "offline");
        BenchResult before = result("r1", "agent", model("m", "111111"), ghost, model("old", "111111"));
        BenchResult after = result("r2", "agent", model("m", "111111"), model("ghost", "111111"), model("new", "000000"));

        String text = BenchCompare.text(before, after);

        assertTrue(text.contains("ghost did not run in r1: offline"), text);
        assertTrue(text.contains("old is only in r1"), text);
        assertTrue(text.contains("new is only in r2"), text);
        assertFalse(text.contains("ghost  "), text);
    }

    @Test
    void differentTaskSetsCompareOnlySharedIds() {
        List<TaskRun> two = runs("1111");
        BenchResult before = result("r1", "agent", model("m", "000011"));
        BenchResult after = result("r2", "mine", new BenchResult.ModelResult("m", "m", two, BenchStats.of(two), null, null));

        String text = BenchCompare.text(before, after);

        assertTrue(text.contains("Different task sets (agent and mine): only tasks with the same id are compared"), text);
        assertTrue(text.contains("Only the 2 tasks found in both runs are compared."), text);
        assertTrue(text.contains("0% → 100%"), text);
        assertFalse(text.contains("hard-c"), text);
    }

    @Test
    void noSharedTasksMeansNothingToCompare() {
        List<TaskRun> other = List.of(new TaskRun("z", false, 1, null, 1000, 1, USAGE));
        BenchResult after = result("r2", "x", new BenchResult.ModelResult("m", "m", other, BenchStats.of(other), null, null));

        assertTrue(BenchCompare.text(result("r1", "agent", model("m", "111111")), after)
                .endsWith("The runs have no tasks in common, nothing to compare."));
    }

    @Test
    void changeMarksBetterAndWorseByDirection() {
        assertEquals("5.0 s → 4.0 s  -1.0 ✓", BenchCompare.change("%.1f s", 5, 4, "%+.1f", Boolean.FALSE));
        assertEquals("20.0 → 18.0  -2.0 ✗", BenchCompare.change("%.1f", 20, 18, "%+.1f", Boolean.TRUE));
        assertEquals("100 → 90  -10", BenchCompare.change("%.0f", 100, 90, "%+.0f", null));
        assertEquals("5.0 s → 5.0 s  =", BenchCompare.change("%.1f s", 5.01, 5.04, "%+.1f", Boolean.FALSE));
        assertEquals("– → 20.0", BenchCompare.change("%.1f", Double.NaN, 20, "%+.1f", Boolean.TRUE));
    }

    @Test
    void noiseNoteDependsOnRuns() {
        assertEquals("With 30 tasks one run is worth 1.1 points of accuracy; a change of a few runs can be chance.",
                BenchCompare.noise(30, 3, 3));
        assertEquals("With 10 tasks one run is worth 10.0 points of accuracy in the older run and 3.3 in the newer one; a change of a few runs can be chance."
                + " Use --runs 3 or more to tell real changes from chance.", BenchCompare.noise(10, 1, 3));
    }
}
