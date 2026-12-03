package com.pulsemonitor.common.protocol;

import com.pulsemonitor.common.dto.ProcessDetails;
import java.util.Objects;

/** Answer to {@link ProcessDetailsRequest}. */
public record ProcessDetailsResponse(String requestId, ProcessDetails details) implements Reply {

    public ProcessDetailsResponse {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(details, "details");
    }
}
