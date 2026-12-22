package tools.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import core.agent.Usage;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

public final class ChatEndpoint implements ChatModel {

    public enum Protocol { OLLAMA, CHAT_COMPLETIONS }

    public record Message(String role, String content) {
        public static Message system(String content) { return new Message("system", content); }
        public static Message user(String content) { return new Message("user", content); }
        public static Message assistant(String content) { return new Message("assistant", content); }
    }

    public record Answer(String text, Usage usage) {}

    public record Memory(long bytes, long vramBytes) {}

    static final int CONTEXT_TOKENS = 16_384;
    static final int MAX_JSON_TOKENS = 2_048;
    static final String KEEP_ALIVE = "30m";
    static final java.time.Duration WARM_UP_TIMEOUT = java.time.Duration.ofSeconds(120);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final String name;
    private final URI endpoint;
    private final String model;
    private final Duration timeout;

    public ChatEndpoint(String name, URI endpoint, String model, Duration timeout) {
        this.name = name;
        this.endpoint = endpoint;
        this.model = model;
        this.timeout = timeout;
    }

    @Override
    public String name() {
        return name;
    }

    public String model() {
        return model;
    }

    public URI endpoint() {
        return endpoint;
    }

    public Protocol protocol() {
        return protocolOf(endpoint);
    }

    static Protocol protocolOf(URI endpoint) {
        String path = endpoint.getPath() == null ? "" : endpoint.getPath().replaceAll("/+$", "");
        return path.endsWith("/v1") ? Protocol.CHAT_COMPLETIONS : Protocol.OLLAMA;
    }

    @Override
    public String reply(String prompt) throws IOException {
        return reply(List.of(Message.user(prompt)), null, null, timeout);
    }

    public String reply(List<Message> messages, JsonNode schema, Boolean think, Duration wait) throws IOException {
        return answer(messages, schema, think, wait).text();
    }

    public Answer answer(List<Message> messages, JsonNode schema, Boolean think, Duration wait) throws IOException {
        String body = requestBody(protocol(), model, messages, schema, think);
        HttpRequest request = HttpRequest.newBuilder(url())
                .timeout(wait)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response;
        long start = System.nanoTime();
        try {
            response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (ConnectException e) {
            throw new IOException(unreachable());
        } catch (HttpTimeoutException e) {
            throw new IOException("Model '" + name + "' gave no answer in " + wait.toSeconds() + " s");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while waiting for model '" + name + "'", e);
        } catch (IOException e) {
            if (e.getCause() instanceof ConnectException) throw new IOException(unreachable());
            throw e;
        }
        long wall = System.nanoTime() - start;
        String text = answerOf(protocol(), model, response.statusCode(), response.body());
        return new Answer(text, usageOf(protocol(), response.body(), wall));
    }

    public void unload() {
        if (protocol() != Protocol.OLLAMA) return;
        String base = endpoint.toString().replaceAll("/+$", "");
        String body = MAPPER.createObjectNode().put("model", model).put("keep_alive", 0).toString();
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/generate"))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        try {
            CLIENT.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException ignored) {
        }
    }

    public Optional<Memory> memory() {
        if (protocol() != Protocol.OLLAMA) return Optional.empty();
        String base = endpoint.toString().replaceAll("/+$", "");
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/ps")).timeout(Duration.ofSeconds(5)).GET().build();
        try {
            HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return response.statusCode() == 200 ? memoryOf(model, response.body()) : Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    static Optional<Memory> memoryOf(String model, String body) {
        try {
            for (JsonNode loaded : MAPPER.readTree(body).path("models")) {
                if (model.equals(loaded.path("name").asText()) || model.equals(loaded.path("model").asText())) {
                    return Optional.of(new Memory(loaded.path("size").asLong(), loaded.path("size_vram").asLong()));
                }
            }
        } catch (JsonProcessingException e) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    static Usage usageOf(Protocol protocol, String body, long wallNanos) {
        JsonNode root;
        try {
            root = MAPPER.readTree(body);
        } catch (JsonProcessingException e) {
            return new Usage(0, 0, 0, wallNanos);
        }
        if (protocol == Protocol.OLLAMA) {
            long generation = root.path("eval_duration").asLong(0);
            long total = root.path("total_duration").asLong(0);
            return new Usage(root.path("prompt_eval_count").asLong(0), root.path("eval_count").asLong(0),
                    generation, total > 0 ? total : wallNanos);
        }
        JsonNode usage = root.path("usage");
        long output = usage.path("completion_tokens").asLong(0);
        return new Usage(usage.path("prompt_tokens").asLong(0), output, output > 0 ? wallNanos : 0, wallNanos);
    }

    public void warmUp(List<Message> messages) throws IOException {
        if (protocol() != Protocol.OLLAMA) return;
        ObjectNode body;
        try {
            body = (ObjectNode) MAPPER.readTree(requestBody(protocol(), model, messages, null, false));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        ((ObjectNode) body.path("options")).put("num_predict", 1);
        HttpRequest request = HttpRequest.newBuilder(url())
                .timeout(WARM_UP_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        try {
            CLIENT.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private URI url() {
        String base = endpoint.toString().replaceAll("/+$", "");
        return URI.create(base + (protocol() == Protocol.OLLAMA ? "/api/chat" : "/chat/completions"));
    }

    private String unreachable() {
        String hint = protocol() == Protocol.OLLAMA ? ". Start it with: ollama serve" : ". Is the server running?";
        return "Cannot reach the model at " + endpoint + hint;
    }

    static String requestBody(Protocol protocol, String model, List<Message> messages, JsonNode schema, Boolean think) {
        ObjectNode body = MAPPER.createObjectNode();
        body.put("model", model);
        body.put("stream", false);
        ArrayNode list = body.putArray("messages");
        for (Message message : messages) {
            list.addObject().put("role", message.role()).put("content", message.content());
        }
        if (protocol == Protocol.OLLAMA) {
            body.put("keep_alive", KEEP_ALIVE);
            ObjectNode options = body.putObject("options");
            options.put("num_ctx", CONTEXT_TOKENS);
            if (schema != null) options.put("num_predict", MAX_JSON_TOKENS);
            if (schema != null) body.set("format", schema);
            if (think != null) body.put("think", think);
        } else if (schema != null) {
            body.put("max_tokens", MAX_JSON_TOKENS);
            ObjectNode format = body.putObject("response_format");
            format.put("type", "json_schema");
            ObjectNode jsonSchema = format.putObject("json_schema");
            jsonSchema.put("name", "answer");
            jsonSchema.set("schema", schema);
        }
        try {
            return MAPPER.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static String answerOf(Protocol protocol, String model, int status, String body) throws IOException {
        JsonNode root;
        try {
            root = MAPPER.readTree(body);
        } catch (JsonProcessingException e) {
            throw new IOException("The model server answered with HTTP " + status + " and no JSON");
        }
        String error = root.path("error").isObject() ? root.path("error").path("message").asText() : root.path("error").asText("");
        if (status == 404 || error.contains("not found")) {
            if (protocol == Protocol.OLLAMA) {
                throw new IOException("Model '" + model + "' is not downloaded. Run: ollama pull " + model);
            }
            throw new IOException("The server has no model '" + model + "'" + (error.isEmpty() ? "" : ": " + error));
        }
        if (status >= 400 || !error.isEmpty()) {
            throw new IOException("The model server answered with HTTP " + status + (error.isEmpty() ? "" : ": " + error));
        }
        JsonNode content = protocol == Protocol.OLLAMA
                ? root.path("message").path("content")
                : root.path("choices").path(0).path("message").path("content");
        if (!content.isTextual()) throw new IOException("The model server sent an answer without text");
        return content.asText().strip();
    }
}
