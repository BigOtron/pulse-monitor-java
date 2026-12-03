package com.pulsemonitor.common.dto;

import java.time.Instant;

/** One row of the Alerts tab. {@code resolvedAt} is null while the alert is still open. */
public record AlertInfo(
        long id,
        String machineId,
        String ruleName,
        Metric metric,
        double value,
        Instant raisedAt,
        Instant resolvedAt) {
}
