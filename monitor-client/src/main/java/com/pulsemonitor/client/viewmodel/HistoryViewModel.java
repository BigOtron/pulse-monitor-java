package com.pulsemonitor.client.viewmodel;

import com.pulsemonitor.client.net.ServerConnection;
import com.pulsemonitor.common.dto.HistoryPoint;
import com.pulsemonitor.common.dto.Metric;
import com.pulsemonitor.common.dto.TopProcess;
import com.pulsemonitor.common.protocol.HistoryRequest;
import com.pulsemonitor.common.protocol.HistoryResponse;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.TopProcessesRequest;
import com.pulsemonitor.common.protocol.TopProcessesResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.concurrent.Service;
import javafx.concurrent.Task;

/** The History tab: what to show, and the data that was loaded. */
public final class HistoryViewModel implements AutoCloseable {

    /** One loaded graph with its table. */
    public record Data(Metric metric, HistoryRange range, Instant from, Instant to,
                       List<HistoryPoint> points, List<TopProcess> topProcesses) {
    }

    private final ServerConnection connection;
    private final ObjectProperty<Metric> metric = new SimpleObjectProperty<>(Metric.CPU_TOTAL);
    private final ObjectProperty<HistoryRange> range = new SimpleObjectProperty<>(HistoryRange.FIVE_MINUTES);
    private final ReadOnlyObjectWrapper<Data> data = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyStringWrapper status = new ReadOnlyStringWrapper("");
    private final ExecutorService loader =
            Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("history-loader").factory());
    private final LoadService service = new LoadService();
    private String machineId;

    public HistoryViewModel(ServerConnection connection) {
        this.connection = connection;
        service.setExecutor(loader);
        service.setOnSucceeded(e -> show(service.getValue()));
        service.setOnFailed(e -> status.set(ProcessActions.reason(service.getException())));
        metric.addListener((o, before, now) -> load());
        range.addListener((o, before, now) -> load());
    }

    /** Selects the machine. Pass null for none. Does not load by itself. */
    public void setMachine(String newMachineId) {
        machineId = newMachineId;
        data.set(null);
        status.set("");
    }

    /** Loads in the background. A load that is still running is cancelled first. */
    public void load() {
        if (machineId != null) {
            service.restart();
        }
    }

    private void show(Data loaded) {
        data.set(loaded);
        status.set(loaded.points().isEmpty() ? "No data in this period." : "");
    }

    public ObjectProperty<Metric> metricProperty() {
        return metric;
    }

    public ObjectProperty<HistoryRange> rangeProperty() {
        return range;
    }

    public ReadOnlyObjectProperty<Data> dataProperty() {
        return data.getReadOnlyProperty();
    }

    public ReadOnlyStringProperty statusProperty() {
        return status.getReadOnlyProperty();
    }

    @Override
    public void close() {
        loader.shutdownNow();
    }

    /** Concurrency: JavaFX Service - waits for the answers on a background thread, so the window never freezes. */
    private final class LoadService extends Service<Data> {

        @Override
        protected Task<Data> createTask() {
            // Read everything on the user interface thread, before the background work starts.
            String machine = machineId;
            Metric wantedMetric = metric.get();
            HistoryRange wantedRange = range.get();
            Instant to = connection.serverNow();
            Instant from = to.minus(wantedRange.length());
            return new Task<>() {
                @Override
                protected Data call() throws Exception {
                    // Both questions are sent at once; then we wait for both answers.
                    CompletableFuture<Message> history = connection.request(new HistoryRequest(newId(), machine,
                            wantedMetric, from, to, wantedRange.bucketSeconds()));
                    CompletableFuture<Message> top = connection.request(
                            new TopProcessesRequest(newId(), machine, from, to));
                    return new Data(wantedMetric, wantedRange, from, to,
                            ((HistoryResponse) history.get()).points(),
                            ((TopProcessesResponse) top.get()).processes());
                }
            };
        }
    }

    private static String newId() {
        return UUID.randomUUID().toString();
    }
}
