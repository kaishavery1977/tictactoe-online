# ghfind score plan — @kaishavery1977 (every dimension → excellent, honestly)

Source of every number below: ghfind's open-source deterministic scorer
(`FindAny/ghfind`, `scoring/src/score.ts` + `extract.ts`), and your live page
https://ghfind.com/u/kaishavery1977 (scored 15 Dec 2026). Recompute anytime:

```bash
python tools/ghfind_targets.py     # verifies 40.1 and prints all targets below
```

> **Hard truth first:** ghfind scores *public evidence* (age, merged PRs, stars,
> followers), not README formatting. No README edit can move Maturity,
> Ecosystem, or Community. Bought stars/followers, fork farms, and templated
> PR floods trigger penalties up to **−25** and violate GitHub's terms. The only
> legitimate path is the work below — the good news is your repos already max
> the one dimension a README *can* affect (see Original, substance = 1.0).

## Where you stand: 40.1 / 100 · Lv.40 Core Formation · #17,254 of 34,645 (beats 50.0%)

| Dimension | Now | Max | Gap | What moves it |
|---|---|---:|---:|---|
| Account maturity | **1.6** | 10 | −8.4 | Account age + years active (time only) |
| Original & Led Projects | **7.9** | 18 | −10.1 | Stars on your 5 project repos (substance already 1.0) |
| Contribution quality | **17.6** | 27 | −9.4 | Merged PRs (only your ArtVault so far), acceptance, issues |
| Ecosystem / maintenance | **0.0** | 20 | −20.0 | Merged *code* PRs into other people's repos ≥200★ |
| Community influence | **0.0** | 8 | −8.0 | Followers (log) + follower/following ratio |
| Activity authenticity | **13.0** | 17 | −4.0 | Contributions/yr, recency <90d, 4 activity types |
| Risk penalty | 0 | −25 max | — | Currently clean. Keep it that way. |

## Exact excellent targets (from the formula, verified by the script)

### 1. Account maturity → 9–10/10 — *time, don't break the streak*
`age/6 × 7 + span` (span = 1, 2, or 3 pts for 1, 2, 3+ active years).
Age 1y→2.2 · 2y→4.3 · 3y→6.5 · 5y→8.8 · **6y→10.0**.
Action: make at least one real contribution **every calendar year** (a gap year
freezes the span points; age points accrue regardless).

### 2. Original & Led → 16–18/18 — *earn stars on ArtVault / TicTacToe*
`logRatio(total★,5000)×7 + logRatio(top★,2000)×5 + 6×substance`.
Your substance is already **1.0/1.0 = 6 pts** (big repos, language, ≥20-char
descriptions, READMEs >800 chars with install/usage/features/test/screenshot,
pushed <180d) — keep every repo that way and push at least every 6 months.
Stars needed: 50 total/top 20 → 11.2 · 500/200 → 14.6 · **1,000/500 → 15.8** ·
**2,000/1,000 → 16.8** · 5,000/2,000 → 18.0.
Action: demo GIFs/videos, dev.to/Show HN/Reddit posts, college demo days —
each legit star from a real user counts in full only if the repo stays
substantive (don't let a thin new repo become your top-starred one).

### 3. Contribution quality → 24–27/27 — *broaden beyond your own repos*
`volume logRatio(merged PRs,200)×16 + acceptance×6 + issues logRatio(issues,100)×5`,
soft-capped by an evidence ceiling: with **zero** external PRs the ceiling is
~20 (you're at 17.6, near it). Ceiling rises with *effective* external PRs:
20 → 21.5 · **80 → 24.4** · 200 → 26.4 · ~400 → 27.0. Bonus +2 needs ≥2 code
PRs merged in a repo whose stars give prestige ≥0.5 (≈316★+) and scales to a
~10,000★ repo (prestige 0.80).
Action targets: **200 merged PRs total, ≥80 of them external, ~100 issues
created** (real bug reports on projects you use), keep acceptance near 100%
(submit only tested PRs — maintainer-closed unmerged PRs cost points).

### 4. Ecosystem / maintenance → 17–20/20 — *your biggest gap (−20)*
Counts only landed work in **other people's** repos with **≥200★** (docs-only
repos need ≥5,000★; ≤5-line trivial PRs are discounted/farmed signals).
Prestige per repo maxes at **12 merged PRs or 40 commits**; depth saturates
with total work; spread across repos and ≥6 months' tenure earn full weight.
Action targets, matched to your stack:
- *Flutter/Dart:* `flutter/flutter`, `dart-lang/sdk` (small tested fixes), `firebase/flutterfire`
- *Python games:* `pygame/pygame`, `panda3d/panda3d`, `python/cpython` (docs-with-tests counts poorly — ship code)
- *Android:* `androidx` samples/repos you actually use
Aim: **sustained code contributions to 5–8 repos ≥200★, including 1–2 repos
≥10k★, over 6+ months.** One merged PR in a 1k★ repo already lifts you well
off 0.0 — 0 is the only score that needs no effort to avoid.

### 5. Community influence → 7–8/8 — *real followers, healthy ratio*
`logRatio(followers,2000)×5 + ratio points` (max +3 when followers ≥ 2× following).
50 followers (≤25 following) → 5.6 · 100 → 6.0 · **500 → 7.1** · 2,000 → 8.0.
You currently follow ~nobody and have 0 followers — every genuine follower is
pure gain. Never follow-back-farm (following >2,000 with <30% of that in
followers zeroes the ratio points and flags follow-farming).
Action: post builds publicly (LinkedIn/X/dev.to), keep the profile README and
pinned repos current (people follow what they can understand in 10 seconds),
reply to issues on your repos fast.

### 6. Activity authenticity → 16–17/17 — *close, just add a 4th activity type*
`logRatio(contribs/yr,2000)×8 + 4.5 if active <90d ago + types×1.125` (max 4 types).
Now: 129 contribs, 3 types → 13.0. 500/yr + 4 types → 15.5 · **1,000/yr → 16.3** · 2,000 → 17.0.
Action: steady weekly rhythm beats bursts; add **PR reviews** on your repos /
others' PRs as the 4th type (commits + PRs + issues + reviews). Never go
>90 days inactive (recency drops 4.5 → 2.0).

## Realistic timeline (what "excellent" actually takes)

| Horizon | Do this | Expected score |
|---|---|---:|
| **Today** | Push improved profile README (this folder); fix pin order (below); keep repos substantive | 40.1 (unchanged — profile README isn't scored; it converts visitors → followers/stars) |
| **3–6 months** | First 3–5 merged code PRs in ≥200★ repos; 100+ followers from posts/demos; reviews habit; ~15–20 legit stars total | ~55–62 (Ecosystem +6–10, Community +5–6, Authenticity +2) |
| **12 months** | ~30 external merged PRs across 4–5 repos; 200 merged PRs total incl. own-repo work; 500 followers; 100★ total | ~68–76 |
| **2–3 years** | 80+ effective external PRs; a ≥10k★ repo contribution; 500★+ on your top repo; 1,000 contribs/yr | ~82–90 (Body Integration → Grand Ascension) |
| **~6 years** | Maturity reaches 10/10 with 3+ active years | 90+ only becomes *unlocked* — everything above must already be maxed |

## Do-not-do list (each one is a scored penalty, up to −25 total)

- ❌ Bought/gifted stars or followers, star-exchange circles (`possible_star_inflation`, `follow_farming`)
- ❌ Templated/trivial ≤5-line PRs into popular repos (typo/whitespace farming — `external_trivial_pr_count`)
- ❌ Batch PRs with near-identical titles (≥50% share to one external repo + ≥50% templated titles = flood suspect)
- ❌ Mass new repos/fork hoarding on a young account
- ❌ Letting PRs die unmerged in volume (rejection rate >50% is penalized)

## GitHub settings checklist (5 minutes, UI only — not in git)

1. **Pin order:** ArtVault → Tic Tac Toe 3D → Aqua Rivals 3D 2.0 → Aqua Rivals 3D → Aqua Rivals 2D.
   (Today the profile-README repo itself wastes a pin slot and `aqua-rivals-3d-2` isn't pinned.)
2. **Topics to add** (discoverability → stars/followers):
   - `tictactoe-online`: `opengl-es`, `android-game`, `minimax`, `multiplayer-game`
   - `artvault`: `supabase`, `ui-security`, `offline-first` ✓(have), `riverpod`
   - `aqua-rivals-3d-2`: `android-game`, `pyinstaller`
   Keep descriptions ≥20 chars (already ✓ on all repos) and a homepage URL
   per repo (ArtVault live app, TicTacToe demo — already the profile URL, set per-repo too).
3. **Profile status:** already "🎯 Open to Internships" ✓. Keep the company
   field (@college) — ✓ already set.
