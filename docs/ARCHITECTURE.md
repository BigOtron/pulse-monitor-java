# Architecture

## The parts

```
  Agent laptop-A ──┐                                 ┌── Client 1
                   ├── TCP ──►  SERVER  ◄── TCP ─────┤
  Agent laptop-B ──┘              │                  └── Client 2
                                  │ JDBC
                                  ▼
                            PostgreSQL 16
```

- **Agents** and **clients** open the connection. The server only waits.
- **Clients never use the database.** They ask the server.

## The modules

| Module | Contains | Depends on |
|---|---|---|
| `monitor-common` | messages, data classes, framing, formatting | nothing of ours |
| `monitor-agent` | measuring, sending, commands | common |
| `monitor-server` | connections, database, alerts | common |
| `monitor-client` | the desktop window | common |

## How one sample travels

1. `MetricsCollector` (agent) asks `OshiMetricsAdapter` for a snapshot, once per second.
2. The snapshot goes into a queue. `SnapshotSender` takes it out and sends it.
3. `ConnectionHandler` (server) receives it. `SnapshotHandler` stamps it with the server's time.
4. `EventBus` tells everyone who listens:
   - `LiveForwarder` sends it to clients that watch this machine.
   - `SampleWriter` puts it into the queue for the database.
   - `AlertEngine` remembers it for the next check.
   - `MachineDirectory` updates the sidebar data.
5. `ConnectionService` (client) receives it and passes it to the user interface thread.
6. `MainViewModel` updates the table and the graphs.

## How a kill travels

1. The user presses **Quit**. `ProcessDialogs` fixes the target (machine, PID, start time) and asks for confirmation.
2. `ProcessActions` sends `KillProcessRequest`. A `CompletableFuture` waits for the answer.
3. `CommandDispatcher` (server) forwards it to the right agent.
4. `KillProcessCommand` (agent) checks that PID and start time still belong together, then ends the process.
5. `CommandResult` travels back the same way. `CommandAudit` writes it to `commands_log`.

## The database

```
 machines ──< metric_samples ──< process_samples
     │
     ├──< alerts >── alert_rules
     └──< commands_log
```

| Table | One row is |
|---|---|
| `machines` | a computer |
| `metric_samples` | one second of one computer |
| `process_samples` | one of the top 20 processes in that second |
| `alert_rules` | a rule, such as "CPU > 90 % for 30 s" |
| `alerts` | a broken rule, with start and end |
| `commands_log` | a quit or refresh command and its result |

The interesting queries:

| Query | Class | SQL |
|---|---|---|
| History graph | `MetricDao` | `date_bin`, `GROUP BY`, `AVG`, `MAX` |
| Top processes | `ProcessDao` | `WITH`, join, `SUM` divided by all samples |
| Sidebar | `MachineDao` | `DISTINCT ON` |
| Alert list | `AlertDao` | join of three tables |
| Save | `MetricDao`, `ProcessDao` | `addBatch` in one transaction |
| Clean-up | `MetricDao` | delete in chunks of 5,000 |

## Decisions

| Question | Decision | Reason |
|---|---|---|
| Whose clock counts? | The server's | Clocks of laptops differ |
| Slow client? | Drop old snapshots for that client | Others must not wait |
| Database down? | Live data continues, samples wait in a queue | Monitoring must not stop |
| Same agent name twice? | The newest wins, the old one stops | Otherwise they throw each other out forever |
| Average of top processes? | Sum divided by **all** samples | A plain average ignores the seconds in which a process was not in the top 20 |
| CPU counters hardly moved? | Keep the last value | On macOS this happens in some reads and would show 0 % or 100 % |
