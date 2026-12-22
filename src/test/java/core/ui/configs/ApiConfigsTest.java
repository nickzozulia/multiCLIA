package core.ui.configs;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiConfigsTest {

    @TempDir
    Path dir;

    private Path previousFile;

    @BeforeEach
    void remember() {
        previousFile = ApiConfigs.envFile();
    }

    @AfterEach
    void restore() {
        ApiConfigs.useFile(previousFile);
    }

    @Test
    void readsKeysFromTheChosenFile() throws Exception {
        Path file = dir.resolve(".env");
        Files.writeString(file, "MULTICLIA_TEST_KEY=abc123\n");

        ApiConfigs.useFile(file);

        assertEquals(Optional.of("abc123"), ApiConfigs.getApiKey("MULTICLIA_TEST_KEY"));
    }

    @Test
    void aMissingFileMeansNoKeys() {
        ApiConfigs.useFile(dir.resolve("missing").resolve(".env"));

        assertEquals(Optional.empty(), ApiConfigs.getApiKey("MULTICLIA_TEST_KEY"));
    }

    @Test
    void aBlankKeyCountsAsMissing() throws Exception {
        Path file = dir.resolve(".env");
        Files.writeString(file, "MULTICLIA_TEST_KEY=\n");

        ApiConfigs.useFile(file);

        assertEquals(Optional.empty(), ApiConfigs.getApiKey("MULTICLIA_TEST_KEY"));
    }

    @Test
    void copiesTheEnvFileFromTheStartFolderOnce() throws Exception {
        Path old = dir.resolve("old.env");
        Files.writeString(old, "MULTICLIA_TEST_KEY=from-old\n");
        Path file = dir.resolve("home").resolve(".env");

        ApiConfigs.useFile(file, old);

        assertEquals(Optional.of("from-old"), ApiConfigs.getApiKey("MULTICLIA_TEST_KEY"));
        assertEquals("MULTICLIA_TEST_KEY=from-old\n", Files.readString(file));
    }

    @Test
    void theCopyIsReadableOnlyByItsOwner() throws Exception {
        Assumptions.assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("posix"));
        Path old = dir.resolve("old.env");
        Files.writeString(old, "MULTICLIA_TEST_KEY=x\n");
        Path file = dir.resolve("home").resolve(".env");

        ApiConfigs.useFile(file, old);

        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
    }
}
