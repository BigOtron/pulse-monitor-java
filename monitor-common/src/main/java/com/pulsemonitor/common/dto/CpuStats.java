package com.pulsemonitor.common.dto;

/** CPU load of one computer. The three percentages add up to 100. */
public record CpuStats(
        double userPercent,
        double systemPercent,
        double idlePercent,
        int logicalCores,
        int processCount,
        int threadCount) {

    /** Busy share of the whole CPU, from 0 to 100. */
    public double totalPercent() {
        return userPercent + systemPercent;
    }
}
