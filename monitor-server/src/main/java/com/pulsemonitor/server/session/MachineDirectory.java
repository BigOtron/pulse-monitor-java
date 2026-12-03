package com.pulsemonitor.server.session;

import com.pulsemonitor.common.dto.MachineInfo;
import com.pulsemonitor.common.protocol.AgentHello;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.event.ServerEvent.MachineOffline;
import com.pulsemonitor.server.event.ServerEvent.MachineOnline;
import com.pulsemonitor.server.event.ServerEvent.SnapshotReceived;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The current state of every known machine, online or offline. Feeds the sidebar of the clients. */
public final class MachineDirectory {

    private final Map<String, MachineInfo> machines = new ConcurrentHashMap<>();

    public MachineDirectory(EventBus events) {
        events.subscribe(MachineOnline.class, e -> online(e.hello(), e.time()));
        events.subscribe(MachineOffline.class, e -> offline(e.machineId(), e.time()));
        events.subscribe(SnapshotReceived.class, e -> update(e.snapshot()));
    }

    /** Adds machines known from earlier runs. Never overwrites a machine that is already known. */
    public void addKnown(Collection<MachineInfo> known) {
        known.forEach(machine -> machines.putIfAbsent(machine.machineId(), machine));
    }

    public List<MachineInfo> all() {
        return machines.values().stream().sorted(Comparator.comparing(MachineInfo::machineId)).toList();
    }

    private void online(AgentHello h, Instant time) {
        machines.put(h.machineId(), new MachineInfo(h.machineId(), h.hostname(), h.os(), h.cpuModel(),
                h.totalMemory(), true, 0, time));
    }

    // computeIfPresent changes one entry in a single step, so two threads can not overwrite each other.
    private void offline(String machineId, Instant time) {
        machines.computeIfPresent(machineId, (id, m) -> new MachineInfo(m.machineId(), m.hostname(), m.os(),
                m.cpuModel(), m.totalMemory(), false, 0, time));
    }

    private void update(MetricsSnapshot s) {
        machines.computeIfPresent(s.machineId(), (id, m) -> new MachineInfo(m.machineId(), m.hostname(), m.os(),
                m.cpuModel(), m.totalMemory(), m.online(), s.cpu().totalPercent(), s.timestamp()));
    }
}
