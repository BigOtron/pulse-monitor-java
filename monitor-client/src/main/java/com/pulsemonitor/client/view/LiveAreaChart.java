package com.pulsemonitor.client.view;

import com.pulsemonitor.client.viewmodel.GraphModel;
import javafx.scene.chart.AreaChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;

/** A small graph of the last 60 seconds that moves to the left. */
public final class LiveAreaChart extends AreaChart<Number, Number> {

    private static final double NICE_STEP = 1024;

    private boolean percent = true;

    public LiveAreaChart() {
        super(new NumberAxis(0, GraphModel.POINTS - 1, 10), new NumberAxis(0, 100, 25));
        setAnimated(false); // an animation per second would cost a lot of CPU
        setCreateSymbols(false);
        setLegendVisible(false);
        setHorizontalZeroLineVisible(false);
        setVerticalZeroLineVisible(false);
        setVerticalGridLinesVisible(false);
        hide((NumberAxis) getXAxis());
        hide((NumberAxis) getYAxis());
        getStyleClass().add("live-chart");
        setMinSize(0, 0);
    }

    /** True: the scale is 0 to 100. False: the scale follows the highest value. */
    public void setPercent(boolean value) {
        this.percent = value;
    }

    public boolean isPercent() {
        return percent;
    }

    /** Connects the chart to its data. Call this once. */
    public void show(GraphModel model) {
        for (int line = 0; line < model.lines(); line++) {
            XYChart.Series<Number, Number> series = new XYChart.Series<>();
            for (int x = 0; x < GraphModel.POINTS; x++) {
                series.getData().add(new XYChart.Data<>(x, 0));
            }
            getData().add(series);
        }
        model.onChange(() -> redraw(model));
    }

    private void redraw(GraphModel model) {
        for (int line = 0; line < model.lines(); line++) {
            var points = getData().get(line).getData();
            for (int x = 0; x < GraphModel.POINTS; x++) {
                points.get(x).setYValue(model.get(line, x));
            }
        }
        if (!percent) {
            NumberAxis axis = (NumberAxis) getYAxis();
            double top = Math.max(NICE_STEP, model.max() * 1.1);
            axis.setUpperBound(top);
            axis.setTickUnit(top / 4);
        }
    }

    private static void hide(NumberAxis axis) {
        axis.setAutoRanging(false);
        axis.setTickLabelsVisible(false);
        axis.setTickMarkVisible(false);
        axis.setMinorTickVisible(false);
        axis.setOpacity(0);
    }
}
