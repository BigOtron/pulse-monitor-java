package com.pulsemonitor.common.util;

import com.pulsemonitor.common.dto.Metric;
import java.util.Locale;

/** Turns raw numbers into short text for people. A negative number means "unknown" and becomes a dash. */
public final class Formatters {

    public static final String UNKNOWN_TEXT = "\u2014";

    private static final String[] UNITS = {"KB", "MB", "GB", "TB", "PB"};

    private Formatters() {
    }

    /** 1288490189 becomes "1.2 GB". One KB is 1024 bytes. */
    public static String bytes(double bytes) {
        if (bytes < 0 || Double.isNaN(bytes)) {
            return UNKNOWN_TEXT;
        }
        // Whole bytes decide the unit, so 1023.6 becomes "1.0 KB" and never "1024 B".
        double value = Math.rint(bytes);
        if (value < 1024) {
            return String.format(Locale.ROOT, "%.0f B", value);
        }
        int unit = -1;
        while (unit < 0 || (Math.round(value * 10) / 10.0 >= 1024 && unit < UNITS.length - 1)) {
            value /= 1024;
            unit++;
        }
        return String.format(Locale.ROOT, "%.1f %s", value, UNITS[unit]);
    }

    /** 358400 becomes "350.0 KB/s". */
    public static String bytesPerSecond(double bytes) {
        return bytes < 0 || Double.isNaN(bytes) ? UNKNOWN_TEXT : bytes(bytes) + "/s";
    }

    /** 12.345 becomes "12.3". */
    public static String percent(double value) {
        return value < 0 || Double.isNaN(value) ? UNKNOWN_TEXT : String.format(Locale.ROOT, "%.1f", value);
    }

    /** Milliseconds become "12:03:45" (hours:minutes:seconds). Hours can be larger than 24. */
    public static String duration(long millis) {
        if (millis < 0) {
            return UNKNOWN_TEXT;
        }
        long seconds = millis / 1000;
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    /** 12345 becomes "12,345". */
    public static String count(long value) {
        return value < 0 ? UNKNOWN_TEXT : String.format(Locale.ROOT, "%,d", value);
    }

    /** Picks the right format for a metric. */
    public static String metric(Metric metric, double value) {
        return switch (metric.unit()) {
            case PERCENT -> value < 0 || Double.isNaN(value) ? UNKNOWN_TEXT : percent(value) + " %";
            case BYTES -> bytes(value);
            case BYTES_PER_SECOND -> bytesPerSecond(value);
            case COUNT -> count(Math.round(value));
        };
    }
}
