package com.pulsemonitor.common.dto;

import java.time.Instant;

/** One entry of the sidebar. */
public record MachineInfo(
        String machineId,
        String hostname,
        String os,
        String cpuModel,
        long totalMemory,
        boolean online,
        double cpuPercent,
        Instant lastSeen) {
}
