package com.pulsemonitor.server.handler;

import com.pulsemonitor.common.protocol.AlertListRequest;
import com.pulsemonitor.common.protocol.AlertListResponse;
import com.pulsemonitor.common.protocol.HistoryRequest;
import com.pulsemonitor.common.protocol.HistoryResponse;
import com.pulsemonitor.common.protocol.TopProcessesRequest;
import com.pulsemonitor.common.protocol.TopProcessesResponse;
import com.pulsemonitor.server.db.dao.AlertDao;
import com.pulsemonitor.server.db.dao.MetricDao;
import com.pulsemonitor.server.db.dao.ProcessDao;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;

/** The three questions a client may ask about the past. Checks the request before asking the database. */
public final class HistoryQueries {

    private static final Duration MAX_RANGE = Duration.ofDays(31);
    private static final int MAX_POINTS = 2_000;
    private static final int TOP_PROCESSES = 10;
    private static final int MAX_ALERTS = 500;

    private final MetricDao metricDao;
    private final ProcessDao processDao;
    private final AlertDao alertDao;

    public HistoryQueries(MetricDao metricDao, ProcessDao processDao, AlertDao alertDao) {
        this.metricDao = metricDao;
        this.processDao = processDao;
        this.alertDao = alertDao;
    }

    public HistoryResponse history(HistoryRequest r) throws SQLException {
        Duration range = checkRange(r.from(), r.to());
        if (r.bucketSeconds() < 1 || range.toSeconds() / r.bucketSeconds() > MAX_POINTS) {
            throw new IllegalArgumentException("The time step is too small for this range.");
        }
        return new HistoryResponse(r.requestId(),
                metricDao.history(r.machineId(), r.metric(), r.from(), r.to(), r.bucketSeconds()));
    }

    public TopProcessesResponse topProcesses(TopProcessesRequest r) throws SQLException {
        checkRange(r.from(), r.to());
        return new TopProcessesResponse(r.requestId(),
                processDao.topByCpu(r.machineId(), r.from(), r.to(), TOP_PROCESSES));
    }

    public AlertListResponse alerts(AlertListRequest r) throws SQLException {
        int limit = Math.max(1, Math.min(MAX_ALERTS, r.limit()));
        return new AlertListResponse(r.requestId(), alertDao.findRecent(limit));
    }

    private static Duration checkRange(Instant from, Instant to) {
        Duration range = Duration.between(from, to);
        if (range.isNegative() || range.isZero() || range.compareTo(MAX_RANGE) > 0) {
            throw new IllegalArgumentException("The time range is not valid.");
        }
        return range;
    }
}
