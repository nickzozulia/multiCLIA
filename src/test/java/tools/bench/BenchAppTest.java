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
}
