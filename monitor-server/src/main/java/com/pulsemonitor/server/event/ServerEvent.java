package com.pulsemonitor.server.event;

import com.pulsemonitor.common.protocol.AgentHello;
import com.pulsemonitor.common.protocol.AgentRequest;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import java.time.Instant;

/** Something that happened on the server and that other parts may want to know. */
public sealed interface ServerEvent {

    /** New data of a machine arrived. */
    record SnapshotReceived(MetricsSnapshot snapshot) implements ServerEvent {
    }

    /** An agent signed in. */
    record MachineOnline(AgentHello hello, Instant time) implements ServerEvent {
    }

    /** A client's command ended. The answer is a result or an error. */
    record CommandFinished(String clientName, AgentRequest request, Message answer, Instant time)
            implements ServerEvent {
    }

    /** An agent is gone. */
    record MachineOffline(String machineId, Instant time) implements ServerEvent {
    }
}
