package com.pulsemonitor.agent.command;

import com.pulsemonitor.agent.collect.MetricsCollector;
import com.pulsemonitor.common.protocol.CommandResult;
import com.pulsemonitor.common.protocol.RefreshRequest;
import java.util.concurrent.TimeUnit;

/** Takes a sample right now instead of waiting for the next second. */
public final class RefreshCommand implements AgentCommand {

    private final RefreshRequest request;
    private final MetricsCollector collector;

    public RefreshCommand(RefreshRequest request, MetricsCollector collector) {
        this.request = request;
        this.collector = collector;
    }

    @Override
    public CommandResult execute() throws Exception {
        collector.sampleNow().get(5, TimeUnit.SECONDS);
        return new CommandResult(request.requestId(), true, "Refreshed.");
    }
}
