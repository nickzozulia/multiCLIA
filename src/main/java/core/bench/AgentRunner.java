package core.bench;

import core.agent.ActionCatalog;
import core.agent.Chat;
import core.agent.StepLoop;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class AgentRunner implements BenchRunner {

    private final BenchModel model;
    private final ActionCatalog catalog;

    public AgentRunner(BenchModel model, ActionCatalog catalog) {
        this.model = model;
        this.catalog = catalog;
    }

    @Override
    public String name() {
        return "A-steps";
    }

    @Override
    public Result run(BenchTask task) throws IOException {
        List<String> transcript = new ArrayList<>();
        Meter meter = new Meter(model);
        Chat recording = (messages, schema) -> {
            String reply = meter.reply(messages, schema);
            transcript.add("model: " + reply);
            return reply;
        };
        StepLoop.Outcome outcome = new StepLoop(recording, catalog,
                (action, args) -> task.output(new BenchTask.Call(action, List.copyOf(args))),
                (action, args) -> true,
                (action, args) -> { }).run(task.goal());
        List<BenchTask.Call> calls = outcome.succeeded().stream()
                .map(step -> new BenchTask.Call(step.action(), step.args())).toList();
        return new Result(calls, outcome.modelCalls(), outcome.finished() ? "done" : outcome.note(), transcript, meter.usage(),
                outcome.finished() ? outcome.summary() : null);
    }
}
