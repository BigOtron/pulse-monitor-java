package com.pulsemonitor.client.net;

import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.Reply;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Matches each answer to the request that is waiting for it. */
public final class RequestTracker {

    private final Map<String, CompletableFuture<Message>> waiting = new ConcurrentHashMap<>();
    private final Duration timeout;

    public RequestTracker(Duration timeout) {
        this.timeout = timeout;
    }

    /** Registers a request. The future ends with the answer, or with a {@link RequestFailedException}. */
    // Concurrency: CompletableFuture - the answer arrives later on the network thread. Nobody has to wait for it.
    public CompletableFuture<Message> register(String requestId) {
        CompletableFuture<Message> future = new CompletableFuture<>();
        waiting.put(requestId, future);
        // Without an answer in time, the future fails by itself.
        CompletableFuture.delayedExecutor(timeout.toMillis(), TimeUnit.MILLISECONDS)
                .execute(() -> future.completeExceptionally(new RequestFailedException("No answer in time.")));
        return future.whenComplete((answer, error) -> waiting.remove(requestId));
    }

    /** Returns true if this message was the answer to a waiting request. */
    public boolean complete(Message message) {
        switch (message) {
            case Reply reply -> {
                CompletableFuture<Message> future = waiting.get(reply.requestId());
                return future != null && future.complete(reply);
            }
            case ErrorMessage error when error.requestId() != null -> {
                CompletableFuture<Message> future = waiting.get(error.requestId());
                return future != null && future.completeExceptionally(new RequestFailedException(error.text()));
            }
            default -> {
                return false;
            }
        }
    }

    public void failAll(String reason) {
        waiting.values().forEach(future -> future.completeExceptionally(new RequestFailedException(reason)));
    }
}
