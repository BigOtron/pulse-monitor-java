package com.pulsemonitor.client.net;

import com.pulsemonitor.common.net.Backoff;
import com.pulsemonitor.common.net.MessageReader;
import com.pulsemonitor.common.net.ProtocolDefaults;
import com.pulsemonitor.common.protocol.ErrorCode;
import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.Heartbeat;
import com.pulsemonitor.common.protocol.HelloAck;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.util.Shutdown;
import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Keeps the client connected and delivers every message to the user interface thread. */
// Concurrency: JavaFX Service - reading from the network blocks, so it runs on a background thread.
// Every change of the user interface goes through Platform.runLater.
public final class ConnectionService extends Service<Void> implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(ConnectionService.class);

    private final ServerConnection connection;
    private final Consumer<Message> onMessage;
    private final ReadOnlyObjectWrapper<ConnectionState> connectionState =
            new ReadOnlyObjectWrapper<>(ConnectionState.CONNECTING);
    private final ExecutorService readerThread =
            Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("client-reader").factory());
    private final ScheduledExecutorService heartbeats = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("client-heartbeat").factory());

    /** @param onMessage called on the user interface thread for every message that is not an answer */
    public ConnectionService(ServerConnection connection, Consumer<Message> onMessage) {
        this.connection = connection;
        this.onMessage = onMessage;
        setExecutor(readerThread);
        long interval = ProtocolDefaults.HEARTBEAT_INTERVAL.toMillis();
        heartbeats.scheduleAtFixedRate(() -> connection.send(new Heartbeat()),
                interval, interval, TimeUnit.MILLISECONDS);
    }

    public ReadOnlyObjectProperty<ConnectionState> connectionStateProperty() {
        return connectionState.getReadOnlyProperty();
    }

    @Override
    protected Task<Void> createTask() {
        return new Task<>() {
            @Override
            protected Void call() throws InterruptedException {
                Backoff backoff = new Backoff(Duration.ofSeconds(1), Duration.ofSeconds(15));
                while (!isCancelled()) {
                    try {
                        if (!connectAndRead(backoff)) {
                            return null;
                        }
                    } catch (IOException e) {
                        log.info("Connection to {} lost: {}", connection.address(), e.getMessage());
                    } finally {
                        connection.disconnect();
                    }
                    if (!isCancelled()) {
                        show(ConnectionState.RECONNECTING);
                        Thread.sleep(backoff.nextDelayMillis());
                    }
                }
                return null;
            }
        };
    }

    /** Returns false if the server refused us for good. Leaves with an exception when the connection is lost. */
    private boolean connectAndRead(Backoff backoff) throws IOException {
        MessageReader[] reader = new MessageReader[1];
        Message answer = connection.open(reader);
        if (answer instanceof ErrorMessage error && error.code() == ErrorCode.UNAUTHORIZED) {
            log.error("{}", error.text());
            show(ConnectionState.REFUSED);
            return false;
        }
        if (!(answer instanceof HelloAck)) {
            throw new IOException("Unexpected answer to the sign-in");
        }
        log.info("Connected to {}", connection.address());
        backoff.reset();
        show(ConnectionState.CONNECTED);
        while (true) {
            Message message = reader[0].read();
            if (!connection.completeRequest(message)) {
                Platform.runLater(() -> onMessage.accept(message));
            }
        }
    }

    private void show(ConnectionState state) {
        Platform.runLater(() -> connectionState.set(state));
    }

    // Concurrency: graceful shutdown
    @Override
    public void close() {
        cancel();
        Shutdown.stop("heartbeats", heartbeats);
        connection.close();
        readerThread.shutdownNow();
    }
}
