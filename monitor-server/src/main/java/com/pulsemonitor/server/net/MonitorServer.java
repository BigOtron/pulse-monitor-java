package com.pulsemonitor.server.net;

import com.pulsemonitor.common.util.Shutdown;
import com.pulsemonitor.server.ServerSettings;
import com.pulsemonitor.server.command.CommandDispatcher;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.handler.MessageHandlerFactory;
import com.pulsemonitor.server.session.MachineDirectory;
import com.pulsemonitor.server.session.SessionRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Waits for TCP connections and gives each one its own thread. */
public final class MonitorServer implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(MonitorServer.class);
    private static final int WAITING_CONNECTIONS = 50;

    private final ServerSettings settings;
    private final ConnectionHandler handler;
    private final Set<Connection> open = ConcurrentHashMap.newKeySet();
    private final ServerSocket serverSocket;

    // Concurrency: one virtual thread per connection. A connection mostly waits for data, and a waiting virtual
    // thread costs almost nothing. So the code stays simple (read, handle, repeat) even with many connections.
    private final ExecutorService threads = Executors.newThreadPerTaskExecutor(
            Thread.ofVirtual().name("connection-", 1).factory());

    public MonitorServer(ServerSettings settings, SessionRegistry registry, MachineDirectory directory,
                         EventBus events, CommandDispatcher dispatcher, MessageHandlerFactory handlers)
            throws IOException {
        this.settings = settings;
        this.handler = new ConnectionHandler(settings.token(), registry, directory, events, dispatcher, handlers,
                threads);
        this.serverSocket = new ServerSocket();
    }

    public void start() throws IOException {
        serverSocket.bind(new InetSocketAddress(settings.bindAddress(), settings.port()), WAITING_CONNECTIONS);
        Thread.ofPlatform().name("acceptor").start(this::acceptLoop);
        log.info("Listening on {}:{}", settings.bindAddress().getHostAddress(), port());
    }

    public int port() {
        return serverSocket.getLocalPort();
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                threads.execute(() -> serve(socket));
            } catch (IOException | RejectedExecutionException e) {
                if (!serverSocket.isClosed()) {
                    log.warn("Could not accept a connection: {}", e.getMessage());
                }
            }
        }
    }

    private void serve(Socket socket) {
        try (socket) {
            socket.setTcpNoDelay(true); // send small messages at once
            Connection connection = new Connection(socket);
            open.add(connection);
            try {
                handler.serve(connection);
            } finally {
                open.remove(connection);
            }
        } catch (IOException e) {
            log.debug("Connection failed at the start", e);
        }
    }

    @Override
    public void close() {
        try {
            serverSocket.close();
        } catch (IOException e) {
            log.debug("Closing the server socket failed", e);
        }
        open.forEach(Connection::close); // wakes up every thread that waits for data
        Shutdown.stop("connections", threads);
    }
}
