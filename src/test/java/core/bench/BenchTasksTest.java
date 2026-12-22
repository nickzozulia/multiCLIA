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
        assertEquals("task 1 (a): give \"steps\", \"answer\" or both", errorOf(one("{\"id\": \"a\", \"goal\": \"g\"}")));
        assertEquals("task 1 (a): \"steps\" must be a list (empty means: no actions allowed)", errorOf(one("{\"id\": \"a\", \"goal\": \"g\", \"steps\": {}}")));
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

    @Test
    void answerChecksAllMustHold() throws IOException {
        BenchTask task = BenchTasks.parse(one("""
                {"id": "m", "goal": "17 * 23?", "answer": [{"matches": "\\\\b391\\\\b"}, {"not": {"has": "392"}}]}""")).get(0);

        assertFalse(task.checksSteps());
        assertNull(task.mismatch(List.of(new BenchTask.Call("calc.eval", List.of("17*23")))));
        assertNull(task.answerMismatch("17 × 23 = **391**"));
        assertEquals("answer '3910', expected matches /\\b391\\b/", task.answerMismatch("3910"));
        assertEquals("answer '391, not 392', expected not contains 392", task.answerMismatch("391, not 392"));
        assertEquals("no final answer", task.answerMismatch(null));
    }

    @Test
    void emptyStepsMeanNoActionsAllowed() throws IOException {
        BenchTask task = BenchTasks.parse(one("{\"id\": \"c\", \"goal\": \"Capital?\", \"steps\": [], \"answer\": {\"has\": \"canberra\"}}")).get(0);

        assertTrue(task.checksSteps());
        assertNull(task.mismatch(List.of()));
        assertEquals("1 actions instead of 0", task.mismatch(List.of(new BenchTask.Call("web.search", List.of("x")))));
        assertNull(task.answerMismatch("It is Canberra."));
    }

    @Test
    void taskWithoutAnswerChecksAcceptsAnyReply() throws IOException {
        BenchTask task = BenchTasks.parse(one("{\"id\": \"t\", \"goal\": \"g\", \"steps\": [{\"action\": \"time.now\"}]}")).get(0);

        assertNull(task.answerMismatch(null));
        assertNull(task.answerMismatch("whatever"));
    }

    @Test
    void hardCanBeSetOrComesFromTheId() throws IOException {
        List<BenchTask> tasks = BenchTasks.parse("""
                {"tasks": [{"id": "a", "goal": "g", "hard": true, "answer": {"any": true}},
                           {"id": "hard-b", "goal": "g", "answer": {"any": true}},
                           {"id": "hard-c", "goal": "g", "hard": false, "answer": {"any": true}}]}""");

        assertEquals(List.of(true, true, false), tasks.stream().map(BenchTask::hard).toList());
        assertEquals("task 1 (a): \"hard\" must be true or false", errorOf(one("{\"id\": \"a\", \"goal\": \"g\", \"hard\": \"yes\", \"answer\": {\"any\": true}}")));
    }

    @Test
    void badAnswerChecksAreRejected() {
        assertEquals("task 1 (a) answer: bad regex \"(\": Unclosed group",
                errorOf(one("{\"id\": \"a\", \"goal\": \"g\", \"answer\": {\"matches\": \"(\"}}")));
        assertEquals("task 1 (a) answer: \"maybe\" makes no sense for an answer",
                errorOf(one("{\"id\": \"a\", \"goal\": \"g\", \"answer\": {\"maybe\": {\"has\": \"x\"}}}")));
        assertEquals("task 1 (a) answer: the list is empty", errorOf(one("{\"id\": \"a\", \"goal\": \"g\", \"answer\": []}")));
    }

    @Test
    void unknownActionsAreListedFromStepsAndStubs() throws IOException {
        List<BenchTask> tasks = BenchTasks.parse("""
                {"tasks": [{"id": "a", "goal": "g", "steps": [{"action": "time.now"}, {"action": "time.nwo"}]},
                           {"id": "b", "goal": "g", "answer": {"any": true}, "stubs": {"web.serch": "x"}}]}""");

        assertEquals("Unknown actions in the tasks (see help for the list): a: time.nwo, b: web.serch",
                BenchTasks.unknownActions(tasks, List.of("time.now", "web.search")));
        assertNull(BenchTasks.unknownActions(tasks.subList(0, 1), List.of("time.now", "time.nwo")));
    }

    @Test
    void nameComesFromTheFileOrTheFallback() {
        assertEquals("quiz", BenchTasks.name("{\"name\": \" quiz \", \"tasks\": []}", "file"));
        assertEquals("file", BenchTasks.name("{\"tasks\": []}", "file"));
        assertEquals("file", BenchTasks.name("{\"name\": 5}", "file"));
        assertEquals("file", BenchTasks.name("not json", "file"));
    }

    @Test
    void regexIgnoresCaseAndSpansLines() {
        BenchTask.Check check = BenchTask.matches("capital.*canberra");

        assertTrue(check.matches("The CAPITAL\nis Canberra"));
        assertFalse(check.matches("Canberra is the capital"));
    }
}
