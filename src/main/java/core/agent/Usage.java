package core.agent;

public record Usage(long promptTokens, long outputTokens, long generationNanos, long totalNanos) {

    public static final Usage NONE = new Usage(0, 0, 0, 0);

    public Usage plus(Usage other) {
        return new Usage(promptTokens + other.promptTokens, outputTokens + other.outputTokens,
                generationNanos + other.generationNanos, totalNanos + other.totalNanos);
    }

    public double tokensPerSecond() {
        return generationNanos <= 0 || outputTokens <= 0 ? Double.NaN : outputTokens * 1e9 / generationNanos;
    }
}
