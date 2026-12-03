package com.pulsemonitor.client.strategy;

import com.pulsemonitor.client.viewmodel.ProcessRow;
import java.util.Comparator;

/** The ways to sort the process table. */
// Pattern: Strategy - each column header selects one of these. The table code has no "if column == ..." chain.
public enum ProcessSortStrategy {
    BY_NAME(Comparator.comparing(ProcessRow::name, String.CASE_INSENSITIVE_ORDER)),
    BY_USER(Comparator.comparing(ProcessRow::user, String.CASE_INSENSITIVE_ORDER)),
    BY_PID(Comparator.comparingInt(ProcessRow::pid)),
    BY_CPU(Comparator.comparingDouble(row -> row.cpuProperty().get())),
    BY_CPU_TIME(Comparator.comparingLong(row -> row.cpuTimeProperty().get())),
    BY_THREADS(Comparator.comparingLong(row -> row.threadsProperty().get())),
    BY_MEMORY(Comparator.comparingLong(row -> row.memoryProperty().get())),
    BY_BYTES_READ(Comparator.comparingLong(row -> row.bytesReadProperty().get())),
    BY_BYTES_WRITTEN(Comparator.comparingLong(row -> row.bytesWrittenProperty().get()));

    private final Comparator<ProcessRow> ascending;

    ProcessSortStrategy(Comparator<ProcessRow> ascending) {
        this.ascending = ascending;
    }

    /** Equal rows are sorted by PID, so they do not jump around at every update. */
    public Comparator<ProcessRow> comparator(boolean descending) {
        Comparator<ProcessRow> main = descending ? ascending.reversed() : ascending;
        return main.thenComparingInt(ProcessRow::pid);
    }
}
