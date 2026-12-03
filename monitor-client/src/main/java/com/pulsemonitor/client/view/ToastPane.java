package com.pulsemonitor.client.view;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/** Shows small messages in the corner that disappear by themselves. */
public final class ToastPane extends VBox {

    /** Decides the colour. */
    public enum Kind { GOOD, BAD, WARNING }

    private static final int MAX_TOASTS = 4;

    public ToastPane() {
        getStyleClass().add("toast-pane");
        setMouseTransparent(true); // clicks go through to the table
        setPickOnBounds(false);
    }

    public void show(Kind kind, String title, String text) {
        Label heading = new Label(title);
        heading.getStyleClass().add("toast-title");
        Label body = new Label(text);
        body.setWrapText(true);
        VBox toast = new VBox(heading, body);
        toast.getStyleClass().addAll("toast", kind.name().toLowerCase());
        getChildren().add(toast);
        if (getChildren().size() > MAX_TOASTS) {
            getChildren().removeFirst();
        }
        FadeTransition fade = new FadeTransition(Duration.millis(400), toast);
        fade.setToValue(0);
        SequentialTransition life = new SequentialTransition(new PauseTransition(Duration.seconds(6)), fade);
        life.setOnFinished(e -> getChildren().remove(toast));
        life.play();
    }
}
