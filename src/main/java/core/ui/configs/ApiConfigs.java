package core.ui.configs;

import core.external.ExternalApps;
import io.github.cdimascio.dotenv.Dotenv;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;

import static core.CommandManager.apiKeyNames;
import static core.ui.configs.AppearanceConfigs.*;
import static core.ui.configs.TextConfigs.message;
import static java.lang.System.out;

public class ApiConfigs {

    static final String FILE_NAME = ".env";
    private static Path envFile = ExternalApps.defaultHome().resolve(FILE_NAME);
    private static Path oldEnvFile = ExternalApps.customHome() ? null : Path.of(FILE_NAME);
    private static Dotenv dotenv = loadDotenv();

    public static Path envFile() {
        return envFile;
    }

    static void useFile(Path file) {
        useFile(file, null);
    }

    static void useFile(Path file, Path oldFile) {
        envFile = file;
        oldEnvFile = oldFile;
        dotenv = loadDotenv();
    }

    private static Dotenv loadDotenv() {
        copyOldEnvFile();
        return Dotenv.configure()
                .directory(envFile.toAbsolutePath().getParent().toString())
                .filename(envFile.getFileName().toString())
                .ignoreIfMissing()
                .ignoreIfMalformed()
                .load();
    }

    private static void copyOldEnvFile() {
        if (oldEnvFile == null || Files.exists(envFile) || !Files.isRegularFile(oldEnvFile)) return;
        try {
            Files.createDirectories(envFile.toAbsolutePath().getParent());
            Files.copy(oldEnvFile, envFile);
            keepPrivate(envFile);
        } catch (IOException e) {
            out.println("Warning: could not copy " + oldEnvFile.toAbsolutePath() + " to " + envFile
                    + ": " + e.getMessage());
        }
    }

    public static void keepPrivate(Path file) {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignored) {
        }
    }

    public static void reloadApiKeys() {
        dotenv = loadDotenv();
    }

    public static void checkApiKeys() {
        message("API Status:", getLayoutColor(), getDefaultTextAlignment(), getDefaultDelay(), out::print);

        for (String name : apiKeyNames) {
            String statusMark;
            boolean present = getApiKey(name).isPresent();

            if (present) {
                statusMark = "[" + getColor(getAcceptanceColor()) + "✓" + getColor(getLayoutColor()) + "]";
            } else {
                statusMark = "[" + getColor(getRejectionColor()) + "✗" + getColor(getLayoutColor()) + "]";
            }

            message(statusMark + " " + name,
                    getLayoutColor(),
                    getDefaultTextAlignment(),
                    getDefaultDelay(),
                    out::print);
        }
    }

    public static Optional<String> getApiKey(String name) {
        return Optional.ofNullable(dotenv.get(name)).filter(s -> !s.isBlank());
    }
}
