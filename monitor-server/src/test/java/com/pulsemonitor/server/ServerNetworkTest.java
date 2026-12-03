package com.pulsemonitor.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pulsemonitor.common.dto.MachineInfo;
import com.pulsemonitor.common.dto.Metric;
import com.pulsemonitor.common.protocol.*;
import com.pulsemonitor.common.util.AppConfig;
import com.pulsemonitor.server.db.Database;
import com.pulsemonitor.server.db.DatabaseSettings;
import java.io.IOException;
import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Starts the real server on a free port and talks to it over real sockets. */
@Timeout(30)
class ServerNetworkTest {

    private static final Duration SILENCE = Duration.ofSeconds(2);

    private ServerApp app;
    private int port;

    @BeforeEach
    void start() throws IOException {
        // Nothing listens on port 1: these tests also prove that the server works while the database is down.
        Database noDatabase = Database.init(new DatabaseSettings("jdbc:postgresql://localhost:1/none", "x", "x", 2));
        app = new ServerApp(new ServerSettings(InetAddress.getLoopbackAddress(), 0, TestPeer.TOKEN, SILENCE, 2),
                noDatabase);
        app.start();
        port = app.port();
    }

    @AfterEach
    void stop() {
        app.close();
    }

    @Test
    void refusesAWrongToken() throws IOException {
        try (TestPeer peer = TestPeer.connect(port)) {
            peer.send(new ClientHello("wrong", "Anna"));
            assertEquals(ErrorCode.UNAUTHORIZED, peer.waitFor(ErrorMessage.class).code());
            assertThrows(IOException.class, peer::read);
        }
    }

    @Test
    void refusesAMessageBeforeTheHello() throws IOException {
        try (TestPeer peer = TestPeer.connect(port)) {
            peer.send(new Subscribe("a"));
            assertEquals(ErrorCode.UNAUTHORIZED, peer.waitFor(ErrorMessage.class).code());
        }
    }

    @Test
    void sendsLiveDataOnlyToSubscribers() throws IOException {
        try (TestPeer a = TestPeer.agent(port, "a"); TestPeer b = TestPeer.agent(port, "b");
                TestPeer client = TestPeer.client(port, "Anna")) {
            client.send(new Subscribe("a"));
            waitUntilHandled(client);
            b.send(TestPeer.snapshot("b", 99));
            a.send(TestPeer.snapshot("a", 12));
            MetricsSnapshot got = client.waitFor(MetricsSnapshot.class);
            assertEquals("a", got.machineId());
            assertEquals(12, got.cpu().userPercent());

            client.send(new Unsubscribe("a"));
            client.send(new Subscribe("b"));
            waitUntilHandled(client);
            a.send(TestPeer.snapshot("a", 1));
            b.send(TestPeer.snapshot("b", 2));
            assertEquals("b", client.waitFor(MetricsSnapshot.class).machineId());
        }
    }

    @Test
    void anAgentCannotSpeakForAnotherMachine() throws IOException {
        try (TestPeer a = TestPeer.agent(port, "a"); TestPeer client = TestPeer.client(port, "Anna")) {
            client.send(new Subscribe("a"));
            client.send(new Subscribe("b"));
            waitUntilHandled(client);
            a.send(TestPeer.snapshot("b", 1));
            a.send(TestPeer.snapshot("a", 2));
            assertEquals("a", client.waitFor(MetricsSnapshot.class).machineId());
        }
    }

    @Test
    void anAgentCannotSendKillRequests() throws IOException {
        try (TestPeer a = TestPeer.agent(port, "a")) {
            a.send(new KillProcessRequest("r", "a", 1, 1, "x", true));
            assertEquals(ErrorCode.BAD_REQUEST, a.waitFor(ErrorMessage.class).code());
        }
    }

    @Test
    void marksAMachineOfflineWhenItDisconnects() throws IOException {
        try (TestPeer client = TestPeer.client(port, "Anna")) {
            try (TestPeer a = TestPeer.agent(port, "a")) {
                assertTrue(waitForMachine(client, "a", true).online());
            }
            assertFalse(waitForMachine(client, "a", false).online());
        }
    }

    @Test
    void marksASilentMachineOffline() throws Exception {
        try (TestPeer client = TestPeer.client(port, "Anna"); TestPeer silent = TestPeer.agent(port, "a")) {
            // The client itself must not go silent, so it sends a heartbeat more often than the limit.
            Thread heartbeats = Thread.ofVirtual().start(() -> sendHeartbeats(client));
            try {
                waitForMachine(client, "a", true);
                long start = System.nanoTime();
                waitForMachine(client, "a", false);
                assertTrue(System.nanoTime() - start < Duration.ofSeconds(8).toNanos());
            } finally {
                heartbeats.interrupt();
                heartbeats.join();
            }
        }
    }

    private static void sendHeartbeats(TestPeer client) {
        try {
            while (true) {
                client.send(new Heartbeat());
                Thread.sleep(500);
            }
        } catch (InterruptedException | IOException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void theNewestAgentWithANameWins() throws IOException {
        try (TestPeer old = TestPeer.agent(port, "a"); TestPeer newer = TestPeer.agent(port, "a");
                TestPeer client = TestPeer.client(port, "Anna")) {
            assertEquals(ErrorCode.REPLACED, old.waitFor(ErrorMessage.class).code());
            assertThrows(IOException.class, old::read);
            assertTrue(waitForMachine(client, "a", true).online());
        }
    }

    @Test
    void forwardsARequestAndItsAnswer() throws IOException {
        try (TestPeer a = TestPeer.agent(port, "a"); TestPeer client = TestPeer.client(port, "Anna")) {
            client.send(new KillProcessRequest("r1", "a", 42, 1, "x", false));
            KillProcessRequest forwarded = a.waitFor(KillProcessRequest.class);
            assertEquals(42, forwarded.pid());
            a.send(new CommandResult("r1", true, "done"));
            assertEquals(new CommandResult("r1", true, "done"), client.waitFor(CommandResult.class));
        }
    }

    @Test
    void onlyTheRightAgentCanAnswer() throws IOException {
        try (TestPeer a = TestPeer.agent(port, "a"); TestPeer b = TestPeer.agent(port, "b");
                TestPeer client = TestPeer.client(port, "Anna")) {
            client.send(new KillProcessRequest("r1", "a", 42, 1, "x", false));
            a.waitFor(KillProcessRequest.class);
            b.send(new CommandResult("r1", true, "fake"));
            // The agent b is asked something afterwards, so its fake answer has certainly been handled.
            client.send(new RefreshRequest("r2", "b"));
            b.waitFor(RefreshRequest.class);
            a.send(new CommandResult("r1", false, "real"));
            assertEquals("real", client.waitFor(CommandResult.class).message());
        }
    }

    @Test
    void reportsAnOfflineMachineAndOneThatLeaves() throws IOException {
        try (TestPeer client = TestPeer.client(port, "Anna")) {
            client.send(new RefreshRequest("r1", "nobody"));
            assertEquals(ErrorCode.MACHINE_OFFLINE, client.waitFor(ErrorMessage.class).code());
            try (TestPeer a = TestPeer.agent(port, "a")) {
                client.send(new RefreshRequest("r2", "a"));
                a.waitFor(RefreshRequest.class);
            }
            assertEquals("r2", client.waitFor(ErrorMessage.class).requestId());
        }
    }

    @Test
    void aClientThatNeverReadsDoesNotSlowDownTheOthers() throws IOException {
        try (TestPeer a = TestPeer.agent(port, "a"); TestPeer stuck = TestPeer.client(port, "stuck");
                TestPeer good = TestPeer.client(port, "good")) {
            stuck.send(new Subscribe("a"));
            good.send(new Subscribe("a"));
            waitUntilHandled(good);
            for (int i = 0; i < 2_000; i++) {
                a.send(TestPeer.snapshot("a", i % 100));
                if (i % 50 == 0) {
                    good.send(new Heartbeat());
                }
            }
            good.waitFor(MetricsSnapshot.class);
        }
    }

    @Test
    void historyFailsFriendlyWhileTheDatabaseIsDown() throws Exception {
        try (TestPeer client = TestPeer.client(port, "Anna")) {
            Thread heartbeats = Thread.ofVirtual().start(() -> sendHeartbeats(client));
            client.send(new AlertListRequest("r1", 10));
            ErrorMessage error = client.waitFor(ErrorMessage.class);
            assertEquals(ErrorCode.DATABASE_UNAVAILABLE, error.code());
            assertEquals("r1", error.requestId());
            Instant now = Instant.now();
            client.send(new HistoryRequest("r2", "a", Metric.CPU_TOTAL, now, now, 5)); // empty range
            assertEquals(ErrorCode.BAD_REQUEST, client.waitFor(ErrorMessage.class).code());
            heartbeats.interrupt();
            heartbeats.join();
        }
    }

    @Test
    void refusesToOpenToTheNetworkWithAPublicToken() throws IOException {
        InetAddress everywhere = InetAddress.getByName("0.0.0.0");
        for (String token : new String[] {AppConfig.DEMO_TOKEN, "change-me"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new ServerSettings(everywhere, 0, token, SILENCE, 2));
        }
    }

    /** Messages of one client are handled in order, so an answer means that everything before it is done. */
    private static void waitUntilHandled(TestPeer client) throws IOException {
        client.send(new RefreshRequest("sync" + System.nanoTime(), "nobody"));
        client.waitFor(ErrorMessage.class);
    }

    private static MachineInfo waitForMachine(TestPeer client, String id, boolean online) throws IOException {
        while (true) {
            Optional<MachineInfo> found = client.waitFor(MachineListUpdate.class).machines().stream()
                    .filter(m -> m.machineId().equals(id) && m.online() == online).findFirst();
            if (found.isPresent()) {
                return found.get();
            }
        }
    }
}
