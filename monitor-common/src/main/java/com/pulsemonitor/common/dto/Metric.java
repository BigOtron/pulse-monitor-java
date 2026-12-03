package com.pulsemonitor.common.dto;

/** Every value that can be shown in a history graph or used in an alert rule. */
public enum Metric {
    CPU_TOTAL("CPU total", Unit.PERCENT),
    CPU_USER("CPU user", Unit.PERCENT),
    CPU_SYSTEM("CPU system", Unit.PERCENT),
    MEMORY_PERCENT("Memory used (%)", Unit.PERCENT),
    MEMORY_USED("Memory used", Unit.BYTES),
    SWAP_USED("Swap used", Unit.BYTES),
    DISK_READ("Disk read", Unit.BYTES_PER_SECOND),
    DISK_WRITE("Disk write", Unit.BYTES_PER_SECOND),
    NETWORK_IN("Network received", Unit.BYTES_PER_SECOND),
    NETWORK_OUT("Network sent", Unit.BYTES_PER_SECOND),
    PROCESS_COUNT("Processes", Unit.COUNT),
    THREAD_COUNT("Threads", Unit.COUNT);

    /** Tells the client how to print the number. */
    public enum Unit { PERCENT, BYTES, BYTES_PER_SECOND, COUNT }

    private final String displayName;
    private final Unit unit;

    Metric(String displayName, Unit unit) {
        this.displayName = displayName;
        this.unit = unit;
    }

    public String displayName() {
        return displayName;
    }

    public Unit unit() {
        return unit;
    }
}
