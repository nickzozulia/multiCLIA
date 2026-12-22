package core.bench;

import com.fasterxml.jackson.databind.JsonNode;
import core.agent.Chat;
import core.agent.Usage;

import java.io.IOException;
import java.util.List;

public final class Meter implements Chat {

    private final BenchModel model;
    private int calls;
    private Usage usage = Usage.NONE;

    public Meter(BenchModel model) {
        this.model = model;
    }

    @Override
    public String reply(List<Message> messages, JsonNode schema) throws IOException {
        calls++;
        BenchModel.Reply reply = model.reply(messages, schema);
        usage = usage.plus(reply.usage());
        return reply.text();
    }

    public int calls() {
        return calls;
    }

    public Usage usage() {
        return usage;
    }
}
