package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.viewmodel.LiveViewModel;
import com.pulsemonitor.common.dto.InterfaceStats;
import com.pulsemonitor.common.util.Formatters;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

/** The table of the Network tab: one row per network interface. */
public final class NetworkTableController {

    private final LiveViewModel live;

    @FXML private TableView<InterfaceStats> table;

    public NetworkTableController(ClientContext context) {
        this.live = context.model().live();
    }

    @FXML
    private void initialize() {
        table.getColumns().add(nameColumn());
        table.getColumns().add(numberColumn("Received/s", InterfaceStats::receivedPerSec, true));
        table.getColumns().add(numberColumn("Sent/s", InterfaceStats::sentPerSec, true));
        table.getColumns().add(numberColumn("Received", i -> (double) i.totalReceived(), false));
        table.getColumns().add(numberColumn("Sent", i -> (double) i.totalSent(), false));
        SortedList<InterfaceStats> sorted = new SortedList<>(live.interfaces());
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
    }

    private static TableColumn<InterfaceStats, String> nameColumn() {
        TableColumn<InterfaceStats, String> column = new TableColumn<>("Name");
        column.setPrefWidth(300);
        column.setCellValueFactory(cell -> {
            InterfaceStats i = cell.getValue();
            boolean same = i.displayName() == null || i.displayName().equals(i.name());
            return new ReadOnlyObjectWrapper<>(same ? i.name() : i.displayName() + " (" + i.name() + ")");
        });
        return column;
    }

    private static TableColumn<InterfaceStats, Double> numberColumn(
            String title, Function<InterfaceStats, Double> value, boolean perSecond) {
        TableColumn<InterfaceStats, Double> column = new TableColumn<>(title);
        column.setPrefWidth(120);
        column.getStyleClass().add("number-column");
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        column.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Double number, boolean empty) {
                super.updateItem(number, empty);
                if (empty || number == null) {
                    setText(null);
                } else {
                    setText(perSecond ? Formatters.bytesPerSecond(number) : Formatters.bytes(number));
                }
            }
        });
        return column;
    }
}
