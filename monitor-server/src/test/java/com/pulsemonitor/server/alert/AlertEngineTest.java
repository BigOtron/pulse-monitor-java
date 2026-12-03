package com.pulsemonitor.server.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pulsemonitor.common.dto.Metric;
import com.pulsemonitor.common.protocol.AlertRaised;
import com.pulsemonitor.common.protocol.AlertResolved;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.server.TestPeer;
import com.pulsemonitor.server.db.dao.AlertRuleDao.AlertRule;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.event.ServerEvent.MachineOffline;
import com.pulsemonitor.server.event.ServerEvent.SnapshotReceived;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlertEngineTest {

    private static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
    private static final AlertRule RULE = new AlertRule(1, "High CPU", Metric.CPU_TOTAL, ">", 90, 30);

    private final EventBus events = new EventBus();
    private final List<Message> sent = new ArrayList<>();
    private final List<String> stored = new ArrayList<>();
    private boolean databaseWorks = true;
    private final AlertEngine engine = new AlertEngine(new AlertEngine.Store() {
        @Override
        public boolean raise(String machineId, long ruleId, double value, Instant time) {
            if (databaseWorks) {
                stored.add("raise " + machineId + " " + value);
            }
            return databaseWorks;
        }

        @Override
        public boolean resolve(String machineId, long ruleId, Instant time) {
            stored.add("resolve " + machineId);
            return true;
        }
    }, sent::add, events);

    AlertEngineTest() {
        engine.setRules(List.of(RULE));
    }

    @Test
    void comparesAndSustains() {
        assertTrue(new GreaterThan(90).isBroken(90.1, T0));
        assertFalse(new GreaterThan(90).isBroken(90, T0));
        assertTrue(new LessThan(10).isBroken(9, T0));
        AlertCondition sustained = AlertCondition.of(">", 90, Duration.ofSeconds(30));
        assertFalse(sustained.isBroken(95, T0));
        assertFalse(sustained.isBroken(95, T0.plusSeconds(29)));
        assertTrue(sustained.isBroken(95, T0.plusSeconds(30)));
        assertFalse(sustained.isBroken(50, T0.plusSeconds(31)));
        assertFalse(sustained.isBroken(95, T0.plusSeconds(32)));
        assertInstanceOf(LessThan.class, AlertCondition.of("<", 1, Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> AlertCondition.of("=", 1, Duration.ZERO));
    }

    @Test
    void raisesOnceAndResolves() {
        for (int second = 0; second <= 40; second++) {
            sample("a", 95, second);
        }
        assertEquals(1, sent.size());
        assertEquals(T0.plusSeconds(30), ((AlertRaised) sent.getFirst()).timestamp());
        sample("a", 20, 41);
        assertInstanceOf(AlertResolved.class, sent.getLast());
        assertEquals(List.of("raise a 95.0", "resolve a"), stored);
    }

    @Test
    void aShortPeakIsNoAlert() {
        for (int second = 0; second < 60; second++) {
            sample("a", second == 25 ? 50 : 95, second < 50 ? second : 50);
        }
        assertTrue(sent.isEmpty());
    }

    @Test
    void machinesDoNotInfluenceEachOther() {
        for (int second = 0; second <= 30; second++) {
            sample("a", 95, second);
            sample("b", second % 2 == 0 ? 95 : 10, second);
        }
        assertEquals(List.of("a"), sent.stream().map(m -> ((AlertRaised) m).machineId()).toList());
    }

    @Test
    void closesAlertsOfMachinesThatLeaveAndOfRemovedRules() {
        sample("a", 95, 0);
        sample("a", 95, 30);
        events.publish(new MachineOffline("a", T0));
        engine.evaluate();
        assertEquals(List.of("raise a 95.0", "resolve a"), stored);

        sample("b", 95, 0);
        sample("b", 95, 30);
        engine.setRules(List.of());
        engine.evaluate();
        assertEquals("resolve b", stored.getLast());
    }

    @Test
    void storesTheAlertLaterIfTheDatabaseWasDown() {
        databaseWorks = false;
        sample("a", 95, 0);
        sample("a", 95, 30);
        assertEquals(1, sent.size()); // clients are told anyway
        databaseWorks = true;
        sample("a", 97, 31);
        assertEquals(List.of("raise a 95.0"), stored);
        assertEquals(1, sent.size());
    }

    private void sample(String machine, double cpu, int second) {
        events.publish(new SnapshotReceived(TestPeer.snapshot(machine, cpu).withTimestamp(T0.plusSeconds(second))));
        engine.evaluate();
    }
}
