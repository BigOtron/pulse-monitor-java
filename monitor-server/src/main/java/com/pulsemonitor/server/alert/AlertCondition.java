package com.pulsemonitor.server.alert;

import java.time.Duration;
import java.time.Instant;

/** Decides if a value is a problem. */
// Pattern: Strategy - the engine only asks "is this a problem?". New kinds of conditions need no change there.
public interface AlertCondition {

    boolean isBroken(double value, Instant time);

    /** Builds the condition of a rule: a comparison that must hold for a while. */
    static AlertCondition of(String operator, double threshold, Duration duration) {
        AlertCondition comparison = switch (operator) {
            case ">" -> new GreaterThan(threshold);
            case "<" -> new LessThan(threshold);
            default -> throw new IllegalArgumentException("Unknown operator: " + operator);
        };
        return duration.isZero() ? comparison : new SustainedCondition(comparison, duration);
    }
}
