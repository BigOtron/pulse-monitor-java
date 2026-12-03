package com.pulsemonitor.server.db;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pulsemonitor.common.dto.ProcessInfo;
import com.pulsemonitor.common.protocol.AgentHello;
import com.pulsemonitor.server.TestPeer;
import com.pulsemonitor.server.db.dao.MachineDao;
import com.pulsemonitor.server.db.dao.MetricDao;
import com.pulsemonitor.server.db.dao.ProcessDao;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.event.ServerEvent.MachineOnline;
import com.pulsemonitor.server.event.ServerEvent.SnapshotReceived;
import java.sql.SQLException;
import java.time.Instant;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(60)
class SampleWriterTest {

    @Test
    void storesEverythingAndOnlyTheTop20Processes() throws SQLException {
        Database database = TestDatabase.fresh();
        EventBus events = new EventBus();
        SampleWriter writer = new SampleWriter(database, new MachineDao(database), new MetricDao(database),
                new ProcessDao(database), events);
        writer.start();
        events.publish(new MachineOnline(new AgentHello("t", "a", "a", "h", "os", "cpu", 1), Instant.now()));
        ProcessInfo[] processes = IntStream.range(0, 30)
                .mapToObj(i -> new ProcessInfo(i, "p" + i, "me", i, 0, 1, 1, 0, 0, 0)).toArray(ProcessInfo[]::new);
        for (int i = 0; i < 120; i++) {
            events.publish(new SnapshotReceived(TestPeer.snapshot("a", i % 100, processes)));
        }
        writer.close(); // stores what is still waiting
        assertEquals(120, TestDatabase.count(database, "metric_samples"));
        assertEquals(120 * 20, TestDatabase.count(database, "process_samples"));
        assertEquals(0, TestDatabase.count(database, "process_samples WHERE cpu_pct < 10"));
        database.close();
    }
}
