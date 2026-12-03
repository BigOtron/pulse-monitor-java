package com.pulsemonitor.client.controller;

import com.pulsemonitor.client.strategy.ProcessSortStrategy;
import com.pulsemonitor.client.viewmodel.MainTab;
import com.pulsemonitor.client.viewmodel.ProcessRow;
import com.pulsemonitor.common.util.Formatters;
import java.util.List;
import java.util.function.Function;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableValue;

/** All columns of the process table: title, width, how to print the value and how to sort. */
enum ProcessColumn {
    NAME("Process Name", 260, false, ProcessSortStrategy.BY_NAME, row -> constant(row.name())),
    CPU("% CPU", 80, true, ProcessSortStrategy.BY_CPU, row -> row.cpuProperty()
            .map(value -> Formatters.percent(value.doubleValue()))),
    CPU_TIME("CPU Time", 100, true, ProcessSortStrategy.BY_CPU_TIME, row -> row.cpuTimeProperty()
            .map(value -> Formatters.duration(value.longValue()))),
    THREADS("Threads", 80, true, ProcessSortStrategy.BY_THREADS, row -> row.threadsProperty()
            .map(value -> Formatters.count(value.longValue()))),
    MEMORY("Memory", 100, true, ProcessSortStrategy.BY_MEMORY, row -> row.memoryProperty()
            .map(value -> Formatters.bytes(value.longValue()))),
    BYTES_WRITTEN("Bytes Written", 120, true, ProcessSortStrategy.BY_BYTES_WRITTEN, row -> row.bytesWrittenProperty()
            .map(value -> Formatters.bytes(value.longValue()))),
    BYTES_READ("Bytes Read", 120, true, ProcessSortStrategy.BY_BYTES_READ, row -> row.bytesReadProperty()
            .map(value -> Formatters.bytes(value.longValue()))),
    PID("PID", 80, true, ProcessSortStrategy.BY_PID, row -> constant(Integer.toString(row.pid()))),
    USER("User", 140, false, ProcessSortStrategy.BY_USER, row -> constant(row.user()));

    final String title;
    final double width;
    final boolean number;
    final ProcessSortStrategy sort;
    final Function<ProcessRow, ObservableValue<String>> text;

    ProcessColumn(String title, double width, boolean number, ProcessSortStrategy sort,
                  Function<ProcessRow, ObservableValue<String>> text) {
        this.title = title;
        this.width = width;
        this.number = number;
        this.sort = sort;
        this.text = text;
    }

    /** The columns of each tab, like in Activity Monitor. */
    static List<ProcessColumn> of(MainTab tab) {
        return switch (tab) {
            case CPU -> List.of(NAME, CPU, CPU_TIME, THREADS, PID, USER);
            case MEMORY -> List.of(NAME, MEMORY, THREADS, PID, USER);
            case DISK -> List.of(NAME, BYTES_WRITTEN, BYTES_READ, PID);
            default -> List.of();
        };
    }

    /** The column that sorts a tab when it is opened. */
    static ProcessColumn defaultSort(MainTab tab) {
        return switch (tab) {
            case MEMORY -> MEMORY;
            case DISK -> BYTES_WRITTEN;
            default -> CPU;
        };
    }

    private static ObservableValue<String> constant(String text) {
        return Bindings.createStringBinding(() -> text);
    }
}
