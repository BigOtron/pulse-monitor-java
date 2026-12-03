package com.pulsemonitor.client.viewmodel;

import com.pulsemonitor.client.strategy.ProcessFilter;
import com.pulsemonitor.client.strategy.ProcessSortStrategy;
import com.pulsemonitor.common.dto.ProcessInfo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;

/**
 * The process table without any graphics. Rows are updated in place, so the table keeps its scroll position.
 *
 * <p>The list goes through two layers: all rows, then filtered, then sorted.
 */
// Pattern: MVVM - the view model holds the data and the logic; the controller only connects it to the screen.
public final class ProcessTableViewModel {

    private final ObservableList<ProcessRow> all = FXCollections.observableArrayList();
    private final FilteredList<ProcessRow> filtered = new FilteredList<>(all);
    private final SortedList<ProcessRow> sorted = new SortedList<>(filtered);
    private final Map<ProcessRow.Key, ProcessRow> byKey = new HashMap<>();
    private final ObjectProperty<ProcessRow> selected = new SimpleObjectProperty<>();
    private ProcessSortStrategy strategy = ProcessSortStrategy.BY_CPU;
    private boolean descending = true;
    private boolean changing;

    public ProcessTableViewModel() {
        sort();
    }

    /** What the table shows. */
    public SortedList<ProcessRow> rows() {
        return sorted;
    }

    public ObjectProperty<ProcessRow> selectedProperty() {
        return selected;
    }

    /** True while rows are being changed by the program. A selection change at that moment is not from the user. */
    public boolean isChanging() {
        return changing;
    }

    /** Takes over the newest list of processes. */
    public void update(List<ProcessInfo> processes) {
        change(() -> replaceRows(processes));
    }

    private void replaceRows(List<ProcessInfo> processes) {
        Set<ProcessRow.Key> alive = new HashSet<>();
        List<ProcessRow> added = new ArrayList<>();
        for (ProcessInfo info : processes) {
            ProcessRow.Key key = ProcessRow.keyOf(info);
            alive.add(key);
            ProcessRow row = byKey.get(key);
            if (row == null) {
                row = new ProcessRow(info);
                byKey.put(key, row);
                added.add(row);
            } else {
                row.update(info);
            }
        }
        if (byKey.keySet().retainAll(alive)) {
            all.removeIf(row -> !alive.contains(row.key()));
        }
        all.addAll(added);
        sort();
    }

    public void clear() {
        change(() -> {
            all.clear();
            byKey.clear();
        });
    }

    public void setFilter(ProcessFilter filter) {
        change(() -> filtered.setPredicate(filter));
    }

    public void setSort(ProcessSortStrategy newStrategy, boolean newDescending) {
        change(() -> {
            strategy = newStrategy;
            descending = newDescending;
            sort();
        });
    }

    /** Every change of the rows goes through here. A selected process that is not visible any more is deselected. */
    private void change(Runnable action) {
        changing = true;
        try {
            action.run();
        } finally {
            changing = false;
        }
        if (selected.get() != null && !filtered.contains(selected.get())) {
            selected.set(null);
        }
    }

    /** A new comparator object makes the list sort itself again, once. */
    private void sort() {
        sorted.setComparator(strategy.comparator(descending));
    }
}
