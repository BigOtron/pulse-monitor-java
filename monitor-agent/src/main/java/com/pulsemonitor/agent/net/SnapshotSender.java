package com.pulsemonitor.agent.net;

import com.pulsemonitor.common.net.MessageWriter;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.common.util.DropOldestQueue;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Takes snapshots out of the queue and sends them. Lives as long as one connection. */
// Concurrency: consumer of the producer-consumer pair. A slow network blocks this thread, never the sampling thread.
final class SnapshotSender implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(SnapshotSender.class);

    private final DropOldestQueue<MetricsSnapshot> queue;
    private final MessageWriter writer;
    private final Runnable onFailure;

    SnapshotSender(DropOldestQueue<MetricsSnapshot> queue, MessageWriter writer, Runnable onFailure) {
        this.queue = queue;
        this.writer = writer;
        this.onFailure = onFailure;
    }

    @Override
    public void run() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                writer.write(queue.take());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // the connection is closing
        } catch (IOException e) {
            log.debug("Sending failed: {}", e.getMessage());
            onFailure.run();
        }
    }
}
