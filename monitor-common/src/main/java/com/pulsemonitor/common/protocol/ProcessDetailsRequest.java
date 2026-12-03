package com.pulsemonitor.common.protocol;

import java.util.Objects;

/** Asks for the full details of one process. */
public record ProcessDetailsRequest(String requestId, String machineId, int pid, long startTime) implements AgentRequest {

    public ProcessDetailsRequest {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(machineId, "machineId");
    }
}
