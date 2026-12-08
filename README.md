# ðŸŽ® Tic Tac Toe 3D â€” Neon Future

<p align="center">
  <img src="docs/images/menu.png" width="300" alt="Tic Tac Toe 3D â€” Neon Future main menu">
</p>

<p align="center"><b>A native Android 3D tic-tac-toe game with a custom OpenGL ES 3.0 engine,<br>
three AI opponents, pass-and-play, and server-authoritative online multiplayer.</b></p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-2FE7FF?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/OpenGL%20ES-3.0-8B5CF6?style=for-the-badge" alt="OpenGL ES 3.0">
  <img src="https://img.shields.io/badge/Java-11-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java">
  <img src="https://img.shields.io/badge/Python%203-stdlib%20only-3776AB?style=for-the-badge&logo=python&logoColor=white" alt="Python stdlib only">
  <img src="https://img.shields.io/badge/APK-~113%20KB-5BFFC8?style=for-the-badge" alt="APK about 113 KB">
  <img src="https://img.shields.io/badge/Version-1.0.0-blue?style=for-the-badge" alt="Version 1.0.0">
  <a href="https://github.com/kaishavery1977/tictactoe-online/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/kaishavery1977/tictactoe-online/ci.yml?style=for-the-badge" alt="CI status"></a>
  <a href="https://github.com/kaishavery1977/tictactoe-online/stargazers"><img src="https://img.shields.io/github/stars/kaishavery1977/tictactoe-online?style=for-the-badge" alt="GitHub stars"></a>
</p>

<p align="center">
  <a href="https://github.com/kaishavery1977/tictactoe-online/releases/download/v1.0.1/TicTacToe3D-NeonFuture.apk"><b>â¬‡ï¸ Download the APK (latest: v1.0.1)</b></a>
  &nbsp;Â·&nbsp; <a href="https://github.com/kaishavery1977/tictactoe-online/releases/tag/v1.0.1">Release notes</a>
</p>

<p align="center">
  ðŸŸ¢ <b>Live backend:</b> <a href="https://tictactoe-online-3t9c.onrender.com/health">tictactoe-online-3t9c.onrender.com/health</a>
  &nbsp;Â·&nbsp; ðŸ“¦ Package: <code>com.neonfuture.tictactoe3d</code> &nbsp;Â·&nbsp; ðŸŽ¯ targetSdk 35 Â· portrait
</p>

> **No game engine. No web view. No Gradle. No assets on disk.**
> Every mesh is generated in code, every sound is synthesised at runtime, and
> the whole signed APK is **~113 KB** â€” because the renderer, UI, AI, audio mixer
> and networking were all written from scratch.

---

## ðŸ“‘ Table of Contents

- [ðŸŽ¥ Demo](#-demo)
- [ðŸ–¼ï¸ Screenshots](#ï¸-screenshots)
- [âœ¨ Game Modes](#-game-modes)
- [ðŸš€ Play It](#-play-it)
- [ðŸŒ Online Multiplayer](#-online-multiplayer)
- [ðŸ”Œ Backend API](#-backend-api)
- [ðŸ§  Tricky Code (the interesting bits)](#-tricky-code-the-interesting-bits)
- [ðŸ—‚ï¸ Source Map â€” what every file does](#ï¸-source-map--what-every-file-does)
- [ðŸ› ï¸ Build the APK (no Gradle)](#ï¸-build-the-apk-no-gradle)
- [â˜ï¸ Deploy the Backend](#ï¸-deploy-the-backend)
- [âš™ï¸ Configuration](#ï¸-configuration)
- [ðŸ“Œ Honest Limitations](#-honest-limitations)
- [ðŸ“„ License](#-license)
- [ðŸ‘¨â€ðŸ’» Author](#-author)

---

## ðŸŽ¥ Demo

<p align="center">
  <img src="docs/demo.gif" width="300" alt="Animated tour: menu, local game, online room, VS AI setup, settings, AI-vs-AI result">
</p>

<p align="center"><i>Screenshot tour of the real build: menu â†’ VS AI match with avatar discs â†’ online room â†’ VS AI setup â†’ settings/themes â†’ AI-vs-AI draw.</i></p>

## ðŸ–¼ï¸ Screenshots

| Main menu | VS AI match â€” avatar discs on the 3D board |
| :---: | :---: |
| <img src="docs/images/menu.png" width="260" alt="Main menu"> | <img src="docs/images/gameplay-vsai.png" width="260" alt="VS AI gameplay with rocket avatar discs"> |

| Online room (server-confirmed moves) | VS AI setup â€” pick name, icon & difficulty |
| :---: | :---: |
| <img src="docs/images/online-room.png" width="260" alt="Online multiplayer room"> | <img src="docs/images/vs-ai-setup.png" width="260" alt="VS AI setup screen"> |

| Settings & themes | AI vs AI â€” a perfect Hard-vs-Hard draw |
| :---: | :---: |
| <img src="docs/images/settings-theme.png" width="260" alt="Settings and theme screen"> | <img src="docs/images/ai-vs-ai-draw.png" width="260" alt="AI versus AI draw result"> |

---

## âœ¨ Game Modes

| Mode | How it plays |
| --- | --- |
| **ðŸ  Local Duel** | Pass-and-play on one device. Editable names, per-match score, alternating starter. |
| **ðŸ¤– VS AI** | **Easy** = random Â· **Medium** = win/block/double-threat heuristics Â· **Hard** = perfect minimax with alpha-beta pruning (**unbeatable** â€” best you can do is draw). |
| **âš”ï¸ AI vs AI** | Alpha (X) vs Omega (O), independent difficulty per side, slow/normal/fast pace, auto next round. Great for watching minimax draw itself. |
| **ðŸŒ Online 1-v-1** | Create a room â†’ share the 6-letter code â†’ friend joins. The **server is authoritative**: it validates turn, occupancy and winner, and rejects cheats (`403`/`409`). |
| **ðŸ‘€ Spectator** | Join any room read-only. Spectators can watch every move but the server returns `403` for any move/vote/profile attempt. HUD shows watcher count. |

**Plus:** 6 avatars (Rocket ðŸš€, Cat ðŸ±, Star â­, Robot ðŸ¤–, Neon X, Neon O) shown as
3D board discs *and* HUD portraits Â· 6 neon themes + a fully custom **MY THEME**
palette (Neon Blue, Violet Storm, Cyber Green, Solar Flare, Synthwave, Platinum)
with animated crossfades Â· statistics, streaks, per-difficulty records and a local
leaderboard Â· resume-last-match after the app closes Â· procedural music + 11 SFX
(no audio files) Â· haptics Â· immersive fullscreen.

---

## ðŸš€ Play It

### Option A â€” already-built APK (latest release below)
Grab [**v1.0.0 from GitHub Releases**](https://github.com/kaishavery1977/tictactoe-online/releases/tag/v1.0.1)
(or [download the APK directly](https://github.com/kaishavery1977/tictactoe-online/releases/download/v1.0.1/TicTacToe3D-NeonFuture.apk)).
The release also contains `TicTacToe3D-NeonFuture-release.aab`, signed with the project's
release keystore and validated with bundletool, ready for Play Console upload. Then install:

```bash
adb install -r TicTacToe3D-NeonFuture.apk
adb shell am start -n com.neonfuture.tictactoe3d/.MainActivity
```

### Option B â€” build from source (no Gradle required)

This project intentionally builds with the **raw Android SDK tools**
(`aapt2 â†’ javac â†’ d8 â†’ zipalign â†’ apksigner`), so it works anywhere with a JDK:

```bash
python tools/setup_sdk.py   # downloads platform-35 + build-tools 35.0.0 into .build/sdk
./build.sh                  # â†’ signed TicTacToe3D-NeonFuture.apk   (~113 KB)
./make_aab.sh               # â†’ TicTacToe3D-NeonFuture.aab          (Play Store bundle)
```

> Run the `.sh` scripts from **Git Bash** on Windows. `make_aab.sh` even
> bootstraps bundletool's classpath from Maven Central when the standalone jar
> isn't reachable, then validates the bundle with `bundletool validate`.
> The debug keystore is auto-generated at `.build/debug.keystore` â€” swap in a
> release keystore in `build.sh` / `make_aab.sh` for store publishing.

### Option C â€” play in your browser (no install)

Open [`docs/demo.html`](docs/demo.html) (or serve this repo with any static
host / GitHub Pages) â€” it creates a room on the live backend, shows your
6-letter code, and plays with long-poll updates. Join it from the Android app,
or open the page in a second tab/window as the opponent.

### Option D â€” just probe the backend live

The multiplayer server is already deployed. Hit
[`/health`](https://tictactoe-online-3t9c.onrender.com/health) â€” on the Render
free tier it may take ~1 minute to wake from sleep on the first request.

---

## ðŸŒ Online Multiplayer

```
  DEVICE                                   CLOUD
  +----------------------------+          +---------------------------+
  | MainActivity (frame loop)  |          | Render Â· Python stdlib    |
  |  â”œâ”€ SceneRenderer (GL ES3) |  HTTPS   |  REST API /rooms/...      |
  |  â”œâ”€ GameUiView  (Canvas 2D)|â—€â”€â”€â”€â”€â”€â”€â”€â”€â–¶|  long-poll hold (20 s)    |
  |  â””â”€ Game + OnlineClient    |  tokens  |  rooms in memory + disk   |
  +----------------------------+          +---------------------------+
```

Every frame draws **two layers**: the 3D scene (OpenGL ES 3.0) underneath a
transparent Canvas 2D UI on top. There are **no XML layout files** â€” every menu,
HUD card, dialog and button is custom-drawn and hit-tested by hand.

**One full online game, start to end:**

1. **Create** â€” tap CREATE ROOM â†’ server issues a 6-character code + secret token (saved on device).
2. **Invite** â€” share the code (tap the big code in-game to copy it).
3. **Join** â€” friend enters the code as player O; a third device can pick **JOIN AS SPECTATOR**.
4. **Play** â€” a tap sends the move; the server validates it, applies it and bumps the room
   `version`; the opponent's long-poll wakes **instantly** and the board updates. No WebSocket needed.
5. **Reconnect** â€” app killed / network dropped? The saved token silently reconnects
   (exponential backoff with jitter); your seat is kept.
6. **Leave / abandon** â€” leaving mid-game forfeits the round. If the turn holder is
   silent for **90 s**, the server awards the round automatically (`FORFEIT_STALE`).
7. **Rematch** â€” both players vote; server resets the board, keeps the score, alternates the starter.
8. **Spectate** â€” read-only at both client *and* server level; spectators receive every state change.

Client-side resilience: offline move queue (flushes on reconnect), move-pending
timeout feedback, live connection quality (RTT), server-restart handling and
automatic state resync. Online results deliberately **never** feed local stats.

---

## ðŸ”Œ Backend API

`backend/server.py` â€” Python 3 **standard library only** (`http.server`, no Flask,
no database, no `pip install`). Threaded HTTP server; rooms are plain dicts in memory.

| Method & path | What it does |
| --- | --- |
| `POST /rooms` | Create a room â†’ `201 {token, role:"X", state}` |
| `POST /rooms/{code}/join` | Join as O (or `409` if full) â†’ `{token, role:"O", state}` |
| `POST /rooms/{code}/spectate` | Join read-only as spectator (role `S`) |
| `GET /rooms/{code}?token=â€¦&wait=1&since=N` | State, or **long-poll** held up to 20 s until `version` changes |
| `POST /rooms/{code}/move` | Submit a move â€” turn/occupancy re-validated server-side |
| `POST /rooms/{code}/rematch` | Vote for a rematch (both votes â‡’ new round) |
| `POST /rooms/{code}/leave` | Leave (forfeits if mid-game; spectators just drop their token) |
| `POST /rooms/{code}/profile` | Sync player name/avatar to the opponent |
| `GET /health` | `{ok:true, rooms:<n>}` liveness probe |

**Try it with curl (tested against the live server shape):**

```bash
BASE=https://tictactoe-online-3t9c.onrender.com

# 1. create a room â€” keep the token, note the 6-char code in state.code
curl -s -X POST $BASE/rooms -H 'Content-Type: application/json' \
     -d '{"name":"KAIS","avatar":2}'

# 2. long-poll for state changes (returns the moment the room version bumps)
curl -s "$BASE/rooms/ABC123?token=<TOKEN>&wait=1&since=1"

# 3. play a move (only the player whose turn it is; server says 403 otherwise)
curl -s -X POST $BASE/rooms/ABC123/move -H 'Content-Type: application/json' \
     -d '{"token":"<TOKEN>","cell":4}'
```

Security model: 6-symbol codes from an **unambiguous alphabet** (no `0/O`, `1/I`),
16-byte hex tokens (`secrets.token_hex(16)`) are the only authority over a seat,
room cap of 300, per-IP create/spectate throttles (`429`), 30-min room TTL with
cleanup every 60 s, and spectator tokens purged after 120 s of silence.

---

## ðŸ§  Tricky Code (the interesting bits)

### 1. Perfect AI â€” minimax with alpha-beta + depth-scored wins
`src/com/neonfuture/tictactoe3d/TicTacToeAI.java` Â· Hard prefers the *fastest* win and the *slowest* loss (`10 - depth`), which is what makes it feel smart instead of robotic:

```java
private static int minimax(int[] board, int player, int me, int depth, int alpha, int beta) {
    int w = winnerOf(board);
    if (w == me) return 10 - depth;          // win sooner  = better
    if (w == 3 - me) return depth - 10;      // lose later  = better
    if (isFull(board)) return 0;             // perfect play â‡’ draw
    // ...alpha-beta pruning below
}
```

Medium is hand-written tactics instead: take the win â†’ block â†’ **build a double
threat** (a move creating two simultaneous winning lines) â†’ centre â†’ corner.

### 2. Instant turns without WebSockets â€” long-poll + version counter
`backend/server.py` `do_GET` Â· the poll is held until `room["version"]` changes, so
the opponent's move lands the instant it happens (presence "touches" never bump
the version â€” only real state changes wake pollers). The `woke` flag lets the
client sample real RTT instead of mistaking a full 20 s hold for lag:

```python
deadline = now() + 20.0
while True:
    with LOCK:
        ...
        forfeit_stale(room)   # abandonment check rides along inside the poll
        if not wait or room["version"] != since or now() >= deadline:
            st = state(room, role)
            st["woke"] = bool(wait and room["version"] != since)
            return self._json(200, st)
    time.sleep(0.25)
```

### 3. Nobody gets stuck â€” auto-forfeit for abandoned turns
`backend/server.py` `forfeit_stale()` Â· if the player to move stops polling for
`FORFEIT_STALE` (default 90 s) mid-round, the round is awarded to the opponent
*inside* the opponent's next poll or the 60 s cleanup sweep â€” no force-closed
app can strand a match (`status="finished"` guarantees it can't double-fire).

### 4. Rooms survive deploys â€” atomic disk snapshots
`backend/server.py` `write_snapshot()` Â· every 20 s the whole room table is dumped
to a temp file and `os.replace()`d into place (atomic on the same filesystem),
restored by `restore_snapshot()` on boot â€” so a Render restart for a deploy
doesn't kill live games.

### 5. Surviving free-tier cold starts â€” deliberately long timeouts
`src/com/neonfuture/tictactoe3d/OnlineClient.java` Â· create/join/spectate use a
**75 s read timeout** because the free host can take ~1 min to wake, and the
platform holds the connection until it's ready. The `/health` ping fires when
the ONLINE screen opens so the wake-up happens before the user commits.

### 6. Themes that crossfade instead of snapping
`src/com/neonfuture/tictactoe3d/Theme.java` Â· switching palettes interpolates every
colour channel per-frame over the transition (and MY THEME rebuilds a full palette
from user-picked HSV values), while X stays cyan / O stays violet across themes so
symbols stay readable.

---

## ðŸ—‚ï¸ Source Map â€” what every file does

**Android app** (`src/com/neonfuture/tictactoe3d/`, ~7,000 lines of Java)

| File | Role |
| --- | --- |
| `MainActivity.java` | Immersive activity, GL surface + UI overlay, frame loop |
| `SceneRenderer.java` | GL scene: procedural nebula shader, glass board, bevelled tiles, avatar discs, particles, win laser, cinematic camera dolly, additive bloom pass |
| `MeshBuilder.java` / `Mesh.java` | Procedural geometry â€” rounded boxes, tori, rods. Zero model files. |
| `ParticleSystem.java` | Additive point-sprite bursts & ambient motes |
| `Mat4.java` / `GlUtil.java` | Matrix math + GL helper boilerplate |
| `GameUiView.java` | **Every** screen, HUD, overlay, dialog and touch hit-test (no XML layouts) |
| `Game.java` | State machine: screens, rounds, scores, turns, AI scheduling, session save/resume, online sync |
| `TicTacToeAI.java` | Easy / Medium / Hard (minimax) opponents |
| `OnlineClient.java` | HTTP client for the authoritative room backend |
| `AudioEngine.java` | Procedural music loop + 11 synthesised SFX, independent music/SFX volumes |
| `StatsStore.java` | Matches, wins, streaks, per-difficulty records, history, leaderboard (`SharedPreferences`) |
| `SettingsStore.java` | Theme, volumes, haptics, quality, online URL + saved room session |
| `Theme.java` / `Haptics.java` | 6 presets + custom HSV palette with crossfades Â· vibration patterns |

**Backend & build**

| File | Role |
| --- | --- |
| `backend/server.py` | Authoritative multiplayer server (stdlib only, ~430 lines) |
| `backend/test_server.py` | Stdlib smoke tests: moves, cheat/spectator rejection, rematch, auto-forfeit (run in CI) |
| `backend/README.md` | Backend-only quickstart |
| `render.yaml` | Render Blueprint â€” auto-deploys `backend/` on every push to `main` |
| `build.sh` / `make_aab.sh` | Raw-SDK APK/AAB pipelines (aapt2 â†’ javac â†’ d8 â†’ zipalign â†’ apksigner/bundletool) |
| `tools/setup_sdk.py` | Bootstraps platform-35 + build-tools into `.build/sdk` |
| `tools/fetch_bundletool_deps.py` | Resolves bundletool's classpath from Maven when the fat jar is unreachable |
| `AndroidManifest.xml` | `com.neonfuture.tictactoe3d`, minSdk 26, targetSdk 35, GL ES 3.0 required, portrait |

---

## â˜ï¸ Deploy the Backend

Push to `main` and Render rebuilds automatically (`render.yaml` is in this repo):

```yaml
buildCommand: pip install -r backend/requirements.txt   # intentionally empty
startCommand: python backend/server.py
healthCheckPath: /health
```

Or run it anywhere Python 3.12 lives:

```bash
python backend/server.py            # listens on $PORT (default 8000)
adb reverse tcp:8000 tcp:8000       # USB test: phone â†’ this PC
```

Then in the game: MULTIPLAYER â†’ CREATE ROOM â†’ share the 6-letter code.
Point the app at your host via Settings â†’ online URL
(default: `https://tictactoe-online-3t9c.onrender.com`).

## âš™ï¸ Configuration

Backend environment variables (all optional):

| Variable | Default | Meaning |
| --- | --- | --- |
| `PORT` | `8000` | Listen port (hosts inject this) |
| `FORFEIT_STALE` | `90` | Seconds of silence before an abandoned turn forfeits |
| `MAX_ROOMS` | `300` | Room cap (`429` beyond it) |
| `CREATE_COOLDOWN` | `3` | Per-IP seconds between room creations |
| `SPECTATE_COOLDOWN` | `2` | Per-IP seconds between spectate joins |
| `SNAPSHOT_EVERY` | `20` | Seconds between room-table disk snapshots |

---

## ðŸ“Œ Honest Limitations

- Rooms are **in-memory** (with disk snapshots for deploys) â€” a full free-tier
  spin-down can still clear them; clients degrade gracefully with a "room not found" flow.
- **No accounts or matchmaking** â€” the room code *is* the invite.
- Stats/leaderboard are **local only**; online results don't feed them (by design).
- Signed with a **debug keystore** in the build scripts â€” swap in a release keystore for store publishing.
- The live backend runs on the Render **free tier** and sleeps when idle (first request â‰ˆ up to 1 min).

## ðŸ“„ License

MIT â€” see [`LICENSE`](LICENSE). Â© 2026 Kais Havery.

## ðŸ‘¨â€ðŸ’» Author

**Crafted by Kais Havery** Â· v1.0.0

*A from-scratch engine, UI, AI, audio synth and authoritative multiplayer server â€”
in ~113 KB, with zero third-party runtime dependencies.*
