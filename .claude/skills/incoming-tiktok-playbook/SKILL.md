---
name: "incoming-tiktok-playbook"
description: "Makes and posts TikTok videos of the Incoming mod: idea and hook, editing to retention rules with an automatic check, post text, series schedule and analytics review. Use when planning, cutting, posting or judging an Incoming TikTok."
---

# Incoming TikTok videos

Goal: a video TikTok pushes beyond the test group. TikTok first shows each post to 400–650 random people (for a new
account, in the phone's country; ours is Poland) and pushes further only if they did not scroll away at once and
reacted. Follower count is not counted directly. So the main lever is the first 2 seconds, then completion, loop and
reactions. Everything below is checked by numbers from frames, game data and TikTok Studio, not by eye; by eye only
taste.

## Reference data

- **Our posts** (TikTok Studio, 17.10; table: `/mnt/project-files/tiktok-final/stats.md`):
  - "Shootdown" («Сбитие», 10 s, one shot): 805 views, retention at 1/2/3 s 69/48/39 %, average view 4.24 s,
    completion 8.9 %, likes 0.9 %, 0 follows. 758 views on day one, then 86 and 45. By frame: 0–3 s sky and city, drone
    under 2 % of frame width, explosion at 4.45 s.
  - FPV "Flybys" («Пролёты», 20.6 s, cuts on the phonk beat): 659 views, retention 68/34/22 %, average view 2.64 s
    (13 %), completion 1.45 %, likes 1.2 %, 0 follows. Two test waves (≈425 and ≈210), then zero.
  - Both: For You 82–95 %, Poland 78–92 %, 100 % new viewers, no penalties and no "AI" label. Sound
    «оригинальный звук – Incoming Mod», < 0.1 % of traffic from the sound.
  - Conclusion: more than half the test group left before second 2, and those who finished barely liked. Caption and
    tags are not the cause. One 10 s shot beat a 20 s edit on every number.
- **@oppencraftmod** (closest to us: air defense and missiles in Minecraft; last 10 posts, 17.10): 19–493 k views,
  likes 5.8–15.9 %. 9 of 10 use a TikTok sound (a known track or someone else's "original sound"); the only one with
  its own sound is the weakest (19 k). Screen recording without editing, 10–52 s. A post every 2–4 days, 15 posts in 47
  days; 02.09 and 04.09, on the account's 2nd and 4th day: 229 and 233 k (with a track). Captions in the developer's
  first person with a call to action: Discord, playtest, "stay for the announcement".
- **Niche** (19 videos of 61 k–2.3 M, analysed by frame and sound 14.10; table of 39 videos from 100 k:
  `/mnt/project-files/tiktok-browser-2026-10-14.md`):
  - 11 of 14 videos from 150 k show a line saying what this is in the first second: a question ("new air defense???",
    2.3 M), the weapon name with its model ("SHAHED-136", 1.0 M), an "X vs Y" pair (304 k), the effect's name (395 k).
    Four of five weak ones (61–129 k) open on a dark frame, a menu or a fade.
  - One shot without cuts is the norm: 8 of 14 have at most one cut per 15 s.
  - Length of videos from 150 k: 14–60 s, median 30 s; median of all 39 from 100 k: 19 s.
  - Median shares of views for videos from 150 k: likes 8.1 %, reposts 1.1 %, saves 2.2 %.
  - "Own sound in 34 of 39" was counted by the "original sound" label, which also marks other people's in-app sounds
    (Oppencraft: 6 of 10). The data do not prove own sound as the norm.
- **TikTok**: at most 5 hashtags per post. 2–5 posts a week get more views per post than one. TikTok removes reuploaded
  and others' content from For You.

## Video formula

Spectacle from frame 0 → something new at least every 3 s → the biggest event in the last third → 1–3 s after it → cut,
and the video starts again (loop). The viewer decides in the first second: frame 0 must already be beautiful and loud
(launch, fire, tracers, burst, siren), not a lead-in to it. A lead-in ("here it comes") does not work for us: fewer than
half watch until it.

## 1. Idea card: before filming and rendering

A missing field keeps the idea out of work:
```
Idea: <one sentence: what happens and how it ends>
On-screen line (whole video, up to 6 words): <MINECRAFT …, "X vs Y" or a question>
Frame 0: <what action is visible, its share of frame width>
Rhythm: <events with seconds, gaps ≤ 3 s>
Biggest: <event, second ≥ 0.6 of length>; after it: <what keeps growing for 1–3 s>
Loop: <how the last frame leads into the first>
Length: <s>
Sound: <game sound; popular in-app sound (which one) or an embedded track>
Source: <Flashback replay | live recording (projectile camera, binoculars) | Artem's recording>
Difference from previous posts: <one thing; analytics will test it>
```
Hooks that work in the niche: a question line or "X vs Y" plus action in frame; the weapon name for 0.8 s over a live
frame; action from frame 0 (launch, tracers, dive, burst, siren with the game's warning). Never open on an empty sky, a
distant dot in the sky, a fade, a logo, a menu, or an approach without the object.

## 2. Editing rules

| What | Rule |
|---|---|
| Frame 0 | The action reads: object in frame, at least 40 % visible, at least 3.5 % of width (≈ 38 px of 1080), and an event in the first second (fire, flash, large motion). No fade, logo or menu |
| Rhythm | No gap over 3 s without something new: launch, second projectile, approach, tracers, siren, burst |
| Biggest | The biggest event no earlier than 0.6 of length, but spectacle on screen before it too, not waiting |
| Tail | From the last big event to the end 0.8–3 s, at least sound delay + 0.5 s (sound 343 blocks/s) |
| End | Cut in motion: no fade (`--fade 0.15`), end card or logo. Last frame close to the first |
| Cuts | One shot by default (screen recording, like Oppencraft). Beat-cut editing lost to one shot for us. Cut only when without it a gap exceeds 3 s, at most once per 2 s |
| Length | 8–12 s while 2 s retention is below 60 %; then up to 20 s for one moment, up to 30 s with three or more escalating events |
| Sound | Deliver a version with game sound and no music (−14 LUFS, peak ≤ −1 dBTP). Artem adds music in the app at upload: a popular sound (For You tab of sounds or a niche track), game sound at about 30 % volume. An embedded CC BY track is the fallback if nothing in the app fits |
| Frame | 1080×1920, 60 fps, H.264/AAC. Keep the main thing clear of the UI: top 1/7, bottom quarter, right ~12 %. In qa.jsonl coordinates: x ≤ 0.75, −0.5 ≤ y ≤ 0.6 |

## 3. Automatic check: before every delivery to Artem

```sh
python3 /mnt/project-files/tiktok-skill/check.py video.mp4 --payoff <s> [--payoff <s> ...] \
  --seg <qa.jsonl>:<tick of the piece's first frame>:<length, s> [--seg ...]
```
- `--payoff`: seconds of big events from game data. Without them the check guesses them from sound and gives WARN.
- `--seg`: pieces in order, as in `cut.py`. Gives: hook, object, object placement clear of the UI, frames in smoke,
  inside blocks and with an unfinished world.
- The shot plan must carry the object (`subject.uuid`) and events (`keys`).
- FAIL: redo the edit, do not deliver. WARN: one line in the delivery saying why it stays.
- "Shootdown" checked retroactively: `tail_after_payoff 5.55 FAIL`.

## 4. Post

Text for Artem as code blocks; he publishes himself.
```
On-screen line ("Aa", white box, whole video, just below the tabs):
<MINECRAFT …>

In-app sound: <name of the popular sound or "own">; video sound ~30 %

Description:
<EN: one short line: a preview of the mod, open source, coming soon>
<RU: the same>
#minecraft #<weapon> #<weapon> #warminecraft #<topic>
<Music: "<track>" by <author>, CC BY 4.0 — only if a track is embedded>
```
- The caption does not describe what the viewer already sees; no fact lists or emoji (Artem's decision, 15.10).
- After the mod's release, "coming soon" → "free on Modrinth and CurseForge". Name no countries; weapons by real names.
- Cover: a frame of the biggest event with the text line.
- Pinned comment: a short choice answered in one word (`Next: Lancet or Grad?`); the next video is the answer.
- Settings: everyone can watch; comments, Duet, Stitch on; "Upload in high quality" on (for the first two posts the site
  serves only 540p from a 1080p file); "AI-generated content" and "commercial content" off.
- Time 16:00–19:00 Warsaw; one time for a series.
- Never delete or reupload. A redo is a new edit with a different opening.

## 5. Series and schedule

- Each post is a new test group; do not judge the account by two posts. 3–4 videos a week without pauses, at least a day
  apart, one moment per video. Nuke, ICBM and carpet bombing are for the trailer and release.
- One change per post against the previous one (hook, length, sound, time).
- A new account's test group is Poland (78–92 %): the on-screen line in English; the Russian caption line currently
  reaches 5–9 % of viewers.
- Shahed and Lancet have no flame after the booster: invisible at night. Night: missiles, Grads, fires, tracers;
  drones by day or at dusk.

| # | Video | On-screen line | Frame 0 → biggest | Length | Source |
|---|---|---|---|---|---|
| 1 | "Shootdown" redone | `MINECRAFT AIR DEFENSE vs SHAHED-136` | SAM launch close up → explosion at ≥ 60 % | 8–10 s | existing POV clips |
| 2 | Grad: 8 seconds | `GRAD STRIKE: 8 SECONDS TO HIDE` | siren and first bursts → 40 bursts all around at the end | 10 s | Artem's recording |
| 3 | City without power | `ONE MISSILE vs A CITY'S POWER` | night city, missile light → substation, blocks go dark | 12–18 s | replay |
| 4 | Shahed sound | `SHAHED-136 OVER YOUR HOUSE. SOUND ON` | drone close up by day → pass overhead, dive into the house opposite | 12–15 s | Artem's recording |
| 5 | Missile on a button | `I WIRED A CRUISE MISSILE TO A BUTTON` | hand presses button, launch → impact | 12–15 s | Artem's recording |
| 6 | Three distances | `MISSILE STRIKE FROM 100, 500, 1500 BLOCKS` | flash up close → farther, sound ever later | 20 s | replay |
| 7 | Air defense vs swarm | `MINECRAFT AIR DEFENSE vs 10 SHAHEDS` | launches and tracers → shootdowns ever closer | 20–25 s | replay |
| 8 | Lancet vs airship | `LANCET vs MY AIRSHIP` | Lancet camera in a dive → the craft falls apart | 15–20 s | live recording + replay |
| 9 | Bunker buster | `BUNKER BUSTER vs 30 BLOCKS OF STONE` | B-2 overhead → silence, burst in the bunker | 15–20 s | replay |
| 10 | Through Shahed's eyes | `WAIT FOR THE LAST SECOND` | Shahed camera over the city → last 1.5 s | 10–12 s | live recording + replay |

## 6. Analytics and what to change

- Measure at 2, 24 and 72 h. Collect everything ourselves, no screenshots from Artem: TikTok Studio is open in his
  Chrome (Claude in Chrome, logged into TikTok there). Read only: publish, edit or delete nothing, touch no settings.
  - Post list: `tiktok.com/tiktokstudio/content`, links `a[href*="/video/"]`.
  - Post: open `tiktok.com/tiktokstudio/analytics/<id>`. A screenshot there may hang (window in background); read via
    JS: take the page's `/aweme/v2/data/insight/` URL from `performance.getEntriesByType('resource')`, replace
    `type_requests` with `[{"insigh_type": t, "aweme_id": id}, …]` and call `fetch(url, {credentials: 'include'})`.
    Types: `video_retention_rate_realtime` (retention per second), `video_traffic_source_percent_realtime`,
    `video_view_realtime` (views per hour or day), `video_per_duration_realtime`, `video_finish_rate_realtime`,
    `video_new_follower_realtime`, `item_search_terms`, `video_viewer_location_percent_realtime`, `video_uv`,
    `video_like_distribution_realtime`. Penalties: the `/mod/v1/getPenaltyDetails/` response on the same page.
  - Another account: last 10 ids from `https://www.tiktok.com/embed/@<name>` via curl (19-digit numbers, date is
    `id >> 32`; the author and request ids are there too, discard them); counters, length and sound from the video page
    (`__UNIVERSAL_DATA_FOR_REHYDRATION__`, as in `stats.py`). The profile grid does not load in a background tab.
  - Public counters of our posts: `python3 /mnt/project-files/tiktok-skill/stats.py <link>` →
    `/mnt/project-files/tiktok-final/stats.jsonl`.
- One row per post in `/mnt/project-files/tiktok-final/stats.md`: date, video, length, editing, sound, hook type, views
  in 24 h, For You share, countries, retention at 1/2/3 s, average view, completion, likes, reposts, saves, follows.
- Working targets (recompute after five posts): 2 s retention ≥ 60 % is the first threshold, without it nothing else
  matters; up to 15 s: average view ≥ 70 % of length, completion ≥ 30 %; 15–30 s: ≥ 50 % and ≥ 15 %; likes ≥ 5 %,
  reposts ≥ 0.8 %, saves ≥ 1.5 %.

| What shows | What it means | What to change |
|---|---|---|
| 2 s retention < 60 % | frame 0 did not stop them | open on the most spectacular part, line from frame 0, shorter |
| Average view ≈ second of the big event | it is early, long tail | biggest in the last third, tail up to 3 s |
| Even decline, completion < 15 % | too long or empty | shorter, an event every 3 s |
| Average view > 100 % of length | the loop works | make this format a series |
| Good completion, likes < 3 % | no "wow" | bigger, camera closer, sound stronger |
| Reposts > 1 %, saves > 2 % | strongest signal | keep the same format |
| Under 1000 views, one or two waves then zero | the test group scrolled away | change opening and sound, not caption and tags |
| Phone country > 75 % | a new account's test group | normal; reach widens with retention |
| Sound < 0.1 % of traffic | the sound brings no viewers | try a popular in-app sound |
| Search > 10 % of traffic | the words get found | same words across the series |
| "AI-generated content" label | C2PA in project files | tell Artem; do not remove the label |

Judge after 24 h, not after an hour. Never delete a weak post: it is data.

## Where things are

- Editing: `/mnt/project-files/handoff/tiktok-edit/`: `cut.py`, `mix.py`, `onset.py`, `spec.py`. Check and counters:
  `/mnt/project-files/tiktok-skill/check.py`, `stats.py`. Post and Oppencraft numbers:
  `/mnt/project-files/tiktok-final/stats.md`.
- Filming from replays: incoming repository, `tools/clips` (`moments.py` → `plan.py` → `tools/replayscan` → `edit.py`).
  Filming on Artem's laptop (GPU, not while he plays) through incoming `tools/laptop_job.sh --gpu`. Jobs: `tools/laptop-jobs/`.
- Flashback does not record the projectile camera, binoculars or the remote's screen: only a live recording or Artem's
  screen recording.
- Music: in the TikTok app at upload (main path); embedded: Free Music Archive, only CC BY or CC0, author line in the
  description; always a version without music.
- Finished: `/mnt/project-files/tiktok-final/`: video, `-no-music`, `.txt`. Project storage files carry Anthropic's
  C2PA label: do not remove it.
