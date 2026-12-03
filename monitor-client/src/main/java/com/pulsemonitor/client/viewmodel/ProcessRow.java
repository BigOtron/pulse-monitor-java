package com.pulsemonitor.client.viewmodel;

import com.pulsemonitor.common.dto.ProcessInfo;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.LongProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleLongProperty;

/** One row of the process table. It stays the same object while the process lives; only its numbers change. */
public final class ProcessRow {

    /** Identifies a process. The PID alone is not enough, because the system reuses PIDs. */
    public record Key(int pid, long startTime) {
    }

    private final Key key;
    private final String name;
    private final String user;
    private final DoubleProperty cpu = new SimpleDoubleProperty();
    private final LongProperty cpuTime = new SimpleLongProperty();
    private final LongProperty threads = new SimpleLongProperty();
    private final LongProperty memory = new SimpleLongProperty();
    private final LongProperty bytesRead = new SimpleLongProperty();
    private final LongProperty bytesWritten = new SimpleLongProperty();

    public ProcessRow(ProcessInfo info) {
        this.key = keyOf(info);
        this.name = info.name() == null ? "" : info.name();
        this.user = info.user() == null ? "" : info.user();
        update(info);
    }

    public static Key keyOf(ProcessInfo info) {
        return new Key(info.pid(), info.startTime());
    }

    // Pattern: Observer - the table cells listen to these properties and repaint themselves.
    public void update(ProcessInfo info) {
        cpu.set(info.cpuPercent());
        cpuTime.set(info.cpuTimeMs());
        threads.set(info.threads());
        memory.set(info.memoryBytes());
        bytesRead.set(info.bytesRead());
        bytesWritten.set(info.bytesWritten());
    }

    public Key key() {
        return key;
    }

    public int pid() {
        return key.pid();
    }

    public String name() {
        return name;
    }

    public String user() {
        return user;
    }

    public DoubleProperty cpuProperty() {
        return cpu;
    }

    public LongProperty cpuTimeProperty() {
        return cpuTime;
    }

    public LongProperty threadsProperty() {
        return threads;
    }

    public LongProperty memoryProperty() {
        return memory;
    }

    public LongProperty bytesReadProperty() {
        return bytesRead;
    }

    public LongProperty bytesWrittenProperty() {
        return bytesWritten;
    }
}
