package core.bench;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record BenchStats(int runs, int passed, int simpleRuns, int simplePassed, int hardRuns, int hardPassed,
                         List<String> flaky, List<String> alwaysFailed,
                         double avgMillis, long medianMillis, long p95Millis, double avgModelCalls,
                         double avgPromptTokens, double avgOutputTokens, double tokensPerSecond) {

    public double accuracy() {
        return runs == 0 ? Double.NaN : 100.0 * passed / runs;
    }

    public static BenchStats of(List<TaskRun> runs) {
        int passed = 0, simpleRuns = 0, simplePassed = 0, hardRuns = 0, hardPassed = 0, calls = 0;
        long prompt = 0, output = 0, generation = 0, millis = 0;
        List<Long> times = new ArrayList<>();
        Map<String, int[]> perTask = new LinkedHashMap<>();
        for (TaskRun run : runs) {
            int[] counts = perTask.computeIfAbsent(run.taskId(), id -> new int[2]);
            counts[1]++;
            if (run.passed()) {
                passed++;
                counts[0]++;
            }
            if (run.hard()) {
                hardRuns++;
                if (run.passed()) hardPassed++;
            } else {
                simpleRuns++;
                if (run.passed()) simplePassed++;
            }
            calls += run.modelCalls();
            prompt += run.usage().promptTokens();
            output += run.usage().outputTokens();
            if (run.usage().generationNanos() > 0) generation += run.usage().generationNanos();
            millis += run.millis();
            times.add(run.millis());
        }
        List<String> flaky = new ArrayList<>();
        List<String> alwaysFailed = new ArrayList<>();
        perTask.forEach((id, counts) -> {
            if (counts[0] == 0) alwaysFailed.add(id);
            else if (counts[0] < counts[1]) flaky.add(id);
        });
        int n = runs.size();
        double tokensPerSecond = generation == 0 || output == 0 ? Double.NaN : output * 1e9 / generation;
        return new BenchStats(n, passed, simpleRuns, simplePassed, hardRuns, hardPassed, List.copyOf(flaky), List.copyOf(alwaysFailed),
                n == 0 ? Double.NaN : (double) millis / n, percentile(times, 50), percentile(times, 95),
                n == 0 ? Double.NaN : (double) calls / n, n == 0 ? Double.NaN : (double) prompt / n,
                n == 0 ? Double.NaN : (double) output / n, tokensPerSecond);
    }

    static long percentile(List<Long> values, int percent) {
        if (values.isEmpty()) return 0;
        List<Long> sorted = values.stream().sorted().toList();
        int rank = (int) Math.ceil(percent / 100.0 * sorted.size());
        return sorted.get(Math.max(rank, 1) - 1);
    }
}
