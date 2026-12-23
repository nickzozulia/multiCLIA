package tools.bench;

import core.agent.ActionCatalog;
import core.commands.CommandHandler;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BenchAppTest {

    @Test
    void parsesModelsAndOptions() {
        BenchApp.Request request = BenchApp.Request.parse("qwen3:8b  llama3.1:8b --runs 5 --tasks AGENT qwen3:8b");

        assertEquals(List.of("qwen3:8b", "llama3.1:8b"), request.models());
        assertEquals(5, request.runs());
        assertEquals("agent", request.tasks());
    }

    @Test
    void defaultsToThreeRunsOfTheBuiltInTasks() {
        BenchApp.Request request = BenchApp.Request.parse("qwen3:8b");

        assertEquals(3, request.runs());
        assertEquals("agent", request.tasks());
    }

    @Test
    void refusesBadOptions() {
        assertEquals("Name at least one model, e.g. bench.run qwen3:8b",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.Request.parse("--runs 2")).getMessage());
        assertEquals("--runs must be a number from 1 to 20, got '0'",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.Request.parse("m --runs 0")).getMessage());
        assertEquals("--runs must be a number from 1 to 20, got 'x'",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.Request.parse("m --runs x")).getMessage());
        assertEquals("--runs needs a value",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.Request.parse("m --runs")).getMessage());
        assertEquals("Unknown option --fast. Use --runs N or --tasks agent|file.json",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.Request.parse("m --fast")).getMessage());
        assertEquals("mine.json", BenchApp.Request.parse("m --tasks mine.json").tasks());
        assertEquals("agent", BenchApp.Request.parse("m --tasks AGENT").tasks());
        assertEquals("At most 8 models at a time",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.Request.parse("a b c d e f g h i")).getMessage());
    }

    @Test
    void benchIsHiddenFromTheAi() {
        ActionCatalog catalog = ActionCatalog.of(CommandHandler.createRegistry());

        assertTrue(catalog.names().stream().noneMatch(name -> name.startsWith("bench.")), catalog.names().toString());
    }

    @Test
    void exportOptions() {
        BenchApp.Export all = BenchApp.Export.parse("");
        BenchApp.Export chosen = BenchApp.Export.parse("20261223-101500 --to ~/Desktop/out --format csv");

        assertNull(all.id());
        assertEquals(java.util.EnumSet.allOf(core.bench.BenchExport.Format.class), all.formats());
        assertEquals("20261223-101500", chosen.id());
        assertEquals("~/Desktop/out", chosen.to());
        assertEquals(java.util.Set.of(core.bench.BenchExport.Format.CSV), chosen.formats());
        assertEquals("Give one run id, got 'a' and 'b'", assertThrows(IllegalArgumentException.class, () -> BenchApp.Export.parse("a b")).getMessage());
        assertEquals("--to needs a value", assertThrows(IllegalArgumentException.class, () -> BenchApp.Export.parse("--to")).getMessage());
    }

    @Test
    void exportWritesTheLatestRunNextToTheWorkingFolder() throws Exception {
        java.nio.file.Path home = java.nio.file.Files.createTempDirectory("home");
        java.nio.file.Path work = java.nio.file.Files.createTempDirectory("work");
        core.bench.BenchStore.save(home, core.bench.BenchExportTest.sample());

        String reply = BenchApp.export(BenchApp.Export.parse("--format md,csv"), home, work);

        java.nio.file.Path target = work.resolve("bench-20261223-101500");
        assertEquals("Exported bench 20261223-101500 to " + target + ":\n  runs.csv\n  summary.csv\n  tasks.csv\n  report.md", reply);
        assertFalse(java.nio.file.Files.exists(target.resolve("result.json")));
        assertEquals(work.resolve("x/y"), BenchApp.expand("x/./y", work));
        assertEquals(java.nio.file.Path.of(System.getProperty("user.home"), "out"), BenchApp.expand("~/out", work));
    }

    @Test
    void listShowsEachSavedRun() throws Exception {
        java.nio.file.Path home = java.nio.file.Files.createTempDirectory("home");

        assertEquals("No saved bench runs in " + home + " yet. Start one with bench.run qwen3:8b", BenchApp.list(home));
        core.bench.BenchStore.save(home, core.bench.BenchExportTest.sample());
        assertTrue(BenchApp.list(home).endsWith("\n  20261223-101500  agent × 2  qwen3:8b 75%, llama 0%, ghost failed"), BenchApp.list(home));
    }

    @Test
    void rootIsTheChosenFolderOrTheDefault() {
        java.nio.file.Path home = java.nio.file.Path.of("/h");

        assertEquals(java.nio.file.Path.of("/h/bench"), BenchApp.root(null, home));
        assertEquals(java.nio.file.Path.of("/h/bench"), BenchApp.root(" ", home));
        assertEquals(java.nio.file.Path.of("/data/reports"), BenchApp.root("/data/reports", home));
    }

    @Test
    void chosenFolderIsMadeAbsoluteAndCreated() throws Exception {
        java.nio.file.Path work = java.nio.file.Files.createTempDirectory("work");

        String chosen = BenchApp.choose("reports/../bench-out", work);

        assertEquals(work.resolve("bench-out").toAbsolutePath().toString(), chosen);
        assertTrue(java.nio.file.Files.isDirectory(work.resolve("bench-out")));
        assertNull(BenchApp.choose("DEFAULT", work));
    }

    @Test
    void fileIsNotAcceptedAsFolder() throws Exception {
        java.nio.file.Path work = java.nio.file.Files.createTempDirectory("work");
        java.nio.file.Files.writeString(work.resolve("notes.txt"), "x");

        Exception error = assertThrows(IllegalArgumentException.class, () -> BenchApp.choose("notes.txt", work));

        assertEquals(work.resolve("notes.txt") + " is a file, not a folder", error.getMessage());
    }

    @Test
    void savedRunsAreFoundInTheChosenRoot() throws Exception {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("reports");
        core.bench.BenchStore.save(root, core.bench.BenchExportTest.sample());

        assertTrue(java.nio.file.Files.isRegularFile(root.resolve("20261223-101500").resolve("report.html")));
        assertTrue(BenchApp.list(root).startsWith("Saved bench runs (" + root + "):"));
    }

    private static final ActionCatalog CATALOG = ActionCatalog.of(CommandHandler.createRegistry());

    @Test
    void initWritesATemplateThatLoadsAgainstTheRealActions() throws Exception {
        java.nio.file.Path work = java.nio.file.Files.createTempDirectory("work");

        String reply = BenchApp.init("bench-tasks.json", work);
        BenchApp.TaskSet set = BenchApp.TaskSet.load("bench-tasks.json", work, CATALOG);

        assertEquals("Wrote " + work.resolve("bench-tasks.json") + " with 4 example tasks."
                + "\nEdit it, then run: bench.run qwen3:8b --tasks bench-tasks.json", reply);
        assertEquals("my-tasks", set.name());
        assertEquals(4, set.tasks().size());
        assertEquals(1, set.tasks().stream().filter(core.bench.BenchTask::hard).count());
        assertNotNull(set.json());
    }

    @Test
    void initDoesNotOverwrite() throws Exception {
        java.nio.file.Path work = java.nio.file.Files.createTempDirectory("work");
        java.nio.file.Files.writeString(work.resolve("mine.json"), "keep");

        Exception error = assertThrows(IllegalArgumentException.class, () -> BenchApp.init("mine.json", work));

        assertEquals(work.resolve("mine.json") + " already exists. Pick another name: bench.init my-tasks.json", error.getMessage());
        assertEquals("keep", java.nio.file.Files.readString(work.resolve("mine.json")));
    }

    @Test
    void builtInTaskSetNeedsNoFile() throws Exception {
        BenchApp.TaskSet set = BenchApp.TaskSet.load("agent", java.nio.file.Path.of("/nowhere"), CATALOG);

        assertEquals("agent", set.name());
        assertEquals(30, set.tasks().size());
        assertNull(set.json());
    }

    @Test
    void taskFileWithoutNameIsNamedAfterTheFile() throws Exception {
        java.nio.file.Path work = java.nio.file.Files.createTempDirectory("work");
        java.nio.file.Files.writeString(work.resolve("quiz.json"),
                "{\"tasks\": [{\"id\": \"q\", \"goal\": \"2+2?\", \"answer\": {\"has\": \"4\"}}]}");

        assertEquals("quiz", BenchApp.TaskSet.load("quiz.json", work, CATALOG).name());
    }

    @Test
    void badTaskFilesSayWhatIsWrong() throws Exception {
        java.nio.file.Path work = java.nio.file.Files.createTempDirectory("work");
        java.nio.file.Files.writeString(work.resolve("typo.json"),
                "{\"tasks\": [{\"id\": \"w\", \"goal\": \"g\", \"steps\": [{\"action\": \"weather.cty\"}]}]}");
        java.nio.file.Files.writeString(work.resolve("broken.json"), "{\"tasks\": [{\"id\": \"w\"}]}");

        assertEquals("typo.json: Unknown actions in the tasks (see help for the list): w: weather.cty",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.TaskSet.load("typo.json", work, CATALOG)).getMessage());
        assertEquals("broken.json: task 1 (w): \"goal\" must be a non-empty text",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.TaskSet.load("broken.json", work, CATALOG)).getMessage());
        assertEquals("No tasks file " + work.resolve("none.json") + ". Use --tasks agent, or create one with bench.init",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.TaskSet.load("none.json", work, CATALOG)).getMessage());
    }

    @Test
    void compareDefaultsToTheLastTwoRuns() throws Exception {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("reports");
        core.bench.BenchResult sample = core.bench.BenchExportTest.sample();
        assertEquals("Need two saved runs to compare, found 0. Run bench.run again, e.g. after changing the model",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.compare("", root)).getMessage());
        for (String id : List.of("20261201-100000", "20261202-100000", "20261203-100000")) {
            core.bench.BenchStore.save(root, new core.bench.BenchResult(id, sample.started(), sample.tasks(), sample.taskCount(),
                    sample.runs(), sample.runner(), sample.models()));
        }

        assertTrue(BenchApp.compare("", root).startsWith("Compare 20261202-100000 (agent, 2 tasks × 2) → 20261203-100000"));
        assertTrue(BenchApp.compare("20261201-100000", root).startsWith("Compare 20261201-100000 (agent, 2 tasks × 2) → 20261203-100000"));
        assertTrue(BenchApp.compare("20261203-100000 20261201-100000", root).startsWith("Compare 20261203-100000 (agent, 2 tasks × 2) → 20261201-100000"));
        assertEquals("That is the same run twice. Name another one: bench.list shows them",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.compare("latest", root)).getMessage());
        assertEquals("Give at most two run ids, e.g. bench.compare 20261222-235403 latest",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.compare("a b c", root)).getMessage());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> BenchApp.compare("1999", root)).getMessage().startsWith("No bench run '1999'"));
    }
}
