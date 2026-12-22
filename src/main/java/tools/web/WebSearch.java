package tools.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import tools.network.NetworkInfo;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static core.ui.configs.ApiConfigs.getApiKey;
import static core.ui.configs.AppearanceConfigs.getWebSource;

final class WebSearch {

    static final String API_KEY_NAME = "OLLAMA_API_KEY";
    static final String OLLAMA = "Ollama web search";
    static final String DUCKDUCKGO = "DuckDuckGo";
    static final int MAX_RESULTS = 5;
    static final int MAX_SNIPPET = 400;
    private static final String OLLAMA_URL = "https://ollama.com/api/web_search";
    private static final String DUCKDUCKGO_URL = "https://html.duckduckgo.com/html/";
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.DOTALL;
    private static final Pattern RESULT = Pattern.compile(
            "<div[^>]*class=\"([^\"]*\\bresult\\b[^\"]*)\"[^>]*>(.*?)(?=<div[^>]*class=\"[^\"]*\\bresult\\b[^\"]*\"|$)", FLAGS);
    private static final Pattern LINK = Pattern.compile("<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]*)\"[^>]*>(.*?)</a>", FLAGS);
    private static final Pattern SNIPPET = Pattern.compile("class=\"result__snippet\"[^>]*>(.*?)</(a|div|td)>", FLAGS);
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private static final ObjectMapper MAPPER = new ObjectMapper();

    record Result(String title, String url, String snippet) {}

    enum Source {
        AUTO("auto"), OLLAMA("ollama"), DUCKDUCKGO("duckduckgo");

        final String word;

        Source(String word) {
            this.word = word;
        }

        static Optional<Source> of(String word) {
            String wanted = word == null ? "" : word.strip().toLowerCase(Locale.ROOT);
            return Arrays.stream(values()).filter(source -> source.word.equals(wanted)).findFirst();
        }

        static String words() {
            return String.join(", ", Arrays.stream(values()).map(source -> source.word).toList());
        }
    }

    private WebSearch() {}

    static String search(String query) throws IOException {
        String wanted = query == null ? "" : query.strip();
        if (wanted.isEmpty()) throw new IllegalArgumentException("Nothing to search for");
        Optional<String> key = getApiKey(API_KEY_NAME);
        Source source = chosen(Source.of(getWebSource()).orElse(Source.AUTO), key.isPresent());
        if (source == Source.OLLAMA) {
            String apiKey = key.orElseThrow(() -> new IllegalStateException(API_KEY_NAME
                    + " is not set. Get a free key at ollama.com/settings/keys and add it in settings → api,"
                    + " or switch to DuckDuckGo: web.source duckduckgo"));
            return format(wanted, OLLAMA, parseOllama(askOllama(wanted, apiKey)));
        }
        return format(wanted, DUCKDUCKGO, askDuckDuckGo(wanted));
    }

    static Source chosen(Source setting, boolean hasKey) {
        if (setting != Source.AUTO) return setting;
        return hasKey ? Source.OLLAMA : Source.DUCKDUCKGO;
    }

    static String describeSource(Source setting, boolean hasKey) {
        Source used = chosen(setting, hasKey);
        String name = used == Source.OLLAMA ? OLLAMA : DUCKDUCKGO;
        if (setting == Source.AUTO) {
            return "auto: " + name + (hasKey ? ", because " + API_KEY_NAME + " is set" : ", no key needed");
        }
        return name + (used == Source.OLLAMA && !hasKey ? ", but " + API_KEY_NAME + " is not set" : "");
    }

    static String currentSource() {
        return describeSource(Source.of(getWebSource()).orElse(Source.AUTO), getApiKey(API_KEY_NAME).isPresent());
    }

    private static String askOllama(String query, String apiKey) throws IOException {
        String body = MAPPER.createObjectNode().put("query", query).put("max_results", MAX_RESULTS).toString();
        HttpRequest request = HttpRequest.newBuilder(URI.create(OLLAMA_URL))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = send(request, "ollama.com");
        if (response.statusCode() / 100 != 2) throw new IOException(ollamaError(response.statusCode()));
        return response.body();
    }

    private static List<Result> askDuckDuckGo(String query) throws IOException {
        String form = "q=" + URLEncoder.encode(query, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(DUCKDUCKGO_URL))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", "Mozilla/5.0 (compatible; MultiCLIA)")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "text/html")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> response = send(request, "duckduckgo.com");
        if (response.statusCode() / 100 != 2) throw new IOException(duckDuckGoError(response.statusCode()));
        if (looksBlocked(response.statusCode(), response.body())) throw new IOException(duckDuckGoError(202));
        return parseDuckDuckGo(response.body());
    }

    private static HttpResponse<String> send(HttpRequest request, String host) throws IOException {
        try {
            return CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new IOException(host + " did not answer in time");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Search was interrupted", e);
        } catch (IOException e) {
            if (e instanceof UnknownHostException || e.getCause() instanceof UnknownHostException
                    || e instanceof java.net.ConnectException) {
                throw new IOException("Cannot reach " + host + ". Check the internet connection");
            }
            throw e;
        }
    }

    static boolean looksBlocked(int status, String html) {
        return status == 202 || html.contains("anomaly.js") || html.contains("anomaly-modal");
    }

    static String ollamaError(int code) {
        return switch (code) {
            case 401, 403 -> "Ollama rejected " + API_KEY_NAME + ". Replace it in settings → api";
            case 402 -> "Ollama web search needs paid usage on this account (HTTP 402). Check usage and billing at"
                    + " ollama.com/settings, or use DuckDuckGo: web.source duckduckgo";
            case 429 -> "Ollama web search limit is reached. Try again later, or use DuckDuckGo: web.source duckduckgo";
            default -> "Ollama web search failed. HTTP Code: " + code;
        };
    }

    static String duckDuckGoError(int code) {
        if (code == 202 || code == 403 || code == 429) {
            return "DuckDuckGo blocked the search as automated (HTTP " + code + "). Wait a few minutes, or add a free "
                    + API_KEY_NAME + " from ollama.com/settings/keys in settings → api";
        }
        return "DuckDuckGo search failed. HTTP Code: " + code;
    }

    static List<Result> parseOllama(String json) throws IOException {
        JsonNode results = MAPPER.readTree(json).get("results");
        if (results == null || !results.isArray()) throw new IOException("Unexpected response: missing 'results'");
        List<Result> found = new ArrayList<>();
        for (JsonNode result : results) {
            String url = result.path("url").asText("").strip();
            if (url.isEmpty()) continue;
            found.add(new Result(oneLine(result.path("title").asText("")), url, oneLine(result.path("content").asText(""))));
            if (found.size() == MAX_RESULTS) break;
        }
        return found;
    }

    static List<Result> parseDuckDuckGo(String html) {
        List<Result> found = new ArrayList<>();
        Matcher result = RESULT.matcher(html);
        while (result.find() && found.size() < MAX_RESULTS) {
            if (result.group(1).contains("result--ad")) continue;
            Matcher link = LINK.matcher(result.group(2));
            if (!link.find()) continue;
            String url = realUrl(PageText.decode(link.group(1)));
            if (url == null) continue;
            Matcher snippet = SNIPPET.matcher(result.group(2));
            found.add(new Result(textOf(link.group(2)), url, snippet.find() ? textOf(snippet.group(1)) : ""));
        }
        return found;
    }

    static String realUrl(String href) {
        String link = href.startsWith("//") ? "https:" + href : href;
        URI uri;
        try {
            uri = URI.create(link);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (uri.getHost() != null && uri.getHost().endsWith("duckduckgo.com")) {
            String query = uri.getRawQuery();
            if (query == null) return null;
            for (String part : query.split("&")) {
                if (part.startsWith("uddg=")) return webAddress(URLDecoder.decode(part.substring(5), StandardCharsets.UTF_8));
            }
            return null;
        }
        return webAddress(link);
    }

    private static String webAddress(String link) {
        try {
            NetworkInfo.requireWebAddress(link);
            return link;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String textOf(String html) {
        return oneLine(PageText.decode(TAG.matcher(html).replaceAll("")));
    }

    private static String oneLine(String text) {
        String line = SPACES.matcher(text).replaceAll(" ").strip();
        return line.length() > MAX_SNIPPET ? line.substring(0, MAX_SNIPPET).strip() + "…" : line;
    }

    static String format(String query, String source, List<Result> results) {
        if (results.isEmpty()) return "No results for '" + query + "' (via " + source + ")";
        StringBuilder text = new StringBuilder("Results for '" + query + "' (via " + source + "):");
        for (int i = 0; i < results.size(); i++) {
            Result result = results.get(i);
            text.append("\n\n").append(i + 1).append(". ").append(result.title().isEmpty() ? result.url() : result.title())
                    .append('\n').append("   ").append(result.url());
            if (!result.snippet().isEmpty()) text.append('\n').append("   ").append(result.snippet());
        }
        return text.toString();
    }
}
