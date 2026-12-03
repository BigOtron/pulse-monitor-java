package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.net.ConnectionState;
import com.pulsemonitor.client.strategy.ProcessFilter;
import com.pulsemonitor.client.view.SegmentedControl;
import com.pulsemonitor.client.view.ThemeManager.Theme;
import com.pulsemonitor.client.view.ToastPane;
import com.pulsemonitor.client.view.ToastPane.Kind;
import com.pulsemonitor.client.viewmodel.MachineRow;
import com.pulsemonitor.client.viewmodel.MainTab;
import com.pulsemonitor.client.viewmodel.MainViewModel;
import com.pulsemonitor.common.protocol.AlertRaised;
import com.pulsemonitor.common.protocol.AlertResolved;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.util.Formatters;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;

/** The main window: menu, toolbar, banner and the switch between the tabs. */
// Pattern: MVVM - the controller connects the FXML view to the view models and holds no data itself.
public final class MainController {

    private final ClientContext context;
    private final MainViewModel model;
    private ProcessDialogs dialogs;

    @FXML private BorderPane root;
    @FXML private MenuBar menuBar;
    @FXML private RadioMenuItem lightItem;
    @FXML private RadioMenuItem darkItem;
    @FXML private Label titleLabel;
    @FXML private Button quitButton;
    @FXML private Button infoButton;
    @FXML private ToastPane toasts;
    @FXML private SegmentedControl tabs;
    @FXML private TextField searchField;
    @FXML private Node searchBox;
    @FXML private Label banner;
    @FXML private Node processTable;
    @FXML private Node networkTable;
    @FXML private Node cpuPanel;
    @FXML private Node memoryPanel;
    @FXML private Node diskPanel;
    @FXML private Node networkPanel;
    @FXML private Node bottomPanels;
    @FXML private Node historyView;
    @FXML private Node alertsTable;

    public MainController(ClientContext context) {
        this.context = context;
        this.model = context.model();
    }

    @FXML
    private void initialize() {
        menuBar.setUseSystemMenuBar(true);
        (context.themes().current() == Theme.DARK ? darkItem : lightItem).setSelected(true);
        titleLabel.textProperty().bind(title(model));
        tabs.selectedProperty().bindBidirectional(model.tabProperty());
        searchField.textProperty().addListener(
                (o, before, now) -> model.processes().setFilter(ProcessFilter.containing(now)));
        searchBox.disableProperty().bind(whenTab(MainTab::showsProcesses).map(shown -> !shown));

        showOnly(processTable, whenTab(MainTab::showsProcesses));
        showOnly(networkTable, whenTab(tab -> tab == MainTab.NETWORK));
        showOnly(cpuPanel, whenTab(tab -> tab == MainTab.CPU));
        showOnly(memoryPanel, whenTab(tab -> tab == MainTab.MEMORY));
        showOnly(diskPanel, whenTab(tab -> tab == MainTab.DISK));
        showOnly(networkPanel, whenTab(tab -> tab == MainTab.NETWORK));

        showOnly(bottomPanels, whenTab(MainTab::isLive));
        showOnly(historyView, whenTab(tab -> tab == MainTab.HISTORY));
        showOnly(alertsTable, whenTab(tab -> tab == MainTab.ALERTS));

        model.alertReceived(this::showAlert);
        dialogs = new ProcessDialogs(context, toasts, root);
        ObservableValue<Boolean> noProcess = Bindings.createBooleanBinding(
                () -> model.processes().selectedProperty().get() == null || !model.tabProperty().get().showsProcesses(),
                model.processes().selectedProperty(), model.tabProperty());
        quitButton.disableProperty().bind(noProcess);
        infoButton.disableProperty().bind(noProcess);
        model.processInfoRequested(dialogs::showInfo);

        banner.textProperty().bind(bannerText());
        showOnly(banner, banner.textProperty().isNotEmpty());
    }

    /** "PulseMonitor - laptop-A", used for the toolbar and the window. */
    public static StringBinding title(MainViewModel model) {
        return Bindings.createStringBinding(() -> {
            MachineRow machine = model.machines().selectedProperty().get();
            return "PulseMonitor \u2014 " + (machine == null ? "no machine" : machine.machineId());
        }, model.machines().selectedProperty());
    }

    private void showAlert(Message message) {
        switch (message) {
            case AlertRaised a -> toasts.show(Kind.WARNING, a.ruleName() + " on " + a.machineId(),
                    "Value: " + Formatters.metric(a.metric(), a.value()));
            case AlertResolved a -> toasts.show(Kind.GOOD, a.ruleName() + " on " + a.machineId(), "Back to normal.");
            default -> { }
        }
    }

    private StringBinding bannerText() {
        ObservableValue<Boolean> offline = model.machines().selectedProperty()
                .flatMap(MachineRow::infoProperty).map(info -> !info.online()).orElse(false);
        ObservableValue<ConnectionState> state = model.connectionService().connectionStateProperty();
        return Bindings.createStringBinding(() -> switch (state.getValue()) {
            case CONNECTING -> "Connecting to " + model.connection().address() + "\u2026";
            case RECONNECTING -> "Disconnected \u2013 reconnecting\u2026";
            case REFUSED -> "The server refused the sign-in. Check auth.token and start the client again.";
            case CONNECTED -> offline.getValue() ? "This machine is offline. You see its last data." : "";
        }, state, offline);
    }

    private ObservableValue<Boolean> whenTab(java.util.function.Predicate<MainTab> test) {
        return model.tabProperty().map(test::test);
    }

    /** Hidden nodes also give up their space. */
    private static void showOnly(Node node, ObservableValue<Boolean> condition) {
        node.visibleProperty().bind(condition);
        node.managedProperty().bind(condition);
    }

    @FXML
    private void onQuit() {
        dialogs.askToQuit();
    }

    @FXML
    private void onInfo() {
        dialogs.showInfo();
    }

    @FXML
    private void onRefresh() {
        model.refresh();
    }

    @FXML
    private void onLight() {
        context.themes().switchTo(Theme.LIGHT, root.getScene());
    }

    @FXML
    private void onDark() {
        context.themes().switchTo(Theme.DARK, root.getScene());
    }

    @FXML
    private void onSearch() {
        searchField.requestFocus();
    }
}
