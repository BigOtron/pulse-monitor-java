package com.pulsemonitor.server.handler;

import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.server.session.AgentSession;
import com.pulsemonitor.server.session.ClientSession;
import com.pulsemonitor.server.session.Session;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Finds the right handler for a message.
 *
 * <p>Agents and clients have separate tables. So an agent can never send a client's message, such as a kill request.
 */
// Pattern: Factory - the connection code asks for a handler and never needs a long if/else over message types.
public final class MessageHandlerFactory {

    private final Map<Class<?>, MessageHandler<Session, Message>> forAgents = new HashMap<>();
    private final Map<Class<?>, MessageHandler<Session, Message>> forClients = new HashMap<>();

    public <M extends Message> MessageHandlerFactory onAgent(
            Class<M> type, MessageHandler<AgentSession, M> handler) {
        forAgents.put(type, (session, message) -> handler.handle((AgentSession) session, type.cast(message)));
        return this;
    }

    public <M extends Message> MessageHandlerFactory onClient(
            Class<M> type, MessageHandler<ClientSession, M> handler) {
        forClients.put(type, (session, message) -> handler.handle((ClientSession) session, type.cast(message)));
        return this;
    }

    /** Returns nothing if this sender may not send this type of message. */
    public Optional<MessageHandler<Session, Message>> handlerFor(Session session, Message message) {
        Map<Class<?>, MessageHandler<Session, Message>> table = switch (session) {
            case AgentSession agent -> forAgents;
            case ClientSession client -> forClients;
        };
        return Optional.ofNullable(table.get(message.getClass()));
    }
}
