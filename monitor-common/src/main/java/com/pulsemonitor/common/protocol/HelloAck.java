package com.pulsemonitor.common.protocol;

import java.time.Instant;

/** The server accepted the sign-in. The server time lets a client correct its own clock. */
public record HelloAck(String sessionId, Instant serverTime) implements Message {
}
