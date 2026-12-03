package com.pulsemonitor.common.protocol;

/** The answer to a {@link Request}. Both carry the same request id. */
public sealed interface Reply extends Message
        permits CommandResult, ProcessDetailsResponse, HistoryResponse, TopProcessesResponse, AlertListResponse {

    String requestId();
}
