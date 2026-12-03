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

Each laptop runs an agent that connects to one server. The client then shows the processes of all of them.

The demo token is public, so with it the server accepts connections from its own laptop only. For several laptops you need your own token.

### 1. On the server's laptop

1. Make a secret token (on Windows, make up a long random text instead):
   ```bash
   openssl rand -hex 16
   ```
2. Find the laptop's IP address. On macOS (Wi-Fi):
   ```bash
   ipconfig getifaddr en0
   ```
   On Linux use `hostname -I`, on Windows `ipconfig`.
3. Create the file `config/application.properties` with these two lines:
   ```properties
   auth.token=PASTE-YOUR-TOKEN
   server.bind=0.0.0.0
   ```
4. Start the database and the server as usual. If the system asks whether Java may accept incoming connections, allow it.

Agents and clients on this laptop read the same file and need no other change.

### 2. On every other laptop

Docker is not needed here.

1. Clone the project.
2. Create `config/application.properties` with the same token and the server's IP address:
   ```properties
   auth.token=PASTE-THE-SAME-TOKEN
   server.host=SERVER-IP-ADDRESS
   ```
3. Start an agent with **its own name**:
   ```bash
   ./gradlew :monitor-agent:run --args="--name anna-laptop"
   ```

### 3. See all laptops

Start the client on any of the laptops. Every agent appears on the left with a green dot. Click one to see its processes.

### If a laptop does not connect

On that laptop (macOS or Linux), check if it can reach the server:

```bash
nc -vz SERVER-IP-ADDRESS 9090
```

| Problem | Try this |
|---|---|
| No answer | Check that the server is running and that its firewall allows Java |
| Still no answer | University Wi-Fi often blocks laptops from reaching each other. Try a phone hotspot. |
| "Sign-in refused" | The tokens are different |
| "Another agent signed in with the name ..." | Two agents have the same `--name` |
| The server refuses to start | The token is still `demo-token` or `change-me` |

### Be careful

- **Ask every owner first.** Everyone with the token can see that laptop's processes and their command lines, which can contain passwords.
- **Quitting is real.** Everyone with the token can also quit programs there, and unsaved work is lost.
- **Use a network you trust.** The traffic is not encrypted, so others on the network could read the token and the data.
- **Keep the token in the file.** Do not type `--auth.token` on the command line: other users of that computer can read it in the process list, and it appears in PulseMonitor's own info dialog.
- **Never put the token into Git.** Git ignores `config/application.properties`.
- **Afterwards,** stop the server and remove the `server.bind` line. Then only the server's own laptop can connect again.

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
| Several computers | Separate Linux containers on one network. Real laptops were not tested. |

## Documents

- [ARCHITECTURE.md](docs/ARCHITECTURE.md): the parts and how data flows
- [PROTOCOL.md](docs/PROTOCOL.md): all network messages
- [CONCURRENCY.md](docs/CONCURRENCY.md): all threads
- [DESIGN_PATTERNS.md](docs/DESIGN_PATTERNS.md): all patterns
- [WINDOWS_CHECKLIST.md](docs/WINDOWS_CHECKLIST.md): what to test on Windows
