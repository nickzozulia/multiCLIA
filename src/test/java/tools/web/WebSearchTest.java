package tools.web;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static core.ui.configs.AppearanceConfigs.getWebSource;
import static core.ui.configs.AppearanceConfigs.setWebSource;
import static org.junit.jupiter.api.Assertions.*;

class WebSearchTest {

    private static String fixture(String path) throws IOException {
        try (InputStream in = WebSearchTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "missing test resource " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void parsesOllamaResultsAndDropsOnesWithoutALink() throws IOException {
        List<WebSearch.Result> results = WebSearch.parseOllama(fixture("/web/ollama-java25.json"));

        assertEquals(List.of(
                new WebSearch.Result("JDK 25 Release Notes",
                        "https://www.oracle.com/java/technologies/javase/25-relnote-issues.html",
                        "These notes describe important changes, enhancements, removed APIs and features in JDK 25."),
                new WebSearch.Result("", "https://openjdk.org/projects/jdk/25/",
                        "JDK 25 reached General Availability on 16 September 2025.")), results);
    }

    @Test
    void ollamaResponseWithoutResultsIsAnError() {
        IOException e = assertThrows(IOException.class, () -> WebSearch.parseOllama("{\"error\":\"unauthorized\"}"));

        assertTrue(e.getMessage().contains("'results'"), e.getMessage());
    }

    @Test
    void parsesDuckDuckGoResultsWithoutAds() throws IOException {
        List<WebSearch.Result> results = WebSearch.parseDuckDuckGo(fixture("/web/duckduckgo-java25.html"));

        assertEquals(3, results.size());
        assertEquals("JDK 25 Release Notes, Important Changes, and Information - Oracle", results.get(0).title());
        assertEquals("https://www.oracle.com/java/technologies/javase/25-relnote-issues.html", results.get(0).url());
        assertTrue(results.get(0).snippet().startsWith("Java™ SE Development Kit 25 These notes describe"), results.get(0).snippet());
        assertEquals("Consolidated JDK 25 Release Notes - Oracle", results.get(1).title());
        assertTrue(results.stream().noneMatch(result -> result.url().contains("example.org")));
    }

    @Test
    void duckDuckGoPageWithoutResultsGivesAnEmptyList() {
        assertEquals(List.of(), WebSearch.parseDuckDuckGo("<html><body><div class=\"no-results\">No results.</div></body></html>"));
    }

    @Test
    void duckDuckGoKeepsAtMostFiveResults() {
        String block = "<div class=\"result results_links web-result\"><a class=\"result__a\" href=\"https://site%d.example/\">Site %d</a></div>";
        StringBuilder html = new StringBuilder();
        for (int i = 1; i <= 8; i++) html.append(block.formatted(i, i));

        List<WebSearch.Result> results = WebSearch.parseDuckDuckGo(html.toString());

        assertEquals(WebSearch.MAX_RESULTS, results.size());
        assertEquals("https://site5.example/", results.get(4).url());
    }

    @Test
    void realUrlUnwrapsTheDuckDuckGoRedirect() {
        assertEquals("https://example.com/a%20b?x=1",
                WebSearch.realUrl("//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Fa%2520b%3Fx%3D1&rut=abc"));
        assertEquals("https://example.com/", WebSearch.realUrl("https://example.com/"));
        assertNull(WebSearch.realUrl("//duckduckgo.com/y.js?ad_domain=example.org"));
        assertNull(WebSearch.realUrl("javascript:alert(1)"));
    }

    @Test
    void longSnippetIsCut() {
        String json = "{\"results\":[{\"title\":\"t\",\"url\":\"https://a.example/\",\"content\":\"" + "x".repeat(1000) + "\"}]}";

        String snippet = assertDoesNotThrow(() -> WebSearch.parseOllama(json)).get(0).snippet();

        assertEquals(WebSearch.MAX_SNIPPET + 1, snippet.length());
        assertTrue(snippet.endsWith("…"));
    }

    @Test
    void recognisesTheBotCheckPage() {
        assertTrue(WebSearch.looksBlocked(202, ""));
        assertTrue(WebSearch.looksBlocked(200, "<script src=\"/dist/anomaly.js?sv=html\"></script>"));
        assertFalse(WebSearch.looksBlocked(200, "<div class=\"result\"></div>"));
    }

    @Test
    void errorsExplainWhatToDo() {
        assertTrue(WebSearch.duckDuckGoError(202).contains("OLLAMA_API_KEY"));
        assertTrue(WebSearch.duckDuckGoError(202).contains("blocked"));
        assertTrue(WebSearch.duckDuckGoError(500).contains("500"));
        assertTrue(WebSearch.ollamaError(401).contains("settings"));
        assertTrue(WebSearch.ollamaError(429).contains("web.source duckduckgo"));
        assertTrue(WebSearch.ollamaError(402).contains("billing"));
        assertTrue(WebSearch.ollamaError(402).contains("402"));
    }

    @Test
    void formatNumbersTheResults() {
        String text = WebSearch.format("jdk", "DuckDuckGo", List.of(
                new WebSearch.Result("JDK", "https://a.example/", "About JDK"),
                new WebSearch.Result("", "https://b.example/", "")));

        assertEquals("""
                Results for 'jdk' (via DuckDuckGo):

                1. JDK
                   https://a.example/
                   About JDK

                2. https://b.example/
                   https://b.example/""", text);
    }

    @Test
    void formatSaysWhenNothingWasFound() {
        assertEquals("No results for 'zzz' (via Ollama web search)", WebSearch.format("zzz", WebSearch.OLLAMA, List.of()));
    }

    @Test
    void autoUsesOllamaOnlyWithAKey() {
        assertEquals(WebSearch.Source.OLLAMA, WebSearch.chosen(WebSearch.Source.AUTO, true));
        assertEquals(WebSearch.Source.DUCKDUCKGO, WebSearch.chosen(WebSearch.Source.AUTO, false));
        assertEquals(WebSearch.Source.DUCKDUCKGO, WebSearch.chosen(WebSearch.Source.DUCKDUCKGO, true));
        assertEquals(WebSearch.Source.OLLAMA, WebSearch.chosen(WebSearch.Source.OLLAMA, false));
    }

    @Test
    void describesTheSource() {
        assertEquals("auto: DuckDuckGo, no key needed", WebSearch.describeSource(WebSearch.Source.AUTO, false));
        assertEquals("auto: Ollama web search, because OLLAMA_API_KEY is set", WebSearch.describeSource(WebSearch.Source.AUTO, true));
        assertEquals("Ollama web search, but OLLAMA_API_KEY is not set", WebSearch.describeSource(WebSearch.Source.OLLAMA, false));
        assertEquals("DuckDuckGo", WebSearch.describeSource(WebSearch.Source.DUCKDUCKGO, true));
    }

    @Test
    void sourceWordsIgnoreCaseAndSpaces() {
        assertEquals(WebSearch.Source.DUCKDUCKGO, WebSearch.Source.of(" DuckDuckGo ").orElseThrow());
        assertTrue(WebSearch.Source.of("google").isEmpty());
        assertTrue(WebSearch.Source.of(null).isEmpty());
        assertEquals("auto, ollama, duckduckgo", WebSearch.Source.words());
    }

    @Test
    void emptyQueryIsRefusedBeforeAnyRequest() {
        assertThrows(IllegalArgumentException.class, () -> WebSearch.search("   "));
    }

    @Test
    void useSourceSavesTheChoice() {
        String before = getWebSource();
        try {
            String reply = WebApp.useSource("DUCKDUCKGO");

            assertEquals("duckduckgo", getWebSource());
            assertEquals("Search source: DuckDuckGo", reply);
        } finally {
            setWebSource(before);
        }
    }

    @Test
    void useSourceRefusesAnUnknownWord() {
        String before = getWebSource();

        Exception error = assertThrows(IllegalArgumentException.class, () -> WebApp.useSource("google"));

        assertTrue(error.getMessage().contains("auto, ollama, duckduckgo"), error.getMessage());
        assertEquals(before, getWebSource());
    }
}
