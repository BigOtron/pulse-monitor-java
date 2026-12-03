package com.pulsemonitor.common.dto;

/** One row of the "top processes in this period" table. */
public record TopProcess(String name, double averageCpu, double maximumCpu, long averageMemory) {
}
