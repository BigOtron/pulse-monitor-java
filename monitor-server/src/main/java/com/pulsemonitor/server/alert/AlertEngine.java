package com.pulsemonitor.server.alert;

import com.pulsemonitor.common.dto.Metric;
import com.pulsemonitor.common.protocol.AlertRaised;
import com.pulsemonitor.common.protocol.AlertResolved;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.MetricsSnapshot;
import com.pulsemonitor.server.db.dao.AlertRuleDao.AlertRule;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.event.ServerEvent.MachineOffline;
import com.pulsemonitor.server.event.ServerEvent.SnapshotReceived;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Checks the alert rules once per second.
 *
 * <p>The connection threads only leave the newest snapshot here. {@link #evaluate} runs on one scheduler thread at a
 * time, so everything else in this class needs no locks.
 */
public final class AlertEngine {

    /** Where alerts are stored. Returns false if that did not work. */
    public interface Store {
        boolean raise(String machineId, long ruleId, double value, Instant time);

        boolean resolve(String machineId, long ruleId, Instant time);
    }

    private record Key(String machineId, long ruleId) {
    }

    /** The state of one rule on one machine. */
    private static final class State {
        private final AlertRule rule;
        private final AlertCondition condition;
        private boolean open;
        private boolean stored;
        private double value;
        private Instant raisedAt;

        State(AlertRule rule) {
            this.rule = rule;
            this.condition = AlertCondition.of(rule.operator(), rule.threshold(),
                    Duration.ofSeconds(rule.durationSeconds()));
        }
    }

    private final Store store;
    private final Consumer<Message> clients;
    private final Map<String, MetricsSnapshot> newest = new ConcurrentHashMap<>();
    private final Map<Key, State> states = new HashMap<>();
    private volatile List<AlertRule> rules = List.of();

    /** @param clients receives every alert message, to send it to all clients */
    public AlertEngine(Store store, Consumer<Message> clients, EventBus events) {
        this.store = store;
        this.clients = clients;
        // Pattern: Observer
        events.subscribe(SnapshotReceived.class, e -> newest.put(e.snapshot().machineId(), e.snapshot()));
        events.subscribe(MachineOffline.class, e -> newest.remove(e.machineId()));
    }

    public void setRules(List<AlertRule> newRules) {
        rules = List.copyOf(newRules);
    }

    /** Called by the scheduler, never by two threads at the same time. */
    public void evaluate() {
        List<AlertRule> current = rules;
        closeWhatIsGone(current);
        for (MetricsSnapshot snapshot : newest.values()) {
            for (AlertRule rule : current) {
                check(snapshot, rule);
            }
        }
    }

    private void check(MetricsSnapshot snapshot, AlertRule rule) {
        State state = states.computeIfAbsent(new Key(snapshot.machineId(), rule.id()), key -> new State(rule));
        double value = valueOf(rule.metric(), snapshot);
        boolean broken = state.condition.isBroken(value, snapshot.timestamp());
        if (broken && !state.open) {
            state.open = true;
            state.value = value;
            state.raisedAt = snapshot.timestamp();
            clients.accept(new AlertRaised(snapshot.machineId(), rule.name(), rule.metric(), value, state.raisedAt));
        } else if (!broken && state.open) {
            close(snapshot.machineId(), state, snapshot.timestamp());
        }
        if (state.open && !state.stored) { // also tries again if the database was down before
            state.stored = store.raise(snapshot.machineId(), rule.id(), state.value, state.raisedAt);
        }
    }

    private void close(String machineId, State state, Instant time) {
        state.open = false;
        if (state.stored) {
            store.resolve(machineId, state.rule.id(), time);
            state.stored = false;
        }
        clients.accept(new AlertResolved(machineId, state.rule.name(), time));
    }

    /** Machines that went offline and rules that were changed or removed. */
    private void closeWhatIsGone(List<AlertRule> current) {
        Iterator<Map.Entry<Key, State>> all = states.entrySet().iterator();
        while (all.hasNext()) {
            Map.Entry<Key, State> entry = all.next();
            String machineId = entry.getKey().machineId();
            State state = entry.getValue();
            if (!newest.containsKey(machineId) || !current.contains(state.rule)) {
                if (state.open) {
                    close(machineId, state, Instant.now());
                }
                all.remove();
            }
        }
    }

    static double valueOf(Metric metric, MetricsSnapshot s) {
        return switch (metric) {
            case CPU_TOTAL -> s.cpu().totalPercent();
            case CPU_USER -> s.cpu().userPercent();
            case CPU_SYSTEM -> s.cpu().systemPercent();
            case MEMORY_PERCENT -> s.memory().usedPercent();
            case MEMORY_USED -> s.memory().usedBytes();
            case SWAP_USED -> s.memory().swapUsedBytes();
            case DISK_READ -> s.disk().readBytesPerSec();
            case DISK_WRITE -> s.disk().writeBytesPerSec();
            case NETWORK_IN -> s.network().receivedPerSec();
            case NETWORK_OUT -> s.network().sentPerSec();
            case PROCESS_COUNT -> s.cpu().processCount();
            case THREAD_COUNT -> s.cpu().threadCount();
        };
    }
}
