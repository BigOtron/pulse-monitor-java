package com.pulsemonitor.server.net;

import com.pulsemonitor.common.protocol.AgentHello;
import com.pulsemonitor.common.protocol.ClientHello;
import com.pulsemonitor.common.protocol.ErrorCode;
import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.HelloAck;
import com.pulsemonitor.common.protocol.MachineListUpdate;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.Request;
import com.pulsemonitor.server.command.CommandDispatcher;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.event.ServerEvent.MachineOffline;
import com.pulsemonitor.server.event.ServerEvent.MachineOnline;
import com.pulsemonitor.server.handler.MessageHandler;
import com.pulsemonitor.server.handler.MessageHandlerFactory;
import com.pulsemonitor.server.session.AgentSession;
import com.pulsemonitor.server.session.ClientSession;
import com.pulsemonitor.server.session.MachineDirectory;
import com.pulsemonitor.server.session.Session;
import com.pulsemonitor.server.session.SessionRegistry;
import java.io.EOFException;
import java.io.IOException;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The life of one connection: sign in, handle messages, clean up. Shared by all connections, so it has no state. */
final class ConnectionHandler {

    private static final Logger log = LoggerFactory.getLogger(ConnectionHandler.class);
    private static final Duration HELLO_TIMEOUT = Duration.ofSeconds(5);
    private static final int MAX_NAME_LENGTH = 100;

    private final byte[] token;
    private final SessionRegistry registry;
    private final MachineDirectory directory;
    private final EventBus events;
    private final CommandDispatcher dispatcher;
    private final MessageHandlerFactory handlers;
    private final ExecutorService requestThreads;

    ConnectionHandler(String token, SessionRegistry registry, MachineDirectory directory, EventBus events,
                      CommandDispatcher dispatcher, MessageHandlerFactory handlers, ExecutorService requestThreads) {
        this.token = token.getBytes(StandardCharsets.UTF_8);
        this.registry = registry;
        this.directory = directory;
        this.events = events;
        this.dispatcher = dispatcher;
        this.handlers = handlers;
        this.requestThreads = requestThreads;
    }

    /** Runs until the connection ends. */
    void serve(Connection connection) {
        Session session = null;
        try {
            connection.setReadTimeout(HELLO_TIMEOUT);
            session = signIn(connection).orElse(null);
            if (session == null) {
                return;
            }
            connection.setReadTimeout(Duration.ZERO); // from now on the heartbeat monitor watches the connection
            while (true) {
                dispatch(session, connection.read());
            }
        } catch (EOFException | SocketException e) {
            log.debug("{} disconnected: {}", connection.remoteAddress(), e.getMessage());
        } catch (IOException e) {
            log.warn("Closing {}: {}", connection.remoteAddress(), e.getMessage());
        } finally {
            connection.close();
            if (session != null) {
                signOut(session);
            }
        }
    }

    private Optional<Session> signIn(Connection connection) throws IOException {
        Message first = connection.read();
        return switch (first) {
            case AgentHello hello when validName(hello.machineId()) && rightToken(hello.token()) ->
                    Optional.of(addAgent(connection, hello));
            case ClientHello hello when validName(hello.clientName()) && rightToken(hello.token()) ->
                    Optional.of(addClient(connection, hello));
            default -> {
                log.warn("Refused {}: wrong token, bad name or no hello", connection.remoteAddress());
                connection.sendNow(new ErrorMessage(null, ErrorCode.UNAUTHORIZED,
                        "Sign-in refused. Check the token (auth.token) and the name."));
                yield Optional.empty();
            }
        };
    }

    private AgentSession addAgent(Connection connection, AgentHello hello) throws IOException {
        AgentSession agent = new AgentSession(newId(), connection, hello);
        connection.sendNow(new HelloAck(agent.id(), Instant.now()));
        connection.startWriter();
        registry.addAgent(agent).ifPresent(this::replace);
        events.publish(new MachineOnline(hello, Instant.now()));
        log.info("Agent {} connected from {}", agent.machineId(), connection.remoteAddress());
        return agent;
    }

    private ClientSession addClient(Connection connection, ClientHello hello) throws IOException {
        ClientSession client = new ClientSession(newId(), connection, hello.clientName());
        connection.sendNow(new HelloAck(client.id(), Instant.now()));
        connection.startWriter();
        registry.addClient(client);
        connection.sendLater(new MachineListUpdate(directory.all()));
        log.info("Client {} connected from {}", client.clientName(), connection.remoteAddress());
        return client;
    }

    /** Two agents with one name: the newest wins. The old one is told, so it does not come back. */
    private void replace(AgentSession old) {
        log.warn("Agent {} was replaced by a newer one", old.machineId());
        requestThreads.execute(() -> { // own thread: the old connection may be stuck
            try {
                old.connection().sendNow(new ErrorMessage(null, ErrorCode.REPLACED,
                        "Another agent signed in with the name " + old.machineId() + "."));
            } catch (IOException e) {
                log.debug("Could not tell the old agent", e);
            } finally {
                old.connection().close();
            }
        });
    }

    private void dispatch(Session session, Message message) throws IOException {
        Optional<MessageHandler<Session, Message>> handler = handlers.handlerFor(session, message);
        if (handler.isEmpty()) {
            log.warn("{} may not send {}", session.connection().remoteAddress(), message.getClass().getSimpleName());
            String id = message instanceof Request request ? request.requestId() : null;
            session.connection().sendNow(new ErrorMessage(id, ErrorCode.BAD_REQUEST, "Message not allowed."));
            return;
        }
        if (message instanceof Request request) {
            // Requests may take a while (database, agent). On their own thread they do not block this connection.
            startRequest(session, request, handler.get());
        } else {
            handler.get().handle(session, message);
        }
    }

    private void startRequest(Session session, Request request, MessageHandler<Session, Message> handler) {
        try {
            requestThreads.execute(() -> runRequest(session, request, handler));
        } catch (RejectedExecutionException e) {
            log.debug("Server is stopping, request ignored");
        }
    }

    private void runRequest(Session session, Request request, MessageHandler<Session, Message> handler) {
        try {
            handler.handle(session, request);
        } catch (IOException e) {
            session.connection().close();
        } catch (RuntimeException e) {
            log.error("Request failed: {}", request, e);
            session.connection().sendLater(
                    new ErrorMessage(request.requestId(), ErrorCode.INTERNAL, "The server could not do this."));
        }
    }

    private void signOut(Session session) {
        switch (session) {
            case AgentSession agent -> {
                dispatcher.failAllOf(agent);
                // If a newer agent took the name, the machine is still online.
                if (registry.removeAgent(agent)) {
                    events.publish(new MachineOffline(agent.machineId(), Instant.now()));
                }
                log.info("Agent {} disconnected", agent.machineId());
            }
            case ClientSession client -> {
                registry.removeClient(client);
                log.info("Client {} disconnected", client.clientName());
            }
        }
    }

    /** Compares in constant time, so the answer time does not reveal how much of the token was right. */
    private boolean rightToken(String candidate) {
        return MessageDigest.isEqual(token, candidate.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean validName(String name) {
        return !name.isBlank() && name.length() <= MAX_NAME_LENGTH;
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }
}
