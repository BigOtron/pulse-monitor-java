# PulseMonitor

PulseMonitor shows what several computers are doing, live, in one window. It looks like the macOS Activity Monitor, but it works over the network.

| Program | Runs on | Job |
|---|---|---|
| Agent | every monitored computer | Measures once per second, sends the data, runs commands |
| Server | one computer | Receives, stores, checks alerts, forwards |
| Client | your laptop | The desktop window |

## What you need

- **Java 17 or newer** to start Gradle. Gradle finds JDK 21 by itself and downloads it if it is missing.
- **Docker**, only on the server's computer.

## Run the demo on one laptop

Use a new terminal for each long-running command.

1. Start the database:
   ```bash
   docker compose up -d
   ```
2. Start the server:
   ```bash
   ./gradlew :monitor-server:run
   ```
3. Start two agents:
   ```bash
   ./gradlew :monitor-agent:run --args="--name laptop-A"
   ```
   ```bash
   ./gradlew :monitor-agent:run --args="--name laptop-B"
   ```
4. Start the client (start it twice to show two clients):
   ```bash
   ./gradlew :monitor-client:run
   ```
5. Make the CPU busy. After 30 seconds at more than 90 %, an alert appears:
   ```bash
   ./gradlew :monitor-agent:loadGenerator --args="--seconds 60"
   ```

On Windows, type `gradlew.bat` instead of `./gradlew`. Stop a program with **Ctrl+C**. Stop the database with `docker compose stop`.

### Using less memory

Every `./gradlew ... run` also keeps a Gradle process open. These scripts do not:

```bash
./gradlew installDist
```
```bash
monitor-server/build/install/monitor-server/bin/monitor-server
```
```bash
monitor-agent/build/install/monitor-agent/bin/monitor-agent --name laptop-A
```
```bash
monitor-client/build/install/monitor-client/bin/monitor-client
```

The scripts need Java 21 (set `JAVA_HOME`). Start them in the project folder.

## Use several laptops

The demo token is public, so with it the server accepts connections from its own laptop only.

1. On **every** laptop, copy `config/application.properties.example` to `config/application.properties`.
2. Set the same secret `auth.token` everywhere.
3. On the server's laptop, set `server.bind=0.0.0.0` and the database password. For the Docker database that is `pulse-demo`, unless you changed it.
4. On the other laptops, set `server.host` to the server's IP address.

**Be careful:** the token keeps strangers out, but the traffic is not encrypted. Anyone who has the token can quit processes on every monitored laptop.

**Keep the token in the file.** Do not type `--auth.token` on the command line: other users of that computer can read it in the process list, and it appears in PulseMonitor's own info dialog.

## Settings

Later ones win: built-in defaults, then `config/application.properties`, then the command line (`--key value`).

| Setting | Default | Meaning |
|---|---|---|
| `server.host`, `server.port` | `localhost`, `9090` | Where agents and clients find the server |
| `server.bind` | `127.0.0.1` | Address the server listens on |
| `auth.token` | `demo-token` | Shared secret |
| `db.url`, `db.user`, `db.password` | port 5433, `pulse`, `pulse-demo` | Database (server only) |
| `sample.interval.ms` | `1000` | Time between two samples |
| `retention.days` | `2` | How long samples are kept |
| `--name` | hostname | Name of an agent |
| `--print` | off | Agent prints every sample |
| `--client.name` | user name | Name in the audit log |

The Docker database reads `PULSE_DB_PASSWORD` and `PULSE_DB_PORT` from the environment.

## Good to know

- **Dashes (—)** mean that the system does not tell us the value. On macOS, processes of other users come from the `ps` command, which knows no threads or disk data. Running the agent with `sudo` should show these values too (not tested).
- **% CPU:** 100 % is one full core, so a busy process can exceed 100 %.
- **Memory Pressure** is used memory divided by total memory. macOS calculates its own value differently.
- **Cached Files** is a dash on Windows.
- **Two agents on one laptop** see the same processes. Quitting a process through either one is real.
- **On Windows**, Quit and Force Quit do the same.

## Tests

```bash
./gradlew build
```

Database tests start a throw-away PostgreSQL in Docker. Without Docker they are skipped. The server tests take about a minute.

## Where it was tested

| System | Result |
|---|---|
| macOS (Apple M1 Pro) | Everything |
| Linux (Ubuntu 26.04 in Docker, ARM) | Server and agent. The window was not tested. |
| Windows | Not tested yet, see the checklist below |

## Documents

- [ARCHITECTURE.md](docs/ARCHITECTURE.md): the parts and how data flows
- [PROTOCOL.md](docs/PROTOCOL.md): all network messages
- [CONCURRENCY.md](docs/CONCURRENCY.md): all threads
- [DESIGN_PATTERNS.md](docs/DESIGN_PATTERNS.md): all patterns
- [WINDOWS_CHECKLIST.md](docs/WINDOWS_CHECKLIST.md): what to test on Windows
