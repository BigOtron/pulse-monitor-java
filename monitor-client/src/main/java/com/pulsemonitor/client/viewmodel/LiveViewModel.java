package com.pulsemonitor.client.viewmodel;

import com.pulsemonitor.common.dto.DiskStats;
import com.pulsemonitor.common.dto.InterfaceStats;
import com.pulsemonitor.common.dto.MemoryStats;
import com.pulsemonitor.common.dto.NetworkStats;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.common.util.Formatters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** The texts and graphs of the four bottom panels (CPU, Memory, Disk, Network). */
public final class LiveViewModel {

    /** Every number that is shown as text in a bottom panel. */
    public enum Text {
        CPU_SYSTEM, CPU_USER, CPU_IDLE, THREADS, PROCESSES,
        MEMORY_TOTAL, MEMORY_USED, MEMORY_CACHED, SWAP_USED, MEMORY_PERCENT,
        DISK_READS, DISK_WRITES, DISK_READ_RATE, DISK_WRITE_RATE, DISK_READ_TOTAL, DISK_WRITTEN_TOTAL,
        PACKETS_IN, PACKETS_OUT, NETWORK_IN_RATE, NETWORK_OUT_RATE, NETWORK_IN_TOTAL, NETWORK_OUT_TOTAL
    }

    private final Map<Text, ReadOnlyStringWrapper> texts = new EnumMap<>(Text.class);
    private final GraphModel cpu = new GraphModel(2);
    private final GraphModel memory = new GraphModel(1);
    private final GraphModel disk = new GraphModel(2);
    private final GraphModel network = new GraphModel(2);
    private final ObservableList<InterfaceStats> interfaces = FXCollections.observableArrayList();

    public LiveViewModel() {
        for (Text text : Text.values()) {
            texts.put(text, new ReadOnlyStringWrapper(Formatters.UNKNOWN_TEXT));
        }
    }

    public void update(MetricsSnapshot s) {
        set(Text.CPU_SYSTEM, Formatters.percent(s.cpu().systemPercent()) + " %");
        set(Text.CPU_USER, Formatters.percent(s.cpu().userPercent()) + " %");
        set(Text.CPU_IDLE, Formatters.percent(s.cpu().idlePercent()) + " %");
        set(Text.THREADS, Formatters.count(s.cpu().threadCount()));
        set(Text.PROCESSES, Formatters.count(s.cpu().processCount()));
        // The first line is system + user and the second line only system. Drawn over each other, they look stacked.
        cpu.push(s.cpu().totalPercent(), s.cpu().systemPercent());
        updateMemory(s.memory());
        updateDisk(s.disk());
        updateNetwork(s.network());
    }

    private void updateMemory(MemoryStats m) {
        set(Text.MEMORY_TOTAL, Formatters.bytes(m.totalBytes()));
        set(Text.MEMORY_USED, Formatters.bytes(m.usedBytes()));
        set(Text.MEMORY_CACHED, Formatters.bytes(m.cachedBytes()));
        set(Text.SWAP_USED, Formatters.bytes(m.swapUsedBytes()));
        set(Text.MEMORY_PERCENT, Formatters.percent(m.usedPercent()) + " %");
        memory.push(m.usedPercent());
    }

    private void updateDisk(DiskStats d) {
        set(Text.DISK_READS, Formatters.count(Math.round(d.readsPerSec())));
        set(Text.DISK_WRITES, Formatters.count(Math.round(d.writesPerSec())));
        set(Text.DISK_READ_RATE, Formatters.bytesPerSecond(d.readBytesPerSec()));
        set(Text.DISK_WRITE_RATE, Formatters.bytesPerSecond(d.writeBytesPerSec()));
        set(Text.DISK_READ_TOTAL, Formatters.bytes(d.totalReadBytes()));
        set(Text.DISK_WRITTEN_TOTAL, Formatters.bytes(d.totalWrittenBytes()));
        disk.push(d.readBytesPerSec(), d.writeBytesPerSec());
    }

    private void updateNetwork(NetworkStats n) {
        set(Text.PACKETS_IN, Formatters.count(Math.round(n.packetsInPerSec())));
        set(Text.PACKETS_OUT, Formatters.count(Math.round(n.packetsOutPerSec())));
        set(Text.NETWORK_IN_RATE, Formatters.bytesPerSecond(n.receivedPerSec()));
        set(Text.NETWORK_OUT_RATE, Formatters.bytesPerSecond(n.sentPerSec()));
        set(Text.NETWORK_IN_TOTAL, Formatters.bytes(n.totalReceived()));
        set(Text.NETWORK_OUT_TOTAL, Formatters.bytes(n.totalSent()));
        network.push(n.receivedPerSec(), n.sentPerSec());
        updateInterfaces(n.interfaces());
    }

    /** Replaces rows one by one, so the selection stays where it is. */
    private void updateInterfaces(List<InterfaceStats> newest) {
        Map<String, InterfaceStats> byName = new java.util.LinkedHashMap<>();
        newest.forEach(i -> byName.put(i.name(), i));
        List<InterfaceStats> gone = new ArrayList<>();
        for (int i = 0; i < interfaces.size(); i++) {
            InterfaceStats fresh = byName.remove(interfaces.get(i).name());
            if (fresh == null) {
                gone.add(interfaces.get(i));
            } else {
                interfaces.set(i, fresh);
            }
        }
        interfaces.removeAll(gone);
        interfaces.addAll(byName.values());
    }

    /** Forgets everything, because another machine was selected. */
    public void clear() {
        texts.values().forEach(text -> text.set(Formatters.UNKNOWN_TEXT));
        List.of(cpu, memory, disk, network).forEach(GraphModel::clear);
        interfaces.clear();
    }

    private void set(Text text, String value) {
        texts.get(text).set(value);
    }

    public ReadOnlyStringProperty text(Text text) {
        return texts.get(text).getReadOnlyProperty();
    }

    public GraphModel cpu() {
        return cpu;
    }

    public GraphModel memory() {
        return memory;
    }

    public GraphModel disk() {
        return disk;
    }

    public GraphModel network() {
        return network;
    }

    public ObservableList<InterfaceStats> interfaces() {
        return interfaces;
    }
}
