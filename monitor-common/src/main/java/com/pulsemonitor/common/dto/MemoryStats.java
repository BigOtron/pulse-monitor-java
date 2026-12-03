package com.pulsemonitor.common.dto;

/** Memory use of one computer. {@code cachedBytes} is {@link ProcessInfo#UNKNOWN} where it cannot be read. */
public record MemoryStats(
        long totalBytes,
        long usedBytes,
        long cachedBytes,
        long swapUsedBytes,
        long swapTotalBytes) {

    /** Used share of physical memory, from 0 to 100. */
    public double usedPercent() {
        return totalBytes <= 0 ? 0 : 100.0 * usedBytes / totalBytes;
    }
}
