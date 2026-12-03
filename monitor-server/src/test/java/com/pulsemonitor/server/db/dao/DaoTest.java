package com.pulsemonitor.server.db.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pulsemonitor.common.dto.AlertInfo;
import com.pulsemonitor.common.dto.HistoryPoint;
import com.pulsemonitor.common.dto.MachineInfo;
import com.pulsemonitor.common.dto.Metric;
import com.pulsemonitor.common.dto.ProcessInfo;
import com.pulsemonitor.common.dto.TopProcess;
import com.pulsemonitor.common.protocol.AgentHello;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.server.TestPeer;
import com.pulsemonitor.server.db.Database;
import com.pulsemonitor.server.db.RetentionJob;
import com.pulsemonitor.server.db.TestDatabase;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Runs every DAO against a real PostgreSQL 16. */
class DaoTest {

    private static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");

    private Database database;
    private MachineDao machines;
    private MetricDao metrics;
    private ProcessDao processes;
    private AlertDao alerts;
    private long machineId;

    @BeforeEach
    void setUp() throws SQLException {
        database = TestDatabase.fresh();
        machines = new MachineDao(database);
        metrics = new MetricDao(database);
        processes = new ProcessDao(database);
        alerts = new AlertDao(database);
        machineId = machines.upsert(hello("a", "host-a"), T0);
    }

    @AfterEach
    void tearDown() {
        if (database != null) {
            database.close();
        }
    }

    @Test
    void upsertKeepsTheIdAndUpdatesTheFacts() throws SQLException {
        assertEquals(machineId, machines.upsert(hello("a", "new-host"), T0.plusSeconds(60)));
        MachineInfo machine = machines.findAllWithLatestSample().getFirst();
        assertEquals("new-host", machine.hostname());
        assertEquals(T0.plusSeconds(60), machine.lastSeen());
    }

    @Test
    void sidebarShowsTheLatestSampleOfEachMachine() throws SQLException {
        long other = machines.upsert(hello("b", "host-b"), T0);
        machines.upsert(hello("c", "host-c"), T0);
        store(machineId, T0.plusSeconds(2), 70);
        store(machineId, T0, 10);
        store(other, T0, 33);
        List<MachineInfo> all = machines.findAllWithLatestSample();
        assertEquals(List.of("a", "b", "c"), all.stream().map(MachineInfo::machineId).toList());
        assertEquals(List.of(70.0, 33.0, 0.0), all.stream().map(MachineInfo::cpuPercent).toList());
    }

    @Test
    void historyGroupsIntoTimeSteps() throws SQLException {
        store(machineId, T0, 10);
        store(machineId, T0.plusSeconds(4), 30);
        store(machineId, T0.plusSeconds(5), 50);
        store(machineId, T0.plusSeconds(60), 99); // outside the range: "to" is not included
        List<HistoryPoint> points = metrics.history("a", Metric.CPU_TOTAL, T0, T0.plusSeconds(60), 5);
        assertEquals(List.of(new HistoryPoint(T0, 20, 30), new HistoryPoint(T0.plusSeconds(5), 50, 50)), points);
        assertTrue(metrics.history("nobody", Metric.CPU_TOTAL, T0, T0.plusSeconds(60), 5).isEmpty());
    }

    @ParameterizedTest
    @EnumSource(Metric.class)
    void everyMetricHasAWorkingQuery(Metric metric) throws SQLException {
        store(machineId, T0, 10);
        assertEquals(1, metrics.history("a", metric, T0, T0.plusSeconds(1), 1).size());
    }

    @Test
    void memoryPercentUsesTheMemoryOfTheMachine() throws SQLException {
        store(machineId, T0, 10); // 8000 of 16000 bytes
        assertEquals(50, metrics.history("a", Metric.MEMORY_PERCENT, T0, T0.plusSeconds(1), 1).getFirst().average());
    }

    @Test
    void topProcessesCountMissingSamplesAsZero() throws SQLException {
        store(machineId, T0, 10, process("steady", 40), process("peak", 100));
        store(machineId, T0.plusSeconds(1), 10, process("steady", 40));
        store(machineId, T0.plusSeconds(2), 10, process("steady", 40));
        store(machineId, T0.plusSeconds(3), 10, process("steady", 40));
        List<TopProcess> top = processes.topByCpu("a", T0, T0.plusSeconds(60), 10);
        assertEquals(List.of("steady", "peak"), top.stream().map(TopProcess::name).toList());
        assertEquals(40, top.get(0).averageCpu());
        assertEquals(25, top.get(1).averageCpu());
        assertEquals(100, top.get(1).maximumCpu());
    }

    @Test
    void unknownValuesAreStoredAsEmpty() throws SQLException {
        store(machineId, T0, 10, new ProcessInfo(1, "hidden", "root", 5, 0, -1, -1, -1, -1, 0));
        assertEquals(-1, processes.topByCpu("a", T0, T0.plusSeconds(1), 10).getFirst().averageMemory());
    }

    @Test
    void onlyOneOpenAlertPerMachineAndRule() throws SQLException {
        long rule = new AlertRuleDao(database).findEnabled().getFirst().id();
        assertTrue(alerts.raise("a", rule, 95, T0));
        assertFalse(alerts.raise("a", rule, 96, T0.plusSeconds(1)));
        AlertInfo open = alerts.findRecent(10).getFirst();
        assertEquals("High CPU load", open.ruleName());
        assertEquals(Metric.CPU_TOTAL, open.metric());
        assertNull(open.resolvedAt());

        assertTrue(alerts.resolve("a", rule, T0.plusSeconds(10)));
        assertFalse(alerts.resolve("a", rule, T0.plusSeconds(11)));
        assertNotNull(alerts.findRecent(10).getFirst().resolvedAt());
        assertTrue(alerts.raise("a", rule, 97, T0.plusSeconds(20)));
        assertEquals(1, alerts.resolveAllOpen(T0.plusSeconds(30)));
        assertEquals(2, alerts.findRecent(10).size());
        assertFalse(alerts.raise("nobody", rule, 1, T0));
    }

    @Test
    void defaultRulesExist() throws SQLException {
        List<AlertRuleDao.AlertRule> rules = new AlertRuleDao(database).findEnabled();
        assertEquals(List.of("High CPU load", "High memory use"), rules.stream().map(r -> r.name()).toList());
        assertEquals(30, rules.getFirst().durationSeconds());
    }

    @Test
    void commandsAreLogged() throws SQLException {
        CommandLogDao log = new CommandLogDao(database);
        CommandLogDao.Entry entry = new CommandLogDao.Entry("a", "Anna'; DROP TABLE machines; --", "KILL", 42, "sleep",
                true, CommandLogDao.Status.FAILED, "Permission denied", T0);
        assertTrue(log.insert(entry));
        assertEquals(List.of(entry), log.findRecent(10));
        assertEquals(1, machines.findAllWithLatestSample().size());
    }

    @Test
    void retentionDeletesOldSamplesWithTheirProcesses() throws SQLException {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        store(machineId, now.minus(Duration.ofDays(3)), 10, process("old", 1));
        store(machineId, now.minus(Duration.ofHours(1)), 10, process("new", 1));
        new RetentionJob(metrics, Duration.ofDays(2)).run();
        assertEquals(1, TestDatabase.count(database, "metric_samples"));
        assertEquals(1, TestDatabase.count(database, "process_samples"));
    }

    @Test
    void generatedIdsHaveTheOrderOfTheBatch() throws SQLException {
        List<MetricDao.Row> rows = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            rows.add(new MetricDao.Row(machineId, TestPeer.snapshot("a", i).withTimestamp(T0.plusSeconds(i))));
        }
        try (Connection connection = database.connection()) {
            List<Long> ids = metrics.insertBatch(connection, rows);
            assertEquals(50, ids.size());
            assertEquals(ids.stream().sorted().toList(), ids);
        }
    }

    private void store(long id, Instant time, double cpu, ProcessInfo... list) throws SQLException {
        MetricsSnapshot snapshot = TestPeer.snapshot("x", cpu, list).withTimestamp(time);
        try (Connection connection = database.connection()) {
            List<Long> ids = metrics.insertBatch(connection, List.of(new MetricDao.Row(id, snapshot)));
            processes.insertBatch(connection, ids, List.of(snapshot.processes()));
        }
    }

    private static ProcessInfo process(String name, double cpu) {
        return new ProcessInfo(1, name, "me", cpu, 0, 1, 100, 0, 0, 0);
    }

    private static AgentHello hello(String name, String host) {
        return new AgentHello("t", name, name, host, "macOS", "M1", 16_000);
    }
}
