package com.pulsemonitor.server;

import com.pulsemonitor.common.util.AppConfig;
import java.io.IOException;
import java.net.InetAddress;
import java.time.Duration;
import java.util.Set;

/** The server's settings, checked once at start-up. */
public record ServerSettings(
        InetAddress bindAddress,
        int port,
        String token,
        Duration silenceTimeout,
        int retentionDays) {

    /** Tokens that are printed in the project files, so everybody knows them. */
    private static final Set<String> PUBLIC_TOKENS = Set.of(AppConfig.DEMO_TOKEN, "change-me");

    public ServerSettings {
        if (!bindAddress.isLoopbackAddress() && PUBLIC_TOKENS.contains(token)) {
            throw new IllegalArgumentException("Refusing to open the server to the network with the public token \""
                    + token + "\". Set your own auth.token in config/application.properties.");
        }
    }

    public static ServerSettings from(AppConfig config) throws IOException {
        return new ServerSettings(
                InetAddress.getByName(config.getString("server.bind")),
                config.getInt("server.port"),
                config.getString("auth.token"),
                Duration.ofMillis(config.getInt("heartbeat.timeout.ms")),
                config.getInt("retention.days"));
    }
}
