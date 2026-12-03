package com.pulsemonitor.agent.collect;

import com.pulsemonitor.common.dto.ProcessInfo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads how much memory holds cached files. OSHI does not offer this number. */
// Pattern: Strategy - every operating system needs another way; the adapter only knows this interface.
@FunctionalInterface
interface CachedMemoryProbe {

    long cachedBytes() throws IOException;

    static CachedMemoryProbe forThisSystem() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("mac")) {
            return () -> parseVmStat(SystemCommand.run("/usr/bin/vm_stat"));
        }
        if (os.contains("linux")) {
            return () -> parseMemInfo(Files.readAllLines(Path.of("/proc/meminfo")));
        }
        return () -> ProcessInfo.UNKNOWN;
    }

    /** macOS: number of file-backed pages times the page size. */
    static long parseVmStat(List<String> lines) {
        long pageSize = firstNumber(lines, Pattern.compile("page size of (\\d+) bytes"));
        long pages = firstNumber(lines, Pattern.compile("File-backed pages:\\s+(\\d+)"));
        return pageSize < 0 || pages < 0 ? ProcessInfo.UNKNOWN : pageSize * pages;
    }

    /** Linux: the "Cached" line, in KB. */
    static long parseMemInfo(List<String> lines) {
        long kiloBytes = firstNumber(lines, Pattern.compile("^Cached:\\s+(\\d+) kB"));
        return kiloBytes < 0 ? ProcessInfo.UNKNOWN : kiloBytes * 1024;
    }

    private static long firstNumber(List<String> lines, Pattern pattern) {
        for (String line : lines) {
            Matcher matcher = pattern.matcher(line);
            if (matcher.find()) {
                return Long.parseLong(matcher.group(1));
            }
        }
        return ProcessInfo.UNKNOWN;
    }
}
