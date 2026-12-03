package com.pulsemonitor.common.util;

import java.util.Collection;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A queue with limited space. When it is full, the oldest item is thrown away, so the producer never waits.
 *
 * <p>Good for live data: if the consumer is too slow, only old values get lost.
 */
// Concurrency: producer-consumer - one thread adds, another thread takes, and they never wait for each other's work.
public final class DropOldestQueue<T> {

    private final LinkedBlockingQueue<T> items;

    public DropOldestQueue(int capacity) {
        this.items = new LinkedBlockingQueue<>(capacity);
    }

    /** Adds an item. Returns how many old items had to be thrown away. */
    public int add(T item) {
        int dropped = 0;
        while (!items.offer(item)) {
            if (items.poll() != null) {
                dropped++;
            }
        }
        return dropped;
    }

    /** Waits until an item is available. */
    public T take() throws InterruptedException {
        return items.take();
    }

    /** Waits a limited time. Returns null if nothing arrived. */
    public T poll(long timeout, TimeUnit unit) throws InterruptedException {
        return items.poll(timeout, unit);
    }

    /** Moves up to {@code max} items into the target, without waiting. */
    public int drainTo(Collection<? super T> target, int max) {
        return items.drainTo(target, max);
    }

    public void clear() {
        items.clear();
    }

    public int size() {
        return items.size();
    }
}
