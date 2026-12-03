package com.pulsemonitor.common.protocol;

import java.util.Objects;

/** The client no longer wants live data of one machine. */
public record Unsubscribe(String machineId) implements Message {

    public Unsubscribe {
        Objects.requireNonNull(machineId, "machineId");
    }
}
