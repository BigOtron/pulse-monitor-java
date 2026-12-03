package com.pulsemonitor.client;

import com.pulsemonitor.common.util.AppConfig;
import javafx.application.Application;

/** Starts the desktop client. Kept separate from the JavaFX class so JavaFX can also start from the classpath. */
public final class ClientMain {

    private ClientMain() {
    }

    public static void main(String[] args) {
        AppConfig.init(args);
        Application.launch(PulseMonitorApp.class, args);
    }
}
