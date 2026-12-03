package com.pulsemonitor.server.db.dao;

import com.pulsemonitor.common.dto.Metric;
import com.pulsemonitor.server.db.Database;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Reads the table {@code alert_rules}. */
// Pattern: DAO
public final class AlertRuleDao {

    private static final String ENABLED = """
            SELECT id, name, metric, operator, threshold, duration_seconds
            FROM alert_rules
            WHERE enabled
            ORDER BY id
            """;

    private final Database database;

    public AlertRuleDao(Database database) {
        this.database = database;
    }

    /** One rule, for example "CPU_TOTAL > 90 for 30 seconds". */
    public record AlertRule(long id, String name, Metric metric, String operator, double threshold,
                            int durationSeconds) {
    }

    public List<AlertRule> findEnabled() throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(ENABLED);
                ResultSet rows = statement.executeQuery()) {
            List<AlertRule> rules = new ArrayList<>();
            while (rows.next()) {
                rules.add(new AlertRule(rows.getLong("id"), rows.getString("name"),
                        Metric.valueOf(rows.getString("metric")), rows.getString("operator"),
                        rows.getDouble("threshold"), rows.getInt("duration_seconds")));
            }
            return rules;
        }
    }
}
