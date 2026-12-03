# Network protocol

## Framing

TCP is a stream of bytes without borders. So every message has this form:

```
+----------------+-----------------------------+
| length, 4 bytes| JSON text, UTF-8            |
+----------------+-----------------------------+
```

- Big-endian length of the JSON text in bytes.
- A length of 0 or less, or more than 8 MB, ends the connection.
- The field `type` says which Java record the JSON is.

Example: `{"type":"Subscribe","machineId":"laptop-A"}` has 43 bytes, so the bytes `00 00 00 2B` come first.

Classes: `MessageReader`, `MessageWriter`, `JsonCodec`, `Message`.

## Signing in

1. The first message must be `AgentHello` or `ClientHello` with the right token, within 5 seconds.
2. The server answers `HelloAck`, or `ErrorMessage` (`UNAUTHORIZED`) and closes.

The token is compared in constant time (`MessageDigest.isEqual`).

## Messages

| Message | Direction | Meaning |
|---|---|---|
| `AgentHello` | agent → server | Sign in with facts about the computer |
| `ClientHello` | client → server | Sign in |
| `HelloAck` | server → both | Accepted, with the server's time |
| `Heartbeat` | all | "I am still here" |
| `ErrorMessage` | all | Something failed |
| `MetricsSnapshot` | agent → server → client | Live data |
| `Subscribe`, `Unsubscribe` | client → server | Which machine to watch |
| `MachineListUpdate` | server → client | The sidebar |
| `KillProcessRequest` | client → server → agent | End a process |
| `RefreshRequest` | client → server → agent | Sample now |
| `CommandResult` | agent → server → client | How a kill or refresh ended |
| `ProcessDetailsRequest`, `ProcessDetailsResponse` | client ↔ server ↔ agent | Info dialog |
| `HistoryRequest`, `HistoryResponse` | client ↔ server | History graph |
| `TopProcessesRequest`, `TopProcessesResponse` | client ↔ server | Top processes |
| `AlertListRequest`, `AlertListResponse` | client ↔ server | Alerts tab |
| `AlertRaised`, `AlertResolved` | server → client | Live alerts |

## Requests and answers

Every `Request` has a `requestId`. Its `Reply` or `ErrorMessage` repeats it. Many requests can be open at the same time.

- The server gives an agent 10 seconds to answer. The client waits 12 seconds.
- Only the agent that got a request may answer it.
- Agents and clients have separate tables of allowed messages (`MessageHandlerFactory`). An agent cannot send a kill request.

## Staying connected

| Rule | Value |
|---|---|
| Heartbeat | every 5 s |
| Silence until a connection counts as lost | 15 s |
| Agent reconnects after | 1, 2, 4, 8, 16, then 30 s |
| Client reconnects after | 1, 2, 4, 8, then 15 s |

## Error codes

| Code | Meaning |
|---|---|
| `UNAUTHORIZED` | Wrong token, or no hello. The program stops trying. |
| `REPLACED` | A newer agent has this name. The old agent stops. |
| `BAD_REQUEST` | Message not allowed, or wrong values |
| `MACHINE_OFFLINE` | No agent for this machine |
| `NOT_FOUND` | The process has ended |
| `TIMEOUT` | The agent did not answer |
| `DATABASE_UNAVAILABLE` | The database cannot be reached |
| `INTERNAL` | Unexpected problem |
