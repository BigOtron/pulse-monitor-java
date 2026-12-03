package com.pulsemonitor.server.scheduler;

import com.pulsemonitor.common.net.ProtocolDefaults;
import com.pulsemonitor.common.protocol.Heartbeat;
import com.pulsemonitor.server.session.Session;
import com.pulsemonitor.server.session.SessionRegistry;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Sends heartbeats and closes connections that have been silent for too long. */
public final class HeartbeatMonitor {

    private static final Logger log = LoggerFactory.getLogger(HeartbeatMonitor.class);

    private final SessionRegistry registry;
    private final Duration silenceTimeout;

    public HeartbeatMonitor(SessionRegistry registry, Duration silenceTimeout) {
        this.registry = registry;
        this.silenceTimeout = silenceTimeout;
    }

    public void schedule(ServerScheduler scheduler) {
        scheduler.every(ProtocolDefaults.HEARTBEAT_INTERVAL, "heartbeat", this::sendHeartbeats);
        scheduler.every(Duration.ofSeconds(1), "silence check", this::closeSilentConnections);
    }

    private void sendHeartbeats() {
        registry.allSessions().forEach(session -> session.connection().sendLater(new Heartbeat()));
    }

    private void closeSilentConnections() {
        for (Session session : registry.allSessions()) {
            if (session.connection().silentFor().compareTo(silenceTimeout) > 0) {
                log.warn("{} is silent for too long, closing", session.connection().remoteAddress());
                session.connection().close(); // its reading thread wakes up and marks the machine offline
            }
        }
    }
}
