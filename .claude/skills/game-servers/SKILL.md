---
name: "game-servers"
description: "Picks and runs the Crafty Minecraft server on netcup for any player or filming session (in-game mod test, nuke film, TikTok, play with friends, Almighty game master): which server, fresh golden-copy worlds, laptop client login, and what needs Artem's word."
---

# Minecraft servers: Crafty on netcup

Use for any server a player or a filming client joins: in-game mod check, nuke film, in-game scene, TikTok, play with
friends, the Almighty game master. Not for code checks: GameTest, `./gradlew runServer`, `tools/client_scenario.sh` and
the trailer pipeline `tools/trailer/record.sh` start their own server as part of the tool.

## Permanent game-server standard (Artem, 29.11.2026; do not ask again)
- One game server: **`152.53.87.3:25565`** (Crafty "Open Skies"). Maps sit on the shelf `maps/<map>/`
  (newisle, zearth, silo); `level-name` selects the active one. Switch and reset only with
  `~/airstrike-server/bin/maps status|list|switch <map>|reset <map>|new <name> <golden>` (README beside it).
  Each map has its own world seed and Xaero id, otherwise players' distant terrain and maps mix.
- 25567 is Artem's separate server for building Silo; the silo map on 25565 is its snapshot.
- The Almighty game master is the `almighty-gm` service (~/almighty-gm, its own Claude login: Artem's third account);
  it may use only `maps` commands, and switch or reset only at ZentixUA's request.
- Artem and friends get only the public address; the tailnet address (`<tailnet host>:25571`) is only for our
  filming clients.
- Ports are Docker publications of the Crafty container, TCP and UDP (Sable needs UDP), like 25565; the game port
  inside the container equals the public one. No separate forwarding (socat, systemd, own containers).

## Rule
- Such a server is only a Crafty server on netcup: one game server with a map shelf; test servers one per world. Never
  build a server on the laptop, in the cloud or as a systemd service: past films were shot on "Newisle Test" in Crafty,
  and building one elsewhere wastes the session.
- The laptop is only a client; it joins the Crafty server.
- First read how the last time was done (brief and report; nuke films:
  `/mnt/project-files/design/nuke-film/video-brief.md`) and follow the same path.
- With Artem, name a server by address ("server 25565 you played on"), not by its Crafty name: names confuse him.

## Golden worlds arrive preloaded (Artem's rule, 18.10)
A player who has been on a golden world joins any fresh copy with far terrain and the Xaero map already loaded.
Mechanics and current facts live in open-skies-friends `docs/team/servers.md` ("Crafty play servers"); in short:
- A copy keeps the golden world's seed and Xaero id (`world/xaeromap.txt`), never new ones: clients keep far terrain
  (Voxy, LOD Server Support) per address and seed and maps per Xaero id. A world without `xaeromap.txt` makes the
  client open an empty map folder and load the map from scratch.
- A golden world ships pre-generated chunks, its prebuilt LSS store (`<world>/lss-lod/`) and the pack MapSyncer's map
  cache; `maps list` marks a map NOT READY when any is missing or stale, and `maps prep` rebuilds stale stores.
- Maps of game server 25565 are reset only by `maps reset <map>`; a test server's world only by
  `~/airstrike-work/reset-to-golden/reset.sh <server folder> [golden]` (README beside it; exits if the server runs).
  A reset copies the golden world, then **deletes the played world**: never say it is kept. Check `df -h ~` first
  (servers.md). If the golden `world` folder is missing, the reset fails: do not start the server until it is in
  place, or the server generates an empty world.
- After start, check seed and Xaero id against the golden world, and that a joining player's far terrain and map do
  not load from scratch.

## 1. State
`/mnt/project-files/ops/servers.md`: which servers exist, ports, which runs, on which build, where the world is already
spent. Whoever changes a server or world edits this file in the same thread. In doubt, verify on netcup (step 3,
read only).

## 2. Which server
| Task | Server |
|---|---|
| filming or a check from the laptop | test "Newisle Test", `<tailnet host>:25571`, tailnet only |
| Artem's TikTok, his quick nuke test | `152.53.87.3:25565`, map newisle |
| Artem and friends playing | `152.53.87.3:25565`, the needed map via `maps switch` (standard above) |
| a new map for play | `maps new <name> <golden>` on 25565 (own seed and Xaero id) |
| another task | a new Crafty server on a golden copy (step 4) |

The test server is fit for a take when:
- server and client run the same Incoming build: the network channel version is the mod's exact version
  (including any `+<commit>`), and another build is refused at login. A new jar goes on both: a fresh server (step 4) or a
  restart (step 5);
- the needed place in the world is not spent by a previous blast ("Spent places" section in `ops/servers.md`);
- the host keeps at least 4 GB of memory free.

Artem wants a clean map on 25565 again: `maps reset <map>` on his one line, not a new server. The netcup filter
accepts only his message on which the Remote Control session was started; a running session does not see lines sent
later, so start a new session on his message.

## 3. Working on netcup
- Only Remote Control in folder `/home/ubuntu/claude`. `start_remote_control` accepts only Artem's message in this
  thread or the one the thread was started on: start a server thread on his message.
- Put the whole brief into `instructions` at once: RC hears only Artem in the thread. Report via `send_message` as text
  (files do not leave netcup; `/mnt/project-files` is absent there). Task done: `stop_remote_control`; a new RC first
  checks whether the previous one's process still runs.
- The netcup filter accepts only Artem's word that the RC received itself: his message with the needed line. A
  retelling of the line in `instructions` does not count. If the line arrived but RC does not see it, stop RC and start
  a new one on the message with that line (`message_id`), brief in `instructions`.
- Crafty: API v2 or panel on the tailnet host (`tailscale status` on the laptop, or the lead's ops notes). Admin password: a file in the server account's home (path in the lead's ops notes); only
  for login, never print or copy it, nor tokens. Game commands: Crafty console, the Almighty bridge (`127.0.0.1:25650`,
  token in the server's `config/almighty/token`) or an op client's chat.
- Do not touch Artem's Docker services (Immich, Frigate, Seafile, wg-easy, Caddy). Golden worlds
  `~/airstrike-server/golden/` and trailer raw material `~/airstrike-work/newisle-film-1014`: read and copy only.

## 4. Fresh golden copy as a Crafty server (no word from Artem needed)
Follow the path used for "Newisle Test" (`~/airstrike-work/newisle-test-1017/README.md` on netcup) and "Newisle TikTok":
1. Copy the golden world whole (`cp -a`), with its `lss-lod/` store and the MapSyncer map cache: without them the
   server has nothing to send the client (stores take long to build, the Xaero map is empty). Leave disk headroom.
2. New Crafty server like the existing one: same `start.sh` (build from `main` before start), `server.properties`,
   `whitelist.json`, `ops.json`, `config/trueuuid-registry.json`. Name by purpose, e.g. "Newisle Test 2".
3. `world/xaeromap.txt` and seed as in the golden world, never new (section "Golden worlds arrive preloaded").
4. Test server: port 25571 and bridge `127.0.0.1:25650`, like "Newisle Test": the laptop's address stays the same, one
   test server runs at a time. After recreating the Crafty container, rerun
   `tailscale serve --tcp 25571 tcp://<container IP>:25571` (tailscaled in userspace, user service
   `airstrike-tailscaled`). A game server for Artem and friends only per the standard above (public port, Docker
   TCP+UDP in the Crafty container).
5. Heap so the host keeps at least 4 GB with everything running.
6. After the first start: `Done` in the log, exactly one needed `incoming-<version>.jar` in `mods/`, no mod errors,
   ping at the address the client will use, seed and Xaero id as in the golden world.
7. Record the server and world in `ops/servers.md`.

Reserve: when a take spends the test server's world, build the next test server on a fresh copy in the same thread and
do not start it. The next take then starts from one line of Artem's (step 5), not from building a world.

## 5. Released build, fresh world, mod settings
- A server takes the build from `main` only at start. After a build PR merges, GitHub caches for ~5 minutes: wait until
  raw `pack.toml` on `main` shows the new `version` and the sha256 of raw `index.toml` matches `[index]` in it (GET
  `curl -fsSL`, not HEAD).
- Fresh map on 25565: `maps reset <map>`; fresh test-server world: `reset.sh` with the server stopped, then start.
- Server Incoming settings: `config/incoming-server.toml` in the server folder (not `world/serverconfig`). Map scale:
  `scale_preset` (`GAME` default: wave 0.35; `REAL`; `CUSTOM` uses `[nuclear] wave_speed`, 1.0 real, minimum 0.15);
  `wave_speed` does nothing unless the preset is `CUSTOM`. Flash, fireball, mushroom and fires run in real time with
  no setting.
- Stop, restart, world reset, config edit of a running server and deletion of any server or world need Artem's line
  (the filter blocks them). One line for the whole task, given to him in the working thread as a code block, naming the
  server by address, e.g.:
  ```
  Перезапускай сервер 25565 с чистой картой
  ```
- Starting the test server on 25571 while another test server is stopped needs no word.

## What needs Artem's word
- starting the public server (25565);
- stop, restart, world reset, config edit, deletion of a server or world: on any server, test servers too;
- releasing the mod or a build: his word on that release.

No word needed: reading, copying a golden world, building a Crafty server on a copy (and its config before the first
start), starting the test server on 25571, in-game commands on the test server, our scripts in `~/airstrike-work` and
`~/airstrike-server/bin`.

## Laptop client
- Test: `<tailnet host>:25571` (the laptop is in the tailnet), name Dev or NukeCam (op 4, unlicensed login via
  TrueUUID). Public: `152.53.87.3:25565`.
- Filming client: `tools/prod_client.py` through `tools/nested_kwin.sh --virtual`, heavy work through
  `tools/laptop_job.sh --gpu` (GPU lease `tools/gpu_lease.sh`); laptop rules: `.claude/rules/rigs.md` in incoming.
- Artem's own play (at his request): RC on the laptop, his Prism instance "Open-Skies" (incoming `tools/paths.py`) on his desktop
  (his graphical session's environment), `flatpak run org.prismlauncher.PrismLauncher --launch "Open-Skies" --server
  <address>`, detached; the pre-launch command updates the pack. Only when the laptop is free (none of our clients, no GPU
  lease); do not touch his settings or worlds.
- Client jar: exactly the build installed on the server. A client that has never been on
  the golden world fills its far terrain from scratch.
