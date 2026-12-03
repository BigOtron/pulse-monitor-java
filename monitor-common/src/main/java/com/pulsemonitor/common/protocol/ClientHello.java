package com.pulsemonitor.common.protocol;

import java.util.Objects;

/** First message of a client. */
public record ClientHello(String token, String clientName) implements Message {

    public ClientHello {
        Objects.requireNonNull(token, "token");
        Objects.requireNonNull(clientName, "clientName");
    }

    /** Leaves out the token, so it never ends up in a log file. */
    @Override
    public String toString() {
        return "ClientHello[clientName=" + clientName + "]";
    }
}
