package com.pulsemonitor.agent.command;

import com.pulsemonitor.agent.collect.MetricsCollector;
import com.pulsemonitor.agent.collect.MetricsSource;
import com.pulsemonitor.common.protocol.AgentRequest;
import com.pulsemonitor.common.protocol.ErrorCode;
import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.KillProcessRequest;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.ProcessDetailsRequest;
import com.pulsemonitor.common.protocol.RefreshRequest;
import com.pulsemonitor.common.util.Shutdown;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs commands on its own threads, so a slow command never blocks reading from the network. */
public final class CommandExecutor implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(CommandExecutor.class);
    private static final int THREADS = 2;
    private static final int MAX_WAITING = 32;

    private final MetricsSource source;
    private final MetricsCollector collector;
    private final ThreadPoolExecutor pool = new ThreadPoolExecutor(THREADS, THREADS, 0, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(MAX_WAITING), Thread.ofPlatform().name("command-", 1).factory());

    public CommandExecutor(MetricsSource source, MetricsCollector collector) {
        this.source = source;
        this.collector = collector;
    }

    /** Starts the command. The answer goes to {@code replyTo}, on another thread. */
    public void submit(AgentRequest request, Consumer<Message> replyTo) {
        try {
            pool.execute(() -> replyTo.accept(run(request)));
        } catch (RejectedExecutionException e) {
            replyTo.accept(new ErrorMessage(request.requestId(), ErrorCode.INTERNAL, "The agent is too busy."));
        }
    }

    private Message run(AgentRequest request) {
        log.info("Running {}", request);
        try {
            return commandFor(request).execute();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new ErrorMessage(request.requestId(), ErrorCode.INTERNAL, "The agent is shutting down.");
        } catch (Exception e) {
            log.warn("Command failed: {}", request, e);
            return new ErrorMessage(request.requestId(), ErrorCode.INTERNAL, "The command failed on the agent.");
        }
    }

    // The interface is sealed, so the compiler reports an error here if a new request type is forgotten.
    private AgentCommand commandFor(AgentRequest request) {
        return switch (request) {
            case KillProcessRequest kill -> new KillProcessCommand(kill);
            case RefreshRequest refresh -> new RefreshCommand(refresh, collector);
            case ProcessDetailsRequest details -> new ProcessDetailsCommand(details, source);
        };
    }

    @Override
    public void close() {
        Shutdown.stop("command executor", pool);
    }
}
