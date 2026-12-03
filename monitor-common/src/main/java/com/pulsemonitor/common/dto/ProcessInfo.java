package com.pulsemonitor.common.dto;

/** One row of the process table. A number of {@link #UNKNOWN} means the system did not let us read it. */
public record ProcessInfo(
        int pid,
        String name,
        String user,
        double cpuPercent,
        long cpuTimeMs,
        int threads,
        long memoryBytes,
        long bytesRead,
        long bytesWritten,
        long startTime) {

    /** Marks a value that the operating system hides from us. */
    public static final long UNKNOWN = -1;
}
