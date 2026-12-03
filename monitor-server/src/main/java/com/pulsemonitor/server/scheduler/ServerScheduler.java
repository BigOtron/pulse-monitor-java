package com.pulsemonitor.server.scheduler;

import com.pulsemonitor.common.util.Shutdown;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs the server's regular jobs: heartbeats, timeouts, alert checks and clean-up. */
// Concurrency: scheduled executor with a few threads, so a slow clean-up does not delay the heartbeats.
public final class ServerScheduler implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(ServerScheduler.class);

    private final ScheduledExecutorService executor =
            Executors.newScheduledThreadPool(3, Thread.ofPlatform().name("scheduler-", 1).factory());

    public void every(Duration period, String name, Runnable job) {
        executor.scheduleWithFixedDelay(() -> {
            try {
                job.run();
            } catch (RuntimeException e) {
                // An exception would silently stop this job for good, so it must not escape.
                log.error("Job {} failed", name, e);
            }
        }, period.toMillis(), period.toMillis(), TimeUnit.MILLISECONDS);
    }

    /** Starts the job now and repeats it until it returns true. */
    public void untilDone(Duration pause, String name, BooleanSupplier job) {
        executor.execute(() -> {
            boolean done = false;
            try {
                done = job.getAsBoolean();
            } catch (RuntimeException e) {
                log.error("Job {} failed", name, e);
            }
            if (!done && !executor.isShutdown()) {
                executor.schedule(() -> untilDone(pause, name, job), pause.toMillis(), TimeUnit.MILLISECONDS);
            }
        });
    }

    @Override
    public void close() {
        Shutdown.stop("scheduler", executor);
    }
}
