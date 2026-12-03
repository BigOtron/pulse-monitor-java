package com.pulsemonitor.agent.collect;

import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.common.util.DropOldestQueue;
import com.pulsemonitor.common.util.Shutdown;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Takes a sample at a fixed rate and puts it into the queue. Knows nothing about the network. */
public final class MetricsCollector implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(MetricsCollector.class);

    private final MetricsSource source;
    private final String machineId;
    private final DropOldestQueue<MetricsSnapshot> queue;
    private final boolean print;

    // Concurrency: scheduled executor - one thread does all sampling, so the source needs no locks.
    private final ScheduledExecutorService sampler =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("sampler").factory());

    public MetricsCollector(MetricsSource source, String machineId, DropOldestQueue<MetricsSnapshot> queue,
                            boolean print) {
        this.source = source;
        this.machineId = machineId;
        this.queue = queue;
        this.print = print;
    }

    public void start(long intervalMillis) {
        // The first sample has nothing to compare with, so its rates are zero. Take it and forget it.
        sampler.execute(() -> source.sample(machineId));
        sampler.scheduleAtFixedRate(this::sampleSafely, intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
    }

    /** Takes an extra sample now. It runs on the sampling thread, between two regular samples. */
    public Future<?> sampleNow() {
        return sampler.submit(this::sampleAndQueue);
    }

    private void sampleSafely() {
        try {
            sampleAndQueue();
        } catch (RuntimeException e) {
            // An exception would silently end the schedule, so it must not escape.
            log.warn("Sample failed, trying again at the next interval", e);
        }
    }

    private void sampleAndQueue() {
        long start = System.nanoTime();
        MetricsSnapshot snapshot = source.sample(machineId);
        queue.add(snapshot);
        if (print) {
            log.info("{}", describe(snapshot, (System.nanoTime() - start) / 1_000_000));
        }
    }

    private static String describe(MetricsSnapshot s, long tookMillis) {
        return String.format("cpu user %.1f%% system %.1f%%, memory %.1f%%, disk r/w %.0f/%.0f B/s, "
                        + "net in/out %.0f/%.0f B/s, %d processes, sampled in %d ms",
                s.cpu().userPercent(), s.cpu().systemPercent(), s.memory().usedPercent(),
                s.disk().readBytesPerSec(), s.disk().writeBytesPerSec(),
                s.network().receivedPerSec(), s.network().sentPerSec(), s.processes().size(), tookMillis);
    }

    @Override
    public void close() {
        Shutdown.stop("sampler", sampler);
    }
}
