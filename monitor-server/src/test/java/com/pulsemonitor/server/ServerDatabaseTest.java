package com.pulsemonitor.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.pulsemonitor.common.protocol.*;
import com.pulsemonitor.server.db.Database;
import com.pulsemonitor.server.db.TestDatabase;
import com.pulsemonitor.server.db.dao.CommandLogDao;
import com.pulsemonitor.server.db.dao.CommandLogDao.Entry;
import com.pulsemonitor.server.db.dao.CommandLogDao.Status;
import java.io.IOException;
import java.net.InetAddress;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The whole server with a real database. */
@Timeout(60)
class ServerDatabaseTest {

    private Database database;
    private ServerApp app;

    @BeforeEach
    void start() throws IOException, SQLException {
        database = TestDatabase.fresh();
        app = new ServerApp(new ServerSettings(InetAddress.getLoopbackAddress(), 0, TestPeer.TOKEN,
                Duration.ofSeconds(30), 2), database);
        app.start();
    }

    @AfterEach
    void stop() {
        if (app != null) {
            app.close();
        }
    }

    @Test
    void everyKillIsInTheAuditLog() throws Exception {
        try (TestPeer agent = TestPeer.agent(app.port(), "a"); TestPeer client = TestPeer.client(app.port(), "Anna")) {
            agent.send(TestPeer.snapshot("a", 1)); // stores the machine
            waitForRows("metric_samples", 1);

            client.send(new KillProcessRequest("r1", "a", 42, 1, "sleep", true));
            agent.waitFor(KillProcessRequest.class);
            agent.send(new CommandResult("r1", true, "done"));
            client.waitFor(CommandResult.class);

            client.send(new KillProcessRequest("r2", "a", 43, 1, "init", false));
            agent.waitFor(KillProcessRequest.class);
            agent.send(new CommandResult("r2", false, "Permission denied"));
            client.waitFor(CommandResult.class);

            client.send(new KillProcessRequest("r3", "a", 44, 1, "slow", false));
            agent.waitFor(KillProcessRequest.class);
        } // the agent leaves without an answer
        waitForRows("commands_log", 3);
        List<Entry> log = new CommandLogDao(database).findRecent(10);
        assertEquals(List.of("slow", "init", "sleep"), log.stream().map(Entry::processName).toList());
        assertEquals(List.of(Status.FAILED, Status.FAILED, Status.OK), log.stream().map(Entry::status).toList());
        assertEquals("Anna", log.getLast().clientName());
        assertEquals(42, log.getLast().pid());
    }

    @Test
    void refreshIsLoggedWithoutAProcess() throws Exception {
        try (TestPeer agent = TestPeer.agent(app.port(), "a"); TestPeer client = TestPeer.client(app.port(), "Anna")) {
            agent.send(TestPeer.snapshot("a", 1));
            waitForRows("metric_samples", 1);
            client.send(new RefreshRequest("r1", "a"));
            agent.waitFor(RefreshRequest.class);
            agent.send(new CommandResult("r1", true, "Refreshed."));
            client.waitFor(CommandResult.class);
            waitForRows("commands_log", 1);
            Entry entry = new CommandLogDao(database).findRecent(1).getFirst();
            assertEquals("REFRESH", entry.command());
            assertNull(entry.pid());
        }
    }

    @Test
    void knownMachinesAreListedAsOfflineAfterARestart() throws Exception {
        try (TestPeer agent = TestPeer.agent(app.port(), "a")) {
            agent.send(TestPeer.snapshot("a", 1));
            waitForRows("metric_samples", 1);
        }
        app.close();
        database = TestDatabase.reconnect();
        app = new ServerApp(new ServerSettings(InetAddress.getLoopbackAddress(), 0, TestPeer.TOKEN,
                Duration.ofSeconds(30), 2), database);
        app.start();
        try (TestPeer client = TestPeer.client(app.port(), "Anna")) {
            MachineListUpdate list;
            do {
                list = client.waitFor(MachineListUpdate.class);
            } while (list.machines().isEmpty());
            assertEquals("a", list.machines().getFirst().machineId());
            assertFalse(list.machines().getFirst().online());
        }
    }

    private void waitForRows(String table, long wanted) throws Exception {
        while (TestDatabase.count(database, table) < wanted) {
            Thread.sleep(50); // the timeout of the test class ends this
        }
    }
}
