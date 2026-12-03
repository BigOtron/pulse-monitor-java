package com.pulsemonitor.common.protocol;

import java.util.Objects;

/** Asks the agent to take a sample right now. */
public record RefreshRequest(String requestId, String machineId) implements AgentRequest {

    public RefreshRequest {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(machineId, "machineId");
    }
}
