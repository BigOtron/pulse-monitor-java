package com.pulsemonitor.common.protocol;

import com.pulsemonitor.common.dto.CpuStats;
import com.pulsemonitor.common.dto.DiskStats;
import com.pulsemonitor.common.dto.MemoryStats;
import com.pulsemonitor.common.dto.NetworkStats;
import com.pulsemonitor.common.dto.ProcessInfo;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Everything measured on one computer at one moment. */
public record MetricsSnapshot(
        String machineId,
        Instant timestamp,
        CpuStats cpu,
        MemoryStats memory,
        DiskStats disk,
        NetworkStats network,
        List<ProcessInfo> processes) implements Message {

    public MetricsSnapshot {
        Objects.requireNonNull(machineId, "machineId");
        Objects.requireNonNull(timestamp, "timestamp");
        Objects.requireNonNull(cpu, "cpu");
        Objects.requireNonNull(memory, "memory");
        Objects.requireNonNull(disk, "disk");
        Objects.requireNonNull(network, "network");
        processes = List.copyOf(Objects.requireNonNull(processes, "processes"));
    }

    /** Copy with another time. The server uses it to stamp snapshots with its own clock. */
    public MetricsSnapshot withTimestamp(Instant newTimestamp) {
        return new MetricsSnapshot(machineId, newTimestamp, cpu, memory, disk, network, processes);
    }

    public static Builder builder(String machineId) {
        return new Builder(machineId);
    }

    /** Collects the parts of a snapshot one by one, then creates it in one step. */
    // Pattern: Builder - a snapshot has seven parts that are measured separately; named steps avoid mixing them up.
    public static final class Builder {

        private final String machineId;
        private Instant timestamp = Instant.now();
        private CpuStats cpu;
        private MemoryStats memory;
        private DiskStats disk;
        private NetworkStats network;
        private List<ProcessInfo> processes = List.of();

        private Builder(String machineId) {
            this.machineId = machineId;
        }

        public Builder timestamp(Instant value) {
            this.timestamp = value;
            return this;
        }

        public Builder cpu(CpuStats value) {
            this.cpu = value;
            return this;
        }

        public Builder memory(MemoryStats value) {
            this.memory = value;
            return this;
        }

        public Builder disk(DiskStats value) {
            this.disk = value;
            return this;
        }

        public Builder network(NetworkStats value) {
            this.network = value;
            return this;
        }

        public Builder processes(List<ProcessInfo> value) {
            this.processes = value;
            return this;
        }

        /** Fails with a clear message if a required part is missing. */
        public MetricsSnapshot build() {
            return new MetricsSnapshot(machineId, timestamp, cpu, memory, disk, network, processes);
        }
    }
}
