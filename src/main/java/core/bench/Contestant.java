package core.bench;

import java.io.IOException;
import java.util.Optional;

public interface Contestant {

    record Memory(long bytes, long vramBytes) {}

    String name();

    String describe();

    BenchModel model();

    default void warmUp() throws IOException {}

    default Optional<Memory> memory() {
        return Optional.empty();
    }

    default void unload() {}
}
