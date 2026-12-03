package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.view.ThemeManager;
import com.pulsemonitor.client.viewmodel.MainViewModel;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.util.Objects;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

/** What every controller needs. Also loads FXML files and creates their controllers. */
public record ClientContext(MainViewModel model, ThemeManager themes) {

    public Parent load(String fxml) {
        FXMLLoader loader = new FXMLLoader(
                Objects.requireNonNull(ClientContext.class.getResource("/fxml/" + fxml + ".fxml")));
        loader.setControllerFactory(this::createController);
        try {
            return loader.load();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + fxml, e);
        }
    }

    /** Every controller has one constructor that takes this context. */
    private Object createController(Class<?> type) {
        try {
            return type.getConstructor(ClientContext.class).newInstance(this);
        } catch (NoSuchMethodException | InstantiationException | IllegalAccessException
                | InvocationTargetException e) {
            throw new IllegalStateException("Cannot create " + type, e);
        }
    }
}
