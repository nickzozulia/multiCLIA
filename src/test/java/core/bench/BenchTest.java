package core.bench;

import core.agent.Usage;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BenchTest {

    private static final BenchTask EASY = new BenchTask("easy", "g", List.of(BenchTask.step("time.now")), java.util.Map.of());
    private static final BenchTask HARD = new BenchTask("hard-x", "g", List.of(BenchTask.step("network.ip")), java.util.Map.of());

    private static final class Fake implements Contestant {
        final String name;
        final boolean warmUpFails;
        final List<String> events = new ArrayList<>();

        Fake(String name, boolean warmUpFails) {
            this.name = name;
            this.warmUpFails = warmUpFails;
        }

        @Override public String name() { return name; }
        @Override public String describe() { return name + " at test"; }
        @Override public BenchModel model() { return (messages, schema) -> new BenchModel.Reply("", Usage.NONE); }
        @Override public void warmUp() throws IOException {
            events.add("warmUp");
            if (warmUpFails) throw new IOException("Cannot reach the model");
        }
        @Override public Optional<Memory> memory() { return Optional.of(new Memory(5_000_000_000L, 4_000_000_000L)); }
        @Override public void unload() { events.add("unload"); }
    }

    private static BenchRunner runner(String passingTask, String throwingTask) {
        return new BenchRunner() {
            @Override public String name() { return "fake"; }
            @Override public Result run(BenchTask task) throws IOException {
                if (task.id().equals(throwingTask)) throw new IOException("Model 'm' gave no answer in 120 s");
                List<BenchTask.Call> calls = task.id().equals(passingTask)
                        ? List.of(new BenchTask.Call(task.expected().get(0).action(), List.of()))
                        : List.of();
                return new Result(calls, 2, "done", List.of(), new Usage(10, 5, 1_000_000_000L, 2_000_000_000L));
            }
        };
    }

    @Test
    void runsEveryTaskTheGivenNumberOfTimes() {
        Fake model = new Fake("m", false);
        List<String> progress = new ArrayList<>();

        BenchResult result = new Bench(m -> runner("easy", null)).run(List.of(model), "agent", List.of(EASY, HARD), 2,
                new Bench.Progress() {
                    @Override public void taskDone(Contestant contestant, int done, int total, TaskRun run) {
                        progress.add(done + "/" + total + " " + run.taskId() + " " + run.passed());
                    }
                });

        assertEquals(List.of("1/4 easy true", "2/4 easy true", "3/4 hard-x false", "4/4 hard-x false"), progress);
        BenchResult.ModelResult only = result.models().get(0);
        assertNull(only.error());
        assertEquals(2, only.stats().passed());
        assertEquals(List.of("hard-x"), only.stats().alwaysFailed());
        assertEquals(new Contestant.Memory(5_000_000_000L, 4_000_000_000L), only.memory());
        assertEquals(List.of("warmUp", "unload"), model.events);
        assertEquals("fake", result.runner());
        assertEquals(2, result.taskCount());
    }

    @Test
    void aModelThatCannotStartIsReportedAndTheNextOneStillRuns() {
        Fake broken = new Fake("broken", true);
        Fake good = new Fake("good", false);

        BenchResult result = new Bench(m -> runner("easy", null)).run(List.of(broken, good), "agent", List.of(EASY), 1, new Bench.Progress() {});

        assertEquals("Cannot reach the model", result.models().get(0).error());
        assertTrue(result.models().get(0).runs().isEmpty());
        assertNull(result.models().get(1).error());
        assertEquals(1, result.models().get(1).stats().passed());
    }

    @Test
    void anErrorOnTheFirstRunStopsThatModel() {
        Fake model = new Fake("m", false);

        BenchResult.ModelResult result = new Bench(m -> runner(null, "easy"))
                .run(List.of(model), "agent", List.of(EASY, HARD), 3, new Bench.Progress() {}).models().get(0);

        assertEquals("Model 'm' gave no answer in 120 s", result.error());
        assertEquals(1, result.runs().size());
        assertEquals(List.of("warmUp", "unload"), model.events);
    }

    @Test
    void laterErrorsAreCountedAsFailedRuns() {
        BenchResult.ModelResult result = new Bench(m -> runner("easy", "hard-x"))
                .run(List.of(new Fake("m", false)), "agent", List.of(EASY, HARD), 1, new Bench.Progress() {}).models().get(0);

        assertNull(result.error());
        assertEquals("error: Model 'm' gave no answer in 120 s", result.runs().get(1).problem());
        assertEquals(1, result.stats().passed());
    }

    @Test
    void mismatchesKeepWhatTheModelDid() {
        TaskRun run = Bench.runTask(runner(null, null), EASY, 1);

        assertEquals("0 actions instead of 1 ⟵ [] (done)", run.problem());
        assertEquals(2, run.modelCalls());
        assertEquals(10, run.usage().promptTokens());
    }

    @Test
    void wrongFinalAnswerFailsTheRun() {
        BenchTask quiz = new BenchTask("quiz", "2+2?", null, java.util.Map.of(), false, List.of(BenchTask.has("4")));
        BenchRunner says = new BenchRunner() {
            int call;
            @Override public String name() { return "fake"; }
            @Override public Result run(BenchTask task) {
                return new Result(List.of(), 1, "done", List.of(), Usage.NONE, call++ == 0 ? "It is 4." : "It is 5.");
            }
        };

        TaskRun right = Bench.runTask(says, quiz, 1);
        TaskRun wrong = Bench.runTask(says, quiz, 2);

        assertTrue(right.passed());
        assertEquals("answer 'It is 5.', expected contains 4 ⟵ [] (done)", wrong.problem());
    }

    @Test
    void stepsAreJudgedBeforeTheAnswer() {
        BenchTask task = new BenchTask("t", "g", List.of(BenchTask.step("time.now")), java.util.Map.of(), false, List.of(BenchTask.has("x")));
        BenchRunner none = new BenchRunner() {
            @Override public String name() { return "fake"; }
            @Override public Result run(BenchTask t) { return new Result(List.of(), 1, "done", List.of(), Usage.NONE, "y"); }
        };

        assertTrue(Bench.runTask(none, task, 1).problem().startsWith("0 actions instead of 1"));
    }
}
