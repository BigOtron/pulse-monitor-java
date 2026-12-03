package com.pulsemonitor.agent.collect;

import com.pulsemonitor.common.dto.CpuStats;
import com.pulsemonitor.common.dto.DiskStats;
import com.pulsemonitor.common.dto.InterfaceStats;
import com.pulsemonitor.common.dto.MemoryStats;
import com.pulsemonitor.common.dto.NetworkStats;
import com.pulsemonitor.common.dto.ProcessDetails;
import com.pulsemonitor.common.dto.ProcessInfo;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.CentralProcessor.TickType;
import oshi.hardware.GlobalMemory;
import oshi.hardware.HWDiskStore;
import oshi.hardware.HardwareAbstractionLayer;
import oshi.hardware.NetworkIF;
import oshi.software.os.OSProcess;
import oshi.software.os.OperatingSystem;

/**
 * Turns the objects of the OSHI library into our own data classes.
 *
 * <p>Many numbers are counters that only grow (bytes read since start-up). To get "per second", the adapter
 * remembers the last counters and divides the difference by the time that passed.
 *
 * <p>Not thread-safe on purpose: only the sampling thread calls {@link #sample}.
 */
// Pattern: Adapter - no other class knows OSHI. If the library changes, only this file changes.
public final class OshiMetricsAdapter implements MetricsSource {

    private static final Logger log = LoggerFactory.getLogger(OshiMetricsAdapter.class);

    /** Look for new disks and network interfaces, and read cached memory, only every few samples. */
    private static final int RELIST_EVERY = 60;
    private static final int CACHED_MEMORY_EVERY = 5;

    /** Measured on macOS. Other systems may count in smaller units, so their counters move faster. That is fine. */
    private static final int TICKS_PER_SECOND_AND_CORE = 100;

    private final HardwareAbstractionLayer hardware;
    private final OperatingSystem system;
    private final CentralProcessor processor;
    private final CachedMemoryProbe cachedMemoryProbe = CachedMemoryProbe.forThisSystem();
    private final HiddenProcessProbe hiddenProcessProbe = HiddenProcessProbe.forThisSystem();

    private long[] lastTicks;
    private long lastTicksNanos = System.nanoTime();
    private double[] lastLoad = {0, 0, 100};
    private Map<Integer, OSProcess> lastProcesses = Map.of();
    private final Map<String, long[]> lastDisk = new HashMap<>();
    private final Map<String, long[]> lastNetwork = new HashMap<>();
    private List<HWDiskStore> disks = List.of();
    private List<NetworkIF> interfaces = List.of();
    private long cachedBytes = ProcessInfo.UNKNOWN;
    private long lastNanos;
    private int sampleNumber;

    public OshiMetricsAdapter() {
        SystemInfo info = new SystemInfo();
        this.hardware = info.getHardware();
        this.system = info.getOperatingSystem();
        this.processor = hardware.getProcessor();
        this.lastTicks = processor.getSystemCpuLoadTicks();
    }

    @Override
    public MachineFacts describeMachine() {
        return new MachineFacts(
                system.getNetworkParams().getHostName(),
                system.toString(),
                processor.getProcessorIdentifier().getName().trim(),
                hardware.getMemory().getTotal());
    }

    @Override
    public MetricsSnapshot sample(String machineId) {
        long now = System.nanoTime();
        double seconds = lastNanos == 0 ? 0 : (now - lastNanos) / 1_000_000_000.0;
        lastNanos = now;
        if (sampleNumber % RELIST_EVERY == 0) {
            disks = hardware.getDiskStores();
            interfaces = hardware.getNetworkIFs();
        }

        List<ProcessInfo> processes = readProcesses();
        MetricsSnapshot snapshot = MetricsSnapshot.builder(machineId)
                .timestamp(Instant.now())
                .cpu(readCpu(processes))
                .memory(readMemory())
                .disk(readDisk(seconds))
                .network(readNetwork(seconds))
                .processes(processes)
                .build();
        sampleNumber++;
        return snapshot;
    }

    @Override
    public Optional<ProcessDetails> findProcess(int pid) {
        OSProcess p = system.getProcess(pid);
        if (p != null) {
            return Optional.of(new ProcessDetails(pid, p.getParentProcessID(), p.getName(), p.getUser(), p.getPath(),
                    p.getCommandLine(), p.getStartTime(), p.getThreadCount(), p.getResidentMemory(),
                    p.getState().toString()));
        }
        return hiddenProcessProbe.find(pid).map(h -> new ProcessDetails(pid, h.parentPid(), h.info().name(),
                h.info().user(), h.path(), "", h.info().startTime(), h.info().threads(), h.info().memoryBytes(), ""));
    }

    private CpuStats readCpu(List<ProcessInfo> processes) {
        long now = System.nanoTime();
        int cores = processor.getLogicalProcessorCount();
        double seconds = (now - lastTicksNanos) / 1_000_000_000.0;
        long[] ticks = processor.getSystemCpuLoadTicks();
        // Too little movement: keep the last load and the old counters. The next sample then covers the longer time.
        if (countersMoved(lastTicks, ticks, seconds * cores * TICKS_PER_SECOND_AND_CORE)) {
            lastLoad = load(lastTicks, ticks);
            lastTicks = ticks;
            lastTicksNanos = now;
        }
        int threads = processes.stream().mapToInt(ProcessInfo::threads).filter(n -> n > 0).sum();
        return new CpuStats(lastLoad[0], lastLoad[1], lastLoad[2], cores, processes.size(), threads);
    }

    /**
     * On macOS, the CPU counters sometimes hardly move between two reads. Calculating with that would show 0 % or
     * 100 %. Less than half of the expected movement is not usable.
     */
    static boolean countersMoved(long[] before, long[] now, double expected) {
        long moved = 0;
        for (int i = 0; i < now.length; i++) {
            moved += Math.max(0, now[i] - before[i]);
        }
        return moved > 0 && moved >= expected / 2;
    }

    /** User, system and idle in percent, from two reads of the counters. */
    static double[] load(long[] before, long[] now) {
        long[] diff = new long[now.length];
        long total = 0;
        for (int i = 0; i < now.length; i++) {
            diff[i] = Math.max(0, now[i] - before[i]);
            total += diff[i];
        }
        long user = diff[TickType.USER.getIndex()] + diff[TickType.NICE.getIndex()];
        long idle = diff[TickType.IDLE.getIndex()] + diff[TickType.IOWAIT.getIndex()];
        double userPercent = 100.0 * user / total;
        double idlePercent = 100.0 * idle / total;
        return new double[] {userPercent, Math.max(0, 100.0 - userPercent - idlePercent), idlePercent};
    }

    private MemoryStats readMemory() {
        if (sampleNumber % CACHED_MEMORY_EVERY == 0) {
            try {
                cachedBytes = cachedMemoryProbe.cachedBytes();
            } catch (IOException e) {
                log.debug("Cannot read cached memory", e);
                cachedBytes = ProcessInfo.UNKNOWN;
            }
        }
        GlobalMemory memory = hardware.getMemory();
        return new MemoryStats(memory.getTotal(), memory.getTotal() - memory.getAvailable(), cachedBytes,
                memory.getVirtualMemory().getSwapUsed(), memory.getVirtualMemory().getSwapTotal());
    }

    private DiskStats readDisk(double seconds) {
        double[] rate = new double[4];
        long totalRead = 0;
        long totalWritten = 0;
        for (HWDiskStore disk : disks) {
            disk.updateAttributes();
            long[] counters = {disk.getReadBytes(), disk.getWriteBytes(), disk.getReads(), disk.getWrites()};
            addRates(rate, lastDisk.put(disk.getName(), counters), counters, seconds);
            totalRead += counters[0];
            totalWritten += counters[1];
        }
        return new DiskStats(rate[0], rate[1], rate[2], rate[3], totalRead, totalWritten);
    }

    private NetworkStats readNetwork(double seconds) {
        double[] sum = new double[4];
        long totalIn = 0;
        long totalOut = 0;
        List<InterfaceStats> rows = new ArrayList<>();
        for (NetworkIF net : interfaces) {
            net.updateAttributes();
            long[] counters = {net.getBytesRecv(), net.getBytesSent(), net.getPacketsRecv(), net.getPacketsSent()};
            double[] rate = new double[4];
            addRates(rate, lastNetwork.put(net.getName(), counters), counters, seconds);
            for (int i = 0; i < sum.length; i++) {
                sum[i] += rate[i];
            }
            totalIn += counters[0];
            totalOut += counters[1];
            rows.add(new InterfaceStats(net.getName(), net.getDisplayName(), rate[0], rate[1],
                    counters[0], counters[1]));
        }
        return new NetworkStats(sum[0], sum[1], sum[2], sum[3], totalIn, totalOut, rows);
    }

    /** Adds "difference per second" of each counter. A device seen for the first time adds nothing. */
    static void addRates(double[] rates, long[] before, long[] now, double seconds) {
        if (before == null || seconds <= 0) {
            return;
        }
        for (int i = 0; i < rates.length; i++) {
            rates[i] += Math.max(0, now[i] - before[i]) / seconds;
        }
    }

    private List<ProcessInfo> readProcesses() {
        List<OSProcess> found = system.getProcesses(null, null, 0);
        Map<Integer, OSProcess> current = new HashMap<>(found.size() * 2);
        List<ProcessInfo> result = new ArrayList<>(found.size() + 300);
        for (OSProcess p : found) {
            current.put(p.getProcessID(), p);
            // 100 % = one full CPU core, like in Activity Monitor. A busy process can exceed 100 %.
            double cpu = 100.0 * p.getProcessCpuLoadBetweenTicks(lastProcesses.get(p.getProcessID()));
            result.add(new ProcessInfo(p.getProcessID(), p.getName(), p.getUser(), Math.max(0, cpu),
                    p.getKernelTime() + p.getUserTime(), p.getThreadCount(), p.getResidentMemory(),
                    p.getBytesRead(), p.getBytesWritten(), p.getStartTime()));
        }
        lastProcesses = current;
        addHiddenProcesses(result, current.keySet());
        return result;
    }

    private void addHiddenProcesses(List<ProcessInfo> result, Set<Integer> known) {
        try {
            Set<Integer> seen = new HashSet<>(known);
            for (ProcessInfo p : hiddenProcessProbe.allProcesses()) {
                // A process owned by this user that OSHI misses has just ended or is the "ps" command itself.
                boolean ownProcess = p.user().equals(System.getProperty("user.name"));
                if (!ownProcess && seen.add(p.pid())) {
                    result.add(p);
                }
            }
        } catch (IOException e) {
            log.debug("Cannot list processes of other users", e);
        }
    }
}
