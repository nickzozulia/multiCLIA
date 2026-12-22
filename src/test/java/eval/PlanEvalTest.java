package eval;

import core.bench.AgentRunner;
import core.bench.BenchRunner;
import core.bench.BenchTask;
import core.bench.BenchTasks;
import core.bench.BenchModel;
import core.bench.BenchStats;
import core.bench.TaskRun;
import core.agent.Usage;

import core.agent.ActionCatalog;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import tools.ai.ChatEndpoint;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

class PlanEvalTest {

    @Test
    void runEval() throws Exception {
        String modelName = System.getProperty("eval.model");
        Assumptions.assumeTrue(modelName != null && !modelName.isBlank(), "run with -Deval.model=qwen3:8b");
        URI endpoint = URI.create(System.getProperty("eval.endpoint", "http://localhost:11434"));
        int runs = Integer.parseInt(System.getProperty("eval.runs", "3"));
        Boolean think = Boolean.valueOf(System.getProperty("eval.think", "false"));
        List<String> only = Arrays.stream(System.getProperty("eval.tasks", "").split(",")).filter(s -> !s.isBlank()).toList();

        ChatEndpoint endpointChat = new ChatEndpoint("eval", endpoint, modelName, Duration.ofSeconds(120));
        BenchModel model = (messages, schema) -> {
            ChatEndpoint.Answer answer = endpointChat.answer(messages.stream()
                    .map(m -> new ChatEndpoint.Message(m.role(), m.content())).toList(), schema, think, Duration.ofSeconds(120));
            return new BenchModel.Reply(answer.text(), answer.usage());
        };
        ActionCatalog catalog = ActionCatalog.of(core.commands.CommandHandler.createRegistry());
        for (String runnerName : System.getProperty("eval.runner", "B").split(",")) {
            BenchRunner runner = runnerName.strip().equalsIgnoreCase("A") ? new AgentRunner(model, catalog) : new PlanRunnerB(model, catalog);
            evaluate(runner, catalog, modelName, think, runs, only);
            endpointChat.memory().ifPresent(memory -> System.out.printf(Locale.ROOT, "Memory: %.1f GB, %.1f GB of it on the GPU%n",
                    memory.bytes() / 1e9, memory.vramBytes() / 1e9));
        }
    }

    private static void evaluate(BenchRunner runner, ActionCatalog catalog, String modelName, Boolean think, int runs, List<String> only)
            throws Exception {

        List<String> report = new ArrayList<>();
        report.add("# Eval " + runner.name() + " · " + modelName + " · think=" + think + " · " + runs + " runs · "
                + catalog.entries().size() + " actions");
        report.add("");
        List<TaskRun> taskRuns = new ArrayList<>();
        for (BenchTask task : BenchTasks.builtIn()) {
            if (!only.isEmpty() && !only.contains(task.id())) continue;
            int taskPassed = 0;
            List<String> failures = new ArrayList<>();
            for (int run = 0; run < runs; run++) {
                long start = System.nanoTime();
                String verdict;
                int modelCalls = 0;
                Usage usage = Usage.NONE;
                try {
                    BenchRunner.Result result = runner.run(task);
                    modelCalls = result.modelCalls();
                    usage = result.usage();
                    String mismatch = task.mismatch(result.calls());
                    verdict = mismatch == null ? null : mismatch + " ⟵ " + result.calls() + " (" + result.note() + ")";
                    if (mismatch != null && Boolean.getBoolean("eval.transcript")) {
                        verdict += "\n" + String.join("\n", result.transcript().stream()
                                .map(line -> "        " + (line.length() > 400 ? line.substring(0, 400) + "…" : line)).toList());
                    }
                } catch (Exception e) {
                    verdict = "error: " + e.getMessage();
                }
                taskRuns.add(new TaskRun(task.id(), task.hard(), run + 1, verdict, (System.nanoTime() - start) / 1_000_000, modelCalls, usage));
                if (verdict == null) taskPassed++;
                else failures.add(verdict);
            }
            String line = String.format(Locale.ROOT, "%-26s %d/%d", task.id(), taskPassed, runs);
            System.out.println(line);
            report.add("- `" + line + "`");
            failures.forEach(failure -> {
                System.out.println("      " + failure);
                report.add("    - " + failure.replace("\n", " / "));
            });
        }
        BenchStats stats = BenchStats.of(taskRuns);
        String summary = String.format(Locale.ROOT, "TOTAL %d/%d = %.0f%% · simple %d/%d · hard %d/%d · avg %.1f s and %.1f model calls per task",
                stats.passed(), stats.runs(), stats.accuracy(), stats.simplePassed(), stats.simpleRuns(), stats.hardPassed(), stats.hardRuns(),
                stats.avgMillis() / 1000.0, stats.avgModelCalls());
        String timing = String.format(Locale.ROOT, "time median %.1f s · p95 %.1f s · tokens per task %.0f in, %.0f out · %.1f tokens/s · flaky %s · always failed %s",
                stats.medianMillis() / 1000.0, stats.p95Millis() / 1000.0, stats.avgPromptTokens(), stats.avgOutputTokens(), stats.tokensPerSecond(),
                stats.flaky(), stats.alwaysFailed());
        System.out.println(summary);
        System.out.println(timing);
        report.add("");
        report.add("**" + summary + "**");
        report.add("");
        report.add(timing);

        Path dir = Path.of("target", "eval");
        Files.createDirectories(dir);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path file = dir.resolve(runner.name() + "-" + modelName.replace(':', '_') + "-" + stamp + ".md");
        Files.writeString(file, String.join("\n", report) + "\n", StandardCharsets.UTF_8);
        System.out.println("Report: " + file.toAbsolutePath());
    }
}
