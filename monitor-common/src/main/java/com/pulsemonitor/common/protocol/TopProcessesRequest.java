package com.pulsemonitor.common.protocol;

import java.time.Instant;
import java.util.Objects;

/** Asks which processes used the most CPU in a period. */
public record TopProcessesRequest(String requestId, String machineId, Instant from, Instant to) implements Request {

    public TopProcessesRequest {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(machineId, "machineId");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
    }
}
