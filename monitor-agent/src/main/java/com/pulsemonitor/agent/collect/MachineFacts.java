package com.pulsemonitor.agent.collect;

/** Facts about this computer that do not change while the agent runs. */
public record MachineFacts(String hostname, String os, String cpuModel, long totalMemory) {
}
