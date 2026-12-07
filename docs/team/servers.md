# Servers and hosts (team reference; rules in .claude/rules/team.md)

Procedures: the `game-servers` skill. Live state (ports in use, settings, golden maps): the lead's project files.

## netcup
- 12 vCPU EPYC, 31 GiB, Ubuntu 24.04, no GPU, no sudo; Artem's Docker services are not ours; keep ≥ 4 GB free.
- The host reboots itself for kernel updates and Crafty servers do not autostart afterwards.
- Claude Code (the binary Remote Control runs) updates every day by the standard
  `claude update`: user units `claude-update.timer` (daily, `Persistent=true`, 10 min after boot) and
  `claude-update.service` running `~/.local/libexec/claude-update.sh`, which fails when `claude --version` is still
  behind `npm view @anthropic-ai/claude-code version` after the update; `claude-update-failed.service` (OnFailure)
  then appends a line to `~/claude-update-FAILED.txt`, and a session that finds that file fixes the updater first.
  The Almighty GM host does not use it: its minds run the Claude Code bundled with its `claude-agent-sdk`
  (`~/almighty/mcp/gm/host/node_modules`). Check:
  `systemctl --user list-timers claude-update.timer` and `journalctl --user -u claude-update`.
- CPU-rendered incoming clients (vanilla frames, incoming `client-scenario.md` "CPU rendering"): clone in
  `~/incoming-soft`, Java 21 in `~/jdk-21*`; environment `JAVA_HOME=~/jdk-21* ORG_GRADLE_PROJECT_noRecompile=1
  ORG_GRADLE_PROJECT_mcModsDir=run/ci-mods GRADLE_OPTS="-Dorg.gradle.daemon=false -Xmx1200m" INCOMING_SOFT_HEAP=1536m`,
  then `tools/sandbox.sh start` / `shot` as on the laptop; one client at a time; copy frames back with `scp`.
- Full-pack frames (store and README shots, Voxy and shaders included) on its CPU: install the client with the pack's
  `tools/boot_check.py client … --world …` under `xvfb-run`, then start it on its own Xvfb with
  `MESA_GL_VERSION_OVERRIDE=4.6 MESA_GLSL_VERSION_OVERRIDE=460`: Ubuntu 24.04's llvmpipe offers only GLSL 4.50, Voxy's
  shaders fail and the game exits. Scenes by chat commands (XTEST keys), F1/F2 for frames; with Complementary a
  1080p frame settles in about a minute. netcup has Go (`go install` packwiz there; the laptop has none).
  Memory: the 1080p full-pack client on llvmpipe needs more than 6 GB in total (killed at a 6 GB cap with a 3.5 GB
  heap and at 5 GB with a 2.5 GB heap, both while loading), and an Incoming nuke adds more; an uncapped client with a
  5 kt nuke ran the host out of memory and two play servers died on their watchdog. Run it only as a capped user
  service (`systemd-run --user -p MemoryMax=<free − 4 GB> -p MemorySwapMax=0 -p OOMScoreAdjust=1000 …`), and only
  when that cap is above 6 GB plus room for the scene; otherwise do not run it there.
- Other work needing no GPU (probes, dumps, builds, GameTest; team.md Machines) uses the same clone and environment, one
  heavy JVM at a time beside the CPU client, at the lowest CPU priority (`nice -n 19`, Gradle `--max-workers=4`): the
  play servers keep their cores. Start it only when `free -m` leaves its heap (GameTest: a quarter of RAM unless `-Xmx`
  is given) plus the 4 GB reserve, and `df -h ~` has room for what it writes (world copies, frames).
- The laptop reaches it with `ssh vps` (Tailscale, user ubuntu). Slow Tailscale upload: check the laptop's wlan IPv6
  MTU first (a mobile router announces 1280; `nmcli` ipv6.mtu 1480 on that connection fixes it). Downloads through the
  tailnet carry about 2 MB/s, through netcup's public address 12–16 MB/s (the route players use): a laptop client
  measuring a netcup server tunnels over the public address (`ssh -o HostName=<public IP> -L …`), or the tailnet paces
  what players get faster.
- A netcup Remote Control session starts only on Artem's message in that thread, hears only his messages and returns
  text only; stop it once its task is done (it answers every message and burns quota); a replacement first checks for
  the old process and its jobs.

## Crafty container
- `~/airstrike-server/crafty/docker-compose.yml`, container `airstrike_crafty`. Game ports are published there, TCP and
  UDP (Sable syncs sub-levels over UDP on the game port); the panel and the Almighty bridge on loopback only. Changes
  to it recreate the container (`docker compose up -d crafty`), which stops every server: stop them first through
  Crafty, then start them again; Crafty does not start them by itself. A changed container address needs
  `tailscale serve --tcp 25571` again.
- Simple Voice Chat needs one UDP port per server, published in the compose file: 24454 (25565) and 24456
  (25567), each set as `port` in that server's `config/voicechat/voicechat-server.properties`. It cannot share the game
  port: Sable holds UDP there. Check: each server's log says "Voice chat server started at port <its port>".
- `sysctls: net.ipv4.tcp_notsent_lowat=16384` caps unsent data per game socket at 16 KiB (the host default is
  unlimited). Without the cap a far-terrain or LOD burst queues megabytes in the socket ahead of movement and
  keepalive packets, which then wait 50–200 ms on a mobile line. With it, the kernel stops taking new data at the
  limit (kernel `Documentation/networking/ip-sysctl.rst`, tcp_notsent_lowat; default UINT_MAX), so the server keeps
  the queue and urgent packets are not stuck behind it. 16 KiB is Cloudflare's tuned value for low-latency streams
  (blog "HTTP/2 prioritization with NGINX"); Docker sets namespaced `net.*` sysctls per container (`docker run
  --sysctl`). Check:
  `docker exec airstrike_crafty cat /proc/sys/net/ipv4/tcp_notsent_lowat` prints 16384.

## Crafty play servers
- One play server, 152.53.87.3:25565 (Crafty "Open Skies"), keeps every map on a shelf: `<server>/maps/<map>/`
  holds a complete map (world with its `lss-lod` store and
  `xaeromap.txt`, plus its MapSyncer tiles in `server_map_cache`), and
  `server.properties` `level-name` points at the active one. `~/airstrike-server/bin/maps` (`status`, `list`,
  `switch <map>`, `reset <map>`, `new <name> <golden>`; README beside it) does every change; a switch keeps the map
  left behind, a reset restores it from its golden. Each map has its own world seed and Xaero id: clients keep far
  terrain per address and seed (Voxy, LOD Server Support) and maps per Xaero id, so maps on one address never mix,
  and a clone of another map gets a new seed and id.
  `maps list` marks each map ready or NOT READY. The pack has MapSyncer 1.0.4beta2 again (30.11; 1.0.3 was removed
  29.11 for 6 GB client heaps, which 1.0.4 fixes): players get the whole server map on M. 25565's
  `config/mapsyncer-server.toml` needs `incrementalUpdateMode = "SCHEDULED"` (with `DISABLED`, 1.0.4 sends nothing
  on join); MapSyncer regenerates changed regions at 25565's start, daily at 04:00 and on `mapsyncer generate`.
  A map's `server_map_cache` is a real folder of its own (with a symlink MapSyncer syncs 0 tiles); the active
  map's cache sits in the server root. A switch stamps one tile, not all, so it does not make every client
  download the whole map again. A map or golden whose cache was not made by the pack's MapSyncer is NOT READY. LOD Server Support drops a map's LOD store when the block registry
  changes (a pack update), so the hourly user timer `maps-prep.timer` rebuilds stale inactive maps and goldens (LOD
  store, MapSyncer tiles) on the
  prep server 25572, never on 25565 or the active map; the active map rebuilds its LODs at its own restart (about
  10–16 min). `maps` keeps the feedback gamerules (`sendCommandFeedback`, `commandBlockOutput`, …) at vanilla
  defaults on every map and golden.
  The Almighty game master of 25565 is a clean install of Almighty's archive by its INSTALL.md (Artem, 07.12: every
  Almighty setting at its default except the settings below; only the ElevenLabs key and the Claude account carry over between installs). GM
  host (Node): `~/almighty` links to the unpacked archive's `almighty/` (in-place update archives copy their changed
  files over it) with `mcp/gm/host` built (`npm ci && npm run
  build`); settings `~/host.toml` from `host.example.toml` with only `url` (`http://127.0.0.1:25650`), `token_file`
  (25565's `config/almighty/token`) and `state_dir` (`~/.local/state/almighty-gm-host`; failures in `host.jsonl`
  there) set. User unit `almighty-gm-host` (the archive's unit, plus a MemoryHigh 6G / MemoryMax 7G drop-in for the
  shared host) starts it through `~/.local/libexec/almighty-gm-host.sh`, which exports `CLAUDE_CODE_OAUTH_TOKEN` from
  `active.token`; a restart touches only the GM. Minds run in boxes with Claude Code's toolset: bubblewrap, socat and
  ripgrep are user-local in `~/.local/pkg` (links in `~/.local/bin`), boxes need unprivileged user namespaces
  (`kernel.apparmor_restrict_unprivileged_userns = 0`, set by Artem as root, kept in
  `/etc/sysctl.d/60-almighty-userns.conf`; without it the host reports "No workspace boxes"). Check:
  `node dist/src/main.js --config ~/host.toml --check` (every line `ok`) and console `/almighty minds` ("host
  connected"). netcup has no `unzip`: unpack archives with `python3 -m zipfile -e`.
  The host and the failover unit below are enabled only while 25565 runs: with 25565 stopped both are disabled
  (`systemctl --user disable --now almighty-gm-failover almighty-gm-host`), and they are enabled again right after
  25565 starts (`systemctl --user enable --now almighty-gm-host almighty-gm-failover`).
  The ElevenLabs key for the GM's voice is 25565's `config/almighty/voice.key` (mode 600; log "Almighty voice:
  elevenlabs key loaded"); save it before a reinstall and put it back after the first start.
  Non-default settings: 25565's `config/almighty-common.toml` sets `[bridge] host = "0.0.0.0"` and
  `allow_plain_http_off_loopback = true`, because the mod's default 127.0.0.1 is the Crafty container's own loopback
  (Almighty's hosting guide names this case); Docker publishes 25650 on the host's loopback only, so the plain-HTTP
  warning in the log is expected. `[minds] quiet_s = 0` there too, as Almighty's update instructions set it.
  `config/almighty/policy.toml` has `identity = "offline"` (Artem, 04.12 and 07.12):
  with `online-mode=false` the default `auto` verifies nobody, so even the owner would be a guest; the whitelist and
  TrueUUID guard logins, so names are trusted (applies live with console `almighty reload`). The owner is set in the
  server console (`almighty owner add ZentixUA`); rights and tone Artem gives the GM himself, in words.
  Claude account: Artem's claude2 or claude3, whichever has quota. Their `claude setup-token` tokens are
  `~/.config/almighty-gm/claude2.token` and `claude3.token` (Artem's; never opened, printed or copied);
  `active.token` is a symlink to one of them, read by the host's wrapper.
  `~/airstrike-server/bin/gm-account status|claude2|claude3 [reason]|check [account]` shows or switches it (switch:
  repoints the symlink, restarts only the host, logs time and reason in `~/.local/state/almighty-gm/accounts.log`).
  Failover: user unit `almighty-gm-failover` (`gm-account watch`) follows the host's `host.jsonl` and journal; on a failed model turn
  it checks the active token with one tiny Haiku request (one check round per 10 min at most) and, when it is out of quota
  ("You've hit your … limit") or rejected (401), switches to the other account if that one answers. Both out: it
  stays and logs it. The GM has no `maps` command.
  `~/airstrike-server/bin/airstrike-world` still calls a deleted old clone and `gm-token` for its bridge reload:
  repoint it to `~/almighty` and the new token before using it.
  25567 is Artem's separate Silo build server; the play server's `silo` map is a snapshot of it.
- `maps list` marks a map or golden NOT READY when its world lacks `xaeromap.txt`, its `lss-lod` store was built for
  another block registry (LOD Server Support drops such a store at start and rebuilds it, 10–16 minutes of empty far
  terrain, measured on the maps), or its feedback gamerules (`sendCommandFeedback`, `commandBlockOutput`,
  `logAdminCommands`, `showDeathMessages`, `announceAdvancements`, `reducedDebugInfo`) differ from vanilla; switch,
  reset and new set those gamerules to vanilla and refuse a map without `xaeromap.txt` or with a stale store. The hourly user timer `maps-prep.timer` (`maps prep`) rebuilds stale stores of inactive maps and goldens on
  the hidden prep server 25572, never on 25565 or the active map, and skips its run while anything else holds 25572.
- online-mode=false + TrueUUID (licensed players verified via Mojang, unknown names offline only), whitelist, op only
  ZentixUA; plain offline mode on a public IP is unsafe. A new player gets the right UUID in
  `config/trueuuid-registry.json` (Artem's brother plays with an offline UUID registered there). The Crafty panel is tailnet-only; its admin
  password file is never copied.
- Stops, restarts, world resets or deletions of any server, and starting a public one, need Artem's own line in the
  working thread.
- Golden worlds ship pre-generated chunks plus a prebuilt LSS store (`<world>/lss-lod/`, SQLite, copied with the
  world): Chunky on a prep server, then `/lsslod store backfill start` (never while Chunky runs). The store drops
  itself on registry drift; `maps prep` (above) rebuilds it. A golden reset bumps .mca header stamps of changed chunks (reset.sh /
  mark_stale.py), or clients keep blasted LODs.
- `reset.sh` copies golden before it deletes the played world, then starts a background `--stage` that makes another
  full golden copy for the next reset: on a nearly full netcup disk both fail (a half copy fills the disk under
  running servers). Check `df -h ~` first; with less free than golden plus a margin, compare, delete the played world,
  then copy (mark_stale plan kept in memory) and skip the stage.
- Every Crafty server's `start.sh` (and `~/airstrike-server/template/start.sh`) installs the pack with
  packwiz-installer from `https://raw.githubusercontent.com/zentixua/open-skies-friends/main/pack/pack.toml`. A
  server still on `zentixua/open-skies/…` gets the public Open Skies pack (since 24.11; without our extras: friends
  cannot join). Moving a server: replace the address in its `start.sh` (takes effect at its next start;
  the same pack, so no restart is needed for the move itself).
- packwiz installs only mods on a server, not the loader: when `pack.toml` changes `[versions] neoforge`, install that
  NeoForge on each server with the official installer (Artem's line).
- Artem's playing Prism instance is never edited, not even for a test: its pack auto-update stays on. A test build
  (`X.Y.Z-rc.N`) for him goes into a copy made with Prism's own "Copy" (name it `Open Skies RC`), never into the
  original; clear the copy's PreLaunchCommand (packwiz would add the pack's jar beside the test one) and delete the
  copy after the release. A test build on a server needs packwiz disabled in its `start.sh` with a backup; restore it
  with the release. Clients and servers on different Incoming versions cannot connect (NeoForge refuses them).
- Play servers run without `MaxTenuringThreshold=1`/`SurvivorRatio=32` (early promotion doubled heap peaks).
- `airstrike-world reset tiktok` deletes the played world; never say it is kept.

## Laptop
- Remote Control is the only way into the laptop from the cloud or netcup. Its Claude app can stay online in Tailscale
  yet stop picking up Remote Control sessions; new sessions then wait in their queue (up to 24 h) and nothing on the
  laptop is reachable: it answers `tailscale ping` from netcup, but every TCP port is refused (no sshd, no Tailscale
  SSH). Recovery is restarting the Claude app at the laptop. A fallback shell needs Artem at the laptop once:
  `sudo tailscale set --ssh` plus a Tailscale ACL rule allowing netcup → laptop SSH.
- TikTok recording: `mc-vertical` (~/.local/bin) toggles a borderless 9:16 Minecraft window; the «OBS TikTok»
  desktop shortcut records, F9 starts.
- Friends' PCs are 1.5–2× weaker than Artem's laptop: frame-cost limits must hold there (Artem, 02.10).
