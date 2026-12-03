package com.pulsemonitor.common.net;

import java.time.Duration;

/** Times that all three programs must agree on. */
public final class ProtocolDefaults {

    /** Both sides send a heartbeat this often. */
    public static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(5);

    /** A connection that stays silent this long is treated as lost. */
    public static final Duration SILENCE_TIMEOUT = Duration.ofSeconds(15);

    public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    /** A request without an answer fails after this time. */
    public static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private ProtocolDefaults() {
    }
}
