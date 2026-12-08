# Project Report — Tic Tac Toe 3D: Neon Future

**Author:** Kais Havery · **Version:** 1.0.0 · **Platforms:** Android (Java) + Python backend

## 1. Abstract

Tic Tac Toe 3D — Neon Future is a complete, playable 3D tic-tac-toe game for
Android with local, AI and server-authoritative online multiplayer. It was
built **without a game engine, UI framework, build orchestrator (Gradle) or
third-party libraries**: the OpenGL ES 3.0 renderer, Canvas UI, minimax AI,
procedural audio synthesizer, raw-SDK build pipeline and the Python
multiplayer server were all written from scratch. The signed APK is ~113 KB.

## 2. Objectives

1. Ship a polished, playable game end-to-end (rendering, input, audio, AI, persistence).
2. Demonstrate systems programming: custom GL renderer, shaders, particle FX.
3. Implement a *correct* AI ladder, with Hard being provably unbeatable.
4. Build secure, cheat-proof online multiplayer with reconnect and spectators.
5. Keep the entire stack dependency-free and auditable.

## 3. Architecture (summary)

Two-layer rendering (OpenGL scene + Canvas 2D UI) over a state machine
(`Game.java`); three AI levels in `TicTacToeAI.java`; authoritative room
server in `backend/server.py` (stdlib only) using token auth, long-polling
updates, auto-forfeit and disk snapshots. Full detail:
[`ARCHITECTURE.md`](ARCHITECTURE.md).

## 4. Key results

| Metric | Value |
|---|---|
| Signed APK size | ~113 KB |
| AAB (Play-ready, release-signed) | ~111 KB |
| Runtime dependencies | 0 (Java stdlib + Android SDK; Python stdlib) |
| Hard AI record vs random play | 0 losses in 200 test games |
| Hard vs Hard | Draw (perfect play) |
| Backend tests | 6/6 passing in CI |
| AI unit tests | 17/17 passing in CI |
| Live backend uptime | Deployed on Render, `/health` monitored |

## 5. Security considerations

Server-authoritative moves (403/409 on cheating), 16-byte seat tokens never
leaked in state responses (regression-tested), snapshot files written 0600,
per-IP throttles on create/join/spectate, token obfuscated at rest on device,
`allowBackup=false`. Branch protection + CI gate on `main`; CodeQL scanning
enabled. A full credential-leak audit of the public repo/history was clean.

## 6. Challenges solved

- **Instant turns without WebSockets** — long-poll + version counter.
- **Abandoned matches** — 90s auto-forfeit fired inside the opponent's poll.
- **Free-tier cold starts** — 75s timeouts + health warm-up pings.
- **No-Gradle builds** — raw `aapt2/javac/d8/apksigner`, bundletool bootstrapped from Maven.
- **Rooms surviving deploys** — atomic snapshots every 20s.

## 7. Future work

Accounts/matchmaking, persistent server store (Redis/Postgres), ranked
ladder, iOS/Web client via the same API, and a Play Store release under the
existing release keystore.

## 8. Conclusion

The project shows end-to-end ownership: product polish (themes, avatars,
haptics, stats), algorithms (alpha-beta minimax), graphics (custom GLSL),
systems (concurrency, long-polling, persistence) and DevOps (CI, branch
protection, signed releases) — in a codebase small enough to read in an
afternoon. Source, tests and a live playable demo are in the repository.
