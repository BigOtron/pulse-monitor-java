package com.pulsemonitor.common.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pulsemonitor.common.dto.*;
import com.pulsemonitor.common.protocol.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class FramingTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:15:30.123Z");

    static Stream<Message> everyMessage() {
        return Stream.of(
                new AgentHello("t", "laptop-A", "laptop-A", "host", "macOS", "M1", 16L),
                new ClientHello("t", "Anna"),
                new HelloAck("s1", NOW),
                new Heartbeat(),
                new ErrorMessage("r1", ErrorCode.TIMEOUT, "too slow"),
                snapshot("laptop-A"),
                new Subscribe("laptop-A"),
                new Unsubscribe("laptop-A"),
                new MachineListUpdate(List.of(
                        new MachineInfo("laptop-A", "host", "macOS", "M1", 16L, true, 12.5, NOW))),
                new KillProcessRequest("r1", "laptop-A", 42, 1000L, "sleep", true),
                new RefreshRequest("r1", "laptop-A"),
                new CommandResult("r1", true, "done"),
                new ProcessDetailsRequest("r1", "laptop-A", 42, 1000L),
                new ProcessDetailsResponse("r1", new ProcessDetails(
                        42, 1, "sleep", "me", "/bin/sleep", "sleep 100", 1000L, 1, 2048L, "SLEEPING")),
                new HistoryRequest("r1", "laptop-A", Metric.CPU_TOTAL, NOW, NOW.plusSeconds(60), 5),
                new HistoryResponse("r1", List.of(new HistoryPoint(NOW, 10.5, 20.0))),
                new TopProcessesRequest("r1", "laptop-A", NOW, NOW.plusSeconds(60)),
                new TopProcessesResponse("r1", List.of(new TopProcess("java", 55.5, 99.9, 4096L))),
                new AlertListRequest("r1", 100),
                new AlertListResponse("r1", List.of(
                        new AlertInfo(1, "laptop-A", "High CPU", Metric.CPU_TOTAL, 95.0, NOW, null))),
                new AlertRaised("laptop-A", "High CPU", Metric.CPU_TOTAL, 95.0, NOW),
                new AlertResolved("laptop-A", "High CPU", NOW));
    }

    @ParameterizedTest
    @MethodSource("everyMessage")
    void everyMessageSurvivesTheTrip(Message message) throws IOException {
        assertEquals(message, reader(frames(message)).read());
    }

    @Test
    void theListAboveHasEveryRecordOfTheProtocol() {
        Set<Class<?>> covered = new HashSet<>(everyMessage().map(Object::getClass).toList());
        assertEquals(concreteTypes(Message.class), covered);
    }

    @Test
    void severalMessagesInOneStream() throws IOException {
        MessageReader reader = reader(frames(new Heartbeat(), new Subscribe("ü你"), new Heartbeat()));
        assertEquals(new Heartbeat(), reader.read());
        assertEquals(new Subscribe("ü你"), reader.read());
        assertEquals(new Heartbeat(), reader.read());
        assertThrows(EOFException.class, reader::read);
    }

    @Test
    void rejectsBadLengths() throws IOException {
        for (int length : new int[] {0, -1, Integer.MAX_VALUE, MessageReader.MAX_MESSAGE_BYTES + 1}) {
            assertThrows(ProtocolException.class, () -> reader(frame(length, "{}")).read());
        }
    }

    @Test
    void rejectsBrokenMessages() {
        for (String json : List.of("not json", "null", "[]", "{}", "{\"type\":\"Nope\"}",
                "{\"type\":\"Subscribe\"}", "{\"type\":\"ErrorMessage\",\"code\":\"NOPE\"}")) {
            assertThrows(ProtocolException.class, () -> reader(frame(json.length(), json)).read(), json);
        }
    }

    @Test
    void cutOffMessageIsEndOfStream() {
        assertThrows(EOFException.class, () -> reader(frame(100, "{\"type\":")).read());
    }

    @Test
    void ignoresUnknownFields() throws IOException {
        String json = "{\"type\":\"Subscribe\",\"machineId\":\"a\",\"newField\":1}";
        assertEquals(new Subscribe("a"), reader(frame(json.length(), json)).read());
    }

    @Test
    void tokenIsNeverPrinted() {
        assertFalse(new AgentHello("secret", "a", "a", "h", "o", "c", 1).toString().contains("secret"));
        assertFalse(new ClientHello("secret", "a").toString().contains("secret"));
    }

    @Test
    void manyThreadsNeverMixTheirBytes() throws Exception {
        int threads = 8;
        int perThread = 200;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        MessageWriter writer = new MessageWriter(bytes);
        try (var pool = Executors.newFixedThreadPool(threads)) {
            for (int t = 0; t < threads; t++) {
                String name = "x".repeat(50 + t * 1000);
                pool.submit(() -> {
                    for (int i = 0; i < perThread; i++) {
                        writer.write(new Subscribe(name));
                    }
                    return null;
                });
            }
            pool.shutdown();
            assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
        }
        MessageReader reader = reader(bytes.toByteArray());
        for (int i = 0; i < threads * perThread; i++) {
            assertTrue(reader.read() instanceof Subscribe);
        }
        assertThrows(EOFException.class, reader::read);
    }

    @Test
    void backoffDoublesUntilTheMaximumAndResets() {
        Backoff backoff = new Backoff(Duration.ofSeconds(1), Duration.ofSeconds(5));
        List<Long> delays = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            delays.add(backoff.nextDelayMillis());
        }
        assertEquals(List.of(1000L, 2000L, 4000L, 5000L), delays);
        backoff.reset();
        assertEquals(1000L, backoff.nextDelayMillis());
    }

    static MetricsSnapshot snapshot(String machineId) {
        return MetricsSnapshot.builder(machineId)
                .timestamp(NOW)
                .cpu(new CpuStats(10, 5, 85, 8, 600, 3000))
                .memory(new MemoryStats(16, 8, ProcessInfo.UNKNOWN, 1, 2))
                .disk(new DiskStats(1, 2, 3, 4, 5, 6))
                .network(new NetworkStats(1, 2, 3, 4, 5, 6,
                        List.of(new InterfaceStats("en0", "Wi-Fi", 1, 2, 3, 4))))
                .processes(List.of(new ProcessInfo(42, "java", "me", 150.5, 1000, 20, 4096, 1, 2, 1000)))
                .build();
    }

    private static Set<Class<?>> concreteTypes(Class<?> type) {
        if (!type.isSealed()) {
            return Set.of(type);
        }
        Set<Class<?>> result = new HashSet<>();
        for (Class<?> sub : type.getPermittedSubclasses()) {
            result.addAll(concreteTypes(sub));
        }
        return result;
    }

    private static byte[] frames(Message... messages) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        MessageWriter writer = new MessageWriter(bytes);
        for (Message message : messages) {
            writer.write(message);
        }
        return bytes.toByteArray();
    }

    private static byte[] frame(int length, String body) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(length);
        out.write(body.getBytes(StandardCharsets.UTF_8));
        return bytes.toByteArray();
    }

    private static MessageReader reader(byte[] bytes) {
        return new MessageReader(new ByteArrayInputStream(bytes));
    }
}
