package core.bench;

import core.agent.Usage;

public record TaskRun(String taskId, boolean hard, int run, String problem, long millis, int modelCalls, Usage usage) {

    public boolean passed() {
        return problem == null;
    }
}
