package core.bench;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BenchTasksTest {

    private static String one(String task) {
        return "{\"tasks\": [" + task + "]}";
    }

    private static String errorOf(String json) {
        return assertThrows(IOException.class, () -> BenchTasks.parse(json)).getMessage();
    }

    @Test
    void builtInSetHasThirtyTasksTenHard() {
        List<BenchTask> tasks = BenchTasks.builtIn();

        assertEquals(30, tasks.size());
        assertEquals(10, tasks.stream().filter(BenchTask::hard).count());
    }

    @Test
    void parsesStepsChecksAndStubs() throws IOException {
        List<BenchTask> tasks = BenchTasks.parse(one("""
                {"id": "t1", "goal": "Weather in Prague as QR",
                 "steps": [{"action": "weather.city", "args": [{"is": "Prague"}]},
                           {"action": "calc.convert", "args": [{"any": true}], "optional": true},
                           {"action": "qr.make", "args": [{"has": ["3", "rain"]}, {"maybe": {"oneOf": ["L", "M"]}}]}],
                 "stubs": {"weather.city": {"template": "{0}: +3 °C, rain"}, "qr.make": "QR"}}"""));

        BenchTask task = tasks.get(0);
        assertEquals("t1", task.id());
        assertFalse(task.hard());
        assertTrue(task.expected().get(1).optional());
        assertEquals("optional one of L/M", task.expected().get(2).args().get(1).describe());
        assertEquals("Prague: +3 °C, rain", task.output(new BenchTask.Call("weather.city", List.of("Prague"))));
        assertEquals("?: +3 °C, rain", task.output(new BenchTask.Call("weather.city", List.of())));
        assertEquals("Done.", task.output(new BenchTask.Call("notes.add", List.of("x"))));
        assertNull(task.mismatch(List.of(new BenchTask.Call("weather.city", List.of("prague")),
                new BenchTask.Call("qr.make", List.of("Prague: +3, rain")))));
    }

    @Test
    void casesMatchExactlyOrByPart() throws IOException {
        BenchTask task = BenchTasks.parse(one("""
                {"id": "t", "goal": "g", "steps": [{"action": "weather.city"}],
                 "stubs": {"weather.city": {"cases": [{"is": "Kyiv", "then": "cold"}, {"has": "pra", "then": "{0} mild"}], "else": "warm"}}}""")).get(0);

        assertEquals("cold", task.output(new BenchTask.Call("weather.city", List.of(" kyiv "))));
        assertEquals("warm", task.output(new BenchTask.Call("weather.city", List.of("Kyiv and Lviv"))));
        assertEquals("Prague mild", task.output(new BenchTask.Call("weather.city", List.of("Prague"))));
        assertEquals("warm", task.output(new BenchTask.Call("weather.city", List.of())));
    }

    @Test
    void brokenJsonNamesTheLine() {
        assertTrue(errorOf("{\"tasks\": [\n{\"id\": }]}").contains("line 2"), errorOf("{\"tasks\": [\n{\"id\": }]}"));
    }

    @Test
    void errorsPointAtTheTaskAndStep() {
        assertEquals("Expected an object with a \"tasks\" list", errorOf("[]"));
        assertEquals("The \"tasks\" list is empty", errorOf("{\"tasks\": []}"));
        assertEquals("task 1: \"id\" must be a non-empty text", errorOf(one("{\"goal\": \"g\"}")));
        assertEquals("task 1 (a): \"steps\" must be a non-empty list", errorOf(one("{\"id\": \"a\", \"goal\": \"g\", \"steps\": []}")));
        assertEquals("task 1 (a) step 1 argument 1: unknown check \"like\"",
                errorOf(one("{\"id\": \"a\", \"goal\": \"g\", \"steps\": [{\"action\": \"x.y\", \"args\": [{\"like\": \"z\"}]}]}")));
        assertTrue(errorOf(one("{\"id\": \"a\", \"goal\": \"g\", \"steps\": [{\"action\": \"x.y\", \"args\": [\"Prague\"]}]}"))
                .startsWith("task 1 (a) step 1 argument 1: expected one of"));
        assertEquals("task 1 (a) step 1 argument 1: \"has\" must be a text or a list of texts",
                errorOf(one("{\"id\": \"a\", \"goal\": \"g\", \"steps\": [{\"action\": \"x.y\", \"args\": [{\"has\": []}]}]}")));
    }

    @Test
    void duplicateIdsAreRefused() {
        String task = "{\"id\": \"a\", \"goal\": \"g\", \"steps\": [{\"action\": \"x.y\"}]}";

        assertEquals("task 2 (a): the id is used twice", errorOf("{\"tasks\": [" + task + "," + task + "]}"));
    }

    @Test
    void badStubsAreExplained() {
        String start = "{\"id\": \"a\", \"goal\": \"g\", \"steps\": [{\"action\": \"x.y\"}], \"stubs\": ";

        assertTrue(errorOf(one(start + "{\"x.y\": 5}}")).startsWith("task 1 (a) stub x.y: expected text"));
        assertEquals("task 1 (a) stub x.y: each case needs either \"is\" or \"has\"",
                errorOf(one(start + "{\"x.y\": {\"cases\": [{\"then\": \"t\"}], \"else\": \"e\"}}}")));
        assertEquals("task 1 (a) stub x.y: \"else\" must be a text",
                errorOf(one(start + "{\"x.y\": {\"cases\": [{\"is\": \"k\", \"then\": \"t\"}]}}}")));
    }
}
