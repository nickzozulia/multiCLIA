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
        assertEquals("Unknown option --fast. Use --runs N or --tasks agent",
                assertThrows(IllegalArgumentException.class, () -> BenchApp.Request.parse("m --fast")).getMessage());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> BenchApp.Request.parse("m --tasks mine"))
                .getMessage().startsWith("Unknown task set 'mine'"));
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
}
