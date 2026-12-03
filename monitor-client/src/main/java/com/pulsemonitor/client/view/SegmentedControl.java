package com.pulsemonitor.client.view;

import com.pulsemonitor.client.viewmodel.MainTab;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;

/** A row of connected buttons. Exactly one of them is always selected. */
public final class SegmentedControl extends HBox {

    private final ToggleGroup group = new ToggleGroup();
    private final ObjectProperty<MainTab> selected = new SimpleObjectProperty<>(MainTab.CPU);

    public SegmentedControl() {
        getStyleClass().add("segmented");
        for (MainTab tab : MainTab.values()) {
            ToggleButton button = new ToggleButton(tab.title());
            button.setUserData(tab);
            button.setToggleGroup(group);
            button.setFocusTraversable(false);
            button.setId("tab-" + tab.name().toLowerCase());
            button.setSelected(tab == selected.get());
            getChildren().add(button);
        }
        group.selectedToggleProperty().addListener((o, before, now) -> {
            if (now == null) {
                group.selectToggle(before); // a second click must not switch the button off
            } else {
                selected.set((MainTab) now.getUserData());
            }
        });
        selected.addListener((o, before, now) -> group.getToggles().stream()
                .filter(toggle -> toggle.getUserData() == now).findFirst().ifPresent(group::selectToggle));
    }

    public ObjectProperty<MainTab> selectedProperty() {
        return selected;
    }
}
