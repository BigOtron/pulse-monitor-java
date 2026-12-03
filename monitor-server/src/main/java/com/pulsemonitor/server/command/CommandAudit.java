package com.pulsemonitor.server.command;

import com.pulsemonitor.common.protocol.CommandResult;
import com.pulsemonitor.common.protocol.ErrorCode;
import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.KillProcessRequest;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.ProcessDetailsRequest;
import com.pulsemonitor.common.protocol.RefreshRequest;
import com.pulsemonitor.server.db.dao.CommandLogDao;
import com.pulsemonitor.server.db.dao.CommandLogDao.Entry;
import com.pulsemonitor.server.db.dao.CommandLogDao.Status;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.event.ServerEvent.CommandFinished;
import java.sql.SQLException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Writes every finished kill and refresh command to the audit log. */
// Pattern: Observer - the handler that runs commands does not know that they are logged.
public final class CommandAudit {

    private static final Logger log = LoggerFactory.getLogger(CommandAudit.class);

    private final CommandLogDao dao;

    public CommandAudit(CommandLogDao dao, EventBus events) {
        this.dao = dao;
        events.subscribe(CommandFinished.class, this::write);
    }

    private void write(CommandFinished event) {
        Optional<Entry> entry = entryFor(event);
        if (entry.isEmpty()) {
            return;
        }
        try {
            if (!dao.insert(entry.get())) {
                log.warn("Not in the audit log, because the machine is not stored yet: {}", entry.get());
            }
        } catch (SQLException e) {
            // The log file is the fallback, so the command never disappears without a trace.
            log.warn("Could not write to the audit log ({}): {}", e.getMessage(), entry.get());
        }
    }

    private static Optional<Entry> entryFor(CommandFinished e) {
        Status status = statusOf(e.answer());
        String message = messageOf(e.answer());
        return switch (e.request()) {
            case KillProcessRequest kill -> Optional.of(new Entry(kill.machineId(), e.clientName(), "KILL", kill.pid(),
                    kill.processName() == null ? "" : kill.processName(), kill.force(), status, message, e.time()));
            case RefreshRequest refresh -> Optional.of(new Entry(refresh.machineId(), e.clientName(), "REFRESH", null,
                    "", false, status, message, e.time()));
            case ProcessDetailsRequest details -> Optional.empty(); // only reads, changes nothing
        };
    }

    private static Status statusOf(Message answer) {
        return switch (answer) {
            case CommandResult result when result.success() -> Status.OK;
            case ErrorMessage error when error.code() == ErrorCode.TIMEOUT -> Status.TIMEOUT;
            default -> Status.FAILED;
        };
    }

    private static String messageOf(Message answer) {
        String text = switch (answer) {
            case CommandResult result -> result.message();
            case ErrorMessage error -> error.text();
            default -> answer.getClass().getSimpleName();
        };
        return text == null ? "" : text;
    }
}
