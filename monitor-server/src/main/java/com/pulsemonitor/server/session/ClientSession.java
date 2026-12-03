package com.pulsemonitor.server.session;

import com.pulsemonitor.server.net.Connection;

/** A connected desktop client. */
public record ClientSession(String id, Connection connection, String clientName) implements Session {
}
