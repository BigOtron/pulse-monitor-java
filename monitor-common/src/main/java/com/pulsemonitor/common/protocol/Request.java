package com.pulsemonitor.common.protocol;

/** A question that expects exactly one {@link Reply} (or {@link ErrorMessage}) with the same request id. */
public sealed interface Request extends Message
        permits AgentRequest, HistoryRequest, TopProcessesRequest, AlertListRequest {

    String requestId();
}
