package com.pulsemonitor.client.view;

import java.util.Objects;
import java.util.prefs.Preferences;
import javafx.collections.ObservableList;
import javafx.scene.Scene;

/** Switches between the light and the dark theme and remembers the choice. */
public final class ThemeManager {

    /** The available themes. Each one is a CSS file with the same colour names. */
    public enum Theme { LIGHT, DARK }

    private static final String KEY = "theme";

    private final Preferences preferences = Preferences.userNodeForPackage(ThemeManager.class);
    private Theme current = read();

    public Theme current() {
        return current;
    }

    public void switchTo(Theme theme, Scene scene) {
        current = theme;
        preferences.put(KEY, theme.name());
        apply(scene.getStylesheets());
    }

    /** Sets the style sheets of a window or a dialog. */
    public void apply(ObservableList<String> stylesheets) {
        stylesheets.setAll(css("app"), css(current.name().toLowerCase()));
    }

    private Theme read() {
        try {
            return Theme.valueOf(preferences.get(KEY, Theme.LIGHT.name()));
        } catch (IllegalArgumentException e) {
            return Theme.LIGHT;
        }
    }

    private static String css(String name) {
        return Objects.requireNonNull(ThemeManager.class.getResource("/css/" + name + ".css")).toExternalForm();
    }
}
