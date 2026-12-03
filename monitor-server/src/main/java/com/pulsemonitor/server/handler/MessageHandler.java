package com.pulsemonitor.server.handler;

import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.server.session.Session;
import java.io.IOException;

/** Handles one type of message from one type of sender. */
@FunctionalInterface
public interface MessageHandler<S extends Session, M extends Message> {

    void handle(S session, M message) throws IOException;
}
