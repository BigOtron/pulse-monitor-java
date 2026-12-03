package com.pulsemonitor.server.db;

import com.pulsemonitor.server.db.dao.MetricDao;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Deletes samples that are too old, so the database does not grow forever. */
public final class RetentionJob implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(RetentionJob.class);

    /** Small steps: one huge delete would lock many rows for a long time. */
    private static final int CHUNK = 5_000;

    private final MetricDao metricDao;
    private final Duration keep;

    public RetentionJob(MetricDao metricDao, Duration keep) {
        this.metricDao = metricDao;
        this.keep = keep;
    }

    @Override
    public void run() {
        Instant limit = Instant.now().minus(keep);
        int total = 0;
        try {
            int deleted;
            do {
                deleted = metricDao.deleteOlderThan(limit, CHUNK);
                total += deleted;
            } while (deleted == CHUNK && !Thread.currentThread().isInterrupted());
            if (total > 0) {
                log.info("Deleted {} samples older than {} days", total, keep.toDays());
            }
        } catch (SQLException e) {
            log.warn("Clean-up failed, trying again later: {}", e.getMessage());
        }
    }
}
