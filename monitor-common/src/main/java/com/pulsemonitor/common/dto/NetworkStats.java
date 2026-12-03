package com.pulsemonitor.common.dto;

import java.util.List;

/** Network traffic of all interfaces together, plus one entry per interface. */
public record NetworkStats(
        double receivedPerSec,
        double sentPerSec,
        double packetsInPerSec,
        double packetsOutPerSec,
        long totalReceived,
        long totalSent,
        List<InterfaceStats> interfaces) {

    public NetworkStats {
        interfaces = interfaces == null ? List.of() : List.copyOf(interfaces);
    }
}
