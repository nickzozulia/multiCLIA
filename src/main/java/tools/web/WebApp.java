package tools.web;

import core.app.Action;
import core.app.Param;
import tools.ActionApp;

import java.util.List;

import static core.ui.configs.AppearanceConfigs.setWebSource;

public final class WebApp extends ActionApp {

    public WebApp() {
        super("web", "Web", "Search the web and read the text of web pages");
    }

    @Override
    protected String intro() {
        return "Search the web and read the text of web pages. Search source: " + WebSearch.currentSource();
    }

    @Override
    public List<Action> actions() {
        return List.of(
                new Action("search", "Search the web: title, link and a short text of the top results. Use web.read on a link for the whole page",
                        List.of(Param.rest("query", "What to search for")),
                        args -> WebSearch.search(args.require("query"))),
                new Action("read", "Title and text of a web page, without the HTML",
                        List.of(Param.required("url", "Address starting with http:// or https://")),
                        args -> WebReader.read(args.require("url"))),
                new Action("source", "Choose where web.search looks: auto (Ollama web search with OLLAMA_API_KEY, DuckDuckGo without), ollama or duckduckgo",
                        List.of(Param.required("source", WebSearch.Source.words())),
                        args -> useSource(args.require("source"))).changing());
    }

    static String useSource(String word) {
        WebSearch.Source source = WebSearch.Source.of(word).orElseThrow(() -> new IllegalArgumentException(
                "Unknown search source '" + word + "'. Use one of: " + WebSearch.Source.words()));
        setWebSource(source.word);
        return "Search source: " + WebSearch.currentSource();
    }
}
