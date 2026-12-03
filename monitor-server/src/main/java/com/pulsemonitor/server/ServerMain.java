package com.pulsemonitor.server;

import com.pulsemonitor.common.util.AppConfig;
import com.pulsemonitor.server.db.Database;
import com.pulsemonitor.server.db.DatabaseSettings;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Starts the server. Stop it with Ctrl+C. */
public final class ServerMain {

    private static final Logger log = LoggerFactory.getLogger(ServerMain.class);

    private ServerMain() {
    }

    public static void main(String[] args) {
        try {
            AppConfig config = AppConfig.init(args);
            ServerSettings settings = ServerSettings.from(config);
            ServerApp app = new ServerApp(settings, Database.init(DatabaseSettings.from(config)));
            Runtime.getRuntime().addShutdownHook(new Thread(app::close, "shutdown"));
            app.start();
        } catch (IOException | IllegalArgumentException e) {
            log.error("Cannot start the server: {}", e.getMessage());
            System.exit(1);
        }
    }
}
