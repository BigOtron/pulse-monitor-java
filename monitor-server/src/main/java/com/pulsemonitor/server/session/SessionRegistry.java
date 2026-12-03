package com.pulsemonitor.server.session;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Knows who is connected and which client watches which machine. Used by many threads at the same time. */
// Concurrency: thread-safe collections instead of one big lock.
// ConcurrentHashMap: threads that work on different machines do not wait for each other.
// CopyOnWriteArrayList: the lists are read for every snapshot but rarely change.
public final class SessionRegistry {

    private final Map<String, AgentSession> agents = new ConcurrentHashMap<>();
    private final List<ClientSession> clients = new CopyOnWriteArrayList<>();
    private final Map<String, CopyOnWriteArrayList<ClientSession>> subscribers = new ConcurrentHashMap<>();

    /** Adds an agent. Returns the older agent with the same name, if there was one. */
    public Optional<AgentSession> addAgent(AgentSession agent) {
        return Optional.ofNullable(agents.put(agent.machineId(), agent));
    }

    /** Removes exactly this session. Returns false if a newer agent has already taken its place. */
    public boolean removeAgent(AgentSession agent) {
        return agents.remove(agent.machineId(), agent);
    }

    public Optional<AgentSession> findAgent(String machineId) {
        return Optional.ofNullable(agents.get(machineId));
    }

    public void addClient(ClientSession client) {
        clients.add(client);
    }

    public void removeClient(ClientSession client) {
        clients.remove(client);
        subscribers.values().forEach(list -> list.remove(client));
    }

    public void subscribe(String machineId, ClientSession client) {
        subscribers.computeIfAbsent(machineId, id -> new CopyOnWriteArrayList<>()).addIfAbsent(client);
    }

    public void unsubscribe(String machineId, ClientSession client) {
        subscribers.getOrDefault(machineId, new CopyOnWriteArrayList<>()).remove(client);
    }

    public List<ClientSession> subscribersOf(String machineId) {
        return subscribers.getOrDefault(machineId, new CopyOnWriteArrayList<>());
    }

    public List<ClientSession> clients() {
        return clients;
    }

    public List<Session> allSessions() {
        List<Session> all = new ArrayList<>(agents.values());
        all.addAll(clients);
        return all;
    }
}
