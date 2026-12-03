package com.pulsemonitor.client.viewmodel;

import com.pulsemonitor.common.dto.MachineInfo;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** The machines in the sidebar and which one is selected. */
public final class MachineListViewModel {

    private final ObservableList<MachineRow> machines = FXCollections.observableArrayList();
    private final ObjectProperty<MachineRow> selected = new SimpleObjectProperty<>();

    public ObservableList<MachineRow> machines() {
        return machines;
    }

    public ObjectProperty<MachineRow> selectedProperty() {
        return selected;
    }

    /** The list from the server is complete and sorted. Known rows are updated in place to keep the selection. */
    public void update(List<MachineInfo> infos) {
        Map<String, MachineRow> known = machines.stream()
                .collect(Collectors.toMap(MachineRow::machineId, Function.identity()));
        for (int i = 0; i < infos.size(); i++) {
            MachineInfo info = infos.get(i);
            MachineRow row = known.get(info.machineId());
            if (row == null) {
                machines.add(Math.min(i, machines.size()), new MachineRow(info));
            } else {
                row.update(info);
            }
        }
        if (selected.get() == null) {
            machines.stream().filter(row -> row.info().online()).findFirst()
                    .or(() -> machines.stream().findFirst()).ifPresent(selected::set);
        }
    }
}
