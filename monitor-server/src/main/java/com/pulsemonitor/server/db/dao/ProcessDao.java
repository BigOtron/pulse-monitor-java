package com.pulsemonitor.server.db.dao;

import com.pulsemonitor.common.dto.ProcessInfo;
import com.pulsemonitor.common.dto.TopProcess;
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

/** Reads and writes the table {@code process_samples}. */
// Pattern: DAO
public final class ProcessDao {

    private static final String INSERT = """
            INSERT INTO process_samples (sample_id, pid, name, user_name, cpu_pct, mem_bytes, threads, start_time)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    /**
     * Only the top 20 processes of each sample are stored. A plain AVG would skip the samples in which a process was
     * not in the top 20, so its average would be too high. Dividing the sum by ALL samples counts them as zero.
     */
    private static final String TOP_BY_CPU = """
            WITH period AS (
                SELECT s.id
                FROM metric_samples s
                JOIN machines m ON m.id = s.machine_id
                WHERE m.machine_key = ? AND s.ts >= ? AND s.ts < ?
            ),
            total AS (
                SELECT COUNT(*) AS samples FROM period
            )
            SELECT p.name,
                   SUM(p.cpu_pct) / total.samples AS average_cpu,
                   MAX(p.cpu_pct) AS maximum_cpu,
                   COALESCE(AVG(p.mem_bytes), -1) AS average_memory
            FROM process_samples p
            JOIN period ON period.id = p.sample_id
            CROSS JOIN total
            GROUP BY p.name, total.samples
            ORDER BY average_cpu DESC, p.name
            LIMIT ?
            """;

    private final Database database;

    public ProcessDao(Database database) {
        this.database = database;
    }

    /** Inserts the processes of many samples in one batch. Both lists have the same order. */
    public void insertBatch(Connection connection, List<Long> sampleIds, List<List<ProcessInfo>> processes)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT)) {
            for (int i = 0; i < sampleIds.size(); i++) {
                for (ProcessInfo p : processes.get(i)) {
                    statement.setLong(1, sampleIds.get(i));
                    statement.setInt(2, p.pid());
                    statement.setString(3, clean(p.name()));
                    statement.setString(4, clean(p.user()));
                    statement.setDouble(5, p.cpuPercent());
                    setKnown(statement, 6, p.memoryBytes(), Types.BIGINT);
                    setKnown(statement, 7, p.threads(), Types.INTEGER);
                    statement.setTimestamp(8, Timestamp.from(Instant.ofEpochMilli(p.startTime())));
                    statement.addBatch();
                }
            }
            statement.executeBatch();
        }
    }

    /** The processes that used the most CPU. Processes with the same name count together. */
    public List<TopProcess> topByCpu(String machineKey, Instant from, Instant to, int limit) throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(TOP_BY_CPU)) {
            statement.setString(1, machineKey);
            statement.setTimestamp(2, Timestamp.from(from));
            statement.setTimestamp(3, Timestamp.from(to));
            statement.setInt(4, limit);
            try (ResultSet rows = statement.executeQuery()) {
                List<TopProcess> result = new ArrayList<>();
                while (rows.next()) {
                    result.add(new TopProcess(rows.getString("name"), rows.getDouble("average_cpu"),
                            rows.getDouble("maximum_cpu"), rows.getLong("average_memory")));
                }
                return result;
            }
        }
    }

    private static void setKnown(PreparedStatement statement, int index, long value, int type) throws SQLException {
        if (value < 0) {
            statement.setNull(index, type);
        } else if (type == Types.INTEGER) {
            statement.setInt(index, (int) value);
        } else {
            statement.setLong(index, value);
        }
    }

    /** PostgreSQL text cannot contain the character with code 0. */
    private static String clean(String text) {
        return text == null ? "" : text.replace("\0", "");
    }
}
