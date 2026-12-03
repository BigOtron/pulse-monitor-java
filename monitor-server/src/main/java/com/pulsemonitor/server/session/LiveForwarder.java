package com.pulsemonitor.server.session;

import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.MachineListUpdate;
import com.pulsemonitor.server.event.EventBus;
import com.pulsemonitor.server.event.ServerEvent.MachineOffline;
import com.pulsemonitor.server.event.ServerEvent.MachineOnline;
import com.pulsemonitor.server.event.ServerEvent.SnapshotReceived;

/** Sends live news to the clients. */
// Pattern: Observer - registers itself at the EventBus.
public final class LiveForwarder {

    private final SessionRegistry registry;
    private final MachineDirectory directory;

    /** Create this after the directory, so the directory is already up to date when the list is sent. */
    public LiveForwarder(EventBus events, SessionRegistry registry, MachineDirectory directory) {
        this.registry = registry;
        this.directory = directory;
        events.subscribe(SnapshotReceived.class, e -> registry.subscribersOf(e.snapshot().machineId())
                .forEach(client -> client.connection().sendLater(e.snapshot())));
        events.subscribe(MachineOnline.class, e -> sendMachineList());
        events.subscribe(MachineOffline.class, e -> sendMachineList());
    }

    public void sendMachineList() {
        sendToAll(new MachineListUpdate(directory.all()));
    }

    public void sendToAll(Message message) {
        registry.clients().forEach(client -> client.connection().sendLater(message));
    }
}
