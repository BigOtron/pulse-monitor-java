package com.pulsemonitor.agent.collect;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Runs a small system command and returns its output lines. Fails if it takes too long. */
final class SystemCommand {

    private static final long TIMEOUT_SECONDS = 2;

    private SystemCommand() {
    }

    static List<String> run(String... command) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        builder.environment().put("LC_ALL", "C"); // English dates, dots in numbers
        Process process = builder.start();
        AtomicBoolean timedOut = new AtomicBoolean();
        // Reading blocks while the command is silent, so a second thread ends it when the time is up.
        Thread watchdog = Thread.ofVirtual().start(() -> {
            try {
                if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    timedOut.set(true);
                    process.destroyForcibly();
                }
            } catch (InterruptedException e) {
                process.destroyForcibly();
            }
        });
        try (InputStream in = process.getInputStream()) {
            String output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            if (timedOut.get()) {
                throw new IOException(command[0] + " took too long");
            }
            return output.lines().toList();
        } finally {
            watchdog.interrupt();
        }
    }
}
