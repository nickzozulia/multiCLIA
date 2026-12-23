package core.ui.input;

import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoryTest {

    @TempDir
    Path home;

    private final List<Terminal> terminals = new ArrayList<>();

    @AfterEach
    void closeTerminals() throws Exception {
        for (Terminal terminal : terminals) terminal.close();
    }

    private LineReader reader() throws Exception {
        Terminal terminal = TerminalBuilder.builder().dumb(true)
                .streams(new ByteArrayInputStream(new byte[0]), new ByteArrayOutputStream()).build();
        terminals.add(terminal);
        return LineReaderBuilder.builder().terminal(terminal).build();
    }

    private static List<String> lines(LineReader reader) {
        List<String> lines = new ArrayList<>();
        reader.getHistory().forEach(entry -> lines.add(entry.line()));
        return lines;
    }

    @Test
    void commandsComeBackAfterARestart() throws Exception {
        Path file = home.resolve("nested").resolve(ConsoleInput.HISTORY_FILE);
        LineReader first = reader();
        ConsoleInput.keepHistory(first, file);

        first.getHistory().add("time.now UTC");
        first.getHistory().add("qr.make github.com");
        LineReader second = reader();
        ConsoleInput.keepHistory(second, file);

        assertEquals(List.of("time.now UTC", "qr.make github.com"), lines(second));
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "POSIX permissions")
    void theFileIsPrivate() throws Exception {
        Path file = home.resolve(ConsoleInput.HISTORY_FILE);

        ConsoleInput.keepHistory(reader(), file);

        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
    }

    @Test
    void aLineStartingWithASpaceIsNotKept() throws Exception {
        Path file = home.resolve(ConsoleInput.HISTORY_FILE);
        LineReader first = reader();
        ConsoleInput.keepHistory(first, file);

        first.getHistory().add(" secret text");
        first.getHistory().add("help");
        LineReader second = reader();
        ConsoleInput.keepHistory(second, file);

        assertEquals(List.of("help"), lines(second));
    }

    @Test
    void onlyTheLastLinesAreKept() throws Exception {
        Path file = home.resolve(ConsoleInput.HISTORY_FILE);
        LineReader first = reader();
        ConsoleInput.keepHistory(first, file);

        for (int i = 1; i <= ConsoleInput.HISTORY_LINES + 5; i++) first.getHistory().add("calc.eval " + i);
        first.getHistory().save();
        LineReader second = reader();
        ConsoleInput.keepHistory(second, file);

        List<String> kept = lines(second);
        assertEquals(ConsoleInput.HISTORY_LINES, kept.size());
        assertEquals("calc.eval " + (ConsoleInput.HISTORY_LINES + 5), kept.get(kept.size() - 1));
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "POSIX permissions")
    void anUnwritableFolderLeavesHistoryInMemory() throws Exception {
        Path locked = Files.createDirectory(home.resolve("locked"));
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("r-x------"));
        LineReader reader = reader();

        ConsoleInput.keepHistory(reader, locked.resolve("sub").resolve(ConsoleInput.HISTORY_FILE));

        assertTrue(reader.getVariable(LineReader.HISTORY_FILE) == null);
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwx------"));
    }
}
