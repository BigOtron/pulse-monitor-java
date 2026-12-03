package com.pulsemonitor.agent.command;

import com.pulsemonitor.common.protocol.CommandResult;
import com.pulsemonitor.common.protocol.KillProcessRequest;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Ends a process, after checking that it is still the process the user saw. */
public final class KillProcessCommand implements AgentCommand {

    /** OSHI and Java round the start time differently, so small differences are fine. */
    private static final long START_TIME_TOLERANCE_MS = 3_000;
    private static final long WAIT_SECONDS = 3;

    private final KillProcessRequest request;

    public KillProcessCommand(KillProcessRequest request) {
        this.request = request;
    }

    @Override
    public CommandResult execute() throws InterruptedException {
        if (request.pid() <= 1) {
            return failed("This is a core system process and cannot be quit.");
        }
        if (request.pid() == ProcessHandle.current().pid()) {
            return failed("This is the monitoring agent itself and cannot be quit from here.");
        }
        Optional<ProcessHandle> found = ProcessHandle.of(request.pid()).filter(ProcessHandle::isAlive);
        if (found.isEmpty()) {
            return failed("The process has already exited.");
        }
        ProcessHandle process = found.get();
        Optional<Instant> started = process.info().startInstant();
        if (started.isEmpty()) {
            return failed("Permission denied: the process could not be checked.");
        }
        if (Math.abs(started.get().toEpochMilli() - request.startTime()) > START_TIME_TOLERANCE_MS) {
            return failed("The process has already exited. Its number now belongs to another process.");
        }
        return end(process);
    }

    private CommandResult end(ProcessHandle process) throws InterruptedException {
        boolean accepted = request.force() ? process.destroyForcibly() : process.destroy();
        if (!accepted) {
            return process.isAlive()
                    ? failed("Permission denied: this process belongs to another user or to the system.")
                    : failed("The process has already exited.");
        }
        try {
            process.onExit().get(WAIT_SECONDS, TimeUnit.SECONDS);
            return new CommandResult(request.requestId(), true, request.force() ? "Process force-quit." : "Process quit.");
        } catch (TimeoutException e) {
            return failed(request.force()
                    ? "The process did not end yet."
                    : "The process was asked to quit but is still running. Try Force Quit.");
        } catch (ExecutionException e) {
            return failed("The process could not be quit: " + e.getCause().getMessage());
        }
    }

    private CommandResult failed(String message) {
        return new CommandResult(request.requestId(), false, message);
    }
}
