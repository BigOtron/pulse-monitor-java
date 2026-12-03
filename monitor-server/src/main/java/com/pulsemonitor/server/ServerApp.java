package com.pulsemonitor.server;

import com.pulsemonitor.common.protocol.AlertListRequest;
import com.pulsemonitor.common.protocol.CommandResult;
import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.Heartbeat;
import com.pulsemonitor.common.protocol.HistoryRequest;
import com.pulsemonitor.common.protocol.KillProcessRequest;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.common.protocol.ProcessDetailsRequest;
import com.pulsemonitor.common.protocol.ProcessDetailsResponse;
import com.pulsemonitor.common.protocol.RefreshRequest;
import com.pulsemonitor.common.protocol.Subscribe;
import com.pulsemonitor.common.protocol.TopProcessesRequest;
import com.pulsemonitor.common.protocol.Unsubscribe;
import com.pulsemonitor.server.alert.AlertEngine;
import com.pulsemonitor.server.alert.DatabaseAlertStore;
import com.pulsemonitor.server.command.CommandAudit;
import com.pulsemonitor.server.command.CommandDispatcher;
import com.pulsemonitor.server.db.Database;
import com.pulsemonitor.server.db.RetentionJob;
import com.pulsemonitor.server.db.SampleWriter;
import com.pulsemonitor.server.db.dao.AlertDao;
import com.pulsemonitor.server.db.dao.AlertRuleDao;
import com.pulsemonitor.server.db.dao.CommandLogDao;
import com.pulsemonitor.server.db.dao.MachineDao;
import com.pulsemonitor.server.db.dao.MetricDao;
import com.pulsemonitor.server.db.dao.ProcessDao;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.handler.AgentRequestHandler;
import com.pulsemonitor.server.handler.DatabaseRequestHandler;
import com.pulsemonitor.server.handler.HistoryQueries;
import com.pulsemonitor.server.handler.MessageHandlerFactory;
import com.pulsemonitor.server.handler.SnapshotHandler;
import com.pulsemonitor.server.net.MonitorServer;
import com.pulsemonitor.server.scheduler.HeartbeatMonitor;
import com.pulsemonitor.server.scheduler.ServerScheduler;
import com.pulsemonitor.server.session.LiveForwarder;
import com.pulsemonitor.server.session.MachineDirectory;
import com.pulsemonitor.server.session.SessionRegistry;
import java.io.IOException;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Creates all parts of the server and connects them. */
public final class ServerApp implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(ServerApp.class);

    private final ServerScheduler scheduler = new ServerScheduler();
    private final EventBus events = new EventBus();
    private final SessionRegistry registry = new SessionRegistry();
    private final MachineDirectory directory = new MachineDirectory(events);
    private final LiveForwarder forwarder = new LiveForwarder(events, registry, directory);
    private final CommandDispatcher dispatcher = new CommandDispatcher(registry);
    private final HeartbeatMonitor heartbeats;
    private final Database database;
    private final MachineDao machineDao;
    private final SampleWriter sampleWriter;
    private final RetentionJob retention;
    private final HistoryQueries history;
    private final AlertDao alertDao;
    private final AlertRuleDao alertRuleDao;
    private final AlertEngine alerts;
    private final MonitorServer server;

    public ServerApp(ServerSettings settings, Database database) throws IOException {
        this.database = database;
        heartbeats = new HeartbeatMonitor(registry, settings.silenceTimeout());
        machineDao = new MachineDao(database);
        MetricDao metricDao = new MetricDao(database);
        ProcessDao processDao = new ProcessDao(database);
        sampleWriter = new SampleWriter(database, machineDao, metricDao, processDao, events);
        retention = new RetentionJob(metricDao, Duration.ofDays(settings.retentionDays()));
        new CommandAudit(new CommandLogDao(database), events); // registers itself at the event bus
        alertDao = new AlertDao(database);
        alertRuleDao = new AlertRuleDao(database);
        alerts = new AlertEngine(new DatabaseAlertStore(alertDao), forwarder::sendToAll, events);
        history = new HistoryQueries(metricDao, processDao, alertDao);
        server = new MonitorServer(settings, registry, directory, events, dispatcher, createHandlers());
    }

    public void start() throws IOException {
        server.start();
        sampleWriter.start();
        heartbeats.schedule(scheduler);
        scheduler.every(Duration.ofSeconds(2), "machine list", forwarder::sendMachineList);
        scheduler.every(Duration.ofSeconds(1), "alerts", alerts::evaluate);
        scheduler.untilDone(Duration.ofSeconds(5), "database start", this::prepareDatabase);
        scheduler.every(Duration.ofHours(1), "retention", retention);
    }

    /** Runs again and again until the database is there. Live data works in the meantime. */
    private boolean prepareDatabase() {
        if (!database.prepare()) {
            return false;
        }
        try {
            directory.addKnown(machineDao.findAllWithLatestSample());
            alertDao.resolveAllOpen(Instant.now()); // left open when the server was stopped
            alerts.setRules(alertRuleDao.findEnabled());
            scheduler.every(Duration.ofSeconds(30), "alert rules", this::reloadRules);
            retention.run();
            return true;
        } catch (SQLException e) {
            log.warn("Cannot read from the database yet: {}", e.getMessage());
            return false;
        }
    }

    /** Rules can be changed in the database while the server runs. */
    private void reloadRules() {
        try {
            alerts.setRules(alertRuleDao.findEnabled());
        } catch (SQLException e) {
            log.warn("Cannot read the alert rules: {}", e.getMessage());
        }
    }

    public int port() {
        return server.port();
    }

    private MessageHandlerFactory createHandlers() {
        return new MessageHandlerFactory()
                // Messages that agents may send
                .onAgent(Heartbeat.class, (agent, message) -> { }) // arriving is enough, see Connection.read
                .onAgent(MetricsSnapshot.class, new SnapshotHandler(events))
                .onAgent(CommandResult.class, (agent, m) -> dispatcher.complete(agent, m.requestId(), m))
                .onAgent(ProcessDetailsResponse.class, (agent, m) -> dispatcher.complete(agent, m.requestId(), m))
                .onAgent(ErrorMessage.class, (agent, m) -> dispatcher.complete(agent, m.requestId(), m))
                // Messages that clients may send
                .onClient(Heartbeat.class, (client, message) -> { })
                .onClient(Subscribe.class, (client, m) -> registry.subscribe(m.machineId(), client))
                .onClient(Unsubscribe.class, (client, m) -> registry.unsubscribe(m.machineId(), client))
                .onClient(KillProcessRequest.class, new AgentRequestHandler<>(dispatcher, events))
                .onClient(RefreshRequest.class, new AgentRequestHandler<>(dispatcher, events))
                .onClient(ProcessDetailsRequest.class, new AgentRequestHandler<>(dispatcher, events))
                .onClient(HistoryRequest.class, new DatabaseRequestHandler<>(history::history))
                .onClient(TopProcessesRequest.class, new DatabaseRequestHandler<>(history::topProcesses))
                .onClient(AlertListRequest.class, new DatabaseRequestHandler<>(history::alerts));
    }

    // Concurrency: graceful shutdown - first stop taking work, then stop the threads that do it.
    @Override
    public void close() {
        server.close();
        scheduler.close();
        sampleWriter.close();
        database.close();
    }
}
