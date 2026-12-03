package com.pulsemonitor.agent.collect;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pulsemonitor.common.dto.ProcessInfo;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProbeParsingTest {

    @Test
    void readsVmStat() {
        assertEquals(16384L * 1000, CachedMemoryProbe.parseVmStat(List.of(
                "Mach Virtual Memory Statistics: (page size of 16384 bytes)",
                "Pages free:                5.", "File-backed pages:                       1000.")));
        assertEquals(ProcessInfo.UNKNOWN, CachedMemoryProbe.parseVmStat(List.of("nothing")));
    }

    @Test
    void readsMemInfo() {
        assertEquals(2048L * 1024, CachedMemoryProbe.parseMemInfo(List.of(
                "MemTotal:  16 kB", "SwapCached:  1 kB", "Cached:    2048 kB")));
    }

    @Test
    void readsPsLineWithSpacesInThePath() {
        var p = MacHiddenProcessProbe.parse(
                "  317     1 root   12345  12:34.56 Thu Dec  3 09:05:07 2026     /Library/My App/helper tool").orElseThrow();
        assertEquals(317, p.info().pid());
        assertEquals(1, p.parentPid());
        assertEquals("root", p.info().user());
        assertEquals("helper tool", p.info().name());
        assertEquals("/Library/My App/helper tool", p.path());
        assertEquals(12345L * 1024, p.info().memoryBytes());
        assertEquals(754_560, p.info().cpuTimeMs());
        assertEquals(ProcessInfo.UNKNOWN, p.info().threads());
    }

    @Test
    void skipsStrangeLines() {
        assertTrue(MacHiddenProcessProbe.parse("").isEmpty());
        assertTrue(MacHiddenProcessProbe.parse("a b c d e f g h i j k").isEmpty());
    }

    @Test
    void ignoresCpuCountersThatHardlyMoved() {
        long[] before = new long[8];
        long[] stuck = new long[8];
        long[] tiny = {5, 0, 0, 0, 0, 0, 0, 0};
        long[] normal = {200, 0, 200, 400, 0, 0, 0, 0}; // 8 cores, 1 second, macOS
        long[] fasterUnit = {2000, 0, 2000, 4000, 0, 0, 0, 0};
        assertFalse(OshiMetricsAdapter.countersMoved(before, stuck, 800));
        assertFalse(OshiMetricsAdapter.countersMoved(before, tiny, 800));
        assertTrue(OshiMetricsAdapter.countersMoved(before, normal, 800));
        assertTrue(OshiMetricsAdapter.countersMoved(before, fasterUnit, 800));
        assertArrayEquals(new double[] {25, 25, 50}, OshiMetricsAdapter.load(before, normal));
    }

    @Test
    void ratesNeedAnEarlierValueAndNeverGoNegative() {
        double[] rates = new double[2];
        OshiMetricsAdapter.addRates(rates, null, new long[] {100, 100}, 1);
        assertArrayEquals(new double[] {0, 0}, rates);
        OshiMetricsAdapter.addRates(rates, new long[] {100, 100}, new long[] {300, 50}, 2);
        assertArrayEquals(new double[] {100, 0}, rates);
    }
}
