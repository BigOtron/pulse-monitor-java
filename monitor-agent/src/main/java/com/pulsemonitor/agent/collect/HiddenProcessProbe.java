package com.pulsemonitor.agent.collect;

import com.pulsemonitor.common.dto.ProcessInfo;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

/** Finds processes of other users that OSHI does not show. */
// Pattern: Strategy - only macOS hides them, so other systems use an implementation that finds nothing.
interface HiddenProcessProbe {

    /** Lists all processes of the computer. The caller keeps only the ones that are missing. */
    List<ProcessInfo> allProcesses() throws IOException;

    /** Looks up one process in the list read last. */
    Optional<HiddenProcess> find(int pid);

    /** What is known about one hidden process. */
    record HiddenProcess(int parentPid, String path, ProcessInfo info) {
    }

    static HiddenProcessProbe forThisSystem() {
        boolean mac = System.getProperty("os.name", "").toLowerCase().contains("mac");
        return mac ? new MacHiddenProcessProbe() : new HiddenProcessProbe() {
            @Override
            public List<ProcessInfo> allProcesses() {
                return List.of();
            }

            @Override
            public Optional<HiddenProcess> find(int pid) {
                return Optional.empty();
            }
        };
    }
}
