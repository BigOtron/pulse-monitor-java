package com.pulsemonitor.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pulsemonitor.common.dto.Metric;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FormattersTest {

    @ParameterizedTest
    @CsvSource({"0, 0 B", "1023, 1023 B", "1023.6, 1.0 KB", "1024, 1.0 KB", "1048575, 1.0 MB",
            "1288490189, 1.2 GB", "1099511627776, 1.0 TB"})
    void bytes(double input, String expected) {
        assertEquals(expected, Formatters.bytes(input));
    }

    @ParameterizedTest
    @CsvSource({"0, 00:00:00", "43425000, 12:03:45", "360000000, 100:00:00"})
    void duration(long input, String expected) {
        assertEquals(expected, Formatters.duration(input));
    }

    @Test
    void unknownBecomesDash() {
        assertEquals(Formatters.UNKNOWN_TEXT, Formatters.bytes(-1));
        assertEquals(Formatters.UNKNOWN_TEXT, Formatters.bytesPerSecond(-1));
        assertEquals(Formatters.UNKNOWN_TEXT, Formatters.percent(-1));
        assertEquals(Formatters.UNKNOWN_TEXT, Formatters.duration(-1));
        assertEquals(Formatters.UNKNOWN_TEXT, Formatters.count(-1));
    }

    @Test
    void metricUsesItsUnit() {
        assertEquals("91.2 %", Formatters.metric(Metric.CPU_TOTAL, 91.24));
        assertEquals("350.0 KB/s", Formatters.metric(Metric.DISK_READ, 358400));
        assertEquals("12,345", Formatters.metric(Metric.THREAD_COUNT, 12345));
    }
}
