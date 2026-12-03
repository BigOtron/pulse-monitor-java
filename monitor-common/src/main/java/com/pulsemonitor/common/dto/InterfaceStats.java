package com.pulsemonitor.common.dto;

/** Traffic of one network interface, such as Wi-Fi. */
public record InterfaceStats(
        String name,
        String displayName,
        double receivedPerSec,
        double sentPerSec,
        long totalReceived,
        long totalSent) {
}
