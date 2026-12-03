package com.pulsemonitor.client.strategy;

import com.pulsemonitor.client.viewmodel.ProcessRow;
import java.util.Locale;
import java.util.function.Predicate;

/** Decides which processes the table shows. */
// Pattern: Strategy - the table only knows "a filter". Typing in the search field swaps the filter.
@FunctionalInterface
public interface ProcessFilter extends Predicate<ProcessRow> {

    ProcessFilter SHOW_ALL = row -> true;

    /** Keeps processes whose name, user or PID contains the text. Upper and lower case do not matter. */
    static ProcessFilter containing(String text) {
        if (text == null || text.isBlank()) {
            return SHOW_ALL;
        }
        String wanted = text.trim().toLowerCase(Locale.ROOT);
        return row -> row.name().toLowerCase(Locale.ROOT).contains(wanted)
                || row.user().toLowerCase(Locale.ROOT).contains(wanted)
                || Integer.toString(row.pid()).contains(wanted);
    }
}
