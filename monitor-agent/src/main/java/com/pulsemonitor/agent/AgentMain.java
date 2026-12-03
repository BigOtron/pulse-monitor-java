package com.pulsemonitor.agent;

import com.pulsemonitor.agent.collect.MachineFacts;
import com.pulsemonitor.agent.collect.MetricsCollector;
import com.pulsemonitor.agent.collect.MetricsSource;
import com.pulsemonitor.agent.collect.OshiMetricsAdapter;
import com.pulsemonitor.agent.command.CommandExecutor;
import com.pulsemonitor.agent.net.AgentConnection;
import com.pulsemonitor.common.protocol.AgentHello;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.common.util.AppConfig;
import com.pulsemonitor.common.util.DropOldestQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Starts the agent: creates all parts, connects them and keeps the connection running.
 *
 * <p>Useful arguments: {@code --name laptop-A}, {@code --server.host 192.168.1.20}, {@code --print}.
 */
public final class AgentMain {

    private static final Logger log = LoggerFactory.getLogger(AgentMain.class);

    private AgentMain() {
    }

    public static void main(String[] args) {
        AppConfig config = AppConfig.init(args);
        MetricsSource source = new OshiMetricsAdapter();
        MachineFacts facts = source.describeMachine();
        String name = config.find("name").orElse(facts.hostname());
        log.info("Agent {} on {} ({})", name, facts.hostname(), facts.os());

        DropOldestQueue<MetricsSnapshot> queue = new DropOldestQueue<>(config.getInt("queue.capacity"));
        MetricsCollector collector =
                new MetricsCollector(source, name, queue, config.find("print").isPresent());
        CommandExecutor commands = new CommandExecutor(source, collector);
        AgentHello hello = new AgentHello(config.getString("auth.token"), name, name,
                facts.hostname(), facts.os(), facts.cpuModel(), facts.totalMemory());
        AgentConnection connection = new AgentConnection(
                config.getString("server.host"), config.getInt("server.port"), hello, queue, commands);

        // Concurrency: graceful shutdown - runs on Ctrl+C and on a normal exit.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            collector.close();
            connection.close();
            commands.close();
        }, "shutdown"));

        collector.start(config.getInt("sample.interval.ms"));
        connection.run();
        System.exit(0); // ends the other threads through the shutdown hook
    }
}
