package com.pulsemonitor.common.protocol;

import java.util.Objects;

/** Something failed. {@code requestId} is null when the error does not belong to a request. */
public record ErrorMessage(String requestId, ErrorCode code, String text) implements Message {

    public ErrorMessage {
        Objects.requireNonNull(code, "code");
    }
}
