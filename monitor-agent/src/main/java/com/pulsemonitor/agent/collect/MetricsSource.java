package com.pulsemonitor.agent.collect;

import com.pulsemonitor.common.dto.ProcessDetails;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import java.util.Optional;

/** Where the agent gets its numbers from. Hides the library that is used. */
public interface MetricsSource {

    MachineFacts describeMachine();

    /** Measures everything once. Always call this from the same thread. */
    MetricsSnapshot sample(String machineId);

    /** Looks up one process. May be called from any thread. */
    Optional<ProcessDetails> findProcess(int pid);
}
