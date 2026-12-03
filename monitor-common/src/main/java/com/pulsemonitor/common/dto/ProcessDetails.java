package com.pulsemonitor.common.dto;

/** Everything shown in the process info dialog. Loaded only when the dialog opens. */
public record ProcessDetails(
        int pid,
        int parentPid,
        String name,
        String user,
        String path,
        String commandLine,
        long startTime,
        int threads,
        long memoryBytes,
        String state) {
}
