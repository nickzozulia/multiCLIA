package core.bench;

import com.fasterxml.jackson.databind.JsonNode;
import core.agent.Chat;
import core.agent.Usage;

import java.io.IOException;
import java.util.List;

@FunctionalInterface
public interface BenchModel {

    record Reply(String text, Usage usage) {}

    Reply reply(List<Chat.Message> messages, JsonNode schema) throws IOException;

    static BenchModel of(Chat chat) {
        return (messages, schema) -> new Reply(chat.reply(messages, schema), Usage.NONE);
    }
}
