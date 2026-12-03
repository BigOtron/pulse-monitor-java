package com.pulsemonitor.common.protocol;

import com.pulsemonitor.common.dto.Metric;
import java.time.Instant;
import java.util.Objects;

/** Asks for the points of a history graph, one per {@code bucketSeconds}. */
public record HistoryRequest(
        String requestId,
        String machineId,
        Metric metric,
        Instant from,
        Instant to,
        int bucketSeconds) implements Request {

    public HistoryRequest {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(machineId, "machineId");
        Objects.requireNonNull(metric, "metric");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
    }
}
