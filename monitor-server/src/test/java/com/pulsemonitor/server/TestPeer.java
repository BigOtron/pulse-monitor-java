package com.pulsemonitor.server;

import com.pulsemonitor.common.dto.CpuStats;
import com.pulsemonitor.common.dto.DiskStats;
import com.pulsemonitor.common.dto.MemoryStats;
import com.pulsemonitor.common.dto.NetworkStats;
import com.pulsemonitor.common.dto.ProcessInfo;
import com.pulsemonitor.common.net.MessageReader;
import com.pulsemonitor.common.net.MessageWriter;
import com.pulsemonitor.common.protocol.*;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.util.List;

/** A small agent or client for tests. Reading fails after 8 seconds. */
public final class TestPeer implements AutoCloseable {

    public static final String TOKEN = "test-token";

    private final Socket socket;
    private final MessageReader reader;
    private final MessageWriter writer;

    private TestPeer(int port) throws IOException {
        socket = new Socket(InetAddress.getLoopbackAddress(), port);
        socket.setSoTimeout(8_000);
        reader = new MessageReader(socket.getInputStream());
        writer = new MessageWriter(socket.getOutputStream());
    }

    public static TestPeer connect(int port) throws IOException {
        return new TestPeer(port);
    }

    public static TestPeer agent(int port, String name) throws IOException {
        TestPeer peer = new TestPeer(port);
        peer.send(new AgentHello(TOKEN, name, name, "host", "macOS", "M1", 16_000L));
        peer.waitFor(HelloAck.class);
        return peer;
    }

    public static TestPeer client(int port, String name) throws IOException {
        TestPeer peer = new TestPeer(port);
        peer.send(new ClientHello(TOKEN, name));
        peer.waitFor(HelloAck.class);
        return peer;
    }

    public void send(Message message) throws IOException {
        writer.write(message);
    }

    public Message read() throws IOException {
        return reader.read();
    }

    /** Skips other messages until one of this type arrives. */
    public <M extends Message> M waitFor(Class<M> type) throws IOException {
        while (true) {
            Message message = reader.read();
            if (type.isInstance(message)) {
                return type.cast(message);
            }
        }
    }

    public static MetricsSnapshot snapshot(String machineId, double cpu, ProcessInfo... processes) {
        return MetricsSnapshot.builder(machineId)
                .cpu(new CpuStats(cpu, 0, 100 - cpu, 8, 600, 3000))
                .memory(new MemoryStats(16_000, 8_000, ProcessInfo.UNKNOWN, 1, 2))
                .disk(new DiskStats(1, 2, 3, 4, 5, 6))
                .network(new NetworkStats(1, 2, 3, 4, 5, 6, List.of()))
                .processes(List.of(processes))
                .build();
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
