# Open Skies Diagnostics: the pack's black box

Records every game run of the friends' pack, client and server, and sends it to our receiver while the game runs, so
that a fault is looked into from data. Our own mod, not for the public. For players: README.md, "Отладка". The
receiver and its deployment: [receiver/README.md](receiver/README.md).

The game writes into `osdiag/<session>/`; a small process beside it (`Companion`, its own JVM, 96 MB of heap at most)
adds the logs, settings and the numbers of the graphics card and the computer, and sends the folder as it grows: text every 10 s, then
pictures, then finished JFR chunks. The receiver's file sizes are the only memory of what was sent, so whatever is cut
off goes on from there. After the game's end, crash or `kill -9`, the companion sends the rest; if it ended too (the
computer went down, a launcher's sandbox like Flatpak's or a container took all its processes along), the companion of the
next run in this folder does, the logs' last lines included. A computer that sleeps only delays it. With an empty `upload_url` nothing is sent and the companion ends with the game. Never above 256 KiB/s while a game runs here (128 for an earlier session
beside a newer game), `upload_kib_per_second` after it.

## A session at the receiver

`~/diag-inbox/<day>/session-<UTC start>-<client|server>-<player>-<random>/`, readable while it grows. A file `finished`
means all of it has arrived. **All times are UTC milliseconds of the computer that wrote them.**

| File | Content |
|---|---|
| `info.txt` | start, side, Java, system, memory flags, mods with versions |
| `session.log` | marks, `<utc_ms> <what>`: start, exit, join, leave, dimension, teleport (over 32 blocks in a tick), death, window focused/unfocused/minimised/hidden, resources and datapacks loading and loaded, commands of operators, heap histograms, hangs (`hang: the stop stands for 20 s`, `hang over: …`), `world stopping` and `world stop`, what became of the companion (`the companion ends before all is sent`: it got a signal or no answer for half an hour; `the companion stood for … min`: the computer slept; `taken over …`; if only the last stands there, it was killed); `power source: mains -> battery, charge 54 % (read at <utc_ms>)`, at most about 15 s after the change; one line with the reason for each source that does not work on this computer (`no gpu.csv: …`, `machine.csv: temperature is not given by this system`, `pictures left out …`) |
| `clock.csv` | every 10 s: `receiver_minus_here_ms` (add it to this session's times to get the receiver's clock), `round_trip_ms` (the error is at most half of it) |
| `frames.csv` | client, each second: frames, frame time p50, p95, p99, max; position, dimension, `yaw`, `pitch`; particles, entities, Java heap; the card's time per frame `gpu_p50_ms`, `gpu_max_ms`; free video memory; `sound_sources` in use/limit, short + streamed; `own_max_ms`, `own_sum_ms`: what this mod took from the render thread; `own_parts_max/cpu_ms`: its parts, the dearest first, `part=longest in a frame/of that on the processor`: much of the first and little of the second is waiting (for the card, or for a free processor). On Windows the second is counted in steps of 16 ms |
| `frametimes.csv` | each second: the length of every frame, and the card's time for every frame (up to 16 frames later), both in 0.1 ms |
| `hitches.csv` | frames over 100 ms and the camera's place |
| `state.csv` | client, when it changes: open screen's class, window (focus, size), FPS limit in force and set, V-Sync, render distance, camera (and paused), game mode, what is ridden, interface hidden; card and driver |
| `sounds.csv` | every sound asked for: id, category, its volume (before the category's slider) and pitch, position, distance to the camera, `started` or `refused` (silent, no free source, stopped by a mod), and `gain`: what its source has at the card as it starts (`AL_GAIN`: with the category's slider, before the card's own fall with distance, the master volume and other mods' filters; empty when it did not start within 5 s). Once a second a row `playing` for each sound that goes on. Sounds that a mod plays past the game's sound engine are not seen |
| `stacks/<utc_ms>-<frame\|tick\|stop\|game>.txt` | the stacks of all threads when one frame or tick lasts over 10 s, or a server's stop over 20 s (a dedicated one's until its process is gone); again after 60 and 120 s. Two at once share a file, `tick+frame`; `game`: this mod's writer thread stood, so the whole game or its disk did. At the end: who holds the locks others wait for |
| `shots/<utc_ms>.jpg` | the world 640 px wide, every 5 s and after a frame over 250 ms, taken before the interface is drawn |
| `gpu.csv` | NVIDIA, each second: load, video memory, clocks (MHz), temperature, power (W), state; from `nvidia-smi`, without it from the driver's library (NVML, as in Flatpak) in a process of its own |
| `amdgpu.csv` | AMD on Linux, each second, in the driver's units (bytes, Hz, 0.001 °C, µW) |
| `intelgpu.csv` | Intel on Linux, each second: actual, requested and highest frequency; `idle_ms`, a counter: 1 - its growth / the time between rows is the load |
| `machine.csv` | client and server, every 10 s, empty where the system does not tell: `power`, `mains` or `battery`, and `charge_percent`; the processor's present clock, `clock_mean_mhz` of all cores and `clock_top_mhz` of the fastest, against its maximum `clock_max_mhz`; `clock_asked_percent`, Windows only; `temperature_c`; `load_percent` of the whole processor and `others_percent`, the part of all processes but the game and the companion, as one sum; `took_ms`: what each reading took, in the companion's own threads. See "Battery or a slowed processor" |
| `ticks.csv` | server, also the one inside a client: ticks, tick time p50, p95, max, the longest gap between tick starts, players, chunks; per dimension mean/longest tick; `own_max_ms`; `dropped_items`; `own_parts_max/cpu_ms` as in `frames.csv` |
| `players.csv` | server, each second and player: place, view, ping, game mode, vehicle |
| `world.csv` | server, every 10 s and dimension: chunks, ticking block entities, time, weather, entities by type, the ten densest chunks `x:z=count` |
| `logs/latest.log`, `logs/debug.log` | without chat, the time at the front in UTC milliseconds |
| `gc.log` | collections and safepoints of the JVM |
| `jfr/*/*.jfr` | Java Flight Recorder chunks: thread samples, lock waits, processor load of the game and the machine, memory; events of our mods. While the game runs the newest one is missing |
| `settings/` | `options.txt` (with the resource packs), `server.properties`, the allowed mods' files of `config/`, `shaderpacks/*.txt`, the world's `serverconfig/`; a changed file comes again as `<name>.<utc_ms>` |
| `crash/`, `heap-histogram-*.txt` | crash reports and JVM crash logs; what filled a heap over 90 % |
| `end.txt` | when the game last wrote, and how it ended: `clean`, `crashed`, `killed` |

Events that our mods write as `jdk.jfr.Event` classes are recorded without being named here (`JfrTest`). An event class
marked `@Enabled(false)` is not.

**Never sent** (`Clean`): players' chat, addresses, account ids, e-mail, values of passwords, tokens and keys, the home
folder's name (also inside JFR files), environment, command line, process list, serial numbers.
A whisper is known only by its form, "up to five words, a colon, text", as its words are in the game's language: a command's
answer of that form is cut from the client's log too; the command itself stands in the server's `session.log`.

## Usual questions

```sh
S=~/diag-inbox/2026-12-29/session-…-server-…                       # C the same of a client
at() { date -d "TZ=\"Europe/Warsaw\" 2026-12-29 $1" +%s%3N; }       # a time on the wall as UTC ms
cut_ms() { awk -F'[, ]' -v a=$(($(at $1)-$2*1000)) -v b=$(($(at $1)+$2*1000)) '$1+0>=a && $1+0<=b' "$3"; }

cut_ms 14:09 60 $S/ticks.csv; cut_ms 14:09 60 $S/world.csv; cut_ms 14:09 60 $S/session.log   # what did the server do at 14:09
ls $C/shots | awk -v t=$(at 15:17) '$1+0>=t-10000 && $1+0<=t+10000'                          # what did the player see at 15:17
cut_ms 15:17 10 $C/sounds.csv                                                                 # which sounds played
less $S/stacks/*-stop.txt                                                                     # what a stop waited for: "Server thread"
jfr print --events jdk.ExecutionSample,jdk.JavaMonitorEnter $S/jfr/*/<chunk>.jfr | less       # where the threads were
tail -3 $C/clock.csv                                                                          # its clock against the server's
```

## Battery or a slowed processor

`machine.csv` beside `gpu.csv` (`power.draw`) tells it: `battery`, or a clock far below its usual one while `load_percent` is high. A low clock
with little load is only a processor at rest.

- **Windows**: the clock is the average since the row before, from the counter `% Processor Performance`, turbo included; `clock_max_mhz` is the nominal one,
  so the clock may stand above it. `clock_asked_percent` is the part of the nominal clock that Windows asks for: under 100 Windows holds the processor
  back (its power plan), 100 beside a low clock points to the processor itself (heat, its power limit). The temperature is Open Hardware Monitor's if that
  runs, else the board's first thermal zone, which most computers give to administrators only. `power` is the word of the first battery: empty on a
  computer without one, or while a second battery works in its place.
- **Linux**: clock and load by OSHI; power source, temperature and maximum from the driver's files, as OSHI there takes a wireless
  mouse for the computer's battery, never tells of mains and gives any sensor's temperature for the processor's.
- A reading that is slow is left out for the run, and `session.log` says it: the temperature when its first time takes over 1.5 s or gives nothing, the others
  when their second to fourth times all do (the first one also loads OSHI). One that stands later leaves its cells empty until it answers.

## Work on it

```sh
cd diag && ./gradlew build                                          # unit tests; the same jar from the same sources
python3 receiver/test_receiver.py
xvfb-run -a -s "-screen 0 1280x720x24" python3 check_play.py        # the whole way with a real client and server
```

`check_play.py` prints the price from `own_*` columns: the time every handler of this mod took, summed per frame. The
same columns stand in every recording, so the price on a player's card is read from his own session:
`awk -F, 'NR>1 && $7==1 {n++; s+=$22; if ($21>2) o++} END {print s/n/10 " % of the time; seconds with a frame over 2 ms: " o+0 " of " n}' $C/frames.csv`.
A part that can be left out (`pictures`, `card_time`, `video_memory`) and takes over 2 ms in three frames within a minute
is left out for 1 minute, the next times for 4, 16, 64, with a mark in `session.log` (`Own`).
