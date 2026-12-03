package com.pulsemonitor.client.viewmodel;

import java.time.Duration;

/** The time ranges of the History tab, with a step that gives a readable number of points. */
public enum HistoryRange {
    FIVE_MINUTES("5 minutes", Duration.ofMinutes(5), 5),
    ONE_HOUR("1 hour", Duration.ofHours(1), 30),
    ONE_DAY("24 hours", Duration.ofDays(1), 600);

    private final String title;
    private final Duration length;
    private final int bucketSeconds;

    HistoryRange(String title, Duration length, int bucketSeconds) {
        this.title = title;
        this.length = length;
        this.bucketSeconds = bucketSeconds;
    }

    public Duration length() {
        return length;
    }

    public int bucketSeconds() {
        return bucketSeconds;
    }

    @Override
    public String toString() {
        return title;
    }
}
