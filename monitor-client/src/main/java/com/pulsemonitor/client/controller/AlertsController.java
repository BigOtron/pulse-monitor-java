package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.viewmodel.AlertsViewModel;
import com.pulsemonitor.common.dto.AlertInfo;
import com.pulsemonitor.common.util.Formatters;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;

/** The Alerts tab: a table of the newest alerts. Open alerts are marked. */
public final class AlertsController {

    private static final PseudoClass OPEN = PseudoClass.getPseudoClass("open");
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final AlertsViewModel alerts;

    @FXML private TableView<AlertInfo> table;

    public AlertsController(ClientContext context) {
        this.alerts = context.model().alerts();
    }

    @FXML
    private void initialize() {
        addColumn("Status", 80, a -> a.resolvedAt() == null ? "Open" : "Resolved");
        addColumn("Machine", 140, AlertInfo::machineId);
        addColumn("Rule", 180, AlertInfo::ruleName);
        addColumn("Value", 110, a -> Formatters.metric(a.metric(), a.value()));
        addColumn("Raised", 160, a -> time(a.raisedAt()));
        addColumn("Resolved", 160, a -> time(a.resolvedAt()));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setItems(alerts.alerts());
        Label placeholder = new Label();
        placeholder.textProperty().bind(alerts.statusProperty());
        table.setPlaceholder(placeholder);
        table.setRowFactory(view -> new TableRow<>() {
            @Override
            protected void updateItem(AlertInfo alert, boolean empty) {
                super.updateItem(alert, empty);
                pseudoClassStateChanged(OPEN, !empty && alert != null && alert.resolvedAt() == null);
            }
        });
    }

    private void addColumn(String title, double width, Function<AlertInfo, String> text) {
        TableColumn<AlertInfo, String> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(text.apply(cell.getValue())));
        column.setSortable(false); // newest first
        column.setReorderable(false);
        table.getColumns().add(column);
    }

    private static String time(Instant time) {
        return time == null ? Formatters.UNKNOWN_TEXT : TIME.format(time);
    }
}
