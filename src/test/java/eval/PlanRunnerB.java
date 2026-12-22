package eval;

import core.bench.BenchModel;
import core.bench.BenchRunner;
import core.bench.Meter;
import core.bench.BenchTask;

import core.agent.ActionCatalog;
import core.agent.PlanRunner;
import core.agent.Planner;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class PlanRunnerB implements BenchRunner {

    private final BenchModel model;
    private final ActionCatalog catalog;

    PlanRunnerB(BenchModel model, ActionCatalog catalog) {
        this.model = model;
        this.catalog = catalog;
    }

    @Override
    public String name() {
        return "B-plan";
    }

    @Override
    public Result run(BenchTask task) throws IOException {
        Meter counting = new Meter(model);
        Planner.Result planned = new Planner(counting, catalog).plan(task.goal());
        List<String> transcript = new ArrayList<>();
        planned.plan().steps().forEach(step -> transcript.add("plan: " + step.show()));
        if (!planned.valid()) {
            transcript.add("invalid: " + planned.problems());
            return new Result(List.of(), counting.calls(), "invalid plan", transcript, counting.usage());
        }
        List<BenchTask.Call> calls = new ArrayList<>();
        PlanRunner runner = new PlanRunner(catalog, (action, args) -> {
            BenchTask.Call call = new BenchTask.Call(action, List.copyOf(args));
            calls.add(call);
            return task.output(call);
        }, Planner.asker(counting), (number, step, args) -> true);
        PlanRunner.Outcome outcome = runner.run(planned.plan());
        outcome.results().stream().filter(r -> r.step().isAsk() || r.status() != PlanRunner.Status.DONE)
                .forEach(r -> transcript.add("run: " + r.number() + " " + r.status() + " " + r.output()));
        return new Result(calls, counting.calls(), outcome.finished() ? "done" : "stopped", transcript, counting.usage());
    }
}
