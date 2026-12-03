package com.pulsemonitor.common.protocol;

import com.pulsemonitor.common.dto.HistoryPoint;
import java.util.List;
import java.util.Objects;

/** Answer to {@link HistoryRequest}. */
public record HistoryResponse(String requestId, List<HistoryPoint> points) implements Reply {

    public HistoryResponse {
        Objects.requireNonNull(requestId, "requestId");
        points = List.copyOf(Objects.requireNonNull(points, "points"));
    }
}
