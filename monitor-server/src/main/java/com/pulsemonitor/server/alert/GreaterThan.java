package com.pulsemonitor.server.alert;

import java.time.Instant;

/** A value above the threshold is a problem. */
// Pattern: Strategy
public record GreaterThan(double threshold) implements AlertCondition {

    @Override
    public boolean isBroken(double value, Instant time) {
        return value > threshold;
    }
}
