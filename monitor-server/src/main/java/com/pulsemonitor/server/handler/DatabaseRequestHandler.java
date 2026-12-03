package com.pulsemonitor.server.handler;

import com.pulsemonitor.common.protocol.ErrorCode;
import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.Request;
import com.pulsemonitor.server.session.ClientSession;
import java.io.IOException;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Answers a request from the database. If that fails, the client gets a friendly error instead. */
public final class DatabaseRequestHandler<R extends Request> implements MessageHandler<ClientSession, R> {

    private static final Logger log = LoggerFactory.getLogger(DatabaseRequestHandler.class);

    /** The part that differs per request: run a query, build the answer. */
    @FunctionalInterface
    public interface Query<R> {
        Message answer(R request) throws SQLException;
    }

    private final Query<R> query;

    public DatabaseRequestHandler(Query<R> query) {
        this.query = query;
    }

    @Override
    public void handle(ClientSession client, R request) throws IOException {
        client.connection().sendNow(answer(request));
    }

    private Message answer(R request) {
        try {
            return query.answer(request);
        } catch (IllegalArgumentException e) {
            return new ErrorMessage(request.requestId(), ErrorCode.BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            log.warn("Query failed: {}", e.getMessage());
            return new ErrorMessage(request.requestId(), ErrorCode.DATABASE_UNAVAILABLE,
                    "The database cannot be reached right now.");
        }
    }
}
