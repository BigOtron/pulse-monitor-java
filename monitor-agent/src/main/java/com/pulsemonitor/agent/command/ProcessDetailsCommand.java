package com.pulsemonitor.agent.command;

import com.pulsemonitor.agent.collect.MetricsSource;
import com.pulsemonitor.common.protocol.ErrorCode;
import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.ProcessDetailsRequest;
import com.pulsemonitor.common.protocol.ProcessDetailsResponse;

/** Reads the details of one process for the info dialog. */
public final class ProcessDetailsCommand implements AgentCommand {

    private final ProcessDetailsRequest request;
    private final MetricsSource source;

    public ProcessDetailsCommand(ProcessDetailsRequest request, MetricsSource source) {
        this.request = request;
        this.source = source;
    }

    @Override
    public Message execute() {
        return source.findProcess(request.pid())
                .filter(d -> Math.abs(d.startTime() - request.startTime()) < 3_000) // same process, not a reused PID
                .<Message>map(d -> new ProcessDetailsResponse(request.requestId(), d))
                .orElseGet(() -> new ErrorMessage(request.requestId(), ErrorCode.NOT_FOUND,
                        "The process has already exited."));
    }
}
