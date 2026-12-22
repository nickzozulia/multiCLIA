package core.bench;

import core.agent.Usage;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class BenchExportTest {

    private static final Usage USAGE = new Usage(6000, 90, 3_000_000_000L, 4_000_000_000L);

    private static TaskRun run(String id, int number, String problem, long millis) {
        return new TaskRun(id, id.startsWith("hard-"), number, problem, millis, 2, USAGE);
    }

    public static BenchResult sample() {
        List<TaskRun> qwen = List.of(run("a", 1, null, 4000), run("a", 2, null, 5000),
                run("hard-b", 1, null, 9000), run("hard-b", 2, "step 1: x, \"y\"\nz", 11000));
        List<TaskRun> llama = List.of(run("a", 1, "0 actions instead of 1", 2000), run("a", 2, "0 actions instead of 1", 2000));
        return new BenchResult("20261223-101500", LocalDateTime.of(2026, 12, 23, 10, 15, 42, 123_000_000), "agent", 2, 2, "A-steps", List.of(
                new BenchResult.ModelResult("qwen3:8b", "qwen3:8b at http://localhost:11434", qwen, BenchStats.of(qwen),
                        new Contestant.Memory(6_300_000_000L, 6_000_000_000L), null),
                new BenchResult.ModelResult("llama", "llama at test", llama, BenchStats.of(llama), null, null),
                new BenchResult.ModelResult("ghost", "ghost at test", List.of(), BenchStats.of(List.of()), null, "Model 'ghost' is not downloaded")));
    }

    @Test
    void quotesOnlyWhenNeeded() {
        assertEquals("plain", BenchExport.quote("plain"));
        assertEquals("\"a,b\"", BenchExport.quote("a,b"));
        assertEquals("\"say \"\"hi\"\"\"", BenchExport.quote("say \"hi\""));
        assertEquals("\"two\nlines\"", BenchExport.quote("two\nlines"));
        assertEquals("\" padded\"", BenchExport.quote(" padded"));
        assertEquals("", BenchExport.quote(null));
    }

    @Test
    void runsCsvHasOneRowPerRun() {
        String[] lines = BenchExport.runs(sample()).split("\r\n");

        assertEquals(7, lines.length);
        assertEquals("bench_id,model,task,hard,run,passed,millis,model_calls,prompt_tokens,output_tokens,generation_ms,tokens_per_second,problem", lines[0]);
        assertEquals("20261223-101500,qwen3:8b,a,false,1,true,4000,2,6000,90,3000,30.00,", lines[1]);
        assertTrue(BenchExport.runs(sample()).contains("hard-b,true,2,false,11000,2,6000,90,3000,30.00,\"step 1: x, \"\"y\"\"\nz\"\r\n"));
    }

    @Test
    void summaryCsvHasOneRowPerModel() {
        String[] lines = BenchExport.summary(sample()).split("\r\n");

        assertEquals(4, lines.length);
        assertEquals("20261223-101500,qwen3:8b,qwen3:8b at http://localhost:11434,4,3,75.0,2,2,1,2,7250,5000,11000,2.00,6000,90,30.00,6.30,6.00,hard-b,,", lines[1]);
        assertEquals("20261223-101500,llama,llama at test,2,0,0.0,0,2,0,0,2000,2000,2000,2.00,6000,90,30.00,,,,a,", lines[2]);
        assertEquals("20261223-101500,ghost,ghost at test,0,0,,0,0,0,0,,0,0,,,,,,,,,Model 'ghost' is not downloaded", lines[3]);
    }

    @Test
    void tasksCsvIsATaskByModelGrid() {
        assertEquals("task,hard,qwen3:8b,llama,ghost\r\n"
                + "a,false,1.000,0.000,\r\n"
                + "hard-b,true,0.500,,\r\n", BenchExport.tasks(sample()));
    }

    @Test
    void markdownHasTheSummaryAndTaskTables() {
        String md = BenchExport.markdown(sample());

        assertTrue(md.startsWith("# Bench 20261223-101500\n\nTasks: **agent**, 2 tasks × 2 runs · started 2026-12-23 10:15\n\n"), md);
        assertTrue(md.contains("| qwen3:8b | 75% | 2/2 | 1/2 | 5.0 s | 11.0 s | 30.0 | 6000 / 90 | 6.3 GB |\n"), md);
        assertTrue(md.contains("| ghost | failed: Model 'ghost' is not downloaded ||||||||\n"), md);
        assertTrue(md.contains("| Task | qwen3:8b | llama |\n|---|---:|---:|\n"), md);
        assertTrue(md.contains("| a | ✅ 2/2 | ❌ 0/2 |\n"), md);
        assertTrue(md.contains("| hard-b | ⚠️ 1/2 | – |\n"), md);
        assertTrue(md.contains("- qwen3:8b sometimes fails: hard-b 1/2\n"), md);
    }

    @Test
    void savesEveryFormatAndLoadsTheSameRuns() throws Exception {
        Path home = Files.createTempDirectory("bench");
        BenchResult result = sample();

        Path folder = BenchStore.save(home, result);
        BenchResult loaded = BenchStore.load(folder);

        for (String file : List.of("result.json", "runs.csv", "summary.csv", "tasks.csv", "report.md", "report.html")) {
            assertTrue(Files.isRegularFile(folder.resolve(file)), file);
        }
        assertEquals(result, loaded);
        assertEquals(List.of("20261223-101500"), BenchStore.ids(home));
        assertEquals(folder, BenchStore.folder(home, "latest"));
        assertEquals(folder, BenchStore.folder(home, null));
    }

    @Test
    void unknownRunIdListsTheSavedOnes() throws Exception {
        Path home = Files.createTempDirectory("bench");
        BenchStore.save(home, sample());

        Exception error = assertThrows(IllegalArgumentException.class, () -> BenchStore.folder(home, "2025"));

        assertEquals("No bench run '2025'. Saved runs: 20261223-101500", error.getMessage());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> BenchStore.folder(Files.createTempDirectory("none"), "latest"))
                .getMessage().startsWith("No saved bench runs yet"));
    }

    @Test
    void refusesAResultOfAnotherVersion() throws Exception {
        Path folder = Files.createTempDirectory("bench");
        Files.writeString(folder.resolve(BenchStore.RESULT_FILE), "{\"version\": 9}");

        assertTrue(assertThrows(java.io.IOException.class, () -> BenchStore.load(folder)).getMessage().contains("has version 9, expected 1"));
    }

    @Test
    void writesOnlyTheChosenFormats() throws Exception {
        Path folder = Files.createTempDirectory("bench").resolve("out");

        List<Path> written = BenchExport.write(folder, sample(), EnumSet.of(BenchExport.Format.MD));

        assertEquals(List.of(folder.resolve("report.md")), written);
        assertFalse(Files.exists(folder.resolve("runs.csv")));
    }

    @Test
    void formatWords() {
        assertEquals(Set.of(BenchExport.Format.CSV, BenchExport.Format.MD), BenchExport.formats("CSV, markdown"));
        assertEquals(EnumSet.allOf(BenchExport.Format.class), BenchExport.formats("all"));
        assertEquals("Unknown format 'xlsx'. Use csv, json, md, html or all",
                assertThrows(IllegalArgumentException.class, () -> BenchExport.formats("csv,xlsx")).getMessage());
    }
}
