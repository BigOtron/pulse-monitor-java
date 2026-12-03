package com.pulsemonitor.server.db.dao;

import com.pulsemonitor.common.dto.HistoryPoint;
import com.pulsemonitor.common.dto.Metric;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.server.db.Database;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Reads and writes the table {@code metric_samples}. */
// Pattern: DAO
public final class MetricDao {

    private static final String INSERT = """
            INSERT INTO metric_samples (machine_id, ts, cpu_user_pct, cpu_system_pct, cpu_idle_pct, mem_used_bytes,
                mem_cached_bytes, swap_used_bytes, disk_read_bps, disk_write_bps, net_rx_bps, net_tx_bps,
                process_count, thread_count)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    /** date_bin puts every sample into a time step ("bucket"). GROUP BY then makes one point per step. */
    private static final String HISTORY = """
            SELECT date_bin(? * INTERVAL '1 second', s.ts, TIMESTAMPTZ '2000-01-01 00:00:00Z') AS bucket,
                   AVG(%1$s) AS average, MAX(%1$s) AS maximum
            FROM metric_samples s
            JOIN machines m ON m.id = s.machine_id
            WHERE m.machine_key = ? AND s.ts >= ? AND s.ts < ?
            GROUP BY bucket
            ORDER BY bucket
            """;

    private static final String DELETE_CHUNK = """
            DELETE FROM metric_samples
            WHERE id IN (SELECT id FROM metric_samples WHERE ts < ? LIMIT ?)
            """;

    private final Database database;

    public MetricDao(Database database) {
        this.database = database;
    }

    /** One sample that is ready to be stored. */
    public record Row(long machineId, MetricsSnapshot snapshot) {
    }

    /** Inserts all rows in one batch. Returns the new ids in the same order. */
    public List<Long> insertBatch(Connection connection, List<Row> rows) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT, new String[] {"id"})) {
            for (Row row : rows) {
                fill(statement, row);
                statement.addBatch();
            }
            statement.executeBatch();
            List<Long> ids = new ArrayList<>(rows.size());
            try (ResultSet keys = statement.getGeneratedKeys()) {
                while (keys.next()) {
                    ids.add(keys.getLong(1));
                }
            }
            return ids;
        }
    }

    private static void fill(PreparedStatement statement, Row row) throws SQLException {
        MetricsSnapshot s = row.snapshot();
        statement.setLong(1, row.machineId());
        statement.setTimestamp(2, Timestamp.from(s.timestamp()));
        statement.setDouble(3, s.cpu().userPercent());
        statement.setDouble(4, s.cpu().systemPercent());
        statement.setDouble(5, s.cpu().idlePercent());
        statement.setLong(6, s.memory().usedBytes());
        if (s.memory().cachedBytes() < 0) {
            statement.setNull(7, Types.BIGINT);
        } else {
            statement.setLong(7, s.memory().cachedBytes());
        }
        statement.setLong(8, s.memory().swapUsedBytes());
        statement.setDouble(9, s.disk().readBytesPerSec());
        statement.setDouble(10, s.disk().writeBytesPerSec());
        statement.setDouble(11, s.network().receivedPerSec());
        statement.setDouble(12, s.network().sentPerSec());
        statement.setInt(13, s.cpu().processCount());
        statement.setInt(14, s.cpu().threadCount());
    }

    /** One point per time step that has data. */
    public List<HistoryPoint> history(String machineKey, Metric metric, Instant from, Instant to, int bucketSeconds)
            throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(HISTORY.formatted(column(metric)))) {
            statement.setInt(1, bucketSeconds);
            statement.setString(2, machineKey);
            statement.setTimestamp(3, Timestamp.from(from));
            statement.setTimestamp(4, Timestamp.from(to));
            try (ResultSet rows = statement.executeQuery()) {
                List<HistoryPoint> points = new ArrayList<>();
                while (rows.next()) {
                    points.add(new HistoryPoint(rows.getTimestamp("bucket").toInstant(),
                            rows.getDouble("average"), rows.getDouble("maximum")));
                }
                return points;
            }
        }
    }

    /**
     * A column name cannot be a "?" parameter. So it comes from this fixed list and never from text that a client
     * sent. This makes SQL injection impossible here.
     */
    private static String column(Metric metric) {
        return switch (metric) {
            case CPU_TOTAL -> "s.cpu_user_pct + s.cpu_system_pct";
            case CPU_USER -> "s.cpu_user_pct";
            case CPU_SYSTEM -> "s.cpu_system_pct";
            case MEMORY_PERCENT -> "100.0 * s.mem_used_bytes / NULLIF(m.total_memory_bytes, 0)";
            case MEMORY_USED -> "s.mem_used_bytes";
            case SWAP_USED -> "s.swap_used_bytes";
            case DISK_READ -> "s.disk_read_bps";
            case DISK_WRITE -> "s.disk_write_bps";
            case NETWORK_IN -> "s.net_rx_bps";
            case NETWORK_OUT -> "s.net_tx_bps";
            case PROCESS_COUNT -> "s.process_count";
            case THREAD_COUNT -> "s.thread_count";
        };
    }

    /** Deletes up to {@code limit} old samples together with their processes. Returns how many were deleted. */
    public int deleteOlderThan(Instant time, int limit) throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(DELETE_CHUNK)) {
            statement.setTimestamp(1, Timestamp.from(time));
            statement.setInt(2, limit);
            return statement.executeUpdate();
        }
    }
}
