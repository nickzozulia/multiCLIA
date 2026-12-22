package core.bench;

import core.agent.Usage;

import java.io.IOException;
import java.util.List;

public interface BenchRunner {

    String name();

    Result run(BenchTask task) throws IOException;

    record Result(List<BenchTask.Call> calls, int modelCalls, String note, List<String> transcript, Usage usage, String answer) {

        public Result(List<BenchTask.Call> calls, int modelCalls, String note, List<String> transcript, Usage usage) {
            this(calls, modelCalls, note, transcript, usage, null);
        }
    }
}
