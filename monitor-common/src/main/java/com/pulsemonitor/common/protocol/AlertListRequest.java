package com.pulsemonitor.common.protocol;

import java.util.Objects;

/** Asks for the newest alerts of all machines. */
public record AlertListRequest(String requestId, int limit) implements Request {

    public AlertListRequest {
        Objects.requireNonNull(requestId, "requestId");
    }
}
