package com.pulsemonitor.client;

import com.pulsemonitor.client.controller.ClientContext;
import com.pulsemonitor.client.controller.MainController;
import com.pulsemonitor.client.view.ThemeManager;
import com.pulsemonitor.client.viewmodel.MainViewModel;
import com.pulsemonitor.common.util.AppConfig;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** The JavaFX application: creates the view models, loads the window and connects to the server. */
public final class PulseMonitorApp extends Application {

    private MainViewModel model;

    @Override
    public void start(Stage stage) {
        model = new MainViewModel(AppConfig.get());
        ThemeManager themes = new ThemeManager();
        Scene scene = new Scene(new ClientContext(model, themes).load("main"), 1100, 700);
        themes.apply(scene.getStylesheets());
        stage.titleProperty().bind(MainController.title(model));
        stage.setMinWidth(860);
        stage.setMinHeight(520);
        stage.setScene(scene);
        stage.show();
        model.start();
    }

    /** Called when the window is closed. */
    @Override
    public void stop() {
        model.close();
    }
}
