package com.pulsemonitor.common.protocol;

import java.util.Objects;

/** How a kill or refresh request ended. */
public record CommandResult(String requestId, boolean success, String message) implements Reply {

    public CommandResult {
        Objects.requireNonNull(requestId, "requestId");
    }
}
