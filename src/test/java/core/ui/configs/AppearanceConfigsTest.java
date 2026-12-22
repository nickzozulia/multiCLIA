package core.ui.configs;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppearanceConfigsTest {

    @TempDir
    Path dir;

    private Path previousFile;
    private AppearanceConfigData previousConfig;

    @BeforeEach
    void remember() {
        previousFile = AppearanceConfigs.file();
        previousConfig = AppearanceConfigs.config;
    }

    @AfterEach
    void restore() {
        AppearanceConfigs.useFile(previousFile);
        AppearanceConfigs.config = previousConfig;
    }

    @Test
    void createsTheFolderAndDefaultsWhenThereIsNoFile() {
        Path file = dir.resolve("home").resolve("config.json");
        AppearanceConfigs.useFile(file);

        AppearanceConfigs.loadConfig();

        assertTrue(Files.exists(file));
        assertEquals(147, AppearanceConfigs.getMainColor());
    }

    @Test
    void keepsSettingsBetweenRunsInUtf8() {
        Path file = dir.resolve("config.json");
        AppearanceConfigs.useFile(file);
        AppearanceConfigs.loadConfig();
        AppearanceConfigs.config.searchingArrow = "▸ ";
        AppearanceConfigs.setMainColor(46);

        AppearanceConfigs.config = new AppearanceConfigData();
        AppearanceConfigs.loadConfig();

        assertEquals(46, AppearanceConfigs.getMainColor());
        assertEquals("▸ ", AppearanceConfigs.getSearchingArrow());
    }

    @Test
    void fallsBackToDefaultsWhenTheFileIsBroken() throws Exception {
        Path file = dir.resolve("config.json");
        Files.writeString(file, "{ not json", StandardCharsets.UTF_8);
        AppearanceConfigs.useFile(file);

        AppearanceConfigs.loadConfig();

        assertEquals(147, AppearanceConfigs.getMainColor());
        assertEquals("> ", AppearanceConfigs.getSearchingArrow());
    }

    @Test
    void copiesTheConfigFromTheStartFolderOnce() throws Exception {
        Path old = dir.resolve("old-config.json");
        Files.writeString(old, "{\"mainColor\": 46, \"searchingArrow\": \"▸ \"}", StandardCharsets.UTF_8);
        Path file = dir.resolve("home").resolve("config.json");
        AppearanceConfigs.useFile(file, old);

        AppearanceConfigs.loadConfig();

        assertTrue(Files.exists(file));
        assertTrue(Files.exists(old));
        assertEquals(46, AppearanceConfigs.getMainColor());
        assertEquals("▸ ", AppearanceConfigs.getSearchingArrow());
    }

    @Test
    void theHomeConfigWinsOverTheOldOne() throws Exception {
        Path old = dir.resolve("old-config.json");
        Files.writeString(old, "{\"mainColor\": 46}", StandardCharsets.UTF_8);
        Path file = dir.resolve("config.json");
        Files.writeString(file, "{\"mainColor\": 33}", StandardCharsets.UTF_8);
        AppearanceConfigs.useFile(file, old);

        AppearanceConfigs.loadConfig();

        assertEquals(33, AppearanceConfigs.getMainColor());
    }

    @Test
    void aPartialFileKeepsDefaultsForMissingFields() throws Exception {
        Path file = dir.resolve("config.json");
        Files.writeString(file, "{\"mainColor\": 46}", StandardCharsets.UTF_8);
        AppearanceConfigs.useFile(file);

        AppearanceConfigs.loadConfig();

        assertEquals(46, AppearanceConfigs.getMainColor());
        assertEquals(15, AppearanceConfigs.getLayoutColor());
        assertEquals("> ", AppearanceConfigs.getSearchingArrow());
    }
}
