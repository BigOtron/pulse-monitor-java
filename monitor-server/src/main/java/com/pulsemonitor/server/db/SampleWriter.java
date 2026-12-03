package com.pulsemonitor.server.db;

import com.pulsemonitor.common.dto.ProcessInfo;
import com.pulsemonitor.common.protocol.AgentHello;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.common.util.DropOldestQueue;
import com.pulsemonitor.server.db.dao.MachineDao;
import com.pulsemonitor.server.db.dao.MetricDao;
import com.pulsemonitor.server.db.dao.ProcessDao;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.event.ServerEvent.MachineOnline;
import com.pulsemonitor.server.event.ServerEvent.SnapshotReceived;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stores snapshots in the database.
 *
 * <p>One transaction per snapshot would be slow. So this class collects snapshots for half a second (or until it has
 * 50) and stores them together.
 */
// Concurrency: producer-consumer - the connection threads put snapshots into a queue and go on immediately.
// One writer thread takes them out. A slow or stopped database never blocks the network.
public final class SampleWriter implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(SampleWriter.class);

    private static final int QUEUE_CAPACITY = 5_000;
    private static final int MAX_BATCH = 50;
    private static final long MAX_WAIT_NANOS = TimeUnit.MILLISECONDS.toNanos(500);
    private static final long RETRY_MILLIS = 2_000;
    private static final int TOP_PROCESSES = 20;

    private final Database database;
    private final MachineDao machineDao;
    private final MetricDao metricDao;
    private final ProcessDao processDao;

    private final DropOldestQueue<MetricsSnapshot> queue = new DropOldestQueue<>(QUEUE_CAPACITY);
    private final Map<String, AgentHello> hellos = new ConcurrentHashMap<>();
    private final Thread thread = Thread.ofPlatform().name("db-writer").unstarted(this::run);
    private volatile boolean running = true;

    // Only used by the writer thread.
    private final Map<String, Long> machineIds = new HashMap<>();
    private boolean failing;

    public SampleWriter(Database database, MachineDao machineDao, MetricDao metricDao, ProcessDao processDao,
                        EventBus events) {
        this.database = database;
        this.machineDao = machineDao;
        this.metricDao = metricDao;
        this.processDao = processDao;
        // Pattern: Observer
        events.subscribe(MachineOnline.class, e -> hellos.put(e.hello().machineId(), e.hello()));
        events.subscribe(SnapshotReceived.class, e -> add(e.snapshot()));
    }

    public void start() {
        thread.start();
    }

    /** Keeps only the top processes before queueing, so a long queue needs little memory. */
    private void add(MetricsSnapshot s) {
        List<ProcessInfo> top = s.processes().stream()
                .sorted(Comparator.comparingDouble(ProcessInfo::cpuPercent).reversed())
                .limit(TOP_PROCESSES)
                .toList();
        queue.add(new MetricsSnapshot(s.machineId(), s.timestamp(), s.cpu(), s.memory(), s.disk(), s.network(), top));
    }

    private void run() {
        try {
            while (running) {
                List<MetricsSnapshot> batch = collectBatch();
                if (!batch.isEmpty()) {
                    storeWithRetry(batch);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // the server is stopping
        }
    }

    private List<MetricsSnapshot> collectBatch() throws InterruptedException {
        List<MetricsSnapshot> batch = new ArrayList<>();
        long deadline = System.nanoTime() + MAX_WAIT_NANOS;
        long left = MAX_WAIT_NANOS;
        while (batch.size() < MAX_BATCH && left > 0) {
            MetricsSnapshot next = queue.poll(left, TimeUnit.NANOSECONDS);
            if (next != null) {
                batch.add(next);
            }
            left = deadline - System.nanoTime();
        }
        return batch;
    }

    private void storeWithRetry(List<MetricsSnapshot> batch) throws InterruptedException {
        while (running) {
            try {
                store(batch);
                if (failing) {
                    log.info("Saving works again");
                    failing = false;
                }
                return;
            } catch (SQLException e) {
                machineIds.clear(); // the database may be a new, empty one
                if (!isConnectionProblem(e)) {
                    log.error("Dropping {} samples that cannot be saved", batch.size(), e);
                    return;
                }
                if (!failing) {
                    log.warn("Cannot save samples, trying again: {}", e.getMessage());
                    failing = true;
                }
                Thread.sleep(RETRY_MILLIS);
            }
        }
    }

    /** Everything in one transaction: either the whole batch is stored or nothing. */
    private void store(List<MetricsSnapshot> batch) throws SQLException {
        try (Connection connection = database.connection()) {
            connection.setAutoCommit(false);
            try {
                List<MetricDao.Row> rows = new ArrayList<>();
                Map<Long, Instant> lastSeen = new HashMap<>();
                for (MetricsSnapshot s : batch) {
                    long id = machineId(connection, s);
                    rows.add(new MetricDao.Row(id, s));
                    lastSeen.put(id, s.timestamp());
                }
                List<Long> sampleIds = metricDao.insertBatch(connection, rows);
                processDao.insertBatch(connection, sampleIds,
                        batch.stream().map(MetricsSnapshot::processes).toList());
                machineDao.updateLastSeen(connection, lastSeen);
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private long machineId(Connection connection, MetricsSnapshot s) throws SQLException {
        Long known = machineIds.get(s.machineId());
        if (known == null) {
            known = machineDao.upsert(connection, hellos.get(s.machineId()), s.timestamp());
            machineIds.put(s.machineId(), known);
        }
        return known;
    }

    /** SQL states: 08 = connection, 57P = database is stopping, 42P01 = tables are not created yet. */
    private static boolean isConnectionProblem(SQLException e) {
        String state = e.getSQLState();
        return e instanceof java.sql.SQLTransientConnectionException || state == null
                || state.startsWith("08") || state.startsWith("57P") || state.equals("42P01");
    }

    // Concurrency: graceful shutdown - stop the thread, then store what is still in the queue (one try).
    @Override
    public void close() {
        running = false;
        try {
            thread.join(TimeUnit.SECONDS.toMillis(5));
            thread.interrupt();
            thread.join(TimeUnit.SECONDS.toMillis(2));
            List<MetricsSnapshot> rest = new ArrayList<>();
            queue.drainTo(rest, QUEUE_CAPACITY);
            if (!rest.isEmpty() && !failing && !thread.isAlive()) {
                store(rest);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (SQLException e) {
            log.warn("The last samples could not be saved: {}", e.getMessage());
        }
    }
}
