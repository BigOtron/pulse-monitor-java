package com.pulsemonitor.client.viewmodel;

import com.pulsemonitor.common.dto.MachineInfo;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;

/** One machine in the sidebar. */
public final class MachineRow {

    private final String machineId;
    private final ReadOnlyObjectWrapper<MachineInfo> info = new ReadOnlyObjectWrapper<>();

    MachineRow(MachineInfo info) {
        this.machineId = info.machineId();
        this.info.set(info);
    }

    void update(MachineInfo newInfo) {
        info.set(newInfo);
    }

    public String machineId() {
        return machineId;
    }

    public MachineInfo info() {
        return info.get();
    }

    public ReadOnlyObjectProperty<MachineInfo> infoProperty() {
        return info.getReadOnlyProperty();
    }
}
