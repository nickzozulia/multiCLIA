package core.bench;

import java.time.LocalDateTime;
import java.util.List;

public record BenchResult(String id, LocalDateTime started, String tasks, int taskCount, int runs, String runner,
                          List<ModelResult> models) {

    public BenchResult {
        models = List.copyOf(models);
    }

    public record ModelResult(String name, String describe, List<TaskRun> runs, BenchStats stats,
                              Contestant.Memory memory, String error) {
        public ModelResult {
            runs = List.copyOf(runs);
        }

        public boolean failed() {
            return error != null;
        }
    }
}
