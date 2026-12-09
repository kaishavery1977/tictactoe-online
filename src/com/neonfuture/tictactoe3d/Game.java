package com.neonfuture.tictactoe3d;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Central game state: screens, match flow, AI scheduling, scoring and persistence. */
public final class Game {

    public enum Screen {SPLASH, MENU, MODES, LOCAL_SETUP, PLAYER_SETUP, ONLINE, HOW_TO, LEADERBOARD, STATS, SETTINGS, DEV_INFO, GAME}

    public static final int MODE_LOCAL = 0;
    public static final int MODE_VSAI = 1;
    public static final int MODE_AIVSAI = 2;
    public static final int MODE_ONLINE = 3;

    public static final int OVERLAY_NONE = 0;
    public static final int OVERLAY_PAUSE = 1;
    public static final int OVERLAY_RESULT = 2;

    public static final int SYM_X = 1;
    public static final int SYM_O = 2;
    public static final int DRAW = 3;

    private static final String SESSION_FILE = "neon_session";

    public final SettingsStore cfg;
    public final StatsStore stats;
    public final AudioEngine audio;
    public final Haptics haptics;

    private final SharedPreferences session;
    private final Random rng = new Random();

    // Network executors: long-polls get a dedicated thread so a held poll can
    // never delay short actions (moves, create/join/leave) behind it.
    private final ExecutorService pollExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService actionExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);

    // Track in-flight futures for cancellation on leave/disconnect.
    private volatile Future<?> currentPollFuture = null;
    private volatile Future<?> currentMoveFuture = null;
    private volatile Future<?> currentActionFuture = null; // create/join/rematch/leave/profile

    // Exponential backoff state for reconnection.
    private volatile int reconnectAttempt = 0;
    private volatile long lastSuccessfulPollAt = 0;
    private static final long MAX_POLL_INTERVAL_MS = 30000; // 30s max backoff
    private static final long STALE_CONNECTION_MS = 60000;  // 60s = stale

    // UI thread handler for posting results from network thread.
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    public Screen screen = Screen.SPLASH;
    public Screen settingsReturn = Screen.MENU;
    public int overlay = OVERLAY_NONE;

    public final int[] cells = new int[9];
    public final long[] cellAt = new long[9];
    public int turn = SYM_X;
    public int winner = 0;
    public int[] winLine = null;
    public long winAt = 0;
    public int lastMoveCell = -1;
    public long lastMoveAt = 0;
    public int hoverCell = -1;

    public int mode = MODE_VSAI;
    public int aiLevel = 1;
    public int aiLevelX = 1;
    public int aiLevelO = 2;
    public int aiSpeed = 1;
    public int scoreX = 0;
    public int scoreO = 0;
    public int round = 1;
    public int starter = SYM_X;
    public String p1Name = "PLAYER 1";
    public String p2Name = "PLAYER 2";
    public int p1Avatar = 0;
    public int p2Avatar = 1;

    // ------------------------------------------------------------ online state
    // All online fields accessed from UI thread and background network threads
    // must be volatile for memory visibility.
    public volatile String onlineCode = "";
    public volatile String onlineToken = "";
    public volatile String onlineRole = "";
    public volatile String onlineStatus = "idle";
    public volatile boolean onlineConnected = false;
    public volatile int onlineFails = 0;
    public volatile String onlineError = "";
    public volatile boolean onlineRematchX = false;
    public volatile boolean onlineRematchO = false;
    public volatile int onlineSpectators = 0; // read-only watchers per server state
    private volatile long nextOnlinePollAt = 0;
    public volatile boolean onlineBusy = false;
    private volatile boolean pollInFlight = false;
    private volatile String pendingStateJson;
    private volatile String onlineMoveError = "";
    private volatile int onlineVersion = 0;
    private volatile boolean pendingRoomGone = false;
    /** True once the server proves it supports long-polling (state carries "version"). */
    public volatile boolean serverLongPoll = false;
    /** True once the backend has answered anything this session (wake-up done). */
    public volatile boolean serverWarm = false;
    public volatile boolean serverChecking = false;

    // Optional: Move timeout tracking
    public volatile int pendingMoveCell = -1;
    public volatile long pendingMoveAt = 0;
    public static final long MOVE_TIMEOUT_MS = 15000; // 15s move timeout

    // Optional: Connection quality indicator
    public volatile long lastRttMs = 0;
    public volatile long avgRttMs = 0;
    private static final float RTT_SMOOTHING = 0.2f;

    // Optional: Offline move queue (retries with backoff; 4xx rejections drop)
    private final java.util.Queue<Integer> offlineMoveQueue = new java.util.LinkedList<>();
    private volatile boolean isProcessingOfflineQueue = false;
    private volatile int queueRetryAttempt = 0;
    private volatile long nextQueueAttemptAt = 0;

    // Optional: Spectator mode
    public volatile boolean isSpectator = false;
    /** True once the user just left an online room, showing post-leave options. */
    public volatile boolean onlineJustLeft = false;
    public volatile boolean onlineJustLeftSoundPlayed = false;

    public long now = 0;
    public long elapsedMs = 0;
    public long screenEnterAt = 0;
    public long resultAt = 0;
    public long autoNextAt = 0;
    public long aiDueAt = 0;
    public long matchStartAt = 0;
    public boolean hasSavedMatch = false;
    public boolean splashDone = false;

    // --- Visual polish ---
    public long laserAnimStart = 0;      // Win laser draw animation start time
    public long roundStartAt = 0;        // Round start for tile stagger

    private long lastFrame = 0;

    public Game(Context context) {
        cfg = new SettingsStore(context);
        stats = new StatsStore(context);
        audio = new AudioEngine();
        audio.attachAudioManager(
                (android.media.AudioManager) context.getSystemService(Context.AUDIO_SERVICE));
        haptics = new Haptics(context);
        haptics.setEnabled(cfg.vibration());
        audio.setVolumes(cfg.music(), cfg.sfx());
        audio.setMusicEnabled(cfg.music() > 0f);
        session = context.getSharedPreferences(SESSION_FILE, Context.MODE_PRIVATE);
        hasSavedMatch = session.getBoolean("active", false);
        p1Name = cfg.playerOne();
        p2Name = cfg.playerTwo();
        p1Avatar = cfg.playerOneAvatar();
        p2Avatar = cfg.playerTwoAvatar();
        onlineCode = cfg.onlineCode();
        onlineToken = cfg.onlineToken();
        onlineRole = cfg.onlineRole();
        if (!onlineCode.isEmpty()) {
            mode = MODE_ONLINE;
            onlineStatus = "reconnect";
            // Restoring a saved session must restore the spectator flag too,
            // or a reconnecting watcher gets the player UI (rematch votes → 403).
            isSpectator = "S".equals(onlineRole);
        }
        aiLevel = cfg.defaultDifficulty();
        now = android.os.SystemClock.uptimeMillis();
        screenEnterAt = now;
        Theme.init(cfg.theme());
        cfg.loadCustomTheme();
    }

    // ------------------------------------------------------------------ screens

    public void setScreen(Screen s) {
        if (screen == s) return;
        screen = s;
        screenEnterAt = now;
        hoverCell = -1;
        if (s == Screen.GAME && overlay == OVERLAY_RESULT) overlay = OVERLAY_NONE;
        if (s == Screen.ONLINE) warmServer(); // wake the free host before CREATE is tapped
    }

    public void goMenu() {
        saveSessionIfActive();
        overlay = OVERLAY_NONE;
        resultAt = 0;
        autoNextAt = 0;
        aiDueAt = 0;
        // fresh preview board — the menu's 3D showpiece must not keep the
        // last match's pieces
        for (int i = 0; i < 9; i++) {
            cells[i] = 0;
            cellAt[i] = 0;
        }
        winLine = null;
        lastMoveCell = -1;
        lastMoveAt = 0;
        setScreen(Screen.MENU);
        audio.play(AudioEngine.BACK, 0.8f);
    }

    public boolean handleBack() {
        if (overlay == OVERLAY_PAUSE) {
            resumeGame();
            return true;
        }
        if (overlay == OVERLAY_RESULT) {
            goMenu();
            return true;
        }
        if (screen == Screen.GAME) {
            pauseGame();
            return true;
        }
        if (screen == Screen.DEV_INFO) {
            audio.play(AudioEngine.BACK, 0.8f);
            setScreen(Screen.SETTINGS);
            return true;
        }
        if (screen == Screen.PLAYER_SETUP) {
            audio.play(AudioEngine.BACK, 0.8f);
            setScreen(Screen.MODES);
            return true;
        }
        if (screen == Screen.ONLINE) {
            audio.play(AudioEngine.BACK, 0.8f);
            setScreen(Screen.MENU);
            return true;
        }
        if (screen == Screen.SETTINGS && settingsReturn == Screen.GAME) {
            audio.play(AudioEngine.BACK, 0.8f);
            overlay = OVERLAY_PAUSE;
            setScreen(Screen.GAME);
            return true;
        }
        if (screen != Screen.MENU && screen != Screen.SPLASH) {
            audio.play(AudioEngine.BACK, 0.8f);
            setScreen(Screen.MENU);
            return true;
        }
        return false;
    }

    public void openSettings(Screen from) {
        settingsReturn = from;
        if (overlay == OVERLAY_PAUSE) overlay = OVERLAY_NONE;
        setScreen(Screen.SETTINGS);
    }

    public void closeSettings() {
        if (settingsReturn == Screen.GAME) {
            setScreen(Screen.GAME);
            overlay = OVERLAY_PAUSE;
        } else {
            setScreen(settingsReturn);
        }
    }

    // -------------------------------------------------------------------- match

    public void startMatch(int newMode) {
        mode = newMode;
        applyNames();
        scoreX = 0;
        scoreO = 0;
        round = 1;
        starter = SYM_X;
        matchStartAt = now;
        overlay = OVERLAY_NONE;
        screen = Screen.GAME;
        screenEnterAt = now;
        beginRound(false);
        audio.play(AudioEngine.WHOOSH, 0.7f);
    }

    public void rematch() {
        starter = 3 - starter;
        beginRound(true);
    }

    public void playAgain() {
        beginRound(true);
    }

    public void restartMatch() {
        scoreX = 0;
        scoreO = 0;
        round = 1;
        starter = SYM_X;
        overlay = OVERLAY_NONE;
        beginRound(false);
        audio.play(AudioEngine.WHOOSH, 0.7f);
    }

    private void beginRound(boolean advance) {
        for (int i = 0; i < 9; i++) {
            cells[i] = 0;
            // Stagger tile entrance: 40ms per tile for cascade effect
            cellAt[i] = now + i * 40;
        }
        winner = 0;
        winLine = null;
        winAt = 0;
        lastMoveCell = -1;
        lastMoveAt = 0;
        hoverCell = -1;
        turn = starter;
        elapsedMs = 0;
        overlay = OVERLAY_NONE;
        resultAt = 0;
        autoNextAt = 0;
        aiDueAt = 0;
        laserAnimStart = 0;
        roundStartAt = now;
        if (advance) round++;
        matchStartAt = now;
        screen = Screen.GAME;
        screenEnterAt = now;
        audio.play(AudioEngine.ROUND, 0.7f);
        saveSessionIfActive();
    }

    public void nextAutoRound() {
        beginRound(true);
        audio.play(AudioEngine.ROUND, 0.6f);
    }

    private void applyNames() {
        if (mode == MODE_LOCAL) {
            p1Name = cfg.playerOne();
            p2Name = cfg.playerTwo();
            p1Avatar = cfg.playerOneAvatar();
            p2Avatar = cfg.playerTwoAvatar();
            if (p1Avatar == p2Avatar) p2Avatar = (p1Avatar + 1) % 6; // never share an icon
        } else if (mode == MODE_VSAI) {
            p1Name = cfg.playerOne();
            p1Avatar = cfg.playerOneAvatar();
            p2Name = "AI " + TicTacToeAI.NAMES[aiLevel];
            p2Avatar = cfg.aiAvatar();
        } else if (mode == MODE_ONLINE) {
            p1Name = cfg.playerOne();
            p2Name = cfg.playerTwo();
            p1Avatar = cfg.playerOneAvatar();
            p2Avatar = cfg.playerTwoAvatar();
        } else {
            p1Name = "ALPHA";
            p2Name = "OMEGA";
        }
    }

    public void setPlayerNames(String a, String b) {
        cfg.setPlayerOne(SettingsStore.sanitize(a, "PLAYER 1"));
        cfg.setPlayerTwo(SettingsStore.sanitize(b, "PLAYER 2"));
        applyNames();
    }

    public boolean isAiControlled(int symbol) {
        if (winner != 0) return false;
        if (mode == MODE_AIVSAI) return true;
        if (mode == MODE_ONLINE) {
            int mine = mySymbol();
            return mine != 0 && symbol != mine;
        }
        return mode == MODE_VSAI && symbol == SYM_O;
    }

    public int mySymbol() {
        if ("X".equals(onlineRole)) return SYM_X;
        if ("O".equals(onlineRole)) return SYM_O;
        return 0;
    }

    public boolean humanCanPlay() {
        if (mode == MODE_ONLINE) {
            // Spectators cannot play - they only watch
            if (isSpectator) return false;
            return onlineConnected && screen == Screen.GAME && overlay == OVERLAY_NONE
                    && winner == 0 && !onlineCode.isEmpty() && turn == mySymbol();
        }
        return screen == Screen.GAME && overlay == OVERLAY_NONE && winner == 0 && !isAiControlled(turn);
    }

    public int levelFor(int symbol) {
        if (mode == MODE_AIVSAI) return symbol == SYM_X ? aiLevelX : aiLevelO;
        return aiLevel;
    }

    /** Board tap from the UI. Returns true when the move was accepted. */
    public boolean play(int cell) {
        if (!humanCanPlay()) return false;
        if (cell < 0 || cell > 8) return false;
        if (cells[cell] != 0) {
            audio.play(AudioEngine.ERROR, 0.5f);
            haptics.error();
            return false;
        }
        if (mode == MODE_ONLINE) {
            if (shuttingDown.get()) return false;
            // Atomic check-and-set for onlineBusy to prevent double-tap race
            synchronized (this) {
                if (onlineBusy) return false;
                onlineBusy = true;
            }
            onlineError = "";
            final int c = cell;
            final int mySym = turn;
            final String code = onlineCode;
            final String token = onlineToken;
            // (Taps are blocked while disconnected — "RESTORING LINK…"; a move
            // that times out re-queues itself in the catch below instead.)
            // Optimistic local apply: show the mark instantly; the authoritative
            // server response reconciles. Reverted if the server refuses the move.
            cells[c] = mySym;
            cellAt[c] = now;
            lastMoveCell = c;
            lastMoveAt = now;
            turn = 3 - mySym;
            audio.play(mySym == SYM_X ? AudioEngine.PLACE_X : AudioEngine.PLACE_O, 0.95f);
            haptics.place();
            // Track pending move for timeout detection
            pendingMoveCell = c;
            pendingMoveAt = now;
            // Submit move to network executor
            Future<?> prev = currentMoveFuture;
            if (prev != null && !prev.isDone()) prev.cancel(true);
            currentMoveFuture = actionExecutor.submit(new Runnable() {
                @Override public void run() {
                    try {
                        OnlineClient cl = new OnlineClient(cfg.onlineUrl());
                        JSONObject r = cl.move(code, token, c);
                        pendingStateJson = r.toString();
                        onlineFails = 0;
                        serverWarm = true;
                    } catch (Exception e) {
                        if (Thread.currentThread().isInterrupted()) return; // cancelled
                        onlineMoveError = e.getMessage() != null ? e.getMessage() : "move failed";
                        // Revert optimistic update on failure
                        if (cells[c] == mySym) {
                            cells[c] = 0;
                            cellAt[c] = 0;
                            if (lastMoveCell == c) lastMoveCell = -1;
                        }
                        if (winner == 0) turn = mySym;
                        // Re-queue if connection lost
                        if (e.getMessage() != null && e.getMessage().contains("timeout")) {
                            queueOfflineMove(c);
                        }
                    } finally {
                        // Clear pending move tracking
                        pendingMoveCell = -1;
                        pendingMoveAt = 0;
                        // Release onlineBusy lock
                        synchronized (Game.this) {
                            onlineBusy = false;
                        }
                    }
                }
            });
            return true;
        }
        place(cell);
        return true;
    }

    private void place(int cell) {
        int symbol = turn;
        cells[cell] = symbol;
        cellAt[cell] = now;
        lastMoveCell = cell;
        lastMoveAt = now;
        audio.play(symbol == SYM_X ? AudioEngine.PLACE_X : AudioEngine.PLACE_O, 0.95f);
        haptics.place();

        winLine = TicTacToeRules.winningLine(cells);
        if (winLine != null) {
            winner = symbol;
            winAt = now;
            if (symbol == SYM_X) scoreX++;
            else scoreO++;
            onMatchEnded();
        } else if (TicTacToeRules.isFull(cells)) {
            winner = DRAW;
            winAt = now;
            onMatchEnded();
        } else {
            turn = 3 - turn;
            aiDueAt = 0;
            saveSessionIfActive();
        }
    }

    private void onMatchEnded() {
        long duration = elapsedMs;
        if (winner == DRAW) {
            audio.play(AudioEngine.DRAW, 0.9f);
            haptics.draw();
        } else if (mode == MODE_VSAI && winner != SYM_X) {
            audio.play(AudioEngine.LOSE, 0.9f);
            haptics.error();
        } else {
            audio.play(AudioEngine.WIN, 0.95f);
            haptics.win();
        }

        if (mode == MODE_ONLINE) {
            // server is authoritative — scores already in synced state
        } else if (mode == MODE_VSAI) {
            int result = winner == DRAW ? StatsStore.RESULT_DRAW
                    : (winner == SYM_X ? StatsStore.RESULT_WIN : StatsStore.RESULT_LOSS);
            stats.recordVsAi(aiLevel, result, duration, p1Name, p2Name);
        } else if (mode == MODE_LOCAL) {
            if (winner == DRAW) {
                stats.recordLocal(null, p1Name, duration);
            } else {
                String winnerName = winner == SYM_X ? p1Name : p2Name;
                String loserName = winner == SYM_X ? p2Name : p1Name;
                stats.recordLocal(winnerName, loserName, duration);
            }
        } else {
            String name = winner == DRAW ? null : (winner == SYM_X ? p1Name : p2Name);
            stats.recordSpectator(duration, p1Name, p2Name, name);
        }

        resultAt = now + (mode == MODE_AIVSAI ? 1400 : 1250);
        if (mode == MODE_AIVSAI) {
            autoNextAt = resultAt + 2600;
        }
        // Start win laser draw animation (only for actual wins, not draws)
        if (winner == SYM_X || winner == SYM_O) {
            laserAnimStart = now;
        }
        clearSession();
    }

    public void pauseGame() {
        if (screen != Screen.GAME) return;
        if (mode == MODE_ONLINE) {
            // online matches cannot pause — opponent keeps playing
            return;
        }
        overlay = OVERLAY_PAUSE;
        aiDueAt = 0;
        audio.play(AudioEngine.BACK, 0.7f);
        saveSessionIfActive();
    }

    public void resumeGame() {
        overlay = OVERLAY_NONE;
        aiDueAt = 0;
        screen = Screen.GAME;
        if (winner == 0) {
            resultAt = 0;
        } else if (resultAt < now) {
            // resumed after the result moment passed while paused —
            // still show the result card, don't leave the board hanging
            resultAt = now + 800;
        }
        audio.play(AudioEngine.TOGGLE, 0.7f);
    }

    // ------------------------------------------------------------------ online

    public void createOnlineRoom() {
        if (onlineBusy) return;
        onlineBusy = true;
        onlineError = "";
        onlineStatus = "creating";
        isSpectator = false;   // a real seat always ends spectator mode
        onlineVersion = 0;     // new room — restart version tracking
        final String name = cfg.playerOne();
        final int avatar = cfg.playerOneAvatar();
        executeOnlineAction(new OnlineAction() {
            @Override public JSONObject run(OnlineClient cl) throws Exception {
                return cl.createRoom(name, avatar);
            }
            @Override public void onSuccess(JSONObject r) throws Exception {
                onlineCode = r.getJSONObject("state").getString("code");
                onlineToken = r.getString("token");
                onlineRole = r.getString("role");
                cfg.setOnlineSession(onlineCode, onlineToken, onlineRole);
                onlineStatus = "waiting";
                JSONObject st = r.getJSONObject("state");
                pendingStateJson = st.toString();
                onlineFails = 0;
                reconnectAttempt = 0; // reset backoff on success
                lastSuccessfulPollAt = now;
                onlineConnected = true;
                mode = MODE_ONLINE;
            }
        });
    }

    public void joinOnlineRoom(String code) {
        if (onlineBusy) return;
        String c = code == null ? "" : code.trim().toUpperCase();
        if (c.length() != 6) { onlineError = "Code must be 6 letters"; return; }
        onlineBusy = true;
        onlineError = "";
        onlineStatus = "joining";
        isSpectator = false;   // a real seat always ends spectator mode
        onlineVersion = 0;     // new room — restart version tracking
        final String cc = c;
        final String name = cfg.playerOne();
        final int avatar = cfg.playerOneAvatar();
        executeOnlineAction(new OnlineAction() {
            @Override public JSONObject run(OnlineClient cl) throws Exception {
                return cl.joinRoom(cc, name, avatar);
            }
            @Override public void onSuccess(JSONObject r) throws Exception {
                onlineCode = r.getJSONObject("state").getString("code");
                onlineToken = r.getString("token");
                onlineRole = r.getString("role");
                cfg.setOnlineSession(onlineCode, onlineToken, onlineRole);
                onlineStatus = r.getJSONObject("state").getString("status");
                pendingStateJson = r.getJSONObject("state").toString();
                onlineFails = 0;
                reconnectAttempt = 0;
                lastSuccessfulPollAt = now;
                onlineConnected = true;
                mode = MODE_ONLINE;
            }
        });
    }

    /** Functional interface for online actions executed on network thread. */
    private interface OnlineAction {
        JSONObject run(OnlineClient cl) throws Exception;
        void onSuccess(JSONObject r) throws Exception;
        /** Optional failure hook — runs on the network thread before the UI error posts. */
        default void onFailure(Exception e) {}
    }

    /** Execute an online action on the network thread with unified error handling. */
    private void executeOnlineAction(final OnlineAction action) {
        if (shuttingDown.get()) return;
        Future<?> prev = currentActionFuture;
        if (prev != null && !prev.isDone()) prev.cancel(true);
        currentActionFuture = actionExecutor.submit(new Runnable() {
            @Override public void run() {
                try {
                    OnlineClient cl = new OnlineClient(cfg.onlineUrl());
                    JSONObject r = action.run(cl);
                    action.onSuccess(r);
                } catch (Exception e) {
                    if (Thread.currentThread().isInterrupted()) return; // cancelled
                    android.util.Log.w("TicTacToe3D", "Online action failed: " + e.getMessage());
                    action.onFailure(e);
                    final String err = friendlyNetError(e, "request failed");
                    uiHandler.post(new Runnable() {
                        @Override public void run() {
                            onlineError = err;
                            onlineStatus = "idle";
                            onlineBusy = false;
                        }
                    });
                } finally {
                    if (!Thread.currentThread().isInterrupted()) {
                        uiHandler.post(new Runnable() {
                            @Override public void run() { onlineBusy = false; }
                        });
                    }
                }
            }
        });
    }

    public void rematchOnline() {
        if (onlineBusy || onlineCode.isEmpty()) return;
        onlineBusy = true;
        onlineError = "";
        final String code = onlineCode;
        final String token = onlineToken;
        executeOnlineAction(new OnlineAction() {
            @Override public JSONObject run(OnlineClient cl) throws Exception {
                return cl.rematch(code, token);
            }
            @Override public void onSuccess(JSONObject r) {
                pendingStateJson = r.toString();
                onlineFails = 0;
                onlineConnected = true;
                onlineRematchX = false; // reset local vote
                onlineRematchO = false;
            }
        });
    }

    public void leaveOnlineRoom() {
        // Cancel all in-flight network requests
        cancelAllNetworkRequests();
        final String code = onlineCode;
        final String token = onlineToken;
        // Set flag so UI shows post-leave options after clearing state
        onlineJustLeft = true;
        // Send leave request to server FIRST, then clear local state on success
        if (code != null && !code.isEmpty() && token != null && !token.isEmpty()) {
            executeOnlineAction(new OnlineAction() {
                @Override public JSONObject run(OnlineClient cl) throws Exception {
                    cl.leave(code, token);
                    return new JSONObject(); // dummy
                }
                @Override public void onSuccess(JSONObject r) {
                    clearOnlineState();
                }
                @Override public void onFailure(Exception e) {
                    clearOnlineState(); // failsafe — never trap the user in a room
                }
            });
        } else {
            // No active session, just clear local state
            clearOnlineState();
        }
    }

    /** Clear all online-related state (call on UI thread). */
    private void clearOnlineState() {
        cfg.clearOnlineSession();
        onlineCode = "";
        onlineToken = "";
        onlineRole = "";
        onlineStatus = "idle";
        onlineConnected = false;
        onlineFails = 0;
        onlineError = "";
        onlineRematchX = false;
        onlineRematchO = false;
        onlineSpectators = 0;
        pendingStateJson = null;
        pendingRoomGone = false;
        reconnectAttempt = 0;
        lastSuccessfulPollAt = 0;
        serverLongPoll = false;
        serverWarm = false;
        isSpectator = false;
        onlineVersion = 0;
        pendingMoveCell = -1;
        pendingMoveAt = 0;
        clearOfflineQueue();
        // onlineJustLeft is intentionally NOT reset here - it is reset
        // after the post-leave transition screen is dismissed by user action
    }

    /** Update online profile (name/avatar). Applies optimistically locally. */
    public void updateOnlineProfile(final String name, final int avatar) {
        if (onlineCode.isEmpty() || onlineToken.isEmpty()) return;
        // Optimistic update
        if (onlineRole.equals("X")) {
            p1Name = name;
            p1Avatar = avatar;
        } else if (onlineRole.equals("O")) {
            p2Name = name;
            p2Avatar = avatar;
        }
        executeOnlineAction(new OnlineAction() {
            @Override public JSONObject run(OnlineClient cl) throws Exception {
                return cl.profile(onlineCode, onlineToken, name, avatar);
            }
            @Override public void onSuccess(JSONObject r) {
                // Server acknowledged - state will be synced via next poll
            }
        });
    }

    /** Cancel all in-flight network requests. Kept separate from shutdown():
     *  leaving a room cancels work but must NOT disable future online play. */
    private void cancelAllNetworkRequests() {
        Future<?>[] futures = {currentPollFuture, currentMoveFuture, currentActionFuture};
        for (Future<?> f : futures) {
            if (f != null && !f.isDone()) f.cancel(true);
        }
        pollInFlight = false;
        onlineBusy = false;
    }

    private void applyOnlineState(JSONObject s) {
        try {
            // never apply a snapshot older than what we already have — an
            // in-flight long-poll can return a pre-move state after the move
            // response already landed
            int incoming = s.optInt("version", -1);
            if (incoming >= 0 && incoming < onlineVersion) return;
            int prevWinner = winner;
            String st = s.optString("status", onlineStatus);
            onlineStatus = st;
            if (incoming >= 0) {
                onlineVersion = incoming;
                serverLongPoll = true;
            }
            serverWarm = true;
            int newRound = s.optInt("round", round);
            if (newRound != round) {
                elapsedMs = 0;
                clearOfflineQueue(); // stale queued moves can't survive a new round
            }
            round = newRound;
            starter = s.optInt("starter", starter);
            turn = s.optInt("turn", turn);
            winner = s.optInt("winner", winner);
            scoreX = s.optInt("scoreX", scoreX);
            scoreO = s.optInt("scoreO", scoreO);
            org.json.JSONArray ca = s.optJSONArray("cells");
            if (ca != null) {
                for (int i = 0; i < 9; i++) {
                    int v = ca.optInt(i, cells[i]);
                    if (v != cells[i]) {
                        cells[i] = v;
                        if (v != 0) {
                            cellAt[i] = now;
                            lastMoveCell = i;
                            lastMoveAt = now;
                        } else {
                            cellAt[i] = 0;
                        }
                    }
                }
            }
            org.json.JSONArray wl = s.optJSONArray("winLine");
            if (wl != null) {
                winLine = new int[3];
                for (int i = 0; i < 3; i++) winLine[i] = wl.optInt(i, 0);
            } else winLine = null;
            JSONObject pl = s.optJSONObject("players");
            if (pl != null) {
                JSONObject px = pl.optJSONObject("X");
                if (px != null) {
                    p1Name = px.optString("name", p1Name);
                    p1Avatar = px.optInt("avatar", p1Avatar);
                }
                JSONObject po = pl.optJSONObject("O");
                if (po != null) {
                    p2Name = po.optString("name", p2Name);
                    p2Avatar = po.optInt("avatar", p2Avatar);
                }
            }
            JSONObject rm = s.optJSONObject("rematch");
            if (rm != null) {
                onlineRematchX = rm.optBoolean("X", false);
                onlineRematchO = rm.optBoolean("O", false);
            }
            onlineSpectators = s.optInt("spectators", 0);
            if (winner != 0 && winAt == 0) {
                winAt = now;
                resultAt = now + 1250;
                if (winner == DRAW) {
                    audio.play(AudioEngine.DRAW, 0.9f);
                    haptics.draw();
                } else if (winner == mySymbol() || isSpectator) {
                    // I won — or I'm a neutral spectator (no losing side to be)
                    audio.play(AudioEngine.WIN, 0.95f);
                    haptics.win();
                } else {
                    // I lost — the loser used to hear the victory jingle
                    audio.play(AudioEngine.LOSE, 0.9f);
                    haptics.error();
                }
            }
            if (winner == 0) {
                winAt = 0;
                if (prevWinner != 0) clearOfflineQueue(); // rematch reset the board
                if (screen == Screen.GAME && overlay == OVERLAY_RESULT) {
                    overlay = OVERLAY_NONE;
                    resultAt = 0;
                }
            }
            String my = s.optString("myRole", onlineRole);
            if (!my.isEmpty()) onlineRole = my;
            if ("playing".equals(st) && screen == Screen.ONLINE) {
                setScreen(Screen.GAME);
                mode = MODE_ONLINE;
                overlay = OVERLAY_NONE;
            }
            if ("waiting".equals(st) && screen == Screen.GAME && !hasAnyMove()) {
                setScreen(Screen.ONLINE);
            }
            onlineConnected = true;
            onlineFails = 0;
            onlineError = "";
        } catch (Exception e) {
            // Log the error for debugging - silent failure could mask issues
            android.util.Log.w("TicTacToe3D", "applyOnlineState failed: " + e.getMessage());
        }
    }

    private void pollOnline() {
        if (shuttingDown.get() || pollInFlight || onlineCode.isEmpty() || onlineToken.isEmpty()) return;
        if (now < nextOnlinePollAt) return;
        // Check for stale connection (no successful poll in 60s)
        if (lastSuccessfulPollAt > 0 && now - lastSuccessfulPollAt > STALE_CONNECTION_MS) {
            onlineConnected = false;
            onlineError = "Connection lost — reconnecting…";
            // Force immediate retry
            nextOnlinePollAt = now;
        }
        final long pollStartMs = now;
        pollInFlight = true;
        final String code = onlineCode;
        final String token = onlineToken;
        final int since = onlineVersion;
        Future<?> prev = currentPollFuture;
        if (prev != null && !prev.isDone()) prev.cancel(true);
        currentPollFuture = pollExecutor.submit(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                boolean woke = false; // server fired early because state changed
                try {
                    OnlineClient cl = new OnlineClient(cfg.onlineUrl());
                    // Long-poll: returns the instant the server room changes.
                    JSONObject r = cl.stateWait(code, token, since);
                    pendingStateJson = r.toString();
                    ok = true;
                    woke = r.optBoolean("woke", false);
                } catch (Exception e) {
                    if (Thread.currentThread().isInterrupted()) return; // cancelled
                    String m = e.getMessage();
                    android.util.Log.w("TicTacToe3D", "Poll failed: " + m);
                    if (m != null && m.contains("HTTP 404")) {
                        pendingRoomGone = true; // server restarted / room wiped
                    } else {
                        onlineFails++;
                        if (onlineFails >= 3) {
                            onlineConnected = false;
                            onlineError = "Reconnecting…";
                        }
                    }
                } finally {
                    if (!Thread.currentThread().isInterrupted()) {
                        pollInFlight = false;
                        // Exponential backoff with jitter on failure
                        if (ok) {
                            reconnectAttempt = 0;
                            // Gap since the previous successful poll, BEFORE
                            // updating it — a gap over ~25s means the device
                            // dozed and the game loop paused, so the sample
                            // measures downtime, not the network.
                            long sincePrev = lastSuccessfulPollAt == 0 ? 0
                                    : now - lastSuccessfulPollAt;
                            lastSuccessfulPollAt = now;
                            // Track RTT for connection quality — but only when
                            // the server woke early (state changed before the
                            // deadline). Riding out the full ~20s hold is the
                            // long-poll working, not a slow network. A huge
                            // wall-clock sample means the loop paused mid-poll
                            // (device doze), so cap it to keep the average true.
                            if (woke && (sincePrev == 0 || sincePrev < 25000)
                                    && now - pollStartMs <= 5000) {
                                long rtt = now - pollStartMs;
                                lastRttMs = rtt;
                                avgRttMs = (long) (avgRttMs * (1f - RTT_SMOOTHING) + rtt * RTT_SMOOTHING);
                            }
                            // long-poll server → re-poll instantly (push-like);
                            // old server → keep the classic 600ms cadence
                            nextOnlinePollAt = serverLongPoll ? 0 : now + 600;
                        } else {
                            reconnectAttempt++;
                            long baseDelay = Math.min(1000L << Math.min(reconnectAttempt, 5), MAX_POLL_INTERVAL_MS);
                            long jitter = (long) (rng.nextDouble() * 500); // 0-500ms jitter
                            nextOnlinePollAt = now + baseDelay + jitter;
                        }
                    }
                }
            }
        });
    }

    /** Pre-warm the free host (Render sleeps after 15 min idle; cold start ~1 min).
     *  Called when the ONLINE screen opens so CREATE/JOIN feels fast. */
    public void warmServer() {
        if (serverWarm || serverChecking || shuttingDown.get()) return;
        serverChecking = true;
        actionExecutor.submit(new Runnable() {
            @Override public void run() {
                try {
                    new OnlineClient(cfg.onlineUrl()).health();
                    serverWarm = true;
                } catch (Exception e) {
                    android.util.Log.w("TicTacToe3D", "Warm server failed: " + e.getMessage());
                } finally {
                    serverChecking = false;
                }
            }
        });
    }

    private static String friendlyNetError(Exception e, String fallback) {
        String m = e.getMessage();
        if (m == null || m.isEmpty()) return fallback;
        String lm = m.toLowerCase();
        if (lm.contains("timeout") || lm.contains("timed out")
                || lm.contains("connect") || lm.contains("unreachable")
                || lm.contains("unable to resolve")) {
            return "Server is waking (free host) — try again in a few seconds";
        }
        if (lm.contains("http 404")) return "Room not found — it may have closed";
        if (lm.contains("http 409")) return "Room is full";
        return m;
    }

    // -------------------------------------------------------------------- frame

    public void update(long nowMs) {
        if (lastFrame == 0) lastFrame = nowMs;
        long dt = nowMs - lastFrame;
        lastFrame = nowMs;
        if (dt < 0) dt = 0;
        if (dt > 120) dt = 120;
        now = nowMs;

        if (screen == Screen.SPLASH && !splashDone && now - screenEnterAt > 1500) {
            splashDone = true;
            setScreen(Screen.MENU);
        }

        if (pendingStateJson != null) {
            String js = pendingStateJson;
            pendingStateJson = null;
            try {
                JSONObject o = new JSONObject(js);
                JSONObject st = o.has("state") ? o.getJSONObject("state") : o;
                applyOnlineState(st);
            } catch (Exception ignored) {}
        }
        if (pendingRoomGone) {
            pendingRoomGone = false;
            cfg.clearOnlineSession();
            onlineCode = "";
            onlineToken = "";
            onlineRole = "";
            onlineStatus = "idle";
            onlineConnected = false;
            onlineFails = 0;
            onlineError = "Room closed (server restarted) — create a new one";
            aiDueAt = 0;
            isSpectator = false;
            onlineVersion = 0;
            pendingMoveCell = -1;
            pendingMoveAt = 0;
            clearOfflineQueue();
            if (screen == Screen.GAME) setScreen(Screen.ONLINE);
        }
        if (!onlineMoveError.isEmpty()) {
            onlineError = onlineMoveError;
            onlineMoveError = "";
        }
        // Check for move timeout
        if (mode == MODE_ONLINE && pendingMoveCell >= 0 && pendingMoveAt > 0) {
            if (now - pendingMoveAt > MOVE_TIMEOUT_MS) {
                onlineMoveError = "Move timed out — server unresponsive";
                pendingMoveCell = -1;
                pendingMoveAt = 0;
                synchronized (Game.this) {
                    onlineBusy = false;
                }
            }
        }
        // Process offline move queue when reconnected
        if (mode == MODE_ONLINE && onlineConnected && !offlineMoveQueue.isEmpty() && !isProcessingOfflineQueue) {
            processOfflineMoveQueue();
        }
        if (mode == MODE_ONLINE && !onlineCode.isEmpty()) pollOnline();

        if (screen == Screen.GAME && overlay == OVERLAY_NONE && winner == 0) {
            elapsedMs += dt;
        }

        if (screen == Screen.GAME && overlay == OVERLAY_NONE && winner == 0
                && mode != MODE_ONLINE) {
            // NOTE: online mode is excluded — the authoritative server owns both
            // sides; the local AI must never fire or the board plays itself.
            boolean aiToMove = isAiControlled(turn);
            if (aiToMove) {
                if (aiDueAt == 0) {
                    aiDueAt = now + aiDelayMs();
                } else if (now >= aiDueAt) {
                    int cell = TicTacToeAI.bestMove(cells, turn, levelFor(turn));
                    aiDueAt = 0;
                    if (cell >= 0 && cells[cell] == 0) {
                        place(cell);
                    }
                }
            } else {
                aiDueAt = 0;
            }
        }

        if (resultAt > 0 && now >= resultAt) {
            resultAt = 0;
            overlay = OVERLAY_RESULT;
        }

        if (mode == MODE_AIVSAI && screen == Screen.GAME && overlay == OVERLAY_RESULT
                && autoNextAt > 0 && now >= autoNextAt) {
            autoNextAt = 0;
            starter = 3 - starter;
            beginRound(true);
        }
    }

    private long aiDelayMs() {
        if (mode == MODE_AIVSAI) {
            switch (aiSpeed) {
                case 0:
                    return 1350;
                case 2:
                    return 220;
                default:
                    return 650;
            }
        }
        return 460 + aiLevel * 130;
    }

    // ----------------------------------------------------------------- session

    private boolean sessionValid() {
        if (mode == MODE_ONLINE) return false;
        return screen == Screen.GAME && winner == 0 && hasAnyMove();
    }

    public boolean hasAnyMove() {
        for (int i = 0; i < 9; i++) {
            if (cells[i] != 0) return true;
        }
        return false;
    }

    private void saveSessionIfActive() {
        if (!sessionValid()) return;
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 9; i++) {
                sb.append(cells[i]);
            }
            session.edit()
                    .putBoolean("active", true)
                    .putInt("mode", mode)
                    .putInt("round", round)
                    .putInt("scoreX", scoreX)
                    .putInt("scoreO", scoreO)
                    .putInt("starter", starter)
                    .putInt("turn", turn)
                    .putInt("aiLevel", aiLevel)
                    .putInt("aiLevelX", aiLevelX)
                    .putInt("aiLevelO", aiLevelO)
                    .putInt("aiSpeed", aiSpeed)
                    .putInt("elapsed", (int) elapsedMs)
                    .putString("cells", sb.toString())
                    .putString("p1", p1Name)
                    .putString("p2", p2Name)
                    .apply();
            hasSavedMatch = true;
        } catch (Exception ignored) {
        }
    }

    private void clearSession() {
        session.edit().clear().apply();
        hasSavedMatch = false;
    }

    public void abandonSavedMatch() {
        clearSession();
    }

    public boolean resumeSavedMatch() {
        if (mode == MODE_ONLINE && !onlineCode.isEmpty()) {
            screen = Screen.ONLINE;
            screenEnterAt = now;
            audio.play(AudioEngine.ROUND, 0.6f);
            return true;
        }
        if (!session.getBoolean("active", false)) {
            hasSavedMatch = false;
            return false;
        }
        try {
            String c = session.getString("cells", "000000000");
            if (c == null || c.length() != 9) return false;
            for (int i = 0; i < 9; i++) {
                cells[i] = c.charAt(i) - '0';
                cellAt[i] = 0;
            }
            mode = session.getInt("mode", MODE_VSAI);
            round = session.getInt("round", 1);
            scoreX = session.getInt("scoreX", 0);
            scoreO = session.getInt("scoreO", 0);
            starter = session.getInt("starter", SYM_X);
            turn = session.getInt("turn", SYM_X);
            aiLevel = session.getInt("aiLevel", 1);
            aiLevelX = session.getInt("aiLevelX", 1);
            aiLevelO = session.getInt("aiLevelO", 2);
            aiSpeed = session.getInt("aiSpeed", 1);
            elapsedMs = session.getInt("elapsed", 0);
            p1Name = session.getString("p1", cfg.playerOne());
            p2Name = session.getString("p2", cfg.playerTwo());
            winner = 0;
            winLine = null;
            overlay = OVERLAY_NONE;
            resultAt = 0;
            autoNextAt = 0;
            aiDueAt = 0;
            screen = Screen.GAME;
            screenEnterAt = now;
            audio.play(AudioEngine.ROUND, 0.6f);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Call when app goes to background. Pauses online polling to avoid
     *  hammering the server while the game isn't visible. */
    public void onPause() {
        if (mode == MODE_ONLINE && !onlineCode.isEmpty()) {
            // Cancel current poll but keep session alive
            if (currentPollFuture != null && !currentPollFuture.isDone()) {
                currentPollFuture.cancel(true);
                pollInFlight = false;
            }
            // Don't clear online state - just pause polling
        }
    }

    /** Call when app returns to foreground. Reconciles state with server. */
    public void onResume() {
        if (mode == MODE_ONLINE && !onlineCode.isEmpty()) {
            // Force immediate poll to get latest state
            nextOnlinePollAt = 0;
            reconnectAttempt = 0;
            // If we were disconnected, try to reconnect
            if (!onlineConnected) {
                onlineStatus = "reconnect";
                onlineError = "";
            }
        }
    }

    /** Call on app destroy to clean up network executors (permanent —
     *  no further network use is allowed on this Game instance). */
    public void shutdown() {
        shuttingDown.set(true);
        cancelAllNetworkRequests();
        pollExecutor.shutdownNow();
        actionExecutor.shutdownNow();
    }

    // ==================== Offline Move Queue ====================

    /** Queue a move locally when the connection drops mid-move. */
    private void queueOfflineMove(int cell) {
        synchronized (offlineMoveQueue) {
            offlineMoveQueue.offer(cell);
        }
    }

    /** Drop any queued moves (round change, rematch, leave, room gone). */
    private void clearOfflineQueue() {
        synchronized (offlineMoveQueue) {
            offlineMoveQueue.clear();
        }
        queueRetryAttempt = 0;
        nextQueueAttemptAt = 0;
    }

    /** Send queued moves once the connection is back. Definitive server
     *  rejections (HTTP 4xx — stale turn, occupied, room gone) are dropped;
     *  timeouts/network errors back off 2s → 30s and retry. */
    private void processOfflineMoveQueue() {
        if (isProcessingOfflineQueue || now < nextQueueAttemptAt) return;
        isProcessingOfflineQueue = true;
        actionExecutor.submit(new Runnable() {
            @Override public void run() {
                try {
                    while (true) {
                        Integer cell;
                        synchronized (offlineMoveQueue) {
                            cell = offlineMoveQueue.poll();
                        }
                        if (cell == null) {
                            queueRetryAttempt = 0;
                            break;
                        }
                        if (!onlineConnected || onlineCode.isEmpty() || onlineToken.isEmpty()) {
                            // Connection dropped again — retry when it returns
                            synchronized (offlineMoveQueue) {
                                offlineMoveQueue.offer(cell);
                            }
                            break;
                        }
                        try {
                            OnlineClient cl = new OnlineClient(cfg.onlineUrl());
                            JSONObject r = cl.move(onlineCode, onlineToken, cell);
                            pendingStateJson = r.toString(); // reconcile the board
                            // Space queued moves out so the server breathes
                            Thread.sleep(200);
                        } catch (InterruptedException ie) {
                            synchronized (offlineMoveQueue) {
                                offlineMoveQueue.offer(cell);
                            }
                            break;
                        } catch (Exception e) {
                            String m = e.getMessage() == null ? "" : e.getMessage();
                            if (m.startsWith("HTTP 4")) {
                                // The board moved on without this move — drop it
                                android.util.Log.w("TicTacToe3D", "Queued move dropped: " + m);
                            } else {
                                // Timeout / network error — retry later with backoff
                                synchronized (offlineMoveQueue) {
                                    offlineMoveQueue.offer(cell);
                                }
                                queueRetryAttempt++;
                                long backoff = Math.min(2000L << Math.min(queueRetryAttempt, 4), 30000L);
                                nextQueueAttemptAt = now + backoff;
                                break;
                            }
                        }
                    }
                } finally {
                    isProcessingOfflineQueue = false;
                }
            }
        });
    }

    /** Get connection quality description for UI. */
    public String getConnectionQuality() {
        if (!onlineConnected) return "Disconnected";
        if (avgRttMs < 100) return "Excellent";
        if (avgRttMs < 250) return "Good";
        if (avgRttMs < 500) return "Fair";
        return "Poor";
    }

    /** Get RTT in milliseconds for UI display. */
    public long getAvgRttMs() {
        return avgRttMs;
    }

    /** Check if there are pending offline moves. */
    public boolean hasPendingOfflineMoves() {
        return !offlineMoveQueue.isEmpty();
    }

    /** Get count of pending offline moves. */
    public int getPendingOfflineMovesCount() {
        return offlineMoveQueue.size();
    }

    // ==================== Spectator Mode ====================

    /** Join a room as spectator (no token, read-only). */
    public void joinAsSpectator(String code) {
        if (onlineBusy) return;
        String c = code == null ? "" : code.trim().toUpperCase();
        if (c.length() != 6) { onlineError = "Code must be 6 letters"; return; }
        onlineBusy = true;
        onlineError = "";
        onlineStatus = "joining";
        final String cc = c;
        onlineVersion = 0; // new room — restart version tracking
        actionExecutor.submit(new Runnable() {
            @Override public void run() {
                try {
                    OnlineClient cl = new OnlineClient(cfg.onlineUrl());
                    // Dedicated spectator endpoint — joining with the name
                    // "SPECTATOR" would either 409 (full room) or take the O seat
                    JSONObject r = cl.spectate(cc);
                    onlineCode = r.getJSONObject("state").getString("code");
                    onlineToken = r.getString("token");
                    onlineRole = "S";
                    isSpectator = true;
                    cfg.setOnlineSession(onlineCode, onlineToken, onlineRole);
                    onlineStatus = r.getJSONObject("state").getString("status");
                    pendingStateJson = r.getJSONObject("state").toString();
                    onlineFails = 0;
                    reconnectAttempt = 0;
                    lastSuccessfulPollAt = now;
                    onlineConnected = true;
                    mode = MODE_ONLINE;
                } catch (Exception e) {
                    if (Thread.currentThread().isInterrupted()) return;
                    android.util.Log.w("TicTacToe3D", "Spectator join failed: " + e.getMessage());
                    final String err = friendlyNetError(e, "join failed");
                    uiHandler.post(new Runnable() {
                        @Override public void run() {
                            onlineError = err;
                            onlineStatus = "idle";
                            onlineBusy = false;
                        }
                    });
                } finally {
                    if (!Thread.currentThread().isInterrupted()) {
                        uiHandler.post(new Runnable() {
                            @Override public void run() { onlineBusy = false; }
                        });
                    }
                }
            }
        });
    }

    /** Check if current player is a spectator. */
    public boolean isSpectator() {
        return isSpectator;
    }
}
