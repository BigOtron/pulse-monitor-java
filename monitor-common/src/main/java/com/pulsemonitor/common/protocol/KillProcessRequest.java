package com.pulsemonitor.common.protocol;

import java.util.Objects;

/** Ends a process. {@code startTime} makes sure a reused PID does not hit another process. */
public record KillProcessRequest(
        String requestId,
        String machineId,
        int pid,
        long startTime,
        String processName,
        boolean force) implements AgentRequest {

    public KillProcessRequest {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(machineId, "machineId");
    }
}
