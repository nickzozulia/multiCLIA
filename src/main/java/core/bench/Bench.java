package core.bench;

import core.agent.ActionCatalog;
import core.agent.Usage;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class Bench {

    public interface Progress {
        default void modelStarted(Contestant contestant, int total) {}

        default void taskDone(Contestant contestant, int done, int total, TaskRun run) {}

        default void modelFinished(BenchResult.ModelResult result) {}
    }

    public static final DateTimeFormatter ID = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Function<BenchModel, BenchRunner> runners;

    public Bench(Function<BenchModel, BenchRunner> runners) {
        this.runners = runners;
    }

    public static Bench agent(ActionCatalog catalog) {
        return new Bench(model -> new AgentRunner(model, catalog));
    }

    public BenchResult run(List<Contestant> contestants, String tasksName, List<BenchTask> tasks, int runs, Progress progress) {
        LocalDateTime started = LocalDateTime.now();
        List<BenchResult.ModelResult> results = new ArrayList<>();
        String runnerName = "";
        for (Contestant contestant : contestants) {
            BenchRunner runner = runners.apply(contestant.model());
            runnerName = runner.name();
            BenchResult.ModelResult result = runOne(contestant, runner, tasks, runs, progress);
            results.add(result);
            progress.modelFinished(result);
        }
        return new BenchResult(started.format(ID), started, tasksName, tasks.size(), runs, runnerName, results);
    }

    private static BenchResult.ModelResult runOne(Contestant contestant, BenchRunner runner, List<BenchTask> tasks, int runs, Progress progress) {
        int total = tasks.size() * runs;
        progress.modelStarted(contestant, total);
        List<TaskRun> done = new ArrayList<>();
        try {
            contestant.warmUp();
        } catch (Exception e) {
            return failed(contestant, done, message(e));
        }
        Contestant.Memory memory = null;
        try {
            for (BenchTask task : tasks) {
                for (int run = 1; run <= runs; run++) {
                    TaskRun result = runTask(runner, task, run);
                    done.add(result);
                    progress.taskDone(contestant, done.size(), total, result);
                    if (done.size() == 1 && result.problem() != null && result.problem().startsWith(ERROR)) {
                        return failed(contestant, done, result.problem().substring(ERROR.length()));
                    }
                    if (memory == null) memory = contestant.memory().orElse(null);
                }
            }
        } finally {
            contestant.unload();
        }
        return new BenchResult.ModelResult(contestant.name(), contestant.describe(), done, BenchStats.of(done), memory, null);
    }

    static final String ERROR = "error: ";

    static TaskRun runTask(BenchRunner runner, BenchTask task, int run) {
        long start = System.nanoTime();
        String problem;
        int calls = 0;
        Usage usage = Usage.NONE;
        try {
            BenchRunner.Result result = runner.run(task);
            calls = result.modelCalls();
            usage = result.usage();
            String mismatch = task.mismatch(result.calls());
            if (mismatch == null) mismatch = task.answerMismatch(result.answer());
            problem = mismatch == null ? null : mismatch + " ⟵ " + result.calls() + " (" + result.note() + ")";
        } catch (Exception e) {
            problem = ERROR + message(e);
        }
        return new TaskRun(task.id(), task.hard(), run, problem, (System.nanoTime() - start) / 1_000_000, calls, usage);
    }

    private static BenchResult.ModelResult failed(Contestant contestant, List<TaskRun> done, String error) {
        return new BenchResult.ModelResult(contestant.name(), contestant.describe(), done, BenchStats.of(done), null, error);
    }

    private static String message(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
