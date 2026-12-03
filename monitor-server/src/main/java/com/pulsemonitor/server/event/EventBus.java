package com.pulsemonitor.server.event;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Delivers events to everyone who registered for them.
 *
 * <p>Listeners run on the thread that publishes, so they must be quick: put work into a queue, do not do it here.
 */
// Pattern: Observer - the network code only says "a snapshot arrived". It does not know who listens
// (live forwarding, database writer, alerts), so new listeners need no change there.
public final class EventBus {

    private static final Logger log = LoggerFactory.getLogger(EventBus.class);

    // Concurrency: CopyOnWriteArrayList - many threads publish at the same time, listeners are rarely added.
    private final List<Listener<?>> listeners = new CopyOnWriteArrayList<>();

    public <E extends ServerEvent> void subscribe(Class<E> type, Consumer<E> action) {
        listeners.add(new Listener<>(type, action));
    }

    public void publish(ServerEvent event) {
        for (Listener<?> listener : listeners) {
            listener.deliver(event);
        }
    }

    private record Listener<E extends ServerEvent>(Class<E> type, Consumer<E> action) {

        void deliver(ServerEvent event) {
            if (!type.isInstance(event)) {
                return;
            }
            try {
                action.accept(type.cast(event));
            } catch (RuntimeException e) {
                // One broken listener must not stop the others or close the connection.
                log.error("Listener for {} failed", type.getSimpleName(), e);
            }
        }
    }
}
