package com.pulsemonitor.server.session;

import com.pulsemonitor.common.protocol.AgentHello;
import com.pulsemonitor.server.net.Connection;

/** A connected agent. */
public record AgentSession(String id, Connection connection, AgentHello hello) implements Session {

    public String machineId() {
        return hello.machineId();
    }
}
