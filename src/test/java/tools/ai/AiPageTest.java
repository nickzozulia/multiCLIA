package tools.ai;

import core.app.AppRegistry;
import core.commands.ActionRunner;
import core.commands.InputSplitter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(60)
class AiPageTest {

    @TempDir
    Path home;
    private ActionRunner runner;

    @BeforeEach
    void setUp() {
        AppRegistry registry = new AppRegistry();
        registry.register(new AiPage(new AiConfig(home.resolve(AiConfig.FILE_NAME))));
        runner = new ActionRunner(registry);
    }

    @Test
    void hasModelOnlyAfterOneIsAdded() throws Exception {
        AiPage page = new AiPage(new AiConfig(home.resolve(AiConfig.FILE_NAME)));
        assertFalse(page.hasModel());

        runner.run("ai.add fake " + InputSplitter.join(FakeChatCli.command("agent")));

        assertTrue(page.hasModel());
    }

    @Test
    void useFindsAModelByItsId() throws Exception {
        runner.run("ai.add local --endpoint http://localhost:11434 --model qwen3:8b");
        runner.run("ai.add claude claude -p");

        assertEquals("Now ai uses local (qwen3:8b)", runner.run("ai.use qwen3:8b"));
        assertEquals("Now ai uses claude", runner.run("ai.use claude"));
        assertEquals("Now ai uses local (qwen)", runner.run("ai.use qwen"));
    }

    @Test
    void useRefusesAnIdThatFitsSeveralModels() throws Exception {
        runner.run("ai.add small --endpoint http://localhost:11434 --model qwen3:8b");
        runner.run("ai.add big --endpoint http://localhost:11434 --model qwen3:14b");

        Exception error = assertThrows(IllegalArgumentException.class, () -> runner.run("ai.use qwen"));

        assertTrue(error.getMessage().contains("small, big") || error.getMessage().contains("big, small"), error.getMessage());
    }

    @Test
    void useOfAnUnknownModelStillFails() {
        assertThrows(IllegalArgumentException.class, () -> runner.run("ai.use nothing"));
    }

    @Test
    void rememberKeepsTheLastTurnsAsDoneReplies() {
        List<core.agent.Chat.Message> history = new java.util.ArrayList<>();
        for (int i = 1; i <= AiPage.REMEMBERED_TURNS + 2; i++) AiPage.remember(history, "q" + i, " a" + i + " ");

        assertEquals(AiPage.REMEMBERED_TURNS * 2, history.size());
        assertEquals(core.agent.Chat.Message.user("q3"), history.get(0));
        assertEquals("{\"action\":\"done\",\"args\":[\"a3\"]}", history.get(1).content());
        assertEquals("assistant", history.get(1).role());
    }

    @Test
    void rememberShortensLongTurns() {
        List<core.agent.Chat.Message> history = new java.util.ArrayList<>();

        AiPage.remember(history, "x".repeat(5000), "y");

        assertEquals(AiPage.REMEMBERED_LENGTH + 1, history.get(0).content().length());
    }

    @Test
    void askWithoutModelExplainsHowToAddOne() {
        Exception error = assertThrows(IllegalStateException.class, () -> runner.run("ai.ask hello"));

        assertTrue(error.getMessage().contains(AiPage.ADD_EXAMPLE), error.getMessage());
    }

    @Test
    void addedModelAnswersTheWholeLine() throws Exception {
        String added = runner.run("ai.add fake " + InputSplitter.join(FakeChatCli.command("agent")));

        assertTrue(added.startsWith("Connected fake"), added);
        assertEquals("answer: сколько будет 2+2", runner.run("ai.ask сколько будет 2+2"));
    }

    @Test
    void listUseAndRemove() throws Exception {
        runner.run("ai.add one " + InputSplitter.join(FakeChatCli.command("agent")));
        runner.run("ai.add two " + InputSplitter.join(FakeChatCli.command("agent-b")));

        assertTrue(runner.run("ai.list").contains("one (in use)"));
        assertEquals("answer: a b c", runner.run("ai.ask a b c"));
        assertEquals("Now ai uses two", runner.run("ai.use two"));
        assertEquals("answer B: a b c", runner.run("ai.ask a b c"));
        assertEquals("Removed two. Now ai uses one", runner.run("ai.remove two"));
    }

    @Test
    void modelChoicesListEveryModelAndMarkTheOneInUse() throws Exception {
        AiConfig config = new AiConfig(home.resolve(AiConfig.FILE_NAME));
        runner.run("ai.add claude claude -p");
        runner.run("ai.add local --endpoint http://localhost:11434 --model qwen3:8b");

        List<core.ui.input.Suggestion> choices = AiPage.modelChoices(config.read());

        assertEquals(List.of(
                new core.ui.input.Suggestion("claude", "claude -p  (in use)", false),
                new core.ui.input.Suggestion("local", "qwen3:8b at http://localhost:11434", false)), choices);
        assertEquals(List.of(), AiPage.modelChoices(new AiConfig(home.resolve("none.json")).read()));
    }

    @Test
    void answerBlockHasOneEmptyLineAroundEachPart() {
        assertEquals(List.of("", "1. calc.eval 2+2", "   4", "", "Qwen: It is 4.", "", "      Done.", ""),
                AiPage.answerBlock("1. calc.eval 2+2\n   4  ", "Qwen: ", List.of("", "It is 4.", "\033[38;5;252m", "Done.", "", "")));
        assertEquals(List.of("", "Qwen: Hi.", ""), AiPage.answerBlock("", "Qwen: ", List.of("Hi.")));
    }

    @Test
    void anEmptyAnswerStillNamesTheModel() {
        assertEquals(List.of("", "Qwen:", ""), AiPage.answerBlock("", "Qwen: ", List.of("", "")));
    }

    @Test
    void findsAnInstalledToolOnThePath() throws Exception {
        Path bin = home.resolve("bin");
        java.nio.file.Files.createDirectories(bin);
        Path ollama = java.nio.file.Files.createFile(bin.resolve("ollama"));
        ollama.toFile().setExecutable(true);

        assertEquals(java.util.Optional.of("Ollama"), AiPage.installedTool(bin.toString()));
    }

    @Test
    void noToolOnAnEmptyPath() {
        assertEquals(java.util.Optional.empty(), AiPage.installedTool(home.toString()));
        assertEquals(java.util.Optional.empty(), AiPage.installedTool(""));
    }

    @Test
    void speakerIsTheModelNameWithACapital() {
        assertEquals("Qwen: ", AiPage.speaker("qwen"));
        assertEquals("Claude: ", AiPage.speaker("claude"));
        assertEquals("AI: ", AiPage.speaker(""));
    }

    @Test
    void bannerIsABoxOfTheGivenWidth() {
        List<String> lines = AiPage.banner("claude", "claude -p --mcp-config " + "x".repeat(100), 40).stream()
                .map(line -> line.replaceAll("\033\\[[0-9;]*m", ""))
                .toList();

        assertEquals(4, lines.size());
        assertTrue(lines.get(0).startsWith("┌─ AI ─"), lines.get(0));
        assertEquals("│ claude" + " ".repeat(30) + " │", lines.get(1));
        assertTrue(lines.get(2).endsWith("… │"), lines.get(2));
        assertTrue(lines.stream().allMatch(line -> line.length() == 40), lines.toString());
    }

    @Test
    void bannerWithoutCommandHasThreeLines() {
        assertEquals(3, AiPage.banner("local", "", 30).size());
    }

    @Test
    void addTakesAnEndpointAndAModel() {
        AiConfig.Model model = AiPage.modelFromWords("local", List.of("--endpoint", "http://localhost:11434", "--model", "qwen3:8b"));

        assertEquals(java.net.URI.create("http://localhost:11434"), model.endpoint());
        assertEquals("qwen3:8b", model.remoteModel());
        assertEquals(List.of("ollama", "run", "x"), AiPage.modelFromWords("o", List.of("ollama", "run", "x")).command());
        assertThrows(IllegalArgumentException.class, () -> AiPage.modelFromWords("l", List.of("--endpoint", "http://x")));
        assertThrows(IllegalArgumentException.class, () -> AiPage.modelFromWords("l", List.of("--endpoint", "http://x", "--name", "m")));
    }
}
