package com.pulsemonitor.client.viewmodel;

/** The tabs in the toolbar. */
public enum MainTab {
    CPU("CPU"),
    MEMORY("Memory"),
    DISK("Disk"),
    NETWORK("Network"),
    HISTORY("History"),
    ALERTS("Alerts");

    private final String title;

    MainTab(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }

    /** True if this tab has a panel with a live graph at the bottom. */
    public boolean isLive() {
        return showsProcesses() || this == NETWORK;
    }

    /** True if this tab shows the process table. */
    public boolean showsProcesses() {
        return this == CPU || this == MEMORY || this == DISK;
    }
}
