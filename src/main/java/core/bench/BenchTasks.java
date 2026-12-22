package core.bench;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.PatternSyntaxException;

public final class BenchTasks {

    public static final String BUILT_IN = "agent";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private BenchTasks() {}

    public static List<BenchTask> builtIn() {
        try (InputStream in = BenchTasks.class.getResourceAsStream("/bench/" + BUILT_IN + ".json")) {
            if (in == null) throw new IllegalStateException("Built-in bench tasks are missing");
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Built-in bench tasks are broken: " + e.getMessage(), e);
        }
    }

    public static List<BenchTask> parse(String json) throws IOException {
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IOException("Not valid JSON: " + e.getOriginalMessage()
                    + (e.getLocation() == null ? "" : " (line " + e.getLocation().getLineNr() + ")"));
        }
        JsonNode tasks = root == null ? null : root.get("tasks");
        if (tasks == null || !tasks.isArray()) throw new IOException("Expected an object with a \"tasks\" list");
        List<BenchTask> result = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < tasks.size(); i++) {
            JsonNode task = tasks.get(i);
            String where = "task " + (i + 1);
            String id = text(task, "id", where);
            where += " (" + id + ")";
            if (!ids.add(id)) throw new IOException(where + ": the id is used twice");
            String goal = text(task, "goal", where);
            List<BenchTask.Check> answer = answer(task.get("answer"), where);
            JsonNode steps = task.get("steps");
            if (steps == null && answer.isEmpty()) throw new IOException(where + ": give \"steps\", \"answer\" or both");
            JsonNode hard = task.get("hard");
            if (hard != null && !hard.isBoolean()) throw new IOException(where + ": \"hard\" must be true or false");
            result.add(new BenchTask(id, goal, steps == null ? null : steps(steps, where), stubs(task.get("stubs"), where),
                    hard == null ? id.startsWith("hard-") : hard.asBoolean(), answer));
        }
        if (result.isEmpty()) throw new IOException("The \"tasks\" list is empty");
        return result;
    }

    private static List<BenchTask.Check> answer(JsonNode answer, String where) throws IOException {
        if (answer == null) return List.of();
        List<BenchTask.Check> checks = new ArrayList<>();
        if (answer.isArray()) {
            if (answer.isEmpty()) throw new IOException(where + " answer: the list is empty");
            for (int i = 0; i < answer.size(); i++) checks.add(answerCheck(answer.get(i), where + " answer check " + (i + 1)));
        } else {
            checks.add(answerCheck(answer, where + " answer"));
        }
        return checks;
    }

    private static BenchTask.Check answerCheck(JsonNode node, String where) throws IOException {
        BenchTask.Check check = check(node, where);
        if (check.optional()) throw new IOException(where + ": \"maybe\" makes no sense for an answer");
        return check;
    }

    private static List<BenchTask.Step> steps(JsonNode steps, String where) throws IOException {
        if (!steps.isArray()) throw new IOException(where + ": \"steps\" must be a list (empty means: no actions allowed)");
        List<BenchTask.Step> result = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            JsonNode step = steps.get(i);
            String at = where + " step " + (i + 1);
            String action = text(step, "action", at);
            List<BenchTask.Check> checks = new ArrayList<>();
            JsonNode args = step.get("args");
            if (args != null) {
                if (!args.isArray()) throw new IOException(at + ": \"args\" must be a list");
                for (int j = 0; j < args.size(); j++) checks.add(check(args.get(j), at + " argument " + (j + 1)));
            }
            BenchTask.Step parsed = new BenchTask.Step(action, checks, false);
            result.add(step.path("optional").asBoolean(false) ? BenchTask.optional(parsed) : parsed);
        }
        return result;
    }

    private static BenchTask.Check check(JsonNode node, String where) throws IOException {
        if (node == null || !node.isObject() || node.size() != 1) {
            throw new IOException(where + ": expected one of {\"is\": …}, {\"has\": …}, {\"oneOf\": […]}, {\"matches\": regex}, {\"not\": {…}}, {\"any\": true}, {\"maybe\": {…}}");
        }
        String kind = node.fieldNames().next();
        JsonNode value = node.get(kind);
        return switch (kind) {
            case "is" -> BenchTask.is(single(value, where, kind));
            case "has" -> BenchTask.has(words(value, where, kind));
            case "oneOf" -> BenchTask.oneOf(words(value, where, kind));
            case "matches" -> regex(value, where);
            case "not" -> BenchTask.not(check(value, where));
            case "any" -> BenchTask.any();
            case "maybe" -> BenchTask.maybe(check(value, where));
            default -> throw new IOException(where + ": unknown check \"" + kind + "\"");
        };
    }

    private static BenchTask.Check regex(JsonNode value, String where) throws IOException {
        String regex = single(value, where, "matches");
        try {
            return BenchTask.matches(regex);
        } catch (PatternSyntaxException e) {
            throw new IOException(where + ": bad regex \"" + regex + "\": " + e.getDescription());
        }
    }

    public static String unknownActions(List<BenchTask> tasks, Collection<String> known) {
        List<String> problems = new ArrayList<>();
        for (BenchTask task : tasks) {
            Set<String> used = new LinkedHashSet<>(task.stubs().keySet());
            if (task.checksSteps()) task.expected().forEach(step -> used.add(step.action()));
            for (String action : used) {
                if (!known.contains(action)) problems.add(task.id() + ": " + action);
            }
        }
        if (problems.isEmpty()) return null;
        return "Unknown actions in the tasks (see help for the list): " + String.join(", ", problems);
    }

    public static String name(String json, String fallback) {
        try {
            JsonNode name = MAPPER.readTree(json).get("name");
            return name != null && name.isTextual() && !name.asText().isBlank() ? name.asText().strip() : fallback;
        } catch (JsonProcessingException e) {
            return fallback;
        }
    }

    private static Map<String, Function<List<String>, String>> stubs(JsonNode stubs, String where) throws IOException {
        Map<String, Function<List<String>, String>> result = new LinkedHashMap<>();
        if (stubs == null) return result;
        if (!stubs.isObject()) throw new IOException(where + ": \"stubs\" must be an object of action → output");
        for (var fields = stubs.fields(); fields.hasNext(); ) {
            var field = fields.next();
            result.put(field.getKey(), stub(field.getValue(), where + " stub " + field.getKey()));
        }
        return result;
    }

    private static Function<List<String>, String> stub(JsonNode node, String where) throws IOException {
        if (node.isTextual()) {
            String text = node.asText();
            return args -> text;
        }
        if (node.has("template")) {
            String template = single(node.get("template"), where, "template");
            return args -> fill(template, args);
        }
        if (node.has("cases")) {
            JsonNode cases = node.get("cases");
            if (!cases.isArray()) throw new IOException(where + ": \"cases\" must be a list");
            List<String[]> rules = new ArrayList<>();
            for (JsonNode rule : cases) {
                boolean exact = rule.has("is");
                if (exact == rule.has("has")) throw new IOException(where + ": each case needs either \"is\" or \"has\"");
                String kind = exact ? "is" : "has";
                rules.add(new String[]{kind, single(rule.get(kind), where, kind).strip().toLowerCase(Locale.ROOT), single(rule.get("then"), where, "then")});
            }
            String otherwise = single(node.get("else"), where, "else");
            return args -> {
                String first = args.isEmpty() ? "" : args.get(0).strip().toLowerCase(Locale.ROOT);
                for (String[] rule : rules) {
                    if (rule[0].equals("is") ? first.equals(rule[1]) : first.contains(rule[1])) return fill(rule[2], args);
                }
                return fill(otherwise, args);
            };
        }
        throw new IOException(where + ": expected text, {\"template\": …} or {\"cases\": [{\"is\" or \"has\": …, \"then\": …}], \"else\": …}");
    }

    static String fill(String template, List<String> args) {
        String result = template;
        for (int i = 0; i < 10; i++) {
            String marker = "{" + i + "}";
            if (result.contains(marker)) result = result.replace(marker, i < args.size() ? args.get(i) : "?");
        }
        return result;
    }

    private static String text(JsonNode node, String field, String where) throws IOException {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IOException(where + ": \"" + field + "\" must be a non-empty text");
        }
        return value.asText();
    }

    private static String single(JsonNode value, String where, String kind) throws IOException {
        if (value == null || !value.isTextual()) throw new IOException(where + ": \"" + kind + "\" must be a text");
        return value.asText();
    }

    private static String[] words(JsonNode value, String where, String kind) throws IOException {
        if (value != null && value.isTextual()) return new String[]{value.asText()};
        if (value == null || !value.isArray() || value.isEmpty()) throw new IOException(where + ": \"" + kind + "\" must be a text or a list of texts");
        String[] result = new String[value.size()];
        for (int i = 0; i < value.size(); i++) {
            if (!value.get(i).isTextual()) throw new IOException(where + ": \"" + kind + "\" must hold only texts");
            result[i] = value.get(i).asText();
        }
        return result;
    }
}
