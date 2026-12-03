package com.pulsemonitor.server.handler;

import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.event.ServerEvent.SnapshotReceived;
import com.pulsemonitor.server.session.AgentSession;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** New data from an agent: stamp it with the server's clock and tell everyone. */
public final class SnapshotHandler implements MessageHandler<AgentSession, MetricsSnapshot> {

    private static final Logger log = LoggerFactory.getLogger(SnapshotHandler.class);

    private final EventBus events;

    public SnapshotHandler(EventBus events) {
        this.events = events;
    }

    @Override
    public void handle(AgentSession agent, MetricsSnapshot snapshot) {
        if (!snapshot.machineId().equals(agent.machineId())) {
            log.warn("{} sent data in the name of {}, ignored", agent.machineId(), snapshot.machineId());
            return;
        }
        events.publish(new SnapshotReceived(snapshot.withTimestamp(Instant.now())));
    }
}
