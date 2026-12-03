package com.pulsemonitor.server.alert;

import java.time.Duration;
import java.time.Instant;

/** Adds "for at least this long" to another condition. A short peak is then no problem. */
// Pattern: Decorator - wraps any other condition and adds behaviour without changing it. (Also a Strategy.)
// It remembers a time, so every machine needs its own object.
public final class SustainedCondition implements AlertCondition {

    private final AlertCondition inner;
    private final Duration duration;
    private Instant brokenSince;

    public SustainedCondition(AlertCondition inner, Duration duration) {
        this.inner = inner;
        this.duration = duration;
    }

    @Override
    public boolean isBroken(double value, Instant time) {
        if (!inner.isBroken(value, time)) {
            brokenSince = null;
            return false;
        }
        if (brokenSince == null) {
            brokenSince = time;
        }
        return Duration.between(brokenSince, time).compareTo(duration) >= 0;
    }
}
