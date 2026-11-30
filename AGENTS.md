# Open Skies — Artem and friends' NeoForge 1.21.1 modpack

These project rules apply to every contributor, human or agent. Read this file in full before starting.

Our own "Open Skies" modpack in [packwiz](https://packwiz.infra.link/): Create, Create Aeronautics, Incoming,
Voxy long-distance rendering (through Roxy), shaders, replay recording, and Almighty on the server. See README.md
for the contents and installation. The mod is at https://github.com/zentixua/incoming;
the Almighty host bridge (server only) is at https://github.com/zentixua/almighty.

This repository, `zentixua/open-skies-friends`, is the friends' pack and the home of the team rules
(`.claude/rules/team.md`, `docs/team/`). It moved here from `zentixua/open-skies` on 24.11.2026 with its full history;
`zentixua/open-skies` is now the public Open Skies pack (English, a template for other pack makers).

**Public upstream: on** (Artem, 26.11.2026). The friends' pack is the public pack plus our extras: every public mod,
and on top of them our own (Almighty and ServerCore on the server, TrueUUID and LAN Server Properties for logins,
Flashback recording with Sinytra Connector, Essential, Vista with Moonlight and Iris Bonk, BSL and Solas
shaderpacks). Remote:
`git remote add upstream https://github.com/zentixua/open-skies.git`. Two public commits are recorded as merged without
their changes: `bcdf2ce` (the team rules moved here) by `git merge -s ours`, and `ca06b71` (the public switch) by the
0.3.0 merge, which took only its new mods and kept everything else of ours. Later public changes come by PR: merge
`upstream/main`, keep this repository's README, AGENTS.md, CI and tools, version line and friends-only mods and
configs. Take new public mods (with their keys in `keybindings.txt` and a README row) and public removals of public
mods; never a removal of ours. A shared `.pw.toml` in conflict keeps ours (the automatic update), then `packwiz refresh`.
A new public config is taken unless it changes a setting of ours (the public `voxy-config.json`, Voxy distance 12, was
left out in 0.3.0 for that reason). **Upstream PRs merge with a merge commit, never squash or rebase**: a squashed
merge loses the recorded join, and the next upstream merge would delete every friends-only mod and file. Files that
exist only for the public pack (`CHANGELOG.md`, `LICENSE`, `tools/check_sources.py`, `docs/` outside `docs/team` and
`docs/releases`) come along unchanged and are not used here. The automatic update keeps updating every Modrinth mod,
the public ones included.

## People and rules

- Author/host: **Artem** (GitHub zentixua, in-game ZentixUA). Friends: **ENOTzRPG**, **WallyFillmark**.
  Chat in Russian, briefly and to the point.
- **`pack/` on `main` is the live modpack**: players' auto-updating instances (Prism, packwiz-installer before every
  launch) and the dedicated server install it from `main` on their next launch. Only CI-verified changes and jars
  from published releases go into `main`. The exception: a jar of Artem's own mod that he hands over before its public
  release (testing with friends) goes into `jars/` (`jars/README.md`), linked by the commit that added it; once the
  release is out, the `.pw.toml` switches to it and the jar is deleted. The pack's own debug recorder (Open Skies
  Diagnostics, source `diag/`, README "Отладка") has no public release: its jar stays in `jars/`, rebuilt from
  `diag/` byte for byte (`cd diag && ./gradlew build`). Its uploads land on netcup (`diag-receiver.service`, port 25580,
  inbox `~/diag-inbox/`).
- **Updates are automatic** (`.github/workflows/update.yml`, `tools/update_pack.py`): every 3 hours it picks up new
  Incoming and Almighty releases and every Modrinth mod's latest version (Artem, 30.11: both packs always on the latest
  versions), as a new patch version with a
  generated README row and English notes. build.yml checks it on branch `pack-update`, then pushes that commit to
  `main` and releases it; no PR or review round (there is no authored code). A failed update opens the issue
  "Automatic pack update failed". Do not open pack PRs for a mod release; to get one in at once, run `update`
  manually. Pinned mods stay out: Voxy and Roxy (below) and Create, Sable, Create Aeronautics and Immersive Aircraft, which
  Incoming's and Almighty's GameTests pin; update those by hand in a PR together with the mods' dev pins. A mod on a
  release never moves to a beta or alpha (`update_pack.py stable`): Sodium pairs with Iris, and a Sodium build Iris does
  not support yet breaks shaders.
- Keep the modpack clean and reliable: standard mechanisms, no workarounds; other mods' settings stay at their
  defaults, and every file in `config/` needs a reason in README.md. Add a required mod only on Artem's instruction.
- Bump `version` in `pack.toml` for every change to the modpack's composition, and add a row to README.md's version
  table: all players must have the same set. Each new pack version also needs
  `docs/releases/<version>.en.md` with the English translation of that row; CI requires both.
- GitHub releases are automatic: a new `version` on `main` becomes release `v<version>` (downloads without signing in
  at `releases/latest/download/Open-Skies.zip` and `…/Open-Skies.mrpack`).
  Other public steps (Modrinth, etc.) require Artem's explicit instruction.
- Merge a ready PR yourself (as the task's owner; team roles: `.claude/rules/team.md`) after green CI and one review round by a model that did not write it. Review the diff
  and surrounding code, not the PR description. Only serious errors (wrong behaviour, a crash) block;
  everything else is optional.
- A commit ends with the `Co-Authored-By:` line of your own agent.
- **Languages (Artem, 26.10).** Everything in the repository is in English: code, comments, log messages, CLAUDE.md,
  `.claude/rules`, AGENTS.md, internal docs, `tools/`, CI, commits and PRs. English plus Russian only for what players
  need: the public docs (README, `docs/guide`, release notes, store pages) and the mod's interface (`en_us`/`ru_ru`).
  No mixing inside one file. Chat with Artem stays in Russian.

## Layout

```text
pack/                    ← the modpack: pack.toml (game and NeoForge versions), index.toml, mods/*.pw.toml and
                           shaderpacks/*.pw.toml (download sources and hashes), config/ (copied into the game as is)
tools/prism_instance.py  ← Prism instance that installs pack/ from main before every launch (Open-Skies.zip)
tools/pack_dir.py        ← game directory from pack/ without Prism (mods checked by hash), for Incoming client checks
.claude/rules/team.md    ← team and operations rules for every agent of Artem's projects (gate tools/check_team_rules.py);
                           docs/team/ — their references. Readers: claude.ai project threads (this repository as a
                           project repository), the laptop-agents hook (laptop clone /mnt/data/projects/open-skies-friends)
tools/check_loader.py    ← every mod (including nested jars) accepts the NeoForge version in pack.toml; a CI step
tools/boot_check.py      ← the modpack boots from scratch: server reaches "Done", client enters a world, client on
                           this server records a Flashback replay; CI job "Запуск с нуля" (client: Xvfb and Mesa);
                           manually: client in Incoming's nested KWin (see the script header)
tools/check_keys.py      ← the key layout (config/defaultoptions/keybindings.txt) covers every key the client registers
                           and no two actions fire on one key; boot_check.py --keys in "Запуск с нуля" (tools/keydump)
.github/workflows/build.yml  ← CI "Сборка модов": fresh index, .mrpack and Prism instance (artifact open-skies);
                               and "Запуск с нуля" (boot_check.py); a new version on main becomes release v<version>
                               with these files only if both pass (notes: README's version table row and
                               docs/releases/<version>.en.md); on pack-update it also moves the checked update to main
.github/workflows/update.yml ← automatic updates (tools/update_pack.py), see "People and rules"
```

Modpack address for packwiz-installer: `https://raw.githubusercontent.com/zentixua/open-skies-friends/main/pack/pack.toml`.
Instances and servers still on the old addresses (`zentixua/open-skies/…`, or `zentixua/airstrike-pack/…`, which
GitHub redirects there) get the public pack (since 24.11), without our extras; README "Переезд" moves them (one
pre-launch command line).
The modpack lives in `pack/`, not the root: repository files (README, CI, tools) stay out of the index and the game.

## Workflow

```sh
go install github.com/packwiz/packwiz@v0.0.0-20260906154125-ef87d964f8cb
cd pack && packwiz update <name>          # mod from Modrinth; exact version: packwiz modrinth add --project-id … --version-id …
cd pack && packwiz refresh                # hash index in the same commit (CI checks it)
cd pack && packwiz mr export              # .mrpack: one-time installation without auto-updates
python3 tools/prism_instance.py           # dist/Open-Skies.zip: new auto-updating instance
```

A new Incoming or Almighty release reaches the pack by itself within 3 hours (`update`); to start it now, run the
`update` workflow (GitHub MCP `actions_run_trigger`, workflow `update.yml`, ref `main`).

## Pitfalls

- The modpack's `config/fml.toml` keeps `maxThreads = 1`: NeoForge constructs mods in parallel, but Create 6.0.10
  registers items through tables that are not thread-safe. Occasionally startup crashes with
  `Trying to access unbound value … create:…` (README's contents section). Remove this only once Create fixes it.
- Roxy loads only `voxy-0.2.16-beta+1.21.11` (Modrinth `H3w2nVdU`): do not update Voxy until Roxy announces support
  for another version. Roxy and Voxy are optional, selected by default, and must be enabled or disabled together.
  Voxy is pinned (`packwiz pin voxy`): `packwiz update --all` leaves it alone.
- GitHub caches raw files for up to 5 minutes: immediately after a merge, `pack.toml` and `index.toml` may come from
  different commits. packwiz-installer reports an incorrect index hash ("Quit", launch again later).
  Restart the server ~5 minutes after a merge.
- The modpack does not select a shaderpack (`config/iris.properties` is absent: the player chooses;
  Artem's decision, 23.10).
- For Modrinth shaderpacks, packwiz writes `side = "both"` (their environment is unspecified); set it to `"client"`.
- Mods must have the correct `side`: the server installs the modpack with `-s server`, skipping `client` mods;
  server-only mods (Almighty) use `side = "server"`, so players do not download them.
- A client mod with its own entries in registries that the server sends to players (sounds, particles, entities,
  items) must also be installed on the server (`side = "both"`) if the mod supports it. After joining a server,
  client-only entries have no id, so packets containing them cannot be encoded. Flashback records sounds that the
  client plays itself, and recording crashed on Subtle Effects snoring (README's contents section).
  CI checks this: a client on the modpack server records a replay next to a sleeping villager.
- packwiz-installer removes only what it installed: when converting an instance from `.mrpack` to auto-updates,
  move `mods` aside (README.md), or an old jar with a different name would remain alongside the new one.
- Index paths cannot leave `pack/` (packwiz-installer discards extra `..`), and `pack.toml` contains the index hash:
  file contents cannot redirect the modpack to another address. Enter the new address in the instance's
  "Pre-launch command". Renaming the GitHub repository does not break the address: raw.githubusercontent.com
  also serves files under the old name.
- An instance with a different address in its "Pre-launch command" does not get the modpack from this `main`:
  replace the address there (README "Переезд") or reinstall it from `Open-Skies.zip`. packwiz-installer has no
  channel to show players a message, so a move is announced by Artem and by the release note.
