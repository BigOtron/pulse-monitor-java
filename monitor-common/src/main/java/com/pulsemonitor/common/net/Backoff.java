package com.pulsemonitor.common.net;

import java.time.Duration;

/** Waiting times between reconnect attempts: 1 s, 2 s, 4 s, ... up to a maximum. Used by one thread only. */
public final class Backoff {

    private final long firstMillis;
    private final long maxMillis;
    private long nextMillis;

    public Backoff(Duration first, Duration max) {
        this.firstMillis = first.toMillis();
        this.maxMillis = max.toMillis();
        this.nextMillis = firstMillis;
    }

    /** Returns the next waiting time and doubles it for the time after that. */
    public long nextDelayMillis() {
        long delay = nextMillis;
        nextMillis = Math.min(maxMillis, nextMillis * 2);
        return delay;
    }

    /** Starts again with the shortest time. Call this after a successful connection. */
    public void reset() {
        nextMillis = firstMillis;
    }
}
