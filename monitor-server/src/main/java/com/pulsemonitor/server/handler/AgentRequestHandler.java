package com.pulsemonitor.server.handler;

import com.pulsemonitor.common.protocol.AgentRequest;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.server.command.CommandDispatcher;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.event.ServerEvent.CommandFinished;
import com.pulsemonitor.server.session.ClientSession;
import java.io.IOException;
import java.time.Instant;

/** A client wants something from an agent (kill, refresh, details): forward it and send back the answer. */
public final class AgentRequestHandler<R extends AgentRequest> implements MessageHandler<ClientSession, R> {

    private final CommandDispatcher dispatcher;
    private final EventBus events;

    public AgentRequestHandler(CommandDispatcher dispatcher, EventBus events) {
        this.dispatcher = dispatcher;
        this.events = events;
    }

    @Override
    public void handle(ClientSession client, R request) throws IOException {
        // join() waits. That is fine: every request runs on its own virtual thread, and a timeout always ends it.
        Message answer = dispatcher.forward(request).join();
        // Even if the client is gone by now, the command must be in the audit log.
        try {
            client.connection().sendNow(answer);
        } finally {
            events.publish(new CommandFinished(client.clientName(), request, answer, Instant.now()));
        }
    }
}
