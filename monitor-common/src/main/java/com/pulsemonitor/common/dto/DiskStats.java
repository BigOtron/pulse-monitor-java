package com.pulsemonitor.common.dto;

/** Disk activity of all disks together. */
public record DiskStats(
        double readBytesPerSec,
        double writeBytesPerSec,
        double readsPerSec,
        double writesPerSec,
        long totalReadBytes,
        long totalWrittenBytes) {
}
