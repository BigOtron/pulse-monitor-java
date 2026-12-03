package com.pulsemonitor.server.alert;

import java.time.Instant;

/** A value below the threshold is a problem. */
// Pattern: Strategy
public record LessThan(double threshold) implements AlertCondition {

    @Override
    public boolean isBroken(double value, Instant time) {
        return value < threshold;
    }
}
