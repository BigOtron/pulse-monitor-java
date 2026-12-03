package com.pulsemonitor.server.db.dao;

import com.pulsemonitor.common.dto.MachineInfo;
import com.pulsemonitor.common.protocol.AgentHello;
import com.pulsemonitor.server.db.Database;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reads and writes the table {@code machines}. */
// Pattern: DAO - all SQL for machines is in this class. The rest of the server never sees SQL.
public final class MachineDao {

    private static final String UPSERT = """
            INSERT INTO machines (machine_key, hostname, os, cpu_model, total_memory_bytes, first_seen, last_seen)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (machine_key) DO UPDATE SET
                hostname = EXCLUDED.hostname,
                os = EXCLUDED.os,
                cpu_model = EXCLUDED.cpu_model,
                total_memory_bytes = EXCLUDED.total_memory_bytes,
                last_seen = EXCLUDED.last_seen
            RETURNING id
            """;

    private static final String UPDATE_LAST_SEEN = "UPDATE machines SET last_seen = ? WHERE id = ?";

    /** DISTINCT ON keeps the first row per machine. Because of the sorting, that is the newest sample. */
    private static final String ALL_WITH_LATEST_SAMPLE = """
            SELECT m.machine_key, m.hostname, m.os, m.cpu_model, m.total_memory_bytes, m.last_seen,
                   COALESCE(latest.cpu_total, 0) AS cpu_total
            FROM machines m
            LEFT JOIN (
                SELECT DISTINCT ON (machine_id) machine_id, cpu_user_pct + cpu_system_pct AS cpu_total
                FROM metric_samples
                ORDER BY machine_id, ts DESC
            ) latest ON latest.machine_id = m.id
            ORDER BY m.machine_key
            """;

    private final Database database;

    public MachineDao(Database database) {
        this.database = database;
    }

    /** Adds the machine or updates its facts. Returns its id. */
    public long upsert(Connection connection, AgentHello hello, Instant time) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(UPSERT)) {
            statement.setString(1, hello.machineId());
            statement.setString(2, orEmpty(hello.hostname()));
            statement.setString(3, orEmpty(hello.os()));
            statement.setString(4, orEmpty(hello.cpuModel()));
            statement.setLong(5, hello.totalMemory());
            statement.setTimestamp(6, Timestamp.from(time));
            statement.setTimestamp(7, Timestamp.from(time));
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    /** Same as above, with its own connection. */
    public long upsert(AgentHello hello, Instant time) throws SQLException {
        try (Connection connection = database.connection()) {
            return upsert(connection, hello, time);
        }
    }

    public void updateLastSeen(Connection connection, Map<Long, Instant> times) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(UPDATE_LAST_SEEN)) {
            for (Map.Entry<Long, Instant> entry : times.entrySet()) {
                statement.setTimestamp(1, Timestamp.from(entry.getValue()));
                statement.setLong(2, entry.getKey());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    /** All known machines with the CPU load of their latest sample. They count as offline. */
    public List<MachineInfo> findAllWithLatestSample() throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(ALL_WITH_LATEST_SAMPLE);
                ResultSet rows = statement.executeQuery()) {
            List<MachineInfo> result = new ArrayList<>();
            while (rows.next()) {
                result.add(new MachineInfo(rows.getString("machine_key"), rows.getString("hostname"),
                        rows.getString("os"), rows.getString("cpu_model"), rows.getLong("total_memory_bytes"),
                        false, rows.getDouble("cpu_total"), rows.getTimestamp("last_seen").toInstant()));
            }
            return result;
        }
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }
}
