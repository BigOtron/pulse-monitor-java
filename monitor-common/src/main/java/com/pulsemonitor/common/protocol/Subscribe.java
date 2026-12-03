package com.pulsemonitor.common.protocol;

import java.util.Objects;

/** The client wants live data of one machine. */
public record Subscribe(String machineId) implements Message {

    public Subscribe {
        Objects.requireNonNull(machineId, "machineId");
    }
}
