package com.pulsemonitor.common.protocol;

/** A request that the server cannot answer itself. It forwards the request to the agent of that machine. */
public sealed interface AgentRequest extends Request
        permits KillProcessRequest, RefreshRequest, ProcessDetailsRequest {

    String machineId();
}
