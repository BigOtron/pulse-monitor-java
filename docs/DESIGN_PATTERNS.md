# Design patterns

Search the code for `// Pattern:` to find every place.

## Singleton
**Where:** `AppConfig` (`common/util`), `Database` (`server/db`)
**Why:** A program has exactly one set of settings. The server must share one connection pool, because two pools would open twice as many database connections. Both have a private constructor and a static `get()`.

## Factory
**Where:** `MessageHandlerFactory` (`server/handler`)
**Why:** The connection code receives 22 kinds of messages. It asks the factory for the right handler, so it needs no long `if/else`. There are separate tables for agents and clients, so nobody can send a message that is not allowed.

## Strategy
**Where:** `ProcessSortStrategy`, `ProcessFilter` (`client/strategy`), `AlertCondition` with `GreaterThan` and `LessThan` (`server/alert`), `CachedMemoryProbe`, `HiddenProcessProbe` (`agent/collect`)
**Why:** The same step can be done in different ways: sort by CPU or by name, compare with > or <, read memory on macOS or Linux. Each way is its own object, and the code that uses it never changes.

## Decorator
**Where:** `SustainedCondition` (`server/alert`)
**Why:** "For at least 30 seconds" must work with every comparison. The decorator wraps any condition and adds the time. Without it, we would need a second version of each comparison.

## Observer
**Where:** `EventBus` (`server/event`) with `LiveForwarder`, `SampleWriter`, `AlertEngine`, `MachineDirectory` and `CommandAudit`; on the client, JavaFX properties in `ProcessRow` and `GraphModel`
**Why:** The network code only says "a snapshot arrived". It does not know who listens, so we added alerts later without changing it. In the client, table cells listen to their row and repaint themselves.

## Command
**Where:** `AgentCommand` with `KillProcessCommand`, `RefreshCommand`, `ProcessDetailsCommand`; `CommandExecutor` (`agent/command`)
**Why:** A request becomes an object, so it can wait in a queue and run on another thread. A slow kill never blocks reading from the network. The result of each kill and refresh is logged on the server by `CommandAudit`.

## DAO (Data Access Object)
**Where:** `MachineDao`, `MetricDao`, `ProcessDao`, `AlertDao`, `AlertRuleDao`, `CommandLogDao` (`server/db/dao`)
**Why:** All SQL is in these six classes. The rest of the server calls methods and never sees SQL. This makes the queries easy to test on a real database.

## Builder
**Where:** `MetricsSnapshot.Builder` (`common/protocol`)
**Why:** A snapshot has seven parts that are measured one after another. Named steps avoid mixing them up, and `build()` checks that nothing is missing.

## Adapter
**Where:** `OshiMetricsAdapter` (`agent/collect`) behind the interface `MetricsSource`
**Why:** OSHI has its own classes and counters. The adapter turns them into our data classes. No other class knows OSHI, so tests can use a fake source.

## MVVM (Model, View, ViewModel)
**Where:** views in `resources/fxml`, controllers in `client/controller`, view models in `client/viewmodel`
**Why:** The view models hold data and logic without any graphics, so we can test them without opening a window (`ProcessTableViewModelTest`). Controllers only connect them to the FXML views.
