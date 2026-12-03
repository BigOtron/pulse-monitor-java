package com.pulsemonitor.agent.collect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pulsemonitor.common.protocol.MetricsSnapshot;
import org.junit.jupiter.api.Test;

/** Runs against the real computer, so it only checks what must be true everywhere. */
class OshiMetricsAdapterTest {

    @Test
    void measuresThisComputer() {
        OshiMetricsAdapter adapter = new OshiMetricsAdapter();
        adapter.sample("test");
        busyWait(1_500); // makes sure that there is some load to measure
        MetricsSnapshot s = adapter.sample("test");
        assertTrue(s.cpu().totalPercent() > 0, "CPU load is stuck at zero");

        assertEquals(100, s.cpu().userPercent() + s.cpu().systemPercent() + s.cpu().idlePercent(), 0.5);
        assertTrue(s.memory().usedBytes() > 0 && s.memory().usedBytes() <= s.memory().totalBytes());
        long myPid = ProcessHandle.current().pid();
        assertTrue(s.processes().stream().anyMatch(p -> p.pid() == myPid));
        assertEquals(s.processes().size(), s.processes().stream().map(p -> p.pid()).distinct().count());

        var details = adapter.findProcess((int) myPid).orElseThrow();
        assertTrue(Math.abs(details.startTime()
                - ProcessHandle.current().info().startInstant().orElseThrow().toEpochMilli()) < 3_000);
    }

    private static void busyWait(long millis) {
        long end = System.nanoTime() + millis * 1_000_000;
        while (System.nanoTime() < end) {
            Thread.onSpinWait();
        }
    }
}
