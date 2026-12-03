package com.pulsemonitor.client.viewmodel;

import com.pulsemonitor.client.net.RequestFailedException;
import com.pulsemonitor.client.net.ServerConnection;
import com.pulsemonitor.common.dto.ProcessDetails;
import com.pulsemonitor.common.protocol.CommandResult;
import com.pulsemonitor.common.protocol.KillProcessRequest;
import com.pulsemonitor.common.protocol.ProcessDetailsRequest;
import com.pulsemonitor.common.protocol.ProcessDetailsResponse;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** What the user can do with one process. */
public final class ProcessActions {

    /** A process on a machine. Fixed when the dialog opens, so a later click elsewhere cannot change it. */
    public record Target(String machineId, int pid, long startTime, String name) {
    }

    private final ServerConnection connection;

    public ProcessActions(ServerConnection connection) {
        this.connection = connection;
    }

    /** Asks the agent to end the process. */
    public CompletableFuture<CommandResult> quit(Target target, boolean force) {
        return connection.request(new KillProcessRequest(newId(), target.machineId(), target.pid(),
                target.startTime(), target.name(), force)).thenApply(CommandResult.class::cast);
    }

    public CompletableFuture<ProcessDetails> details(Target target) {
        return connection.request(new ProcessDetailsRequest(newId(), target.machineId(), target.pid(),
                target.startTime())).thenApply(answer -> ((ProcessDetailsResponse) answer).details());
    }

    /** The text to show when a request failed. */
    public static String reason(Throwable error) {
        Throwable cause = error.getCause() == null ? error : error.getCause();
        return cause instanceof RequestFailedException ? cause.getMessage() : "Something went wrong.";
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }
}
