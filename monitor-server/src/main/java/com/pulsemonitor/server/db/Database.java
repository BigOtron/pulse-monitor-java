package com.pulsemonitor.server.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Holds the connection pool and creates the tables.
 *
 * <p>Opening a database connection is slow, so the pool keeps a few open and lends them out.
 */
// Pattern: Singleton - the whole server must share one pool. Two pools would open twice as many connections.
public final class Database implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(Database.class);

    private static volatile Database instance;

    private final HikariDataSource pool;
    private final Flyway flyway;
    private volatile boolean ready;

    private Database(DatabaseSettings settings) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(settings.url());
        config.setUsername(settings.user());
        config.setPassword(settings.password());
        config.setMaximumPoolSize(settings.poolSize());
        config.setConnectionTimeout(3_000);
        config.setInitializationFailTimeout(-1); // start even if the database is down
        config.setPoolName("pulse-db");
        this.pool = new HikariDataSource(config);
        this.flyway = Flyway.configure().dataSource(pool).load();
    }

    /** Creates the one instance. An older one is closed. */
    public static synchronized Database init(DatabaseSettings settings) {
        if (instance != null) {
            instance.close();
        }
        instance = new Database(settings);
        return instance;
    }

    public static Database get() {
        Database current = instance;
        if (current == null) {
            throw new IllegalStateException("Database.init(settings) must be called first");
        }
        return current;
    }

    /** Creates or updates the tables. Returns false if the database cannot be reached; try again later. */
    public synchronized boolean prepare() {
        if (ready) {
            return true;
        }
        try {
            flyway.migrate();
            ready = true;
            log.info("Database is ready");
        } catch (FlywayException e) {
            log.warn("Database is not ready, trying again soon: {}", firstLine(e));
        }
        return ready;
    }

    /** Borrows a connection. Always use it in try-with-resources, so it goes back to the pool. */
    public Connection connection() throws SQLException {
        return pool.getConnection();
    }

    private static String firstLine(Throwable e) {
        return String.valueOf(e.getMessage()).lines().filter(line -> !line.isBlank()).findFirst().orElse("");
    }

    @Override
    public void close() {
        pool.close();
    }
}
