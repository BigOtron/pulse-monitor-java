package com.pulsemonitor.server.db.dao;

import com.pulsemonitor.common.dto.AlertInfo;
import com.pulsemonitor.common.dto.Metric;
import com.pulsemonitor.server.db.Database;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Reads and writes the table {@code alerts}. */
// Pattern: DAO
public final class AlertDao {

    /** The unique index allows one open alert per machine and rule. A second one is silently ignored. */
    private static final String RAISE = """
            INSERT INTO alerts (machine_id, rule_id, value, raised_at)
            SELECT id, ?, ?, ? FROM machines WHERE machine_key = ?
            ON CONFLICT (machine_id, rule_id) WHERE resolved_at IS NULL DO NOTHING
            """;

    private static final String RESOLVE = """
            UPDATE alerts SET resolved_at = GREATEST(?, raised_at)
            WHERE rule_id = ? AND resolved_at IS NULL
              AND machine_id = (SELECT id FROM machines WHERE machine_key = ?)
            """;

    private static final String RESOLVE_ALL = """
            UPDATE alerts SET resolved_at = GREATEST(?, raised_at) WHERE resolved_at IS NULL
            """;

    private static final String RECENT = """
            SELECT a.id, m.machine_key, r.name AS rule_name, r.metric, a.value, a.raised_at, a.resolved_at
            FROM alerts a
            JOIN machines m ON m.id = a.machine_id
            JOIN alert_rules r ON r.id = a.rule_id
            ORDER BY a.raised_at DESC, a.id DESC
            LIMIT ?
            """;

    private final Database database;

    public AlertDao(Database database) {
        this.database = database;
    }

    /** Returns false if this alert is already open, or the machine is not stored yet. */
    public boolean raise(String machineKey, long ruleId, double value, Instant time) throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(RAISE)) {
            statement.setLong(1, ruleId);
            statement.setDouble(2, value);
            statement.setTimestamp(3, Timestamp.from(time));
            statement.setString(4, machineKey);
            return statement.executeUpdate() == 1;
        }
    }

    public boolean resolve(String machineKey, long ruleId, Instant time) throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(RESOLVE)) {
            statement.setTimestamp(1, Timestamp.from(time));
            statement.setLong(2, ruleId);
            statement.setString(3, machineKey);
            return statement.executeUpdate() == 1;
        }
    }

    /** Closes alerts that an earlier run of the server left open. */
    public int resolveAllOpen(Instant time) throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(RESOLVE_ALL)) {
            statement.setTimestamp(1, Timestamp.from(time));
            return statement.executeUpdate();
        }
    }

    /** The newest alerts with the names of their rules. */
    public List<AlertInfo> findRecent(int limit) throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(RECENT)) {
            statement.setInt(1, limit);
            try (ResultSet rows = statement.executeQuery()) {
                List<AlertInfo> alerts = new ArrayList<>();
                while (rows.next()) {
                    Timestamp resolved = rows.getTimestamp("resolved_at");
                    alerts.add(new AlertInfo(rows.getLong("id"), rows.getString("machine_key"),
                            rows.getString("rule_name"), Metric.valueOf(rows.getString("metric")),
                            rows.getDouble("value"), rows.getTimestamp("raised_at").toInstant(),
                            resolved == null ? null : resolved.toInstant()));
                }
                return alerts;
            }
        }
    }
}
