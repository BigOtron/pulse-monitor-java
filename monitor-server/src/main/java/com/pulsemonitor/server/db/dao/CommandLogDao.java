package com.pulsemonitor.server.db.dao;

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

/** Reads and writes the table {@code commands_log}. */
// Pattern: DAO
public final class CommandLogDao {

    private static final String INSERT = """
            INSERT INTO commands_log (machine_id, client_name, command, pid, process_name, force, status, success,
                message, created_at)
            SELECT id, ?, ?, ?, ?, ?, ?, ?, ?, ? FROM machines WHERE machine_key = ?
            """;

    private static final String RECENT = """
            SELECT m.machine_key, c.client_name, c.command, c.pid, c.process_name, c.force, c.status, c.message,
                   c.created_at
            FROM commands_log c
            JOIN machines m ON m.id = c.machine_id
            ORDER BY c.created_at DESC, c.id DESC
            LIMIT ?
            """;

    private final Database database;

    public CommandLogDao(Database database) {
        this.database = database;
    }

    /** How a command ended. */
    public enum Status { OK, FAILED, TIMEOUT }

    /** One line of the audit log. The PID is null for commands without a process. */
    public record Entry(String machineKey, String clientName, String command, Integer pid, String processName,
                        boolean force, Status status, String message, Instant createdAt) {
    }

    /** Returns false if the machine is not stored in the database. */
    public boolean insert(Entry entry) throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(INSERT)) {
            statement.setString(1, entry.clientName());
            statement.setString(2, entry.command());
            statement.setObject(3, entry.pid(), Types.INTEGER);
            statement.setString(4, entry.processName());
            statement.setBoolean(5, entry.force());
            statement.setString(6, entry.status().name());
            statement.setBoolean(7, entry.status() == Status.OK);
            statement.setString(8, entry.message());
            statement.setTimestamp(9, Timestamp.from(entry.createdAt()));
            statement.setString(10, entry.machineKey());
            return statement.executeUpdate() == 1;
        }
    }

    public List<Entry> findRecent(int limit) throws SQLException {
        try (Connection connection = database.connection();
                PreparedStatement statement = connection.prepareStatement(RECENT)) {
            statement.setInt(1, limit);
            try (ResultSet rows = statement.executeQuery()) {
                List<Entry> entries = new ArrayList<>();
                while (rows.next()) {
                    entries.add(new Entry(rows.getString("machine_key"), rows.getString("client_name"),
                            rows.getString("command"), rows.getObject("pid", Integer.class), rows.getString("process_name"),
                            rows.getBoolean("force"), Status.valueOf(rows.getString("status")),
                            rows.getString("message"), rows.getTimestamp("created_at").toInstant()));
                }
                return entries;
            }
        }
    }
}
