package com.pulsemonitor.agent.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.pulsemonitor.agent.collect.MachineFacts;
import com.pulsemonitor.agent.collect.MetricsCollector;
import com.pulsemonitor.agent.collect.MetricsSource;
import com.pulsemonitor.agent.command.CommandExecutor;
import com.pulsemonitor.common.dto.CpuStats;
import com.pulsemonitor.common.dto.DiskStats;
import com.pulsemonitor.common.dto.MemoryStats;
import com.pulsemonitor.common.dto.NetworkStats;
import com.pulsemonitor.common.dto.ProcessDetails;
import com.pulsemonitor.common.net.MessageReader;
import com.pulsemonitor.common.net.MessageWriter;
import com.pulsemonitor.common.protocol.*;
import com.pulsemonitor.common.util.DropOldestQueue;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class AgentConnectionTest {

    private final DropOldestQueue<MetricsSnapshot> queue = new DropOldestQueue<>(10);
    private final FakeSource source = new FakeSource();
    private final MetricsCollector collector = new MetricsCollector(source, "a", queue, false);
    private final CommandExecutor commands = new CommandExecutor(source, collector);
    private ServerSocket server;
    private AgentConnection connection;
    private Thread runner;

    @BeforeEach
    void start() throws IOException {
        server = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
        connection = new AgentConnection("localhost", server.getLocalPort(),
                new AgentHello("t", "a", "a", "h", "os", "cpu", 1), queue, commands);
        runner = Thread.ofPlatform().start(connection::run);
    }

    @AfterEach
    void stop() throws IOException {
        connection.close();
        commands.close();
        collector.close();
        server.close();
    }

    @Test
    void signsInSendsSnapshotsAndAnswersCommands() throws IOException {
        try (Peer peer = accept()) {
            assertInstanceOf(AgentHello.class, peer.reader.read());
            peer.writer.write(new HelloAck("s", Instant.now()));
            peer.writer.write(new RefreshRequest("r1", "a"));
            boolean snapshot = false;
            CommandResult result = null;
            while (!snapshot || result == null) {
                switch (peer.reader.read()) {
                    case MetricsSnapshot s -> snapshot = true;
                    case CommandResult r -> result = r;
                    case Message other -> { }
                }
            }
            assertEquals(new CommandResult("r1", true, "Refreshed."), result);
        }
    }

    @Test
    void reconnectsAfterTheServerIsGone() throws IOException {
        try (Peer peer = accept()) {
            peer.reader.read();
            peer.writer.write(new HelloAck("s", Instant.now()));
        }
        try (Peer again = accept()) {
            assertInstanceOf(AgentHello.class, again.reader.read());
        }
    }

    @Test
    void givesUpWhenRefused() throws Exception {
        try (Peer peer = accept()) {
            peer.reader.read();
            peer.writer.write(new ErrorMessage(null, ErrorCode.UNAUTHORIZED, "wrong token"));
            runner.join(5_000);
            assertFalse(runner.isAlive());
        }
    }

    private Peer accept() throws IOException {
        return new Peer(server.accept());
    }

    private static final class Peer implements AutoCloseable {
        private final Socket socket;
        private final MessageReader reader;
        private final MessageWriter writer;

        Peer(Socket socket) throws IOException {
            this.socket = socket;
            this.reader = new MessageReader(socket.getInputStream());
            this.writer = new MessageWriter(socket.getOutputStream());
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }

    private static final class FakeSource implements MetricsSource {
        @Override
        public MachineFacts describeMachine() {
            return new MachineFacts("h", "os", "cpu", 1);
        }

        @Override
        public MetricsSnapshot sample(String machineId) {
            return MetricsSnapshot.builder(machineId)
                    .cpu(new CpuStats(1, 1, 98, 1, 1, 1)).memory(new MemoryStats(2, 1, -1, 0, 0))
                    .disk(new DiskStats(0, 0, 0, 0, 0, 0)).network(new NetworkStats(0, 0, 0, 0, 0, 0, List.of()))
                    .build();
        }

        @Override
        public Optional<ProcessDetails> findProcess(int pid) {
            return Optional.empty();
        }
    }
}
