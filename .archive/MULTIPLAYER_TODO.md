# Multiplayer Mode - Known Weak Points & Fixes

## ✅ All Implemented (Critical + Optional)

### Critical Fixes (Thread Safety & Architecture)

| # | Issue | Fix |
|---|-------|-----|
| 1 | **Thread safety** - shared fields accessed from UI + network threads | All online fields `volatile`; `synchronized` atomic check-and-set for `onlineBusy` |
| 2 | **Thread explosion** - `new Thread()` per request | Single-thread `ExecutorService` serializes all network calls |
| 3 | **No request cancellation** | `cancelAllNetworkRequests()` cancels poll/move/action futures on leave, pause, destroy |
| 4 | **Fixed retry interval** | Exponential backoff with jitter: 1s→2s→4s→8s→16s→30s max |
| 5 | **No stale connection detection** | Tracks `lastSuccessfulPollAt`; marks stale after 60s, forces immediate retry |
| 6 | **leaveOnlineRoom race** | Sends leave request first, clears state only on success (or failsafe) |
| 7 | **Silent failures** | All exceptions logged via `Log.w()` with context |
| 8 | **No app lifecycle handling** | Added `onPause()`/`onResume()`/`shutdown()`; integrated with `MainActivity` |
| 9 | **Profile updates not optimistic** | Added `updateOnlineProfile()` applies locally immediately |
| 10 | **Duplicated network code** | Unified via `executeOnlineAction()` helper |

### Optional Features Implemented

| # | Feature | Implementation |
|---|---------|----------------|
| 11 | **Move timeout feedback** | Tracks `pendingMoveCell`/`pendingMoveAt`; shows "Move pending..." after 5s; auto-reverts after 15s timeout |
| 12 | **Connection quality indicator** | Tracks RTT per poll; exponential moving average; displays "Excellent/Good/Fair/Poor" with ms in online screen & HUD |
| 13 | **Offline move queue** | `LinkedList<Integer>` queues moves when disconnected; auto-sends on reconnect with 200ms spacing; re-queues on failure |
| 14 | **Spectator mode** | `joinAsSpectator(code)` joins as read-only "SPECTATOR" role; `isSpectator()` flag; `humanCanPlay()` blocks spectators; UI shows "JOIN AS SPECTATOR" button |

---

## Summary of Changes

### Game.java - Core Multiplayer Logic
**New imports:** `ExecutorService`, `Executors`, `Future`, `AtomicBoolean`, `AtomicInteger`, `Handler`, `Looper`, `Queue`, `LinkedList`

**New fields (all volatile for thread safety):**
- Network executor: `netExecutor`, `shuttingDown`, `currentPollFuture`, `currentMoveFuture`, `currentActionFuture`
- Backoff: `reconnectAttempt`, `lastSuccessfulPollAt`
- Move timeout: `pendingMoveCell`, `pendingMoveAt`, `MOVE_TIMEOUT_MS = 15000`
- Connection quality: `lastRttMs`, `avgRttMs`, `RTT_SMOOTHING = 0.2f`
- Offline queue: `offlineMoveQueue`, `isProcessingOfflineQueue`
- Spectator: `isSpectator`
- UI handler: `uiHandler`

**New methods:**
- `OnlineAction` interface + `executeOnlineAction()` - unified network action executor
- `cancelAllNetworkRequests()` - cancels all in-flight futures
- `clearOnlineState()` - clears all online state
- `updateOnlineProfile(name, avatar)` - optimistic profile updates
- `onPause()` / `onResume()` / `shutdown()` - app lifecycle hooks
- `queueOfflineMove(cell)` / `processOfflineMoveQueue()` - offline queue handling
- `getConnectionQuality()` / `getAvgRttMs()` / `hasPendingOfflineMoves()` / `getPendingOfflineMovesCount()` - UI queries
- `joinAsSpectator(code)` / `isSpectator()` - spectator mode

**Refactored methods:**
- `createOnlineRoom()`, `joinOnlineRoom()`, `rematchOnline()`, `leaveOnlineRoom()` - use `executeOnlineAction()`
- `pollOnline()` - exponential backoff, RTT tracking, stale detection
- `warmServer()` - uses executor
- `play()` - move timeout tracking, offline queuing
- `applyOnlineState()` - proper logging
- `humanCanPlay()` - blocks spectators
- `mySymbol()` - returns 0 for spectators (unchanged)

### MainActivity.java
- `onResume()`: calls `game.onResume()`
- `onPause()`: calls `game.onPause()`
- `onDestroy()`: calls `game.shutdown()`

### GameUiView.java - UI Enhancements
**Online screen (in room):**
- Connection quality: "Excellent/Good/Fair/Poor (XXms)" with color coding
- Offline move queue warning: "⚠ N moves queued — sending on reconnect"
- Move timeout indicator: "⏳ Move pending... (Xs)" after 5s wait

**Online screen (lobby):**
- Added "JOIN AS SPECTATOR" button with dedicated prompt dialog

**In-game HUD:**
- Shows role (SPECTATOR/X/O), connection quality, RTT
- Spectators see read-only view, cannot play

---

## Build Status
✅ APK compiles successfully (111 KB)  
✅ No compilation errors  
✅ All features integrated and thread-safe

---

## ⚠️ Batch 1 Corrective Fixes (2026-11-10)

The hardening pass above introduced regressions, found in the Nov 10 audit. All fixed and verified on device:

| # | Regression | Fix |
|---|-----------|-----|
| 1 | `cancelAllNetworkRequests()` set `shuttingDown = true` (never reset) — after leaving one room, the leave POST was never sent and every later CREATE/JOIN/REMATCH silently no-oped | `shuttingDown` is now only set in `shutdown()`; leaving cancels futures but keeps the Game usable |
| 2 | Single-thread executor meant a held 20s long-poll delayed every move tap behind it (then the 15s move-timeout fired spuriously) | Split into `pollExecutor` + `actionExecutor`; moves never queue behind polls. `applyOnlineState` also ignores stale version snapshots |
| 3 | `isSpectator` was never reset — one spectator join blocked play forever after | Reset in `clearOnlineState()`, create/join onSuccess, and room-gone handling |
| 4 | Offline queue retried rejected moves in a tight loop every frame (403/409 re-queued forever); queued sends discarded server responses | HTTP 4xx drops the move, network errors back off 2s→30s, move responses now feed `pendingStateJson` for reconciliation. Queue cleared on round change / rematch / leave / room-gone |

Also fixed: post-leave panel height (720→820) so JOIN AS SPECTATOR no longer overflows the card.

### ✅ Batch 2 Corrective Fixes (2026-11-10) — DONE

| # | Issue | Fix |
|---|-------|-----|
| 5 | Spectator mode had no server support — join with name "SPECTATOR" either 409'd or hijacked the O seat | Full server spectator design (below), client wiring: `joinAsSpectator` → `POST /rooms/{code}/spectate`, role "S", read-only board + panel. Verified live on device (join, live-move mirror via long-poll, read-only taps, leave, forfeit win view) |
| 6 | `updateOnlineProfile()` was dead code — lobby renames never reached the server | In-room identity is always PLAYER 1 on a device: `name_online` case calls `editName(1)`; SAVE syncs `(cfg.playerOne(), cfg.playerOneAvatar())` gated on `which == 1`; icon tap syncs `(cfg.playerOne(), v)`. "PLAYING AS … TAP TO RENAME" label added |
| 7 | Connection-quality RTT included the intentional long-poll hold — read "Poor" in good conditions | RTT sampled only when server returns `"woke": true` on a long-poll (version changed before deadline); full 20s holds excluded |
| 8 | Loser heard the WIN jingle (`applyOnlineState` played WIN for any winner) | Draw → DRAW jingle + `haptics.draw()`; winner or spectator → WIN + `haptics.win()`; loser → LOSE + `haptics.error()` |
| 9 | Post-leave panel lacked ENTER CODE | Panel reflowed (820→1000 height): CREATE 560, ENTER CODE 700, SPECTATE 830, BACK 970 |

**Server spectator design** (deployed as commit `afc94f7` "Backend: spectator mode (role S, /spectate endpoint, woke flag)", Render auto-deployed):
- `spectators` dict (token → lastSeen) per room; `POST /rooms/{code}/spectate` returns `{token, role: "S", state}` with **no version bump**
- `role_for` recognizes "S"; spectator long-poll/touch refreshes `spectators[token]`
- Spectator move / rematch / profile → 403 "spectators are read-only"
- Leave: pops spectator token; room deleted only when both seats None AND no spectators; player-leave deletion also requires no spectators
- Cleanup: purges spectator tokens stale >120s; deletes empty husks (both seats None + no spectators) or TTL-stale rooms
- 24/24 local server assertions passed (`test_spectate.py`); note the server reads the `PORT` env var (no `--port` flag)

**Regression-run live on device Nov 10:** spectator dialog → spectator panel (no icon row) → auto-entered game screen when O joined → API move mirrored on spectator board via long-poll → spectator taps inert → spectator LEAVE cleared session (no reconnect on relaunch) → forfeit win rendered VICTORY 1–0.

### Remaining cosmetic notes (non-blocking)
- ~~Spectator HUD turn line reads "OPPONENT TURN"~~ **FIXED Nov 10, 18:58** — GameUiView `drawGame` now shows "SPECTATING" when `isSpectator()`; verified live on device (room 5JG4KW). Builds rebuilt: APK 115,986 B (18:35), AAB 106,013 B (18:58, validation OK).
- RTT average can include device-doze gaps when the game loop pauses (test artifact; screen-on users get true samples).
- Spectator reconnect after process death reuses the same SettingsStore "S" role path — verified by design, not retested live.

**Builds current with source:** APK 115,986 B (17:11), AAB 106,001 B (18:32, bundle validation OK).