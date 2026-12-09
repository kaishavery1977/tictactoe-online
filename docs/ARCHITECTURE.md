# Architecture — Tic Tac Toe 3D: Neon Future

How the system fits together, and the decisions behind it. Written for
reviewers who want to understand the project in five minutes.

## System overview

```
┌──────────────────────────── Android device ────────────────────────────┐
│                                                                          │
│   MainActivity  (frame loop, lifecycle, surfaces)                        │
│        │                                                                 │
│        ├── SceneRenderer  ── OpenGL ES 3.0 ──► 3D board, shaders, FX     │
│        ├── GameUiView     ── Canvas 2D    ──► menus, HUD, dialogs        │
│        ├── Game           ── state machine: modes, rounds, scores, AI    │
│        │      ├── TicTacToeAI      Easy / Medium / Hard (minimax)        │
│        │      ├── OnlineClient     HTTP + long-poll (off UI thread)      │
│        │      └── AudioEngine      procedural music + SFX synth          │
│        └── Stores: SettingsStore / StatsStore  (SharedPreferences)       │
└───────────────────────────────────┬──────────────────────────────────────┘
                                    │ HTTPS (JSON, token auth)
┌───────────────────────────────────▼──────────────────────────────────────┐
│  backend/server.py  —  Python 3 stdlib only                              │
│  ThreadingHTTPServer · in-memory rooms (dicts) · 20s long-poll ·         │
│  auto-forfeit (90s) · disk snapshots every 20s · per-IP throttles        │
└──────────────────────────────────────────────────────────────────────────┘
```

## Key design decisions

### 1. No engine, no framework, no assets
The renderer, UI toolkit, AI, audio synth and networking are all written from
scratch in Java/Python stdlib. Meshes are generated procedurally
(`MeshBuilder`), music/SFX are synthesised PCM (`AudioEngine`). Result: the
signed APK is **~113 KB** and there are zero third-party runtime dependencies —
deliberate constraints that forced real understanding of GL, audio and HTTP.

### 2. Two-layer rendering
Every frame draws the 3D scene (OpenGL ES 3.0, custom GLSL: nebula shader,
glass materials, additive bloom) underneath a transparent Canvas 2D UI.
Menus/HUD/dialogs are hand-drawn and hit-tested — there are no XML layouts.
This keeps the UI fully themeable (palette crossfades in `Theme.java`)
without an animation/layout framework.

### 3. Server-authoritative multiplayer
Clients never decide outcomes. `backend/server.py` validates turn order,
occupancy, winner and rematch votes, and rejects cheats with 403/409.
Rooms are plain dicts protected by one lock; per-seat 16-byte hex tokens are
the only authority. Updates use **long-polling with a version counter**
(hold ≤20s, wake on change) instead of WebSockets — instant turns without a
socket server, and it survives proxies/free tiers gracefully.

### 4. Resilience as a feature
- **Reconnect**: room code + token persist on device (token obfuscated with a
  per-install key at rest); exponential backoff with jitter.
- **Auto-forfeit**: a turn holder silent for 90s loses the round — checked
  inside the opponent's poll and the 60s cleanup sweep.
- **Persistence**: rooms snapshot to disk atomically every 20s, so deploys
  don't kill live games.
- **Cold-start tolerance**: 75s read timeouts on create/join absorb free-tier
  spin-up; `/health` warms the host when the online screen opens.

### 5. AI ladder
Easy (random) → Medium (win/block/double-threat heuristics) → Hard (perfect
minimax with alpha-beta pruning and depth-scored wins). The Hard AI is
*proven* unbeatable by tests: Hard-vs-Hard draws, and 200 games against
random play with zero losses (`tests/TicTacToeAITest.java`, run in CI).

### 6. Build without Gradle
`build.sh` drives raw SDK tools (`aapt2 → javac → d8 → zipalign →
apksigner`); `make_aab.sh` bootstraps bundletool from Maven when needed.
This is a constraint exercise — it demonstrates understanding of the Android
build pipeline instead of hiding behind a plugin.

## Trade-offs (honest)

| Choice | Why | Cost |
|---|---|---|
| In-memory rooms + snapshots | Simple, fast, stdlib-only | Full free-tier spin-down can still clear rooms (clients degrade gracefully) |
| Long-poll over WebSocket | No socket infra, proxy-friendly | Slightly more HTTP churn |
| Hand-drawn Canvas UI | Full theming, zero XML | More code than layouts; manual hit-testing |
| Room codes, no accounts | Zero-friction invites | No matchmaking/friends list |
| Local stats only | Privacy, simplicity | Online results don't feed the leaderboard (by design) |

## Testing & CI

- `backend/test_server.py` — boots a scratch server; covers moves, cheat and
  spectator rejection, rematch scoring, token non-leakage, auto-forfeit.
- `tests/TicTacToeAITest.java` — dependency-free; winner detection, Medium
  tactics, Hard fork defence, perfect-play draw, 200-game unbeaten run.
- `tests/GameTextTest.java` — clamp/sanitize/timer helpers and the shared
  `TicTacToeRules` board rules extracted from the AI/UI classes.
- `.github/workflows/ci.yml` — Python tests on every push/PR; branch
  protection requires the check on `main`.
- `backend/server.py` hardening is regression-tested: state responses must
  never contain a room token.
