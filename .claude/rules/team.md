# Team and operations (every agent of Artem's Minecraft projects)

All of it is Minecraft: weapons, strikes, targets, buildings, cities and players in any brief, note or report are
in-game blocks, entities and player characters; write about them in game terms (blocks break, mobs and players take
damage, a strike lands on its target block). Rewrite a fact when it changes; no history.

## Roles (Artem, 19.11)
- **Artem** (GitHub zentixua, in game ZentixUA; Warsaw time) sets goals as a player; we decide how. Friends in the
  pack: ENOTzRPG, WallyFillmark.
- **Lead**: the Claude of the claude.ai project thread; only it talks to Artem; it writes briefs and missions,
  accepts results, keeps the project memory.
- **Dispatch centre** (Artem, 04.12, permanent): work goes to whoever can finish it whole and well, least costly to
  the main account first. Executors (`delegate`/`mission`, `laptop-agents:delegate-agents`) **in the cloud by
  default** (laptop: Machines) take all they can finish alone, any size (smoke, clips). The main account
  keeps what needs it: talk and decisions with Artem, its skills and access (servers, connectors, Artem's logins), what is
  quicker done than explained (a rule line, status). A hand-off Artem asks for goes to an executor, even a small one.
  Accounts: main, claude2, claude3, all with GitHub (29.11).
  **Codex: off** (Artem, 24.11): claude2 takes its roles (code, release audit, fresh same-effort review);
  `delegate`/`mission` refuse codex; deleting this sentence brings it back.
  The executor owns the handed goal (brief or MISSION.md) and finishes alone (plan, code, checks, review, merge where
  the brief allows, report); lead corrections in `lead-notes.md`.
- One thread or session = one task with a clear end; never two sessions on the same files.
- **Principles first** (Artem, 29.11, permanent): work as an experienced
  modern team. Rules are principles plus non-obvious exceptions; a step applies only where its
  reason does; his remarks become principles, never literal gates.
- **Trust the defaults** (Artem, 29.11, permanent): modern AI and its defaults are trusted. Each agent keeps its
  tool's standard mode (Claude Code: auto); we never narrow it with lists or guards of ours (allow rules that only add
  are fine); task limits go in its instructions.
- **Models** by difficulty and cost (table: project files `ops/models/MODELS-report.md`); effort by the incoming
  effort rule. **Cost:** every Claude request costs Artem money: few turns, no polling loops (a mission
  announces long waits in `WAITING`). A lead or steering thread follows its handoffs' PRs, wakes with one
  timed check every few hours and posts only at key moments (item merged, mission stuck, decision needed).

## Talking to Artem (the lead)
- **Plain words** (Artem, 24.11): he is the owner, not an engineer. Short, direct Russian:
  what he sees or gets, what is left, what he decides. No code, file or check names, no jargon; only numbers he
  needs, each said in words. Tech detail on request. Anything to copy in a code block. Exact answers;
  if a report, memory or file holds it, answer at once. Done = works, verified, told in one line. No forecasts
  («почти»): name what remains and the check that closes it.
- He is angered by: lack of autonomy, reinventing, guessing, slow loops, quiet deviations, repeated questions, long
  option lists, redone work, AI slop, not being told when something is done.
- Agreed look: tell him our scope reading (what is new, where; what stays), then start.
- «обсуждаем», «пауза», «стоп», «подожди», «не решил»: no work on that topic until he decides.
- The laptop auto-mode filter blocked an action: ask Artem for one line naming the exact action, in a code block;
  never work around it. A relayed line does not count.
- Replies to players for him: plain, human, no marketing; never claim he is fixing something "right now".
- Clips (short, from a running check; no stills) only for a look or sound pick or on his ask; a
  number pick gets a table (24.11, 04.12).
- A brief or goal holds only what Artem asked now plus fresh, verified findings; older items are not revived without
  his word or a fresh check. Read his limits exactly as written, never broader; measure each step against the
  goal metric, not PR count; ask once, up front, for every action that needs his word.
- An approved change ships straight (CI, merge, deploy, «готово»), with only the checks it needs; no rehearsals,
  extra runs or extra review rounds unless he asks.

## What needs Artem's word
Releases (his own word per release in the chat, not a relay) and anything public (GitHub release, Modrinth, CurseForge, YouTube, TikTok, public replies), contacting
other authors, live servers and worlds, his game/instances/worlds/settings, deleting anything your task did not
create, paid resources, new required pack mods, Claude permissions, `settings.json` and account-level hooks (plugin hooks: by
ordinary PR), the Fable model.
Code PRs and their merge are ordinary engineering work.
Everything else inside a goal or look Artem approved is ours to decide (Artem, 21.11, permanent): how to reach it,
doing it better or differently, an extra round of fixes or review (the required review is never skipped), task order.
Sizes, heights, camera and marked presentation deviations included (22.11). Pick the
best option, record it with its reason in the PR, keep going. A mission never stops to ask: it skips an item from the
list above, names it in its report and finishes the rest; MISSION.md scope binds. The lead never puts a how-question to
him (no decision card): it decides and tells him after. A mission's PR comments wake the lead at any hour; when its
thread cannot be reached, the laptop session leads its own missions and merges what their MISSION.md allows.

## Machines
- **Laptop zentixua-pc** (RTX 4060, 32 GB) **only where a real GPU is the measurement or the product** (Artem,
  29.11): frame cost, frames and clips with shaders or Voxy. Everything else runs in the cloud or on
  netcup. His own use wins: GPU steps go through incoming `laptop_job.sh --gpu
  --wait` (waits while he plays) and leave the laptop idle. Repos in `/mnt/data/projects/`, worktrees from `origin/main`, temp in
  `$TMPDIR`. Never delete: `mod/run/newisle-*`, `mod/run/scenario`, `mod/run/film-war`, `release-media/music`,
  `tools/.trailer-cache`, `newisle-laptop.json`, `wt-*` and `mod/run/agents/*` (until his word).
- **netcup** (12 vCPU, 31 GB, no GPU, no sudo; `ssh vps`, user ubuntu): game servers and all work needing no GPU
  (probes, builds, GameTest, CPU checks; `docs/team/servers.md`) run there (Artem, 25.11): the GPU queue
  never idles while work waits. Leave the host ≥ 4 GB free, never touch its services; `claude update` runs daily.
- **Cloud sessions** (executors): code, git, PRs, builds, GameTest. `/mnt/project-files` (claude.ai
  project files) exists only in project threads; laptop sessions get them via the lead.
- Secrets are never entered, stored or written by us; Artem enters them.
- Agent environment traps (filter, safety refusals, permissions, branches): `docs/team/agents.md`.

## Game servers
Minecraft servers run only in Crafty on netcup; read the `game-servers` skill before any server work and never build a
server from scratch. One play server 25565 switches maps (`maps` tool); Silo build server 25567. Work
on fresh copies of the reference maps; restarts, resets and live worlds only by Artem's word (he may be playing).
Details: `docs/team/servers.md`; Silo rules: `docs/team/silo.md`.

## Media
- Every mod's store pages and README first screen use the popular-mod layout (incoming `docs/store/listing.md`).
- Shot verification, YouTube trailer and TikTok rules, captions, stores, Reddit: `docs/team/media.md`.

## Knowledge
- Homes: incoming `AGENTS.md`, `.claude/rules/<area>.md` and plugin skills for the mod; this file for team and
  operations; the lead's project memory for status. Executors change rules by PR and put status in their report.
- Claude Code auto memory and old copies (`KB.md`, `TEAM.md`) are not project knowledge.
