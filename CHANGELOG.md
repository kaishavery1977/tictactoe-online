# Changelog

All notable changes to Tic Tac Toe 3D — Neon Future are documented here.

## [Unreleased]

### Added
- Community health pack: `CONTRIBUTING.md`, `SECURITY.md`,
  `CODE_OF_CONDUCT.md`, issue templates and a PR template
- `tests/GameTextTest.java` for the extracted pure helpers (now 33 Java checks in CI)

### Changed
- Extracted pure board rules into `TicTacToeRules` and formatting helpers
  into `GameText`; `TicTacToeAI` keeps its public API via delegation, so AI
  behaviour is unchanged (17/17 AI tests still pass)
- Removed local-only `.archive/` scratch files from the public repo
  (kept locally, now git-ignored)

## [1.0.0] — first public release

Full game published to GitHub together with the previously backend-only repo:
complete Android source (custom OpenGL ES 3.0 engine, Canvas UI, 3-level AI,
procedural audio), no-Gradle APK/AAB build scripts, showcase README with
screenshots and a demo tour, and the `v1.0.0` GitHub Release with the APK.

### Backend (`backend/server.py`)
- Authoritative rooms: 6-char codes, secret per-seat tokens, server-validated moves
- Long-polling with a room version counter for instant turns (no WebSocket)
- Spectator mode (read-only `S` role, watcher count in state)
- Auto-forfeit after 90 s of silence from the player to move
- Disk snapshots every 20 s so rooms survive deploy restarts
- Hardening: 300-room cap, per-IP create/spectate throttles, 30-min room TTL

### App (`com.neonfuture.tictactoe3d`)
- Modes: Local Duel, VS AI (Easy / Medium / Hard minimax), AI vs AI, Online, Spectator
- 6 avatars, 6 neon themes + custom MY THEME palette with crossfades
- Local stats, streaks, leaderboard, resume-last-match
- Procedural music + 11 synthesised SFX — no audio or model assets
- Signed APK ≈ 113 KB built with raw Android SDK tools (no Gradle)
