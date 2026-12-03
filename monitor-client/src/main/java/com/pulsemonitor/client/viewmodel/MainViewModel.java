package com.pulsemonitor.client.viewmodel;

import com.pulsemonitor.client.net.ConnectionService;
import com.pulsemonitor.client.net.ConnectionState;
import com.pulsemonitor.client.net.ServerConnection;
import com.pulsemonitor.common.protocol.AlertRaised;
import com.pulsemonitor.common.protocol.AlertResolved;
import com.pulsemonitor.common.protocol.ClientHello;
import com.pulsemonitor.common.protocol.MachineListUpdate;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.common.protocol.RefreshRequest;
import com.pulsemonitor.common.protocol.Subscribe;
import com.pulsemonitor.common.protocol.Unsubscribe;
import com.pulsemonitor.common.util.AppConfig;
import java.util.UUID;
import java.util.function.Consumer;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

/** The state of the whole window. Receives all messages and hands them to the other view models. */
// Pattern: MVVM - this is the top view model. It knows the network but no buttons or tables.
public final class MainViewModel implements AutoCloseable {

    private final ServerConnection connection;
    private final ConnectionService connectionService;
    private final MachineListViewModel machines = new MachineListViewModel();
    private final ProcessTableViewModel processes = new ProcessTableViewModel();
    private final LiveViewModel live = new LiveViewModel();
    private final ProcessActions actions;
    private final HistoryViewModel history;
    private final AlertsViewModel alerts;
    private Consumer<Message> onAlert = message -> { };
    private Runnable onProcessInfo = () -> { };
    private final ObjectProperty<MainTab> tab = new SimpleObjectProperty<>(MainTab.CPU);

    public MainViewModel(AppConfig config) {
        String name = config.find("client.name").orElse(System.getProperty("user.name"));
        connection = new ServerConnection(config.getString("server.host"), config.getInt("server.port"),
                new ClientHello(config.getString("auth.token"), name));
        connectionService = new ConnectionService(connection, this::receive);
        actions = new ProcessActions(connection);
        history = new HistoryViewModel(connection);
        alerts = new AlertsViewModel(connection);
        tab.addListener((o, before, now) -> reloadTab());
        machines.selectedProperty().addListener((o, before, now) -> switchMachine(before, now));
        connectionService.connectionStateProperty().addListener((o, before, now) -> {
            if (now == ConnectionState.CONNECTED && machines.selectedProperty().get() != null) {
                connection.send(new Subscribe(machines.selectedProperty().get().machineId()));
            }
            if (now == ConnectionState.CONNECTED) {
                reloadTab();
            }
        });
    }

    public void start() {
        connectionService.start();
    }

    /** Runs on the user interface thread. */
    private void receive(Message message) {
        switch (message) {
            case MachineListUpdate update -> machines.update(update.machines());
            case MetricsSnapshot snapshot -> show(snapshot);
            case AlertRaised alert -> showAlert(alert);
            case AlertResolved alert -> showAlert(alert);
            default -> { }
        }
    }

    private void showAlert(Message alert) {
        onAlert.accept(alert);
        if (tab.get() == MainTab.ALERTS) {
            alerts.load();
        }
    }

    /** History and Alerts come from the database, so they are loaded when they are needed. */
    public void reloadTab() {
        switch (tab.get()) {
            case HISTORY -> history.load();
            case ALERTS -> alerts.load();
            default -> { }
        }
    }

    private void show(MetricsSnapshot snapshot) {
        MachineRow selected = machines.selectedProperty().get();
        // A last snapshot of the machine that was selected before may still arrive.
        if (selected != null && selected.machineId().equals(snapshot.machineId())) {
            processes.update(snapshot.processes());
            live.update(snapshot);
        }
    }

    private void switchMachine(MachineRow before, MachineRow now) {
        if (before != null) {
            connection.send(new Unsubscribe(before.machineId()));
        }
        processes.clear();
        live.clear();
        history.setMachine(now == null ? null : now.machineId());
        reloadTab();
        if (now != null) {
            connection.send(new Subscribe(now.machineId()));
        }
    }

    /** Asks the agent for a new sample right now. */
    public void refresh() {
        MachineRow selected = machines.selectedProperty().get();
        if (selected != null) {
            connection.request(new RefreshRequest(UUID.randomUUID().toString(), selected.machineId()));
        }
    }

    /** Sets what happens when an alert is raised or resolved. */
    public void alertReceived(Consumer<Message> action) {
        onAlert = action;
    }

    /** Sets what happens when the user wants to see the details of the selected process. */
    public void processInfoRequested(Runnable action) {
        onProcessInfo = action;
    }

    public void requestProcessInfo() {
        onProcessInfo.run();
    }

    public ServerConnection connection() {
        return connection;
    }

    public ConnectionService connectionService() {
        return connectionService;
    }

    public MachineListViewModel machines() {
        return machines;
    }

    public ProcessTableViewModel processes() {
        return processes;
    }

    public HistoryViewModel history() {
        return history;
    }

    public AlertsViewModel alerts() {
        return alerts;
    }

    public ProcessActions actions() {
        return actions;
    }

    public LiveViewModel live() {
        return live;
    }

    public ObjectProperty<MainTab> tabProperty() {
        return tab;
    }

    @Override
    public void close() {
        history.close();
        connectionService.close();
    }
}
