package com.pulsemonitor.common.net;

import java.io.IOException;

/** The other side sent bytes that are not a valid message. The connection should be closed. */
public final class ProtocolException extends IOException {

    public ProtocolException(String message) {
        super(message);
    }

    public ProtocolException(String message, Throwable cause) {
        super(message, cause);
    }
}
