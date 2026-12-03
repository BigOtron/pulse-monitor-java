package com.pulsemonitor.server.command;

import com.pulsemonitor.common.net.ProtocolDefaults;
import com.pulsemonitor.common.protocol.AgentRequest;
import com.pulsemonitor.common.protocol.ErrorCode;
import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.server.session.AgentSession;
import com.pulsemonitor.server.session.SessionRegistry;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Forwards requests to agents and matches each answer to its request. */
public final class CommandDispatcher {

    private record Pending(AgentSession agent, CompletableFuture<Message> answer) {
    }

    private final SessionRegistry registry;
    private final Map<String, Pending> pending = new ConcurrentHashMap<>();

    public CommandDispatcher(SessionRegistry registry) {
        this.registry = registry;
    }

    /** Sends the request to its machine. The result is always a message: the answer or an error. */
    // Concurrency: CompletableFuture - stands for an answer that arrives later, on another thread, or never.
    public CompletableFuture<Message> forward(AgentRequest request) {
        String id = request.requestId();
        AgentSession agent = registry.findAgent(request.machineId()).orElse(null);
        if (agent == null) {
            return CompletableFuture.completedFuture(
                    new ErrorMessage(id, ErrorCode.MACHINE_OFFLINE, "The machine is offline."));
        }
        CompletableFuture<Message> answer = new CompletableFuture<>();
        if (pending.putIfAbsent(id, new Pending(agent, answer)) != null) {
            return CompletableFuture.completedFuture(
                    new ErrorMessage(id, ErrorCode.BAD_REQUEST, "This request id is already in use."));
        }
        CompletableFuture<Message> result = answer
                .completeOnTimeout(new ErrorMessage(id, ErrorCode.TIMEOUT, "The machine did not answer in time."),
                        ProtocolDefaults.REQUEST_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
                .whenComplete((message, error) -> pending.remove(id));
        try {
            agent.connection().sendNow(request);
        } catch (IOException e) {
            answer.complete(new ErrorMessage(id, ErrorCode.MACHINE_OFFLINE, "The machine is offline."));
        }
        return result;
    }

    /** Called when an agent answered. Only the agent that got the request may answer it. */
    public void complete(AgentSession from, String requestId, Message answer) {
        Pending waiting = requestId == null ? null : pending.get(requestId);
        if (waiting != null && waiting.agent().equals(from)) {
            waiting.answer().complete(answer);
        }
    }

    /** Called when an agent is gone: nobody has to wait for it any longer. */
    public void failAllOf(AgentSession agent) {
        pending.forEach((id, waiting) -> {
            if (waiting.agent().equals(agent)) {
                waiting.answer().complete(
                        new ErrorMessage(id, ErrorCode.MACHINE_OFFLINE, "The machine went offline."));
            }
        });
    }
}
