# Threads

**The main rule:** no thread that others depend on may wait for something slow.

## Agent

| Thread | Job | Class |
|---|---|---|
| `main` | Reads from the server, reconnects | `AgentConnection` |
| `sampler` | Measures every second | `MetricsCollector` |
| `sender` | Sends snapshots | `SnapshotSender` |
| `command-1`, `command-2` | Run commands | `CommandExecutor` |
| `heartbeat` | Sends heartbeats | `AgentConnection` |

**Producer and consumer:** `sampler` puts snapshots into a `DropOldestQueue`, `sender` takes them out. A slow network blocks only `sender`.

## Server

| Thread | Job | Class |
|---|---|---|
| `acceptor` | Waits for new connections | `MonitorServer` |
| `connection-N` (virtual) | Reads one connection, or runs one request | `ConnectionHandler` |
| `writer-…` (virtual) | Sends the queue of one connection | `Connection` |
| `scheduler-1..3` | Heartbeats, alerts, clean-up | `ServerScheduler` |
| `db-writer` | Stores samples | `SampleWriter` |

## Client

| Thread | Job | Class |
|---|---|---|
| JavaFX thread | All changes of the window | – |
| `client-reader` | Reads from the server | `ConnectionService` |
| `client-sender` | Sends messages | `ServerConnection` |
| `client-heartbeat` | Sends heartbeats | `ConnectionService` |
| `history-loader` | Waits for history data | `HistoryViewModel` |

## The mechanisms

| # | Mechanism | Where | Why |
|---|---|---|---|
| 1 | `ScheduledExecutorService` | `MetricsCollector`, `ServerScheduler` | Regular work |
| 2 | Virtual threads | `MonitorServer` | Thousands of waiting connections cost little |
| 3 | `BlockingQueue` (producer–consumer) | `DropOldestQueue`, used by `SampleWriter` and `SnapshotSender` | Fast producers never wait for slow consumers |
| 4 | `ConcurrentHashMap` | `SessionRegistry`, `CommandDispatcher` | Many threads change the map at the same time |
| 5 | `CopyOnWriteArrayList` | `SessionRegistry`, `EventBus` | Read for every snapshot, rarely changed |
| 6 | `ReentrantLock` | `MessageWriter` | Two threads must not mix their bytes |
| 7 | `CompletableFuture` with timeout | `RequestTracker`, `CommandDispatcher` | The answer comes later, or never |
| 8 | JavaFX `Service`, `Task`, `Platform.runLater` | `ConnectionService`, `HistoryViewModel` | The window must not freeze |
| 9 | `volatile` with immutable data | `MacHiddenProcessProbe`, `AlertEngine` | One thread replaces, others read |
| 10 | Thread confinement | `OshiMetricsAdapter`, `AlertEngine.evaluate` | Data that only one thread uses needs no lock |
| 11 | Shutdown hook, `awaitTermination` | `Shutdown`, `AgentMain`, `ServerMain` | Stop cleanly and store the last samples |

## Questions you may be asked

**Why virtual threads and not a thread pool?**
A connection mostly waits for data. A pool thread would be blocked all that time, so a pool of 50 could serve only 50 connections. A waiting virtual thread gives its real thread back.

**Why `ReentrantLock` and not `synchronized`?**
In Java 21, a virtual thread that waits inside `synchronized` keeps its real thread busy ("pinning"). With `ReentrantLock` it does not.

**What happens when a client is too slow?**
Its queue holds 100 messages. Then the oldest are dropped. Agents and other clients do not notice. Test: `aClientThatNeverReadsDoesNotSlowDownTheOthers`.

**What happens when the database stops?**
`SampleWriter` keeps its batch and tries again every 2 seconds. New samples wait in a queue of 5,000. Live data does not touch the database.

**Why does the alert engine need no lock?**
Connection threads only put the newest snapshot into a `ConcurrentHashMap`. Everything else happens in `evaluate`, which never runs twice at the same time (`scheduleWithFixedDelay`).

**How do you know that the window does not freeze?**
We measured how long the JavaFX thread needed to react: at most 16 ms while the CPU was at 100 %.
