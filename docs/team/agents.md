# Agent environment (team reference; rules in .claude/rules/team.md)

- Codex, when it is on (team.md), reads a generated copy of team.md, `~/.codex/AGENTS.md`.
- A laptop thread shown offline or silent usually dropped from idling: message it.
- The laptop auto-mode filter judges each action, case by case. Observed: the lead's relays alone start and continue
  delegated tasks, update the plugin and merge plugin PRs; it refuses branch deletion, `.claude/settings.json`
  and frame pushes, and server actions need Artem's own line: ask for those up front, for the whole scope. A quiet
  laptop session is checked by its processes and service state, not its last report.
- Laptop `~/.claude/settings.json` allows `delegate` (`permissions.allow`, Artem, 23.11): agents start,
  continue and stop executors themselves; Artem never runs them by hand. Other filter refusals still need his line.
- The laptop lead is a Remote Control session bound to one project thread; another thread's cross-session message to
  it is refused. A new thread that must steer the
  laptop starts its own session (`start_remote_control`, folder from `list_devices`, carrying Artem's line), approved
  once on a card. Executors cannot read project files: what they need goes on a git branch (skill
  `delegate`), on the laptop its lead may copy it in (read_project_file).
- Project threads run in auto mode (bypass/dontAsk ignored); auto mode drops broad allow rules and every Agent/Monitor
  allow rule. Agent writes to `.claude/settings.json` are blocked as self-modification even after Artem's «да»: send
  him the exact text and the GitHub edit link.
- A safety refusal (`safeguards_refusal`, or "a safety check separate from auto mode blocked this request") is the API's
  check of the whole conversation, its startup context included (AGENTS.md, team.md, hook output, auto memory, the
  brief). Never retry, rephrase or split the refused request to get it past the check. Report it to the
  lead with the session's start time and first prompt. The lead looks for text in that context that reads as
  real-world harm once the Minecraft frame is stripped (people killed, a building with people inside as a target,
  weapon effects on humans) and rewrites it at its home in game terms without changing what it means: blocks break,
  mobs and players take damage, the strike lands on its target block. A fresh session follows only once that text is
  fixed, or on Artem's word; blocked again: stop and tell Artem (04.12).
- Cloud threads cannot delete GitHub branches (proxy 403); a netcup session with `gh` can
  (`gh api -X DELETE repos/zentixua/<repo>/git/refs/heads/<branch>`) after Artem's line. Merged heads auto-delete.
- Through the cloud proxy, wait for a release jar with a GET (`curl -fsSL -o …`) or the run status, never `curl -I`
  (HEAD loops on the redirect). Cloud sessions get 403 editing releases and repo settings.
- Keep the `incoming` plugin (marketplace `zentixua-incoming`) enabled on Artem's claude.ai account: it brings the hooks
  that point at area rules and tell of outdated ones. Skills come from the repositories attached to the project
  (`.claude/skills`), from the branch checked out; a thread starts on `main`, and after the checkout of another branch
  that branch's skills appear.
- «Сделай перезагрузку» / «генеральная уборка» (Artem, 01.10): every working thread stops (WIP pushed to its own
  branch, handoff ≤ 60 lines in the project files' `handoff/<task>.md`); one cleanup thread sorts the project files
  (move to `archive/`, never delete; README index) and closes superseded PRs with a reason; laptop cleanup never
  touches the keep-list or his game, worlds, settings; the lead rewrites project memory; open tasks restart from the
  handoffs.
- File exchange: `/mnt/project-files` is the claude.ai project storage, mounted only in cloud sessions.
  Laptop → project files: SendUserFile (lands in the root, subfolders dropped); the laptop reads them with
  list_project_files/read_project_file. A cloud thread linked to the laptop reads and writes laptop files directly.
  Big files go through netcup.
- Frames or clips for Artem's review go in a private claude.ai artifact (made by the session that has them), its link
  posted in the thread; never pushed to a branch: the auto-mode filter refuses that as leakage, in a public or a private
  repository, and SendUserFile from a laptop session reaches only that session's desktop chat, not the project.
- A repository's worktrees share one stash list: never `git stash` in a laptop worktree. A `pop` without an entry of your
  own pops another session's latest work into yours (restore it with `git stash store` from `git fsck --no-reflog`'s
  dangling commit). Swap a file with `cp` to test an old version, or commit work in progress to your own branch.
- Browsing for research on the laptop: Camoufox on a hidden/virtual display, never flickering on Artem's desktop.
- Laptop clock: `tsc=directsync` in /etc/default/limine keeps it right; his client logs are in local time.
- Weekly knowledge self-test (laptop `knowledge-check.timer`, fresh executor sessions, a fixed quiz): a failure opens the
  issue "Knowledge self-test failed" in this repository.

## Project memory

It holds what a new thread needs and no repository can tell: live status, pointers to files, Artem's decisions on work in
progress, trials already rejected, traps without a home yet, what waits for him. A lasting rule or fact goes to its
repository by PR, and memory then keeps at most a pointer: two homes drift apart, and a thread believes the wrong one.
- One file per subject, rewritten in place: the present state, no log of days. Its first line says truly what is inside,
  because threads choose by it what to read. About 4 KB; the index `MEMORY.md` under 12 KB, every link in it alive.
- A finished part keeps its decisions, traps and rejected trials; its story goes. A note that nothing needs any more leaves
  memory after a word-for-word copy in the project files, `archive/memory-<date>/`, compared with the original first: a
  move that loses nothing, so it needs no word of Artem's.
- Whoever finishes a piece of work cleans its notes; the weekly diagnostics check the rest.
