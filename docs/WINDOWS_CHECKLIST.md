# Windows checklist

PulseMonitor was tested on macOS, and its server and agent also on Linux. Please test these points on Windows and write down what happens.

| # | Do this | Expected |
|---|---|---|
| 1 | `gradlew.bat build` | BUILD SUCCESSFUL |
| 2 | `docker compose up -d`, then `gradlew.bat :monitor-server:run` | "Listening on 127.0.0.1:9090" and "Database is ready" |
| 3 | `gradlew.bat :monitor-agent:run --args="--name win --print"` | One line per second, "sampled in" clearly below 1000 ms |
| 4 | Compare CPU and memory with the Task Manager | Similar numbers |
| 5 | `gradlew.bat :monitor-client:run` | The window opens and shows live data |
| 6 | Select a process and wait 10 s | It stays selected |
| 7 | Memory tab | Cached Files is a dash |
| 8 | Open Notepad, find `notepad.exe`, press Quit | Notepad closes |
| 9 | Try to quit a process of SYSTEM | "Permission denied" |
| 10 | Stop and restart the server | The banner appears, then the data comes back |
| 11 | Press Ctrl+C everywhere | No `java.exe` of PulseMonitor is left |

On a laptop with a touch screen, also tap a row: it must be selected.
