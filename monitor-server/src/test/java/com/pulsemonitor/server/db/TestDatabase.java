package com.pulsemonitor.server.db;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** A throw-away PostgreSQL in Docker, shared by all tests. Without Docker these tests are skipped. */
public final class TestDatabase {

    private static PostgreSQLContainer container;

    private TestDatabase() {
    }

    /** Returns an empty database with all tables and the default rules. */
    public static synchronized Database fresh() throws SQLException {
        assumeTrue(DockerClientFactory.instance().isDockerAvailable(), "Docker is not running");
        if (container == null) {
            container = new PostgreSQLContainer("postgres:16");
            container.start();
        }
        Database database = reconnect();
        if (!database.prepare()) {
            throw new IllegalStateException("The test database could not be prepared");
        }
        try (Connection connection = database.connection(); Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE machines RESTART IDENTITY CASCADE");
        }
        return database;
    }

    /** A new connection pool to the same data. */
    public static synchronized Database reconnect() {
        return Database.init(new DatabaseSettings(
                container.getJdbcUrl(), container.getUsername(), container.getPassword(), 4));
    }

    public static long count(Database database, String table) throws SQLException {
        try (Connection connection = database.connection(); Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
