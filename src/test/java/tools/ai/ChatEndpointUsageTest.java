package tools.ai;

import core.agent.Usage;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ChatEndpointUsageTest {

    @Test
    void readsOllamaTokensAndTimes() {
        String body = "{\"message\":{\"content\":\"hi\"},\"prompt_eval_count\":1200,\"eval_count\":80,"
                + "\"eval_duration\":2000000000,\"total_duration\":3500000000}";

        Usage usage = ChatEndpoint.usageOf(ChatEndpoint.Protocol.OLLAMA, body, 4_000_000_000L);

        assertEquals(new Usage(1200, 80, 2_000_000_000L, 3_500_000_000L), usage);
        assertEquals(40.0, usage.tokensPerSecond(), 1e-9);
    }

    @Test
    void ollamaWithoutCountsKeepsTheWallTime() {
        Usage usage = ChatEndpoint.usageOf(ChatEndpoint.Protocol.OLLAMA, "{\"message\":{\"content\":\"hi\"}}", 1_500_000_000L);

        assertEquals(new Usage(0, 0, 0, 1_500_000_000L), usage);
        assertTrue(Double.isNaN(usage.tokensPerSecond()));
    }

    @Test
    void chatCompletionsUseTheWallTimeForSpeed() {
        String body = "{\"choices\":[{\"message\":{\"content\":\"hi\"}}],\"usage\":{\"prompt_tokens\":50,\"completion_tokens\":30}}";

        Usage usage = ChatEndpoint.usageOf(ChatEndpoint.Protocol.CHAT_COMPLETIONS, body, 3_000_000_000L);

        assertEquals(new Usage(50, 30, 3_000_000_000L, 3_000_000_000L), usage);
        assertEquals(10.0, usage.tokensPerSecond(), 1e-9);
    }

    @Test
    void brokenBodyGivesOnlyTheWallTime() {
        assertEquals(new Usage(0, 0, 0, 7), ChatEndpoint.usageOf(ChatEndpoint.Protocol.OLLAMA, "not json", 7));
    }

    @Test
    void findsTheLoadedModelMemory() {
        String ps = "{\"models\":[{\"name\":\"llama3.1:8b\",\"model\":\"llama3.1:8b\",\"size\":1,\"size_vram\":1},"
                + "{\"name\":\"qwen3:8b\",\"model\":\"qwen3:8b\",\"size\":6200000000,\"size_vram\":5900000000}]}";

        assertEquals(Optional.of(new ChatEndpoint.Memory(6_200_000_000L, 5_900_000_000L)), ChatEndpoint.memoryOf("qwen3:8b", ps));
        assertEquals(Optional.empty(), ChatEndpoint.memoryOf("mistral:7b", ps));
        assertEquals(Optional.empty(), ChatEndpoint.memoryOf("qwen3:8b", "{\"models\":[]}"));
        assertEquals(Optional.empty(), ChatEndpoint.memoryOf("qwen3:8b", "oops"));
    }

    @Test
    void usageAddsUp() {
        assertEquals(new Usage(3, 5, 7, 9), new Usage(1, 2, 3, 4).plus(new Usage(2, 3, 4, 5)));
        assertEquals(new Usage(1, 2, 3, 4), Usage.NONE.plus(new Usage(1, 2, 3, 4)));
    }
}
