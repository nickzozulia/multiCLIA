package core.bench;

import java.io.IOException;
import java.util.List;

public interface BenchRunner {

    String name();

    Result run(BenchTask task) throws IOException;

    record Result(List<BenchTask.Call> calls, int modelCalls, String note, List<String> transcript) {}
}
