package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.viewmodel.HistoryRange;
import com.pulsemonitor.client.viewmodel.HistoryViewModel;
import com.pulsemonitor.client.viewmodel.HistoryViewModel.Data;
import com.pulsemonitor.client.viewmodel.MainTab;
import com.pulsemonitor.client.viewmodel.MainViewModel;
import com.pulsemonitor.common.dto.HistoryPoint;
import com.pulsemonitor.common.dto.Metric;
import com.pulsemonitor.common.dto.TopProcess;
import com.pulsemonitor.common.util.Formatters;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.util.Duration;
import javafx.util.StringConverter;

/** The History tab: a graph from the database and the top processes of the same period. */
public final class HistoryController {

    private static final DateTimeFormatter CLOCK =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final Duration AUTO_RELOAD = Duration.seconds(10);

    private final MainViewModel model;
    private final HistoryViewModel history;

    @FXML private ComboBox<Metric> metricBox;
    @FXML private ComboBox<HistoryRange> rangeBox;
    @FXML private Label statusLabel;
    @FXML private LineChart<Number, Number> chart;
    @FXML private NumberAxis timeAxis;
    @FXML private NumberAxis valueAxis;
    @FXML private TableView<TopProcess> topTable;

    public HistoryController(ClientContext context) {
        this.model = context.model();
        this.history = model.history();
    }

    @FXML
    private void initialize() {
        metricBox.getItems().setAll(Metric.values());
        metricBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Metric metric) {
                return metric == null ? "" : metric.displayName();
            }

            @Override
            public Metric fromString(String text) {
                throw new UnsupportedOperationException("The box cannot be edited");
            }
        });
        metricBox.valueProperty().bindBidirectional(history.metricProperty());
        rangeBox.getItems().setAll(HistoryRange.values());
        rangeBox.valueProperty().bindBidirectional(history.rangeProperty());
        statusLabel.textProperty().bind(history.statusProperty());
        timeAxis.setTickLabelFormatter(formatter(seconds -> CLOCK.format(Instant.ofEpochSecond(seconds.longValue()))));
        addColumn("Process Name", TopProcess::name, false);
        addColumn("Average % CPU", p -> Formatters.percent(p.averageCpu()), true);
        addColumn("Highest % CPU", p -> Formatters.percent(p.maximumCpu()), true);
        addColumn("Average Memory", p -> Formatters.bytes(p.averageMemory()), true);
        topTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        history.dataProperty().addListener((o, before, now) -> show(now));

        Timeline reload = new Timeline(new KeyFrame(AUTO_RELOAD, e -> history.load()));
        reload.setCycleCount(Animation.INDEFINITE);
        model.tabProperty().addListener((o, before, now) -> {
            if (now == MainTab.HISTORY) {
                reload.playFromStart();
            } else {
                reload.stop();
            }
        });
    }

    private void show(Data data) {
        chart.getData().clear();
        topTable.getItems().clear();
        if (data == null) {
            return;
        }
        timeAxis.setLowerBound(data.from().getEpochSecond());
        timeAxis.setUpperBound(data.to().getEpochSecond());
        timeAxis.setTickUnit(data.range().length().toSeconds() / 6.0);
        valueAxis.setTickLabelFormatter(formatter(value -> Formatters.metric(data.metric(), value.doubleValue())));
        boolean percent = data.metric().unit() == Metric.Unit.PERCENT;
        valueAxis.setAutoRanging(!percent); // percentages always use 0 to 100
        if (percent) {
            valueAxis.setLowerBound(0);
            valueAxis.setUpperBound(100);
            valueAxis.setTickUnit(20);
        }
        chart.getData().add(series("Average", data, HistoryPoint::average));
        chart.getData().add(series("Highest", data, HistoryPoint::maximum));
        topTable.getItems().setAll(data.topProcesses());
    }

    private static XYChart.Series<Number, Number> series(
            String name, Data data, Function<HistoryPoint, Number> value) {
        XYChart.Series<Number, Number> series = new XYChart.Series<>();
        series.setName(name);
        for (HistoryPoint point : data.points()) {
            series.getData().add(new XYChart.Data<>(point.time().getEpochSecond(), value.apply(point)));
        }
        return series;
    }

    private void addColumn(String title, Function<TopProcess, String> text, boolean number) {
        TableColumn<TopProcess, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(text.apply(cell.getValue())));
        column.setSortable(false); // the server already sorted the rows
        column.setReorderable(false);
        if (number) {
            column.getStyleClass().add("number-column");
        }
        topTable.getColumns().add(column);
    }

    private static StringConverter<Number> formatter(Function<Number, String> text) {
        return new StringConverter<>() {
            @Override
            public String toString(Number number) {
                return text.apply(number);
            }

            @Override
            public Number fromString(String string) {
                throw new UnsupportedOperationException("The axis cannot be edited");
            }
        };
    }

    @FXML
    private void onReload() {
        history.load();
    }
}
