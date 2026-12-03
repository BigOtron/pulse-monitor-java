package com.pulsemonitor.agent.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pulsemonitor.common.protocol.CommandResult;
import com.pulsemonitor.common.protocol.KillProcessRequest;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Starts its own victim process. Never touches any other process. */
class KillProcessCommandTest {

    private Process victim;

    @BeforeEach
    void startVictim() throws IOException {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        victim = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), Victim.class.getName()).start();
    }

    @AfterEach
    void stopVictim() {
        victim.destroyForcibly();
    }

    @Test
    void quits() throws InterruptedException {
        CommandResult result = kill(victim.pid(), startTime(), false);
        assertTrue(result.success(), result.message());
        assertFalse(victim.isAlive());
    }

    @Test
    void forceQuits() throws InterruptedException {
        assertTrue(kill(victim.pid(), startTime(), true).success());
        assertFalse(victim.isAlive());
    }

    @Test
    void refusesWhenThePidWasReused() throws InterruptedException {
        CommandResult result = kill(victim.pid(), startTime() - 60_000, true);
        assertFalse(result.success());
        assertTrue(victim.isAlive());
    }

    @Test
    void reportsThatTheProcessIsGone() throws InterruptedException {
        long start = startTime();
        victim.destroyForcibly().waitFor();
        assertEquals("The process has already exited.", kill(victim.pid(), start, false).message());
    }

    @Test
    void protectsTheSystemAndTheAgent() throws InterruptedException {
        assertFalse(kill(1, 0, true).success());
        assertFalse(kill(ProcessHandle.current().pid(), 0, true).success());
    }

    private long startTime() {
        return victim.info().startInstant().orElseThrow().toEpochMilli();
    }

    private static CommandResult kill(long pid, long startTime, boolean force) throws InterruptedException {
        return new KillProcessCommand(
                new KillProcessRequest("r1", "test", (int) pid, startTime, "victim", force)).execute();
    }

    /** A program that only sleeps. */
    static final class Victim {
        public static void main(String[] args) throws InterruptedException {
            Thread.sleep(60_000);
        }
    }
}
