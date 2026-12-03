package com.pulsemonitor.common.protocol;

import java.util.Objects;

/** First message of an agent: the shared token and what computer it runs on. */
public record AgentHello(
        String token,
        String machineId,
        String name,
        String hostname,
        String os,
        String cpuModel,
        long totalMemory) implements Message {

    public AgentHello {
        Objects.requireNonNull(token, "token");
        Objects.requireNonNull(machineId, "machineId");
    }

    /** Leaves out the token, so it never ends up in a log file. */
    @Override
    public String toString() {
        return "AgentHello[machineId=" + machineId + ", name=" + name + ", hostname=" + hostname + ", os=" + os + ", cpuModel=" + cpuModel + ", totalMemory=" + totalMemory + "]";
    }
}
