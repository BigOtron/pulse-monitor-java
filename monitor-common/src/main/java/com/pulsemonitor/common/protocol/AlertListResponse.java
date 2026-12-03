package com.pulsemonitor.common.protocol;

import com.pulsemonitor.common.dto.AlertInfo;
import java.util.List;
import java.util.Objects;

/** Answer to {@link AlertListRequest}. */
public record AlertListResponse(String requestId, List<AlertInfo> alerts) implements Reply {

    public AlertListResponse {
        Objects.requireNonNull(requestId, "requestId");
        alerts = List.copyOf(Objects.requireNonNull(alerts, "alerts"));
    }
}
