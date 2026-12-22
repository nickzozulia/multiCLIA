package core.bench;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

public record BenchTask(String id, String goal, List<Step> expected, Map<String, Function<List<String>, String>> stubs,
                        boolean hard, List<Check> answer) {

    public BenchTask {
        expected = expected == null ? null : List.copyOf(expected);
        stubs = Map.copyOf(stubs);
        answer = List.copyOf(answer);
    }

    public BenchTask(String id, String goal, List<Step> expected, Map<String, Function<List<String>, String>> stubs) {
        this(id, goal, expected, stubs, id.startsWith("hard-"), List.of());
    }

    public boolean checksSteps() {
        return expected != null;
    }

    public record Call(String action, List<String> args) {
        @Override
        public String toString() {
            return action + (args.isEmpty() ? "" : " " + String.join(" | ", args));
        }
    }

    public interface Check {
        boolean matches(String value);

        boolean optional();

        String describe();
    }

    public record Step(String action, List<Check> args, boolean optional) {
        public Step {
            args = List.copyOf(args);
        }
    }

    public static Step step(String action, Check... args) {
        return new Step(action, List.of(args), false);
    }

    public static Step optional(Step step) {
        return new Step(step.action(), step.args(), true);
    }

    public static Check is(String expected) {
        return check("= " + expected, false, value -> value.strip().equalsIgnoreCase(expected));
    }

    public static Check has(String... parts) {
        return check("contains " + String.join(" & ", parts), false, value -> {
            String lower = value.toLowerCase(Locale.ROOT);
            return Arrays.stream(parts).allMatch(part -> lower.contains(part.toLowerCase(Locale.ROOT)));
        });
    }

    public static Check oneOf(String... options) {
        return check("one of " + String.join("/", options), false,
                value -> Arrays.stream(options).anyMatch(option -> value.strip().equalsIgnoreCase(option)));
    }

    public static Check matches(String regex) {
        Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL);
        return check("matches /" + regex + "/", false, value -> pattern.matcher(value).find());
    }

    public static Check not(Check inner) {
        return check("not " + inner.describe(), false, value -> !inner.matches(value));
    }

    public static Check any() {
        return check("anything", false, value -> !value.isBlank());
    }

    public static Check maybe(Check inner) {
        return check("optional " + inner.describe(), true, inner::matches);
    }

    private static Check check(String description, boolean optional, Predicate<String> test) {
        return new Check() {
            @Override public boolean matches(String value) { return value != null && test.test(value); }
            @Override public boolean optional() { return optional; }
            @Override public String describe() { return description; }
        };
    }

    public String output(Call call) {
        Function<List<String>, String> stub = stubs.get(call.action());
        if (stub != null) return stub.apply(call.args());
        return "Done.";
    }

    public String answerMismatch(String reply) {
        if (answer.isEmpty()) return null;
        if (reply == null) return "no final answer";
        for (Check check : answer) {
            if (!check.matches(reply)) return "answer '" + shorten(reply) + "', expected " + check.describe();
        }
        return null;
    }

    public String mismatch(List<Call> calls) {
        if (expected == null) return null;
        List<Integer> optional = new ArrayList<>();
        for (int i = 0; i < expected.size(); i++) if (expected.get(i).optional()) optional.add(i);
        String firstProblem = null;
        for (int mask = 0; mask < 1 << optional.size(); mask++) {
            List<Step> variant = new ArrayList<>();
            for (int i = 0; i < expected.size(); i++) {
                int index = optional.indexOf(i);
                if (index < 0 || (mask & 1 << index) != 0) variant.add(expected.get(i));
            }
            String problem = mismatch(variant, calls);
            if (problem == null) return null;
            if (mask == 0) firstProblem = problem;
        }
        return firstProblem;
    }

    private static String mismatch(List<Step> expected, List<Call> calls) {
        if (calls.size() != expected.size()) {
            return calls.size() + " actions instead of " + expected.size();
        }
        for (int i = 0; i < calls.size(); i++) {
            Call call = calls.get(i);
            Step step = expected.get(i);
            if (!call.action().equals(step.action())) return "step " + (i + 1) + ": " + call.action() + " instead of " + step.action();
            List<String> args = new ArrayList<>(call.args());
            int required = (int) step.args().stream().filter(a -> !a.optional()).count();
            if (args.size() < required || args.size() > step.args().size()) {
                return "step " + (i + 1) + ": " + args.size() + " arguments " + args;
            }
            for (int j = 0; j < args.size(); j++) {
                if (!step.args().get(j).matches(args.get(j))) {
                    return "step " + (i + 1) + " argument " + (j + 1) + ": '" + shorten(args.get(j)) + "', expected " + step.args().get(j).describe();
                }
            }
        }
        return null;
    }

    private static String shorten(String text) {
        String single = text.replace("\n", " / ");
        return single.length() > 60 ? single.substring(0, 60) + "…" : single;
    }
}
