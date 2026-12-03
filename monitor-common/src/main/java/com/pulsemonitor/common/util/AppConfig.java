package com.pulsemonitor.common.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;

/**
 * Settings of the running program.
 *
 * <p>Values come from three places. Later ones win:
 * <ol>
 *   <li>{@code application.properties} packed inside the program (defaults)</li>
 *   <li>{@code config/application.properties} in the working directory (optional)</li>
 *   <li>command-line arguments such as {@code --name laptop-A}</li>
 * </ol>
 */
// Pattern: Singleton - one program has exactly one set of settings, and every part must see the same values.
public final class AppConfig {

    /** Token shipped with the project. It is public, so the server only accepts it on the local computer. */
    public static final String DEMO_TOKEN = "demo-token";

    private static final Path EXTERNAL_FILE = Path.of("config", "application.properties");

    // volatile: a value set by the main thread is visible to every other thread.
    private static volatile AppConfig instance;

    private final Properties values;

    private AppConfig(Properties values) {
        this.values = values;
    }

    /** Loads the settings. Call this once, at the start of {@code main}. */
    public static AppConfig init(String[] args) {
        Properties values = new Properties();
        loadDefaults(values);
        loadExternalFile(values, EXTERNAL_FILE);
        applyArguments(values, args);
        instance = new AppConfig(values);
        return instance;
    }

    /** Returns the one instance. */
    public static AppConfig get() {
        AppConfig current = instance;
        if (current == null) {
            throw new IllegalStateException("AppConfig.init(args) must be called first");
        }
        return current;
    }

    public String getString(String key) {
        String value = values.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing setting: " + key);
        }
        return value.trim();
    }

    public Optional<String> find(String key) {
        return Optional.ofNullable(values.getProperty(key)).map(String::trim).filter(v -> !v.isEmpty());
    }

    public int getInt(String key) {
        String value = getString(key);
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Setting " + key + " must be a whole number, but was: " + value, e);
        }
    }

    private static void loadDefaults(Properties values) {
        try (InputStream in = AppConfig.class.getResourceAsStream("/application.properties")) {
            if (in != null) {
                values.load(in);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read the built-in application.properties", e);
        }
    }

    private static void loadExternalFile(Properties values, Path file) {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            values.load(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + file.toAbsolutePath(), e);
        }
    }

    /** Accepts both {@code --key value} and {@code --key=value}. A key without a value means "true". */
    static void applyArguments(Properties values, String[] args) {
        for (int i = 0; i < args.length; i++) {
            if (!args[i].startsWith("--")) {
                throw new IllegalArgumentException("Unexpected argument: " + args[i] + " (expected --key value)");
            }
            String key = args[i].substring(2);
            int equals = key.indexOf('=');
            if (equals >= 0) {
                values.setProperty(key.substring(0, equals), key.substring(equals + 1));
            } else if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                values.setProperty(key, args[++i]);
            } else {
                values.setProperty(key, "true");
            }
        }
    }
}
