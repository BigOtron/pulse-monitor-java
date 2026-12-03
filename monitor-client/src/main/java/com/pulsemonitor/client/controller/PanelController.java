package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.view.LiveAreaChart;
import com.pulsemonitor.client.viewmodel.GraphModel;
import com.pulsemonitor.client.viewmodel.LiveViewModel;
import com.pulsemonitor.client.viewmodel.LiveViewModel.Text;
import java.util.function.Function;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;

/**
 * Base of the four bottom panels. They differ only in their FXML file and in the graph they show.
 *
 * <p>A label in the FXML file with {@code userData="CPU_USER"} automatically shows that text of the view model.
 */
public abstract class PanelController {

    private final LiveViewModel live;
    private final Function<LiveViewModel, GraphModel> graph;

    @FXML private Parent panel;
    @FXML private LiveAreaChart chart;

    protected PanelController(ClientContext context, Function<LiveViewModel, GraphModel> graph) {
        this.live = context.model().live();
        this.graph = graph;
    }

    @FXML
    private void initialize() {
        chart.show(graph.apply(live));
        bindLabels(panel);
    }

    private void bindLabels(Parent parent) {
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Label label && label.getUserData() instanceof String name) {
                label.textProperty().bind(live.text(Text.valueOf(name)));
            } else if (child instanceof Parent inner && child != chart) {
                bindLabels(inner);
            }
        }
    }
}
