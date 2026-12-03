package com.pulsemonitor.agent.net;

import com.pulsemonitor.agent.command.CommandExecutor;
import com.pulsemonitor.common.net.Backoff;
import com.pulsemonitor.common.net.MessageReader;
import com.pulsemonitor.common.net.MessageWriter;
import com.pulsemonitor.common.net.ProtocolDefaults;
import com.pulsemonitor.common.net.ProtocolException;
import com.pulsemonitor.common.protocol.AgentHello;
import com.pulsemonitor.common.protocol.AgentRequest;
import com.pulsemonitor.common.protocol.ErrorCode;
import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.Heartbeat;
import com.pulsemonitor.common.protocol.HelloAck;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.common.util.DropOldestQueue;
import com.pulsemonitor.common.util.Shutdown;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Keeps the agent connected to the server. Reconnects by itself, with growing waiting times. */
public final class AgentConnection implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(AgentConnection.class);

    private final String host;
    private final int port;
    private final AgentHello hello;
    private final DropOldestQueue<MetricsSnapshot> queue;
    private final CommandExecutor commands;
    private final Backoff backoff = new Backoff(Duration.ofSeconds(1), Duration.ofSeconds(30));
    private final ScheduledExecutorService heartbeats =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("heartbeat").factory());

    private volatile boolean running = true;
    private volatile Socket socket;
    private volatile Thread runner;

    public AgentConnection(String host, int port, AgentHello hello, DropOldestQueue<MetricsSnapshot> queue,
                           CommandExecutor commands) {
        this.host = host;
        this.port = port;
        this.hello = hello;
        this.queue = queue;
        this.commands = commands;
    }

    /** Runs until {@link #close} is called or the server refuses this agent for good. */
    public void run() {
        runner = Thread.currentThread();
        while (running) {
            try {
                connectOnce();
            } catch (EOFException e) {
                log.warn("The server closed the connection");
            } catch (IOException e) {
                if (running) {
                    log.warn("No connection to {}:{}: {}", host, port, e.getMessage());
                }
            }
            if (running && !sleep(backoff.nextDelayMillis())) {
                return;
            }
        }
    }

    private void connectOnce() throws IOException {
        try (Socket s = new Socket()) {
            socket = s;
            s.setTcpNoDelay(true);
            s.connect(new InetSocketAddress(host, port), (int) ProtocolDefaults.CONNECT_TIMEOUT.toMillis());
            // The server sends heartbeats. If nothing at all arrives, read() fails and we reconnect.
            s.setSoTimeout((int) ProtocolDefaults.SILENCE_TIMEOUT.toMillis());
            MessageWriter writer = new MessageWriter(s.getOutputStream());
            MessageReader reader = new MessageReader(s.getInputStream());

            writer.write(hello);
            if (!signInAccepted(reader.read())) {
                return;
            }
            log.info("Connected to {}:{} as {}", host, port, hello.machineId());
            backoff.reset();
            serve(s, reader, writer);
        }
    }

    private boolean signInAccepted(Message answer) throws ProtocolException {
        return switch (answer) {
            case HelloAck ack -> true;
            case ErrorMessage error -> {
                handleError(error);
                yield false;
            }
            default -> throw new ProtocolException("Unexpected answer: " + answer.getClass().getSimpleName());
        };
    }

    private void serve(Socket s, MessageReader reader, MessageWriter writer) throws IOException {
        queue.clear(); // samples from before the connection are too old
        Thread sender = Thread.ofPlatform().name("sender").start(
                new SnapshotSender(queue, writer, () -> closeQuietly(s)));
        long interval = ProtocolDefaults.HEARTBEAT_INTERVAL.toMillis();
        ScheduledFuture<?> heartbeat = heartbeats.scheduleAtFixedRate(
                () -> send(s, writer, new Heartbeat()), interval, interval, TimeUnit.MILLISECONDS);
        try {
            while (running) {
                switch (reader.read()) {
                    case AgentRequest request -> commands.submit(request, reply -> send(s, writer, reply));
                    case Heartbeat ignored -> { }
                    case ErrorMessage error -> {
                        if (handleError(error)) {
                            return;
                        }
                    }
                    case Message other -> log.warn("Ignoring {}", other.getClass().getSimpleName());
                }
            }
        } finally {
            heartbeat.cancel(true);
            sender.interrupt();
            closeQuietly(s);
        }
    }

    /** Returns true if it makes no sense to connect again. */
    private boolean handleError(ErrorMessage error) {
        log.error("Server says {}: {}", error.code(), error.text());
        if (error.code() == ErrorCode.UNAUTHORIZED || error.code() == ErrorCode.REPLACED) {
            running = false;
            return true;
        }
        return false;
    }

    private static void send(Socket s, MessageWriter writer, Message message) {
        try {
            writer.write(message);
        } catch (IOException e) {
            closeQuietly(s); // wakes up the reading thread, which then reconnects
        }
    }

    private boolean sleep(long millis) {
        log.info("Trying again in {} s", millis / 1000);
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (IOException e) {
            log.debug("Closing failed", e);
        }
    }

    @Override
    public void close() {
        running = false;
        Socket s = socket;
        if (s != null) {
            closeQuietly(s);
        }
        Thread r = runner;
        if (r != null) {
            r.interrupt();
        }
        Shutdown.stop("heartbeat", heartbeats);
    }
}
