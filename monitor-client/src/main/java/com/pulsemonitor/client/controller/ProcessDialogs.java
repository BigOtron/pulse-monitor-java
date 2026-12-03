package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.view.ToastPane;
import com.pulsemonitor.client.view.ToastPane.Kind;
import com.pulsemonitor.client.viewmodel.MachineRow;
import com.pulsemonitor.client.viewmodel.MainViewModel;
import com.pulsemonitor.client.viewmodel.ProcessActions;
import com.pulsemonitor.client.viewmodel.ProcessActions.Target;
import com.pulsemonitor.client.viewmodel.ProcessRow;
import com.pulsemonitor.common.dto.ProcessDetails;
import com.pulsemonitor.common.util.Formatters;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.GridPane;

/** The "quit process" question and the process info dialog. */
public final class ProcessDialogs {

    private static final ButtonType FORCE_QUIT = new ButtonType("Force Quit", ButtonData.OTHER);
    private static final ButtonType QUIT = new ButtonType("Quit", ButtonData.OK_DONE);
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final ClientContext context;
    private final MainViewModel model;
    private final ToastPane toasts;
    private final Node owner;

    public ProcessDialogs(ClientContext context, ToastPane toasts, Node owner) {
        this.context = context;
        this.model = context.model();
        this.toasts = toasts;
        this.owner = owner;
    }

    /** The selected process, or nothing. */
    private Optional<Target> target() {
        MachineRow machine = model.machines().selectedProperty().get();
        ProcessRow row = model.processes().selectedProperty().get();
        return machine == null || row == null ? Optional.empty()
                : Optional.of(new Target(machine.machineId(), row.pid(), row.key().startTime(), row.name()));
    }

    public void askToQuit() {
        target().ifPresent(target -> {
            Alert alert = new Alert(AlertType.NONE, "Are you sure you want to quit this process?\n\n"
                    + target.name() + " (PID " + target.pid() + ") on " + target.machineId()
                    + "\n\nUnsaved data of this process may be lost.",
                    ButtonType.CANCEL, FORCE_QUIT, QUIT);
            prepare(alert, "Quit Process");
            alert.setHeaderText("Quit \u201c" + target.name() + "\u201d?");
            alert.showAndWait().filter(button -> button != ButtonType.CANCEL)
                    .ifPresent(button -> quit(target, button == FORCE_QUIT));
        });
    }

    private void quit(Target target, boolean force) {
        // Concurrency: the answer arrives on the network thread, so the user interface is changed with runLater.
        model.actions().quit(target, force).whenComplete((result, error) -> Platform.runLater(() -> {
            if (error != null) {
                toasts.show(Kind.BAD, target.name(), ProcessActions.reason(error));
            } else {
                toasts.show(result.success() ? Kind.GOOD : Kind.BAD, target.name(), result.message());
            }
        }));
    }

    public void showInfo() {
        target().ifPresent(target -> model.actions().details(target)
                .whenComplete((details, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        toasts.show(Kind.BAD, target.name(), ProcessActions.reason(error));
                    } else {
                        showInfo(details);
                    }
                })));
    }

    private void showInfo(ProcessDetails d) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("info-grid");
        addRow(grid, "Process Name", d.name());
        addRow(grid, "PID", Integer.toString(d.pid()));
        addRow(grid, "Parent PID", Integer.toString(d.parentPid()));
        addRow(grid, "User", d.user());
        addRow(grid, "State", d.state());
        addRow(grid, "Started", d.startTime() <= 0 ? "" : TIME.format(Instant.ofEpochMilli(d.startTime())));
        addRow(grid, "Threads", Formatters.count(d.threads()));
        addRow(grid, "Memory", Formatters.bytes(d.memoryBytes()));
        addRow(grid, "Path", d.path());
        addRow(grid, "Command Line", d.commandLine());
        Dialog<Void> dialog = new Dialog<>();
        prepare(dialog, d.name() + " (" + d.pid() + ")");
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.show();
    }

    /** Long texts go into a small text area, so they wrap and can be copied. */
    private static void addRow(GridPane grid, String name, String value) {
        Label label = new Label(name + ":");
        label.getStyleClass().add("panel-label");
        String text = value == null || value.isBlank() ? Formatters.UNKNOWN_TEXT : value;
        Node content;
        if (text.length() > 60) {
            TextArea area = new TextArea(text);
            area.setEditable(false);
            area.setWrapText(true);
            area.setPrefRowCount(Math.min(6, 1 + text.length() / 60));
            area.setPrefColumnCount(40);
            content = area;
        } else {
            content = new Label(text);
        }
        grid.addRow(grid.getRowCount(), label, content);
    }

    private void prepare(Dialog<?> dialog, String title) {
        dialog.setTitle(title);
        dialog.initOwner(owner.getScene().getWindow());
        dialog.getDialogPane().getStyleClass().add("main-dialog");
        context.themes().apply(dialog.getDialogPane().getStylesheets());
    }
}
