package com.pulsemonitor.server.alert;

import com.pulsemonitor.server.db.dao.AlertDao;
import java.sql.SQLException;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Stores alerts in the database. A database problem is logged and never stops the alert engine. */
public final class DatabaseAlertStore implements AlertEngine.Store {

    private static final Logger log = LoggerFactory.getLogger(DatabaseAlertStore.class);

    private final AlertDao dao;

    public DatabaseAlertStore(AlertDao dao) {
        this.dao = dao;
    }

    @Override
    public boolean raise(String machineId, long ruleId, double value, Instant time) {
        try {
            return dao.raise(machineId, ruleId, value, time);
        } catch (SQLException e) {
            log.warn("Alert not stored: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean resolve(String machineId, long ruleId, Instant time) {
        try {
            return dao.resolve(machineId, ruleId, time);
        } catch (SQLException e) {
            log.warn("Alert not closed in the database: {}", e.getMessage());
            return false;
        }
    }
}
