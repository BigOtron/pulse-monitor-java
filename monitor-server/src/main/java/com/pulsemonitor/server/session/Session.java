package com.pulsemonitor.server.session;

import com.pulsemonitor.server.net.Connection;

/** A connection that has signed in. */
public sealed interface Session permits AgentSession, ClientSession {

    String id();

    Connection connection();
}
