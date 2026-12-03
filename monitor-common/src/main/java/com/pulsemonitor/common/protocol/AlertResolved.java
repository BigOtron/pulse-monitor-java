package com.pulsemonitor.common.protocol;

import java.time.Instant;
import java.util.Objects;

/** A broken rule is fine again. */
public record AlertResolved(String machineId, String ruleName, Instant timestamp) implements Message {

    public AlertResolved {
        Objects.requireNonNull(machineId, "machineId");
        Objects.requireNonNull(ruleName, "ruleName");
    }
}
