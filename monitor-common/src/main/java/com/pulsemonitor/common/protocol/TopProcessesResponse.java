package com.pulsemonitor.common.protocol;

import com.pulsemonitor.common.dto.TopProcess;
import java.util.List;
import java.util.Objects;

/** Answer to {@link TopProcessesRequest}. */
public record TopProcessesResponse(String requestId, List<TopProcess> processes) implements Reply {

    public TopProcessesResponse {
        Objects.requireNonNull(requestId, "requestId");
        processes = List.copyOf(Objects.requireNonNull(processes, "processes"));
    }
}
