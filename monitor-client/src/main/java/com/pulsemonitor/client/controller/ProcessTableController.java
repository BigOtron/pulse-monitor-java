package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.viewmodel.MainTab;
import com.pulsemonitor.client.viewmodel.MainViewModel;
import com.pulsemonitor.client.viewmodel.ProcessRow;
import com.pulsemonitor.client.viewmodel.ProcessTableViewModel;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javafx.application.Platform;
import javafx.beans.Observable;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableColumn.SortType;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;

/** Shows the process table. Keeps the selected row while the rows move around. */
public final class ProcessTableController {

    private final MainViewModel model;
    private final ProcessTableViewModel processes;
    private final Map<ProcessColumn, TableColumn<ProcessRow, String>> columns = new EnumMap<>(ProcessColumn.class);
    private boolean restoring;
    private boolean userInput;

    @FXML private TableView<ProcessRow> table;

    public ProcessTableController(ClientContext context) {
        this.model = context.model();
        this.processes = model.processes();
    }

    @FXML
    private void initialize() {
        for (ProcessColumn column : ProcessColumn.values()) {
            columns.put(column, createColumn(column));
        }
        table.setItems(processes.rows());
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setSortPolicy(t -> {
            sortBySelectedHeader();
            return true;
        });
        table.setRowFactory(view -> {
            TableRow<ProcessRow> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    processes.selectedProperty().set(row.getItem());
                    model.requestProcessInfo();
                }
            });
            return row;
        });
        keepSelection();
        model.tabProperty().addListener((o, before, now) -> showTab(now));
        showTab(model.tabProperty().get());
    }

    private TableColumn<ProcessRow, String> createColumn(ProcessColumn column) {
        TableColumn<ProcessRow, String> result = new TableColumn<>(column.title);
        result.setUserData(column);
        result.setPrefWidth(column.width);
        result.setCellValueFactory(cell -> column.text.apply(cell.getValue()));
        result.setReorderable(false);
        if (column.number) {
            result.getStyleClass().add("number-column");
        }
        // Like in Activity Monitor, the first click on a number shows the biggest value on top.
        result.setSortType(column.number ? SortType.DESCENDING : SortType.ASCENDING);
        return result;
    }

    private void showTab(MainTab tab) {
        List<ProcessColumn> wanted = ProcessColumn.of(tab);
        if (wanted.isEmpty()) {
            return;
        }
        table.getColumns().setAll(wanted.stream().map(columns::get).toList());
        TableColumn<ProcessRow, String> sortColumn = columns.get(ProcessColumn.defaultSort(tab));
        sortColumn.setSortType(SortType.DESCENDING);
        table.getSortOrder().setAll(List.of(sortColumn));
        table.sort();
    }

    private void sortBySelectedHeader() {
        if (table.getSortOrder().isEmpty()) {
            return; // the third click removes the arrow; keep the last order
        }
        TableColumn<ProcessRow, ?> header = table.getSortOrder().getFirst();
        ProcessColumn column = (ProcessColumn) header.getUserData();
        processes.setSort(column.sort, header.getSortType() == SortType.DESCENDING);
    }

    /**
     * The view model remembers the selected process. The table must not decide this: when rows move or are filtered,
     * JavaFX may select another row by itself, and then "Quit" would hit the wrong process. So a new selection only
     * counts if it comes from a mouse click or a key press. Everything else is corrected.
     */
    private void keepSelection() {
        // A mouse selects when it is pressed, a touch screen when the finger is lifted.
        table.addEventFilter(MouseEvent.MOUSE_PRESSED, this::onMouse);
        table.addEventFilter(MouseEvent.MOUSE_RELEASED, this::onMouse);
        table.addEventFilter(KeyEvent.KEY_PRESSED, e -> expectUserSelection());
        table.getSelectionModel().selectedItemProperty().addListener((o, before, now) -> {
            if (userInput && !restoring && !processes.isChanging() && now != null) {
                processes.selectedProperty().set(now);
            } else if (!restoring) {
                Platform.runLater(this::restoreSelection);
            }
        });
        processes.selectedProperty().addListener((o, before, now) -> Platform.runLater(this::restoreSelection));
        processes.rows().addListener((Observable o) -> Platform.runLater(this::restoreSelection));
    }

    /** Only clicks on a row can select. A click on a header sorts, so it must not count. */
    private void onMouse(MouseEvent event) {
        for (Node node = event.getTarget() instanceof Node n ? n : null; node != null; node = node.getParent()) {
            if (node instanceof TableRow<?>) {
                expectUserSelection();
                return;
            }
        }
    }

    /** The table handles the click or key in the same event, so the flag is needed only until that is done. */
    private void expectUserSelection() {
        userInput = true;
        Platform.runLater(() -> userInput = false);
    }

    private void restoreSelection() {
        ProcessRow wanted = processes.selectedProperty().get();
        if (restoring || wanted == table.getSelectionModel().getSelectedItem()) {
            return;
        }
        restoring = true;
        try {
            int index = wanted == null ? -1 : processes.rows().indexOf(wanted);
            if (index < 0) {
                table.getSelectionModel().clearSelection();
            } else {
                table.getSelectionModel().clearAndSelect(index);
            }
        } finally {
            restoring = false;
        }
    }
}
