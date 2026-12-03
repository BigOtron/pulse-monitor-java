package com.pulsemonitor.common.dto;

import java.time.Instant;

/** One point of a history graph: the average and the highest value inside one time step. */
public record HistoryPoint(Instant time, double average, double maximum) {
}
