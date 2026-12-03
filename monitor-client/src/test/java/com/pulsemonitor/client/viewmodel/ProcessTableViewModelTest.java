package com.pulsemonitor.client.viewmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.pulsemonitor.client.strategy.ProcessFilter;
import com.pulsemonitor.client.strategy.ProcessSortStrategy;
import com.pulsemonitor.common.dto.ProcessInfo;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProcessTableViewModelTest {

    private final ProcessTableViewModel model = new ProcessTableViewModel();

    @Test
    void keepsRowObjectsAndTheSelection() {
        model.update(List.of(process(1, "a", 10), process(2, "b", 20)));
        ProcessRow a = row("a");
        model.selectedProperty().set(a);
        model.update(List.of(process(2, "b", 5), process(1, "a", 90)));
        assertSame(a, row("a"));
        assertEquals(90, a.cpuProperty().get());
        assertSame(a, model.selectedProperty().get());
        assertEquals(List.of("a", "b"), names());
    }

    @Test
    void sortsAgainWhenNumbersChange() {
        model.update(List.of(process(1, "a", 10), process(2, "b", 20), process(3, "c", 30)));
        assertEquals(List.of("c", "b", "a"), names());
        model.update(List.of(process(1, "a", 99), process(2, "b", 20), process(3, "c", 1)));
        assertEquals(List.of("a", "b", "c"), names());
        model.setSort(ProcessSortStrategy.BY_NAME, true);
        assertEquals(List.of("c", "b", "a"), names());
    }

    @Test
    void removesEndedProcessesAndTheirSelection() {
        model.update(List.of(process(1, "a", 1), process(2, "b", 2)));
        model.selectedProperty().set(row("a"));
        model.update(List.of(process(2, "b", 2), process(3, "c", 3)));
        assertEquals(List.of("c", "b"), names());
        assertNull(model.selectedProperty().get());
    }

    @Test
    void aReusedPidIsANewRow() {
        model.update(List.of(new ProcessInfo(1, "a", "me", 0, 0, 1, 1, 0, 0, 1000)));
        ProcessRow old = row("a");
        model.update(List.of(new ProcessInfo(1, "a", "me", 0, 0, 1, 1, 0, 0, 2000)));
        assertNotSame(old, row("a"));
    }

    @Test
    void filtersByNameUserAndPid() {
        model.update(List.of(process(101, "Finder", 1), process(202, "java", 2)));
        for (String text : List.of("FIND", "101", " finder ")) {
            model.setFilter(ProcessFilter.containing(text));
            assertEquals(List.of("Finder"), names(), text);
        }
        model.setFilter(ProcessFilter.containing("me"));
        assertEquals(2, names().size());
        model.setFilter(ProcessFilter.containing(""));
        assertEquals(2, names().size());
    }

    @Test
    void aProcessHiddenByTheSearchIsNotSelectedAnyMore() {
        model.update(List.of(process(1, "a", 1), process(2, "b", 2)));
        model.selectedProperty().set(row("a"));
        model.setFilter(ProcessFilter.containing("a"));
        assertEquals("a", model.selectedProperty().get().name());
        model.setFilter(ProcessFilter.containing("b"));
        assertNull(model.selectedProperty().get());
    }

    @Test
    void equalValuesKeepAFixedOrder() {
        model.update(List.of(process(3, "c", 0), process(1, "a", 0), process(2, "b", 0)));
        assertEquals(List.of("a", "b", "c"), names());
    }

    private ProcessRow row(String name) {
        return model.rows().stream().filter(r -> r.name().equals(name)).findFirst().orElseThrow();
    }

    private List<String> names() {
        return model.rows().stream().map(ProcessRow::name).toList();
    }

    private static ProcessInfo process(int pid, String name, double cpu) {
        return new ProcessInfo(pid, name, "me", cpu, 0, 1, 1, 0, 0, 1000);
    }
}
