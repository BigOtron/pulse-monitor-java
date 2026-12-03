package com.pulsemonitor.client.viewmodel;

import com.pulsemonitor.client.net.ServerConnection;
import com.pulsemonitor.common.dto.AlertInfo;
import com.pulsemonitor.common.protocol.AlertListRequest;
import com.pulsemonitor.common.protocol.AlertListResponse;
import java.util.UUID;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** The Alerts tab: the newest alerts of all machines. */
public final class AlertsViewModel {

    private static final int LIMIT = 200;

    private final ServerConnection connection;
    private final ObservableList<AlertInfo> alerts = FXCollections.observableArrayList();
    private final ReadOnlyStringWrapper status = new ReadOnlyStringWrapper("No alerts so far");

    public AlertsViewModel(ServerConnection connection) {
        this.connection = connection;
    }

    /** Loads the list in the background. */
    public void load() {
        connection.request(new AlertListRequest(UUID.randomUUID().toString(), LIMIT))
                .whenComplete((answer, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        status.set(ProcessActions.reason(error));
                    } else {
                        alerts.setAll(((AlertListResponse) answer).alerts());
                        status.set("No alerts so far");
                    }
                }));
    }

    public ObservableList<AlertInfo> alerts() {
        return alerts;
    }

    /** Shown instead of an empty table. */
    public ReadOnlyStringProperty statusProperty() {
        return status.getReadOnlyProperty();
    }
}
