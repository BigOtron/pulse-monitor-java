package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.viewmodel.MachineListViewModel;
import com.pulsemonitor.client.viewmodel.MachineRow;
import com.pulsemonitor.common.dto.MachineInfo;
import com.pulsemonitor.common.util.Formatters;
import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** The list of machines on the left. */
public final class SidebarController {

    private static final PseudoClass ONLINE = PseudoClass.getPseudoClass("online");

    private final MachineListViewModel machines;

    @FXML private ListView<MachineRow> list;

    public SidebarController(ClientContext context) {
        this.machines = context.model().machines();
    }

    @FXML
    private void initialize() {
        list.setItems(machines.machines());
        list.setCellFactory(view -> new MachineCell());
        list.getSelectionModel().selectedItemProperty().addListener((o, before, now) -> {
            if (now != null) {
                machines.selectedProperty().set(now);
            }
        });
        machines.selectedProperty().addListener((o, before, now) -> list.getSelectionModel().select(now));
    }

    /** Dot, name, host, system and CPU load of one machine. */
    private static final class MachineCell extends ListCell<MachineRow> {

        private final Region dot = new Region();
        private final Label name = new Label();
        private final Label details = new Label();
        private final Label cpu = new Label();
        private final HBox box;
        private final ChangeListener<MachineInfo> onChange = (o, before, now) -> show(now);

        MachineCell() {
            dot.getStyleClass().add("status-dot");
            name.getStyleClass().add("machine-name");
            details.getStyleClass().add("machine-details");
            cpu.getStyleClass().add("machine-cpu");
            cpu.setMinWidth(Region.USE_PREF_SIZE);
            VBox texts = new VBox(name, details);
            texts.setMinWidth(0);
            HBox.setHgrow(texts, Priority.ALWAYS);
            box = new HBox(dot, texts, cpu);
            box.getStyleClass().add("machine-cell");
            setPrefWidth(0); // long texts are cut off instead of adding a scroll bar
        }

        @Override
        protected void updateItem(MachineRow row, boolean empty) {
            if (getItem() != null) {
                getItem().infoProperty().removeListener(onChange);
            }
            super.updateItem(row, empty);
            if (empty || row == null) {
                setGraphic(null);
                setTooltip(null);
            } else {
                row.infoProperty().addListener(onChange);
                show(row.info());
                setGraphic(box);
            }
        }

        private void show(MachineInfo info) {
            name.setText(info.machineId());
            setTooltip(new Tooltip(info.hostname() + "\n" + info.os() + "\n" + info.cpuModel()));
            details.setText(info.hostname() + "\n" + info.os());
            cpu.setText(info.online() ? Formatters.percent(info.cpuPercent()) + " %" : "offline");
            dot.pseudoClassStateChanged(ONLINE, info.online());
        }
    }
}
