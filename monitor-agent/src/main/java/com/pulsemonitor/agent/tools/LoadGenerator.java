package com.pulsemonitor.agent.tools;

import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Keeps the CPU busy for a while, so the demo can show a spike, an alert and a process to quit.
 *
 * <p>Arguments: {@code --seconds 60} and {@code --threads 8} (default: all cores).
 */
public final class LoadGenerator {

    /** Every thread adds to this, so the Java compiler cannot remove the work as useless. */
    private static volatile double sink;

    private LoadGenerator() {
    }

    public static void main(String[] args) throws InterruptedException {
        Properties values = new Properties();
        for (int i = 0; i + 1 < args.length; i += 2) {
            values.setProperty(args[i], args[i + 1]);
        }
        int cores = Runtime.getRuntime().availableProcessors();
        int threads = Integer.parseInt(values.getProperty("--threads", String.valueOf(cores)));
        int seconds = Integer.parseInt(values.getProperty("--seconds", "60"));
        System.out.printf("Load generator: PID %d, %d threads, %d seconds. Stop it with Ctrl+C.%n",
                ProcessHandle.current().pid(), threads, seconds);

        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        for (int i = 0; i < threads; i++) {
            pool.execute(() -> burn(end));
        }
        pool.shutdown();
        pool.awaitTermination(seconds + 5L, TimeUnit.SECONDS);
    }

    private static void burn(long end) {
        double x = 1;
        while (System.nanoTime() < end) {
            for (int i = 1; i < 100_000; i++) {
                x += Math.sqrt(i) * Math.sin(x);
            }
            sink = x;
        }
    }
}
