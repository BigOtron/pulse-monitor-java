package com.pulsemonitor.agent.collect;

import com.pulsemonitor.common.dto.ProcessInfo;
import java.io.IOException;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Reads the process list from the system command {@code ps}, which may see the processes of every user. */
final class MacHiddenProcessProbe implements HiddenProcessProbe {

    private static final String[] PS = {"/bin/ps", "-axo", "pid=,ppid=,user=,rss=,time=,lstart=,comm="};
    private static final DateTimeFormatter START_FORMAT =
            DateTimeFormatter.ofPattern("EEE MMM d HH:mm:ss yyyy", Locale.ENGLISH);

    // volatile + immutable map: the sampling thread replaces it, the command threads only read it.
    private volatile Map<Integer, HiddenProcess> last = Map.of();
    private long lastNanos;

    @Override
    public List<ProcessInfo> allProcesses() throws IOException {
        List<String> lines = SystemCommand.run(PS);
        long now = System.nanoTime();
        double elapsedMs = lastNanos == 0 ? 0 : (now - lastNanos) / 1_000_000.0;
        Map<Integer, HiddenProcess> current = new HashMap<>();
        for (String line : lines) {
            parse(line).ifPresent(p -> current.put(p.info().pid(), withCpu(p, last, elapsedMs)));
        }
        last = Map.copyOf(current);
        lastNanos = now;
        return current.values().stream().map(HiddenProcess::info).toList();
    }

    @Override
    public Optional<HiddenProcess> find(int pid) {
        return Optional.ofNullable(last.get(pid));
    }

    /** Parses one line: pid, parent pid, user, memory in KB, CPU time, start time (5 words), path. */
    static Optional<HiddenProcess> parse(String line) {
        String[] f = line.trim().split("\\s+", 11);
        if (f.length < 11) {
            return Optional.empty();
        }
        try {
            int pid = Integer.parseInt(f[0]);
            String startText = String.join(" ", f[5], f[6], f[7], f[8], f[9]);
            long start = LocalDateTime.parse(startText, START_FORMAT)
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            String path = f[10];
            String name = path.substring(path.lastIndexOf('/') + 1);
            ProcessInfo info = new ProcessInfo(pid, name, f[2], 0, parseCpuTime(f[4]),
                    (int) ProcessInfo.UNKNOWN, Long.parseLong(f[3]) * 1024,
                    ProcessInfo.UNKNOWN, ProcessInfo.UNKNOWN, start);
            return Optional.of(new HiddenProcess(Integer.parseInt(f[1]), path, info));
        } catch (NumberFormatException | DateTimeException e) {
            return Optional.empty(); // one strange line must not hide all the others
        }
    }

    /** "12:34.56" (minutes:seconds) or "1:02:03" (hours:minutes:seconds) in milliseconds. */
    static long parseCpuTime(String text) {
        double seconds = 0;
        for (String part : text.split(":")) {
            seconds = seconds * 60 + Double.parseDouble(part);
        }
        return Math.round(seconds * 1000);
    }

    /** CPU load = CPU time used since the last look, divided by the time that passed. */
    private static HiddenProcess withCpu(HiddenProcess now, Map<Integer, HiddenProcess> before, double elapsedMs) {
        HiddenProcess old = before.get(now.info().pid());
        ProcessInfo p = now.info();
        if (old == null || elapsedMs <= 0 || old.info().startTime() != p.startTime()) {
            return now;
        }
        double cpu = Math.max(0, 100.0 * (p.cpuTimeMs() - old.info().cpuTimeMs()) / elapsedMs);
        return new HiddenProcess(now.parentPid(), now.path(), new ProcessInfo(p.pid(), p.name(), p.user(), cpu,
                p.cpuTimeMs(), p.threads(), p.memoryBytes(), p.bytesRead(), p.bytesWritten(), p.startTime()));
    }
}
