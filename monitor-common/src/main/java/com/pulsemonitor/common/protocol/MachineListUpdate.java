package com.pulsemonitor.common.protocol;

import com.pulsemonitor.common.dto.MachineInfo;
import java.util.List;
import java.util.Objects;

/** The full list of known machines, for the sidebar. */
public record MachineListUpdate(List<MachineInfo> machines) implements Message {

    public MachineListUpdate {
        machines = List.copyOf(Objects.requireNonNull(machines, "machines"));
    }
}
