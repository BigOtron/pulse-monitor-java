package com.pulsemonitor.common.protocol;

import com.pulsemonitor.common.dto.Metric;
import java.time.Instant;
import java.util.Objects;

/** A rule was broken just now. */
public record AlertRaised(
        String machineId,
        String ruleName,
        Metric metric,
        double value,
        Instant timestamp) implements Message {

    public AlertRaised {
        Objects.requireNonNull(machineId, "machineId");
        Objects.requireNonNull(ruleName, "ruleName");
    }
}
