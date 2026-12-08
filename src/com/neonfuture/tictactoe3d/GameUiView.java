package com.neonfuture.tictactoe3d;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.InputFilter;
import android.util.AttributeSet;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Hand-drawn neon UI: menus, HUD, overlays, tutorial and settings. */
public final class GameUiView extends View {

    private static final int VW = 1080;
    private static final int VH = 2160;

    private static final int STYLE_PRIMARY = 0;
    private static final int STYLE_GLASS = 1;
    private static final int STYLE_DANGER = 2;
    private static final int STYLE_ACCENT = 3;

    private final Game game;
    private SceneRenderer renderer;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    // Dedicated opaque paint for the theme swatches (glowPaint carries text alpha).
    private final Paint swatchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmpRect = new RectF();
    private final Path tmpPath = new Path();
    private final Rect tmpTextBounds = new Rect();

    private static final String[] ICON_NAMES = {"ROCKET", "CAT", "STAR", "ROBOT", "NEON X", "NEON O"};
    private static final int[] ICON_RES = {
            R.drawable.icon_rocket, R.drawable.icon_cat,
            R.drawable.icon_star, R.drawable.icon_robot,
            R.drawable.icon_neon_x, R.drawable.icon_neon_o
    };

    private Bitmap[] avatars = new Bitmap[6];
    private boolean avatarsLoaded;
    private final Path avatarClip = new Path();
    private final Paint avatarPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private Typeface tfHeavy;
    private Typeface tfMid;

    private float s = 1f;
    private float ox = 0f;
    private float oy = 0f;
    private int safeL, safeT, safeR, safeB;

    private final float[] nodeL = new float[256];
    private final float[] nodeT = new float[256];
    private final float[] nodeR = new float[256];
    private final float[] nodeB = new float[256];
    private final String[] nodeId = new String[256];
    private int nodeCount;

    private String pressedId;
    private String activeSliderId;
    // Content-space rows of the audio sliders, recorded while drawing the settings.
    private float musicRowT, musicRowB, sfxRowT, sfxRowB;
    private float settingsScroll;
    private Game.Screen lastUiScreen;
    private float scrollStartY;
    private float scrollStartValue;
    private boolean settingsScrolling;
    private int touchCell = -1;
    private int downCell = -1;
    private float touchDownX, touchDownY;

    private Game.Screen lastScreen;
    private long screenSeenAt;
    private long demoStart;
    private long lastDebugAt;

    private Shader topScrim;
    private Shader bottomScrim;

    private int thPrimary;
    private int thSecondary;

    public GameUiView(Context context, Game game) {
        super(context);
        this.game = game;
        setFocusable(true);
        setFocusableInTouchMode(true);
        tfHeavy = Typeface.create("sans-serif-black", Typeface.BOLD);
        if (tfHeavy == null) tfHeavy = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
        tfMid = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        if (tfMid == null) tfMid = Typeface.SANS_SERIF;
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
        demoStart = SystemClock.uptimeMillis();
    }

    public void setRenderer(SceneRenderer r) {
        renderer = r;
    }

    public void setSafeInsets(int l, int t, int r, int b) {
        if (safeL == l && safeT == t && safeR == r && safeB == b) return;
        safeL = l;
        safeT = t;
        safeR = r;
        safeB = b;
        invalidate();
    }

    private void computeLayout() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float availH = Math.max(1f, h - safeT - safeB - 24f);
        s = Math.min(w / (float) VW, availH / (float) (VH - 40));
        s = Math.max(0.2f, s);
        ox = (w - VW * s) * 0.5f;
        oy = safeT + (availH - (VH - 40) * s) * 0.5f + 12f;
    }

    private float X(float v) {
        return ox + v * s;
    }

    private float Y(float v) {
        return oy + v * s;
    }

    private float L(float v) {
        return v * s;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void onDraw(Canvas canvas) {
        if (game == null) return;
        computeLayout();
        long now = SystemClock.uptimeMillis();
        if (lastScreen != game.screen) {
            lastScreen = game.screen;
            screenSeenAt = now;
            pressedId = null;
            touchCell = -1;
        }
        Theme th = Theme.getCurrent();
        thPrimary = th.primary;
        thSecondary = th.secondary;
        nodeCount = 0;

        if (topScrim == null) buildScrims();

        // entering SETTINGS always starts scrolled to the top
        if (game.screen != lastUiScreen) {
            if (game.screen == Game.Screen.SETTINGS) settingsScroll = 0f;
            lastUiScreen = game.screen;
        }

        switch (game.screen) {
            case SPLASH:
                drawSplash(canvas, now, th);
                break;
            case MENU:
                drawMenu(canvas, now, th);
                break;
            case MODES:
                drawModes(canvas, now, th);
                break;
            case LOCAL_SETUP:
                drawLocalSetup(canvas, now, th);
                break;
            case PLAYER_SETUP:
                drawPlayerSetup(canvas, now, th);
                break;
            case ONLINE:
                drawOnline(canvas, now, th);
                break;
            case HOW_TO:
                drawHowTo(canvas, now, th);
                break;
            case LEADERBOARD:
                drawLeaderboard(canvas, now, th);
                break;
            case STATS:
                drawStats(canvas, now, th);
                break;
            case SETTINGS:
                drawSettings(canvas, now, th);
                break;
            case DEV_INFO:
                drawDevInfo(canvas, now, th);
                break;
            case GAME:
                drawGame(canvas, now, th);
                break;
            default:
                break;
        }

        if (game.screen != Game.Screen.SPLASH) {
            if (game.overlay == Game.OVERLAY_PAUSE) drawPause(canvas, now, th);
            if (game.overlay == Game.OVERLAY_RESULT) drawResult(canvas, now, th);
        }

        if (now - lastDebugAt > 600) {
            lastDebugAt = now;
            StringBuilder sb = new StringBuilder(160);
            sb.append("s=").append(String.format(java.util.Locale.US, "%.3f", s));
            sb.append(" ox=").append(Math.round(ox));
            sb.append(" oy=").append(Math.round(oy));
            sb.append(" screen=").append(game.screen);
            sb.append(" overlay=").append(game.overlay);
            if (renderer != null) {
                sb.append(" cells=");
                for (int i = 0; i < 9; i++) {
                    if (i > 0) sb.append('|');
                    sb.append(Math.round(renderer.cellPx[i * 2])).append(',')
                            .append(Math.round(renderer.cellPx[i * 2 + 1]));
                }
            }
            Log.d("NeonUi", sb.toString());
        }
        postInvalidateOnAnimation();
    }

    private void buildScrims() {
        int w = Math.max(1, getWidth());
        int h = Math.max(1, getHeight());
        topScrim = new LinearGradient(0, 0, 0, h * 0.34f,
                new int[]{0xCC02050D, 0x8802050D, 0x0002050D}, null, Shader.TileMode.CLAMP);
        bottomScrim = new LinearGradient(0, h * 0.72f, 0, h,
                new int[]{0x0002050D, 0x9A02050D, 0xE602050D}, null, Shader.TileMode.CLAMP);
    }

    // ------------------------------------------------------------------- splash

    private void drawSplash(Canvas c, long now, Theme th) {
        c.drawRect(0, 0, getWidth(), getHeight(), paintFill(0xFF02040B));
        float cx = X(540);
        float cy = Y(880);
        float pulse = 0.85f + 0.15f * (float) Math.sin(now / 260.0);
        drawGlowCircle(c, cx, cy, L(300) * pulse, th.primary, 26);
        drawGlyphO(c, cx, cy, L(330), th.oColor, 0.95f);
        drawGlyphX(c, cx, cy, L(190), th.xColor, 0.98f);
        text(c, "TIC TAC TOE", cx, Y(1180), 76, 0xFFEAF7FF, "center", true, 0.10f, 0.55f);
        text(c, "NEON FUTURE", cx, Y(1240), 30, th.primary, "center", false, 0.42f, 0.5f);

        float p = Math.min(1f, (now - screenSeenAt) / 1400f);
        tmpRect.set(X(300), Y(1400), X(780), Y(1412));
        c.drawRoundRect(tmpRect, L(6), L(6), paintFill(0x33FFFFFF));
        tmpRect.set(X(300), Y(1400), X(300 + 480 * p), Y(1412));
        c.drawRoundRect(tmpRect, L(6), L(6), paintFill(th.primary));
        drawGlowPanel(c, X(300), Y(1400), X(780), Y(1412), L(6), th.primary, 110);
        text(c, "INITIALISING HOLOGRID", cx, Y(1470), 20, 0x99FFFFFF, "center", false, 0.34f, 0f);
    }

    // --------------------------------------------------------------------- menu

    private void drawMenu(Canvas c, long now, Theme th) {
        c.drawRect(0, 0, getWidth(), getHeight(), paintFill(0x00000000));
        c.drawRect(0, 0, getWidth(), getHeight() * 0.42f, paintShader(topScrim));

        // profile chip
        float float1 = (float) Math.sin(now / 900.0) * L(3);
        panel(c, 60, 56 + float1, 560, 168 + float1, 56, 0xCC081120, th.primary, 0.20f);
        drawAvatar(c, X(122), Y(112 + float1), L(42), Game.SYM_X, th);
        text(c, game.cfg.playerOne(), X(182), Y(100 + float1), 30, 0xFFEAF7FF, "left", true, 0.06f, 0.15f);
        text(c, "NEON PILOT  •  " + game.stats.wins() + " WINS", X(182), Y(138 + float1), 20,
                0xFF7E96BC, "left", false, 0.16f, 0f);

        iconButton(c, "settings_top", 1010, 112 + float1, 44, th);

        // logo
        float glowPulse = 0.45f + 0.15f * (float) Math.sin(now / 700.0);
        text(c, "TIC TAC TOE", X(540), Y(360), 96, 0xFFF2FBFF, "center", true, 0.04f, glowPulse);
        text(c, "NEON FUTURE", X(540), Y(422), 30, th.primary, "center", false, 0.46f, 0.6f);
        drawGradientRule(c, 540, 462, 520, th, 0.7f);

        // play button
        primaryButton(c, "play_now", "PLAY NOW", 540, 590, 900, 150, 0);

        float y = 700;
        if (game.hasSavedMatch) {
            ghostButton(c, "resume", "RESUME LAST MATCH", 540, y + 40, 640, 84, th, 1);
            y += 92;
        }

        float gridTop = Math.max(y + 12, 790);
        secondaryButton(c, "modes", "GAME MODES", 275, gridTop + 60, 420, 120, th, 2);
        secondaryButton(c, "multiplayer", "MULTIPLAYER", 805, gridTop + 60, 420, 120, th, 3);
        secondaryButton(c, "howto", "HOW TO PLAY", 275, gridTop + 210, 420, 120, th, 4);
        secondaryButton(c, "leaderboard", "LEADERBOARD", 805, gridTop + 210, 420, 120, th, 5);
        secondaryButton(c, "stats", "STATISTICS", 275, gridTop + 360, 420, 120, th, 6);
        secondaryButton(c, "settings", "SETTINGS", 805, gridTop + 360, 420, 120, th, 7);
        dangerButton(c, "exit_app", "EXIT APP", 540, gridTop + 500, 700, 110, th, 8);
        // preview caption (below the 3D board, clear of its footprint)
        float capY = Y(2020);
        line.setColor(0x22FFFFFF);
        line.setStrokeWidth(L(1.2f));
        c.drawLine(X(120), capY, X(370), capY, line);
        c.drawLine(X(710), capY, X(960), capY, line);
        text(c, "LIVE 3D PREVIEW", X(540), capY + L(9), 20, 0x998FA6C8, "center", false, 0.42f, 0f);

        // footer — developer credit
        text(c, "CRAFTED BY  KAIS HAVERY", X(540), Y(2090), 22,
                0x99A8D8EA, "center", false, 0.24f, 0.25f);
        text(c, "v1.0.0", X(1010), Y(2090), 18, 0x44A8BDDC, "right", false, 0.1f, 0f);
    }

    // -------------------------------------------------------------------- modes

    private void drawModes(Canvas c, long now, Theme th) {
        header(c, "GAME MODES", "SELECT YOUR BATTLE", th);

        // local card
        card(c, 60, 290, 1020, 760, th, 0);
        text(c, "LOCAL DUEL", X(120), Y(380), 46, 0xFFEAF7FF, "left", true, 0.04f, 0.3f);
        text(c, "TWO PLAYERS  •  ONE DEVICE", X(120), Y(424), 22, th.primary, "left", false, 0.22f, 0f);
        text(c, "Pass the phone and outplay your rival", X(120), Y(480), 26, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        drawGlyphX(c, X(880), Y(400), L(80), th.xColor, 0.9f);
        drawGlyphO(c, X(960), Y(400), L(80), th.oColor, 0.9f);
        primaryButton(c, "start_local", "START DUEL", 540, 660, 780, 120, 1);

        // vs ai card
        card(c, 60, 820, 1020, 1420, th, 1);
        text(c, "VS ARTIFICIAL INTELLIGENCE", X(120), Y(910), 40, 0xFFEAF7FF, "left", true, 0.03f, 0.3f);
        text(c, "YOU PLAY X  •  NEXUS PLAYS O", X(120), Y(952), 22, th.secondary, "left", false, 0.20f, 0f);
        text(c, "AI DIFFICULTY", X(120), Y(1004), 22, 0xFF9FB3D0, "left", false, 0.26f, 0f);
        pill(c, "diff_0", "EASY", 240, 1100, 240, 76, game.aiLevel == 0, th, 2);
        pill(c, "diff_1", "MEDIUM", 500, 1100, 240, 76, game.aiLevel == 1, th, 3);
        pill(c, "diff_2", "HARD", 760, 1100, 240, 76, game.aiLevel == 2, th, 4);
        text(c, TicTacToeAI.DESCRIPTORS[game.aiLevel], X(120), Y(1190), 24, 0xFF7E96BC, "left", false, 0.04f, 0f);
        primaryButton(c, "start_ai", "START MATCH", 540, 1330, 780, 120, 5);

        // ai vs ai card
        card(c, 60, 1450, 1020, 2040, th, 2);
        text(c, "AI VS AI  SPECTATOR", X(120), Y(1540), 40, 0xFFEAF7FF, "left", true, 0.03f, 0.3f);
        text(c, "WATCH TWO MINDS FIGHT", X(120), Y(1582), 22, th.primary, "left", false, 0.20f, 0f);

        text(c, "ALPHA (X)", X(120), Y(1660), 22, th.xColor, "left", false, 0.2f, 0f);
        pill(c, "alpha_0", "EASY", 360, 1640, 180, 68, game.aiLevelX == 0, th, 6);
        pill(c, "alpha_1", "MEDIUM", 555, 1640, 190, 68, game.aiLevelX == 1, th, 7);
        pill(c, "alpha_2", "HARD", 760, 1640, 180, 68, game.aiLevelX == 2, th, 8);

        text(c, "OMEGA (O)", X(120), Y(1760), 22, th.oColor, "left", false, 0.2f, 0f);
        pill(c, "omega_0", "EASY", 360, 1740, 180, 68, game.aiLevelO == 0, th, 9);
        pill(c, "omega_1", "MEDIUM", 555, 1740, 190, 68, game.aiLevelO == 1, th, 10);
        pill(c, "omega_2", "HARD", 760, 1740, 180, 68, game.aiLevelO == 2, th, 11);

        text(c, "SPEED", X(120), Y(1860), 22, 0xFF9FB3D0, "left", false, 0.2f, 0f);
        pill(c, "speed_0", "SLOW", 360, 1840, 170, 68, game.aiSpeed == 0, th, 12);
        pill(c, "speed_1", "NORMAL", 545, 1840, 190, 68, game.aiSpeed == 1, th, 13);
        pill(c, "speed_2", "FAST", 750, 1840, 180, 68, game.aiSpeed == 2, th, 14);

        primaryButton(c, "start_ai_vs_ai", "WATCH MATCH", 540, 1960, 780, 110, 15);
    }

    // ---------------------------------------------------------------- local duel

    private void drawLocalSetup(Canvas c, long now, Theme th) {
        header(c, "LOCAL DUEL", "PASS AND PLAY", th);

        playerNamePanel(c, 60, 300, 500, 620, Game.SYM_X, game.cfg.playerOne(), "name_p1", th, 0);
        playerNamePanel(c, 580, 300, 1020, 620, Game.SYM_O, game.cfg.playerTwo(), "name_p2", th, 1);

        drawGlowCircle(c, X(540), Y(460), L(52), th.secondary, 18);
        text(c, "VS", X(540), Y(474), 38, 0xFFEAF7FF, "center", true, 0.1f, 0.4f);

        text(c, "PLAYER 1 (X) — CHOOSE ICON", X(90), Y(648), 24, th.xColor, "left", false, 0.22f, 0.2f);
        drawIconRow(c, 698, 1, th);
        text(c, "PLAYER 2 (O) — CHOOSE ICON", X(90), Y(844), 24, th.oColor, "left", false, 0.22f, 0.2f);
        drawIconRow(c, 890, 2, th);

        if (avatarHint != null && now - avatarHintAt < 3200) {
            text(c, avatarHint, X(540), Y(1006), 24, 0xFFFF9DB0, "center", false, 0.04f, 0.55f);
        } else {
            text(c, "Tap a name to rename — or START to keep it", X(540), Y(1006), 24, 0xFF7E96BC, "center", false, 0.04f, 0f);
        }
        if (game.cfg.playerOneAvatar() == game.cfg.playerTwoAvatar()) {
            text(c, "PICK A DIFFERENT ICON FOR EACH PLAYER", X(540), Y(1320), 22, 0xFFFF9DB0,
                    "center", true, 0.16f, 0.5f);
        }

        panel(c, 60, 1030, 1020, 1290, 36, 0x88091020, th.primary, 0.14f);
        text(c, "HOW IT COUNTS", X(120), Y(1100), 26, th.primary, "left", false, 0.24f, 0f);
        text(c, "•  Winner stays on the scoreboard for this match", X(120), Y(1160), 26, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        text(c, "•  Alternate starter each rematch", X(120), Y(1210), 26, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        text(c, "•  First to line up three wins the round", X(120), Y(1260), 26, 0xFF9FB3D0, "left", false, 0.02f, 0f);

        primaryButton(c, "start_local_match", "START DUEL", 540, 1450, 900, 150, 2);
        ghostButton(c, "back", "BACK", 540, 1630, 360, 90, th, 3);
    }

    private void drawPlayerSetup(Canvas c, long now, Theme th) {
        header(c, "VS AI", "CHOOSE YOUR FIGHTER", th);

        // your panel
        float l = 60, t = 300, r = 1020, b = 620;
        int col = th.xColor;
        panel(c, l, t, r, b, 40, 0xAA0A1322, col, 0.32f);
        drawAvatar(c, X(190), Y(460), L(84), Game.SYM_X, th);
        text(c, game.cfg.playerOne(), X(310), Y(428), 40, 0xFFEAF7FF, "left", true, 0.04f, 0.3f);
        text(c, "YOU PLAY X", X(310), Y(476), 22, col, "left", false, 0.28f, 0.2f);
        addNode("name_p1", 310, 392, 800, 492);
        text(c, "Tap name to rename — or START to keep", X(310), Y(530), 20, 0xFF7E96BC, "left", false, 0.04f, 0f);

        text(c, "YOUR ICON — CHOOSE ONE", X(90), Y(670), 26, th.xColor, "left", false, 0.22f, 0.2f);
        drawIconRow(c, 724, 1, th);

        // difficulty
        text(c, "AI DIFFICULTY", X(90), Y(842), 26, 0xFFBFD3EA, "left", false, 0.08f, 0f);
        pill(c, "diff_0", "EASY", 240, 906, 240, 78, game.aiLevel == 0, th, 2);
        pill(c, "diff_1", "MEDIUM", 500, 906, 240, 78, game.aiLevel == 1, th, 3);
        pill(c, "diff_2", "HARD", 760, 906, 240, 78, game.aiLevel == 2, th, 4);
        text(c, TicTacToeAI.DESCRIPTORS[game.aiLevel], X(120), Y(1010), 24, 0xFF7E96BC, "left", false, 0.04f, 0f);

        // nexus preview + AI ICON picker
        panel(c, 60, 1060, 1020, 1320, 36, 0x99080F1C, th.oColor, 0.2f);
        drawAvatar(c, X(170), Y(1190), L(76), Game.SYM_O, th);
        text(c, "AI  " + TicTacToeAI.NAMES[game.aiLevel], X(280), Y(1178), 34, 0xFFEAF7FF, "left", true, 0.04f, 0.3f);
        text(c, "NEXUS PLAYS O", X(280), Y(1220), 22, th.oColor, "left", false, 0.22f, 0.2f);
        text(c, "PICK THE AI FIGHTER", X(960), Y(1220), 20, 0xFF7E96BC, "right", false, 0.22f, 0f);
        text(c, "AI ICON — CHOOSE ONE", X(90), Y(1360), 26, th.oColor, "left", false, 0.22f, 0.2f);
        drawAiIconRow(c, 1420, th);

        primaryButton(c, "start_ai_from_setup", "START MATCH", 540, 1640, 900, 150, 5);
        ghostButton(c, "back", "BACK", 540, 1820, 360, 90, th, 6);
    }

    private void drawOnline(Canvas c, long now, Theme th) {
        header(c, "MULTIPLAYER", "ONLINE ROOMS", th);
        if (!game.onlineCode.isEmpty() && !game.onlineJustLeft) {
            boolean spectator = game.isSpectator();
            panel(c, 60, 320, 1020, spectator ? 870 : 1000, 40, 0xAA0A1322, th.primary, 0.3f);
            text(c, "ROOM CODE", X(540), Y(400), 24, 0xFF7E96BC, "center", false, 0.34f, 0f);
            addNode("copy_code", 60, 428, 1020, 516);
            text(c, game.onlineCode, X(540), Y(478), 84, 0xFFF2FBFF, "center", true, 0.14f, 0.6f);

            // Role indicator with spectator support
            String roleText = spectator
                    ? (game.onlineSpectators > 1 ? "SPECTATOR  •  " + game.onlineSpectators + " WATCHING" : "SPECTATOR")
                    : "ROLE " + game.onlineRole;
            String sub = "waiting".equals(game.onlineStatus)
                    ? "Share this code with your friend — TAP THE CODE TO COPY"
                    : (!game.onlineConnected ? "RECONNECTING…" : "PLAYING  •  " + roleText);
            text(c, sub, X(540), Y(530), 26, game.onlineConnected ? th.primary : 0xFFFF9DB0,
                    "center", false, 0.14f, game.onlineConnected ? 0.4f : 0.6f);
            if (!game.onlineConnected) {
                text(c, "Connection lost — resyncing automatically", X(540), Y(576), 20, 0xFF7E96BC,
                        "center", false, 0.02f, 0f);
            }

            // Connection quality indicator
            if (game.onlineConnected) {
                String quality = game.getConnectionQuality();
                long rtt = game.getAvgRttMs();
                int qualityColor = quality.equals("Excellent") ? 0xFF5BFFC8 :
                                 quality.equals("Good") ? 0xFF2FE7FF :
                                 quality.equals("Fair") ? 0xFFFFD700 : 0xFFFF5C7A;
                text(c, "CONNECTION: " + quality + "  (" + rtt + "ms)", X(540), Y(576), 20, qualityColor,
                        "center", false, 0.14f, 0.3f);
            }

            // Offline move queue indicator
            if (game.hasPendingOfflineMoves()) {
                int count = game.getPendingOfflineMovesCount();
                text(c, "⚠ " + count + " move" + (count > 1 ? "s" : "") + " queued — sending on reconnect",
                        X(540), Y(608), 20, 0xFFFFD700, "center", false, 0.02f, 0.4f);
            }

            // Move timeout indicator
            if (game.pendingMoveCell >= 0 && game.pendingMoveAt > 0) {
                long waitTime = now - game.pendingMoveAt;
                if (waitTime > 5000) {
                    text(c, "⏳ Move pending... (" + (waitTime / 1000) + "s)",
                            X(540), Y(636), 20, 0xFFFFD700, "center", false, 0.02f, 0.4f);
                }
            }

            if (!game.onlineError.isEmpty()) {
                text(c, game.onlineError, X(540), Y(664), 20, 0xFFFF9DB0, "center", false, 0.02f, 0f);
            }

            if (spectator) {
                text(c, "Spectators watch in read-only mode", X(540), Y(700), 24,
                        0xFF8B5CF6, "center", false, 0.1f, 0.2f);
                dangerButton(c, "online_leave", "LEAVE ROOM", 540, 800, 640, 108, th, 0);
            } else {
                // live profile editing — changes sync to the server instantly
                text(c, "YOUR ICON — SERVER-SYNCED", X(90), Y(700), 26, th.xColor, "left", false, 0.22f, 0.2f);
                drawIconRow(c, 752, 1, th);
                addNode("name_online", 60, 842, 1020, 892);
                text(c, "PLAYING AS  " + game.cfg.playerOne() + "   —   TAP TO RENAME",
                        X(540), Y(874), 24, 0xFFBFD3EA, "center", false, 0.14f, 0.2f);
                dangerButton(c, "online_leave", "LEAVE ROOM", 540, 940, 640, 108, th, 0);
            }
            ghostButton(c, "back", "BACK", 540, spectator ? 940 : 1070, 360, 88, th, 1);
        } else if (game.onlineJustLeft) {
            // Post-leave transition: create, join by code, or spectate
            // Animated scale-in: 0.8 -> 1.0 over 300ms
            float transitionP = Math.min(1f, (now - screenSeenAt) / 300f);
            float scale = 0.8f + 0.2f * transitionP;
            panel(c, 60, 320, 1020, 920, 40, 0xAA0A1322, th.primary, 0.3f);
            text(c, "LEFT ROOM", X(540), Y(420), (int)(32 * scale), 0xFF7E96BC, "center", false, 0.34f * scale, 0f);
            text(c, "You have left the room.", X(540), Y(470), (int)(24 * scale), 0xFFBFD3EA, "center", false, 0.14f * scale, 0.4f);
            primaryButton(c, "online_create", "CREATE ROOM", 540, 560, (int)(760 * scale), (int)(130 * scale), 2);
            secondaryButton(c, "online_join", "ENTER CODE", 540, 700, (int)(760 * scale), (int)(120 * scale), th, 3);
            secondaryButton(c, "online_spectate", "JOIN AS SPECTATOR", 540, 830, (int)(760 * scale), (int)(110 * scale), th, 4);
            ghostButton(c, "back", "BACK", 540, 970, (int)(360 * scale), (int)(88 * scale), th, 1);
            // Play sound effect only once when transitioning to post-leave screen
            if (!game.onlineJustLeftSoundPlayed) {
                game.haptics.tap();
                game.audio.play(AudioEngine.TAP, 0.7f);
                game.onlineJustLeftSoundPlayed = true;
            }
        } else {
            // Reset sound flag when leaving the post-leave screen
            if (game.screen != Game.Screen.ONLINE || !game.onlineJustLeft) {
                game.onlineJustLeftSoundPlayed = false;
            }
            panel(c, 60, 320, 1020, 560, 40, 0xAA0A1322, th.primary, 0.3f);
            drawAvatar(c, X(190), Y(440), L(72), Game.SYM_X, th);
            text(c, game.cfg.playerOne(), X(310), Y(430), 36, 0xFFEAF7FF, "left", true, 0.04f, 0.3f);
            addNode("name_p1", 310, 392, 900, 450);
            text(c, "Tap name to rename — or keep it", X(310), Y(482), 22, 0xFF7E96BC, "left", false, 0.04f, 0f);
            text(c, "YOUR ICON — CHOOSE ONE", X(90), Y(630), 26, th.xColor, "left", false, 0.22f, 0.2f);
            drawIconRow(c, 684, 1, th);

            // Stack below the icon row (icons + labels end ≈800) so nothing overlaps.
            primaryButton(c, "online_create", "CREATE ROOM", 540, 900, 760, 130, 2);
            secondaryButton(c, "online_join", "ENTER CODE", 540, 1050, 760, 120, th, 3);
            secondaryButton(c, "online_spectate", "JOIN AS SPECTATOR", 540, 1190, 760, 110, th, 4);
            if (!game.onlineError.isEmpty()) {
                text(c, game.onlineError, X(540), Y(1290), 22, 0xFFFF9DB0, "center", false, 0.02f, 0.4f);
            }
            String busy = "busy".equals(game.onlineStatus) ? "…" : "";
            text(c, "Online uses the server in Settings. Reconnect is automatic.",
                    X(540), Y(1330), 20, 0xFF6F87A8, "center", false, 0.04f, 0f);
            if (!game.serverWarm) {
                text(c, "WAKING FREE SERVER — FIRST TRY CAN TAKE UP TO A MINUTE",
                        X(540), Y(1372), 19, 0xFFFFC866, "center", false, 0.04f, 0.3f);
            }
            ghostButton(c, "back", "BACK", 540, 1470, 360, 88, th, 4);
            if (game.onlineBusy) text(c, "WORKING" + busy, X(540), Y(1550), 22, th.primary,
                    "center", false, 0.3f, 0.5f);
        }
    }

    private void drawDevInfo(Canvas c, long now, Theme th) {
        header(c, "DEVELOPER", "CRAFTED BY KAIS HAVERY", th);
        int y = 340;
        panel(c, 60, y, 1020, y + 260, 36, 0x99080F1C, th.primary, 0.18f);
        text(c, "DEVELOPER", X(120), Y(y + 62), 26, th.primary, "left", false, 0.3f, 0.2f);
        text(c, "KAIS HAVERY", X(120), Y(y + 130), 52, 0xFFF2FBFF, "left", true, 0.06f, 0.4f);
        text(c, "Tic Tac Toe 3D — Neon Future", X(120), Y(y + 180), 26, 0xFFD6E6FF, "left", false, 0.02f, 0f);
        text(c, "Version 1.0.0 (code 1)  •  com.neonfuture.tictactoe3d", X(120), Y(y + 222), 22, 0xFF7E96BC, "left", false, 0.02f, 0f);
        y += 300;
        panel(c, 60, y, 1020, y + 420, 36, 0x99080F1C, th.primary, 0.16f);
        text(c, "ENGINE", X(120), Y(y + 62), 26, th.primary, "left", false, 0.3f, 0.2f);
        text(c, "Native Android Java + OpenGL ES 3.0", X(120), Y(y + 116), 28, 0xFFEAF7FF, "left", true, 0.03f, 0.25f);
        text(c, "Custom renderer (SceneRenderer, MeshBuilder,", X(120), Y(y + 162), 24, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        text(c, "ParticleSystem, Mat4, GlUtil) — no Unity,", X(120), Y(y + 198), 24, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        text(c, "no Gradle, no WebView. Raw SDK build.", X(120), Y(y + 234), 24, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        text(c, "Offline, minSdk 26, targetSdk 35, portrait.", X(120), Y(y + 280), 24, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        text(c, "Procedural audio (AudioEngine) — no assets.", X(120), Y(y + 326), 24, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        text(c, "Canvas UI (GameUiView) + SharedPreferences.", X(120), Y(y + 372), 24, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        y += 460;
        panel(c, 60, y, 1020, y + 340, 36, 0x99080F1C, th.primary, 0.16f);
        text(c, "AI MODELS", X(120), Y(y + 62), 26, th.primary, "left", false, 0.3f, 0.2f);
        text(c, "TicTacToeAI (TicTacToeAI.java):", X(120), Y(y + 116), 28, 0xFFEAF7FF, "left", true, 0.03f, 0.25f);
        text(c, "• Easy — random move", X(120), Y(y + 170), 26, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        text(c, "• Medium — win / block / double-threat", X(120), Y(y + 214), 26, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        text(c, "• Hard — perfect minimax + alpha-beta", X(120), Y(y + 258), 26, 0xFF9FB3D0, "left", false, 0.02f, 0f);
        text(c, "AI vs AI: Alpha (X) / Omega (O) levels.", X(120), Y(y + 302), 24, 0xFF7E96BC, "left", false, 0.02f, 0f);
        ghostButton(c, "back_dev", "BACK TO SETTINGS", 540, y + 460, 640, 100, th, 9);
    }

    private void playerNamePanel(Canvas c, float l, float t, float r, float b, int symbol,
                                 String name, String id, Theme th, int idx) {
        float a = appear(idx);
        float yoff = (1f - a) * L(60);
        int color = symbol == Game.SYM_X ? th.xColor : th.oColor;
        addNode(id, l, t + yoff / s, r, b + yoff / s);
        panel(c, l, t + yoff / s, r, b + yoff / s, 40, 0xAA0A1322, color, 0.32f);
        float cx = X((l + r) * 0.5f);
        float cy = Y((t + b) * 0.5f) + yoff;
        drawAvatar(c, cx, cy - L(52), L(60), symbol, th);
        text(c, name, cx, Y((t + b) * 0.5f + 70) + yoff, 32, 0xFFEAF7FF, "center", true, 0.06f, 0.25f);
        text(c, "TAP TO RENAME", cx, Y((t + b) * 0.5f + 108) + yoff, 18, 0xFF7E96BC, "center", false, 0.24f, 0f);
    }

    // ---------------------------------------------------------------- how to play

    private void drawHowTo(Canvas c, long now, Theme th) {
        header(c, "HOW TO PLAY", "MASTER THE GRID", th);

        String[] titles = {
                "THE BOARD", "PLAYER X", "PLAYER O", "TAKE TURNS", "WIN THE LINE", "STALEMATE"
        };
        String[] bodies = {
                "A 3x3 holographic grid of nine glass cells.",
                "Player one places glowing cyan X marks.",
                "Player two places glowing violet O rings.",
                "Turns always alternate, one mark per turn.",
                "Line up three matching marks in any row, column or diagonal.",
                "If all nine cells fill with no line, the round is a draw."
        };
        for (int i = 0; i < 6; i++) {
            float t = 292 + i * 138;
            float a = appear(i);
            panel(c, 60, t, 1020, t + 118, 28, 0x99080F1C, th.primary, 0.13f * a);
            drawGlowCircle(c, X(122), Y(t + 59), L(34), th.primary, 70);
            fill.setStyle(Paint.Style.FILL);
            fill.setShader(null);
            fill.setColor(Theme.alpha(th.primary, 240));
            c.drawCircle(X(122), Y(t + 59), L(28), fill);
            text(c, String.valueOf(i + 1), X(122), Y(t + 70), 30, 0xFF04121A, "center", true, 0.02f, 0f);
            text(c, titles[i], X(180), Y(t + 50), 30, 0xFFEAF7FF, "left", true, 0.08f, 0.2f);
            text(c, bodies[i], X(180), Y(t + 88), 22, 0xFF8FA6C8, "left", false, 0.01f, 0f);
        }

        // animated demo
        float boardCx = X(540);
        float boardCy = Y(1470);
        float cell = L(118);
        float gap = L(12);
        float total = cell * 3 + gap * 2;
        float left = boardCx - total / 2;
        float top = boardCy - total / 2;
        text(c, "LIVE WINNING DEMO", boardCx, Y(1225), 22, 0xFF7E96BC, "center", false, 0.36f, 0f);

        long t0 = now - demoStart;
        float cycle = 7800f;
        float t = (t0 % (long) cycle) / 1000f;
        int placed = Math.min(5, 1 + (int) (t / 0.85f));
        int[] moves = {0, 1, 4, 2, 8};
        int[] demo = new int[9];
        for (int i = 0; i < placed; i++) {
            demo[moves[i]] = (i % 2 == 0) ? Game.SYM_X : Game.SYM_O;
        }
        boolean won = placed >= 5;

        for (int i = 0; i < 9; i++) {
            float cx = left + (i % 3) * (cell + gap) + cell / 2;
            float cy = top + (i / 3) * (cell + gap) + cell / 2;
            tmpRect.set(cx - cell / 2, cy - cell / 2, cx + cell / 2, cy + cell / 2);
            boolean winning = won && (i == 0 || i == 4 || i == 8);
            c.drawRoundRect(tmpRect, L(16), L(16), paintFill(0x99101C2E));
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(L(2.4f));
            line.setColor(winning ? 0xFFFFFFFF : (th.primary & 0x00FFFFFF | 0x66000000));
            c.drawRoundRect(tmpRect, L(16), L(16), line);
            if (demo[i] == Game.SYM_X) drawGlyphX(c, cx, cy, cell * 0.52f, th.xColor, 1f);
            else if (demo[i] == Game.SYM_O) drawGlyphO(c, cx, cy, cell * 0.52f, th.oColor, 1f);
        }
        if (won) {
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeWidth(L(9));
            line.setColor(th.xColor & 0x00FFFFFF | 0x55000000);
            c.drawLine(left + cell / 2, top + cell / 2,
                    left + 2 * (cell + gap) + cell / 2, top + 2 * (cell + gap) + cell / 2, line);
            line.setStrokeWidth(L(3));
            line.setColor(0xFFFFFFFF);
            c.drawLine(left + cell / 2, top + cell / 2,
                    left + 2 * (cell + gap) + cell / 2, top + 2 * (cell + gap) + cell / 2, line);
        }

        text(c, "Three in a row wins the round", X(540), Y(1930), 26, 0xFFBFD3EA, "center", false, 0.04f, 0.2f);
        ghostButton(c, "back", "BACK TO MENU", 540, 2020, 500, 96, th, 6);
    }

    // --------------------------------------------------------------- leaderboard

    private void drawLeaderboard(Canvas c, long now, Theme th) {
        header(c, "LEADERBOARD", "LOCAL LEGENDS", th);

        java.util.List<StatsStore.PlayerRow> rows = game.stats.leaderboard();
        if (rows.isEmpty()) {
            panel(c, 60, 340, 1020, 700, 40, 0x99081020, th.primary, 0.16f);
            text(c, "NO DATA YET", X(540), Y(470), 40, 0xFFEAF7FF, "center", true, 0.1f, 0.3f);
            text(c, "Play a match to forge your record", X(540), Y(530), 24, 0xFF8FA6C8, "center", false, 0.06f, 0f);
            primaryButton(c, "play_now", "PLAY NOW", 540, 620, 520, 110, 0);
        } else {
            text(c, "RANK", X(120), Y(330), 20, 0xFF6F87A8, "left", false, 0.3f, 0f);
            text(c, "PLAYER", X(260), Y(330), 20, 0xFF6F87A8, "left", false, 0.3f, 0f);
            text(c, "W / L / D", X(720), Y(330), 20, 0xFF6F87A8, "center", false, 0.2f, 0f);
            text(c, "WIN %", X(960), Y(330), 20, 0xFF6F87A8, "center", false, 0.2f, 0f);
            int max = Math.min(rows.size(), 8);
            for (int i = 0; i < max; i++) {
                StatsStore.PlayerRow r = rows.get(i);
                float t = 356 + i * 142;
                float a = appear(i);
                int accent = i == 0 ? 0xFFFFD166 : (i == 1 ? 0xFFC9D6E8 : (i == 2 ? 0xFFE0A17A : th.primary));
                panel(c, 60, t, 1020, t + 124, 26, 0x99080F1C, accent, 0.14f * a);
                drawGlowCircle(c, X(122), Y(t + 62), L(34), accent, 10);
                text(c, String.valueOf(i + 1), X(122), Y(t + 74), 28, 0xFF06121C, "center", true, 0.02f, 0f);
                text(c, r.name, X(200), Y(t + 56), 32, 0xFFEAF7FF, "left", true, 0.06f, 0.2f);
                text(c, r.matches() + " MATCHES", X(200), Y(t + 94), 20, 0xFF7E96BC, "left", false, 0.18f, 0f);
                text(c, r.wins + " / " + r.losses + " / " + r.draws, X(720), Y(t + 74), 30,
                        0xFFBFD3EA, "center", true, 0.04f, 0f);
                text(c, r.winRate() + "%", X(950), Y(t + 74), 32, accent, "center", true, 0.04f, 0.3f);
            }
        }
        ghostButton(c, "back", "BACK", 540, 2020, 420, 96, th, 1);
    }

    // -------------------------------------------------------------------- stats

    private void drawStats(Canvas c, long now, Theme th) {
        header(c, "STATISTICS", "YOUR PERFORMANCE", th);
        StatsStore st = game.stats;

        kpi(c, 60, 300, 500, 520, String.valueOf(st.total()), "MATCHES", th, 0);
        kpi(c, 580, 300, 1020, 520, String.valueOf(st.wins()), "WINS", th, 1);
        kpi(c, 60, 540, 500, 760, st.winRate() + "%", "WIN RATE", th, 2);
        kpi(c, 580, 540, 1020, 760, String.valueOf(st.bestStreak()), "BEST STREAK", th, 3);

        panel(c, 60, 800, 1020, 1252, 36, 0x99080F1C, th.primary, 0.14f);
        text(c, "AI RECORDS", X(120), Y(860), 24, th.primary, "left", false, 0.26f, 0f);
        for (int d = 0; d < 3; d++) {
            float t = 890 + d * 120;
            int w = st.aiWins(d);
            int l = st.aiLosses(d);
            int dr = st.aiDraws(d);
            int total = w + l + dr;
            text(c, TicTacToeAI.NAMES[d], X(120), Y(t + 44), 28, 0xFFEAF7FF, "left", true, 0.1f, 0.15f);
            tmpRect.set(X(320), Y(t + 26), X(760), Y(t + 56));
            c.drawRoundRect(tmpRect, L(15), L(15), paintFill(0x33FFFFFF));
            if (total > 0) {
                float wf = (float) w / total;
                tmpRect.set(X(320), Y(t + 26), X(320 + 440 * wf), Y(t + 56));
                c.drawRoundRect(tmpRect, L(15), L(15), paintFill(th.primary));
            }
            text(c, w + "W  " + l + "L  " + dr + "D", X(940), Y(t + 50), 24, 0xFF9FB3D0, "right", false, 0.04f, 0f);
        }

        text(c, "CURRENT STREAK", X(120), Y(1300), 22, 0xFF7E96BC, "left", false, 0.2f, 0f);
        text(c, st.streak() + " WINS", X(960), Y(1300), 26, 0xFFEAF7FF, "right", true, 0.06f, 0.2f);

        text(c, "MATCH HISTORY", X(120), Y(1388), 24, th.secondary, "left", false, 0.26f, 0f);
        java.util.List<StatsStore.HistoryRow> hist = st.history();
        if (hist.isEmpty()) {
            panel(c, 60, 1410, 1020, 1560, 28, 0x99080F1C, th.primary, 0.10f);
            text(c, "No matches recorded yet", X(540), Y(1500), 24, 0xFF8FA6C8, "center", false, 0.04f, 0f);
        } else {
            int max = Math.min(hist.size(), 4);
            for (int i = 0; i < max; i++) {
                StatsStore.HistoryRow h = hist.get(i);
                float t = 1410 + i * 132;
                panel(c, 60, t, 1020, t + 116, 24, 0x99080F1C, th.primary, 0.09f);
                boolean win = h.result.startsWith("WIN") || h.result.equals("X") || h.result.equals("O");
                boolean draw = h.result.equals("DRAW");
                int color = draw ? 0xFFB0BED4 : (win ? 0xFF5BFFC8 : 0xFFFF6E8A);
                text(c, h.mode, X(120), t > 0 ? Y(t + 50) : 0, 24, 0xFFEAF7FF, "left", true, 0.04f, 0f);
                text(c, h.result, X(960), Y(t + 50), 24, color, "right", true, 0.16f, 0.3f);
                text(c, h.p1 + "  vs  " + h.p2, X(120), Y(t + 88), 20, 0xFF7E96BC, "left", false, 0.02f, 0f);
                text(c, (h.durationMs / 1000) + "s", X(960), Y(t + 88), 20, 0xFF7E96BC, "right", false, 0.08f, 0f);
            }
        }

        primaryButton(c, "play_now", "PLAY NOW", 540, 2020, 460, 108, 4);
    }

    private void kpi(Canvas c, float l, float t, float r, float b, String value, String label, Theme th, int idx) {
        float a = appear(idx);
        panel(c, l, t, r, b, 32, 0x99080F1C, th.primary, 0.18f * a);
        text(c, value, X((l + r) / 2), Y(t + 148), 86, 0xFFF2FBFF, "center", true, 0.02f, 0.4f);
        text(c, label, X((l + r) / 2), Y(t + 196), 20, 0xFF7E96BC, "center", false, 0.34f, 0f);
    }

    // ----------------------------------------------------------------- settings

    private void drawSettings(Canvas c, long now, Theme th) {
        header(c, "SETTINGS", "TUNE THE ARCADE  •  SWIPE TO SCROLL", th);

        int save = c.save();
        c.clipRect(0, (int) Y(280), getWidth(), getHeight());
        c.translate(0, -(int) (settingsScroll * s));

        text(c, "NEON THEME", X(90), Y(325), 30, 0xFF7E96BC, "left", false, 0.26f, 0f);
        text(c, "Pick your glow", X(90), Y(357), 20, 0xFF6F87A8, "left", false, 0.06f, 0f);

        // Theme grid: 3 per row. The row count is derived from the theme list so
        // every section below always starts after the last row.
        int themeCount = Theme.NAMES.length;
        int themeRows = (themeCount + 2) / 3;
        for (int i = 0; i < themeCount; i++) {
            int row = i / 3;
            int col = i % 3;
            float l = 60 + col * 320;
            float t = 385 + row * 150;
            boolean on = game.cfg.theme() == i;
            addNode("theme_" + i, l, t, l + 300, t + 130);
            Theme th2 = Theme.get(i);
            int swatch = th2.primary;
            panel(c, l, t, l + 300, t + 130, 26, on ? 0xCC0E2233 : 0x99080F1C, swatch, on ? 0.45f : 0.12f);

            // Swatch: a small colour wheel built from the theme's own palette, so each
            // card reads as a multi-colour gem instead of one flat dot.
            float scx = X(l + 150);
            float scy = Y(t + 48);
            float sr = L(26);
            drawGlowCircle(c, scx, scy, sr * 0.85f, swatch, on ? 34 : 14);
            swatchPaint.setStyle(Paint.Style.FILL);
            swatchPaint.setAlpha(255);
            swatchPaint.setShader(new android.graphics.SweepGradient(scx, scy,
                    new int[]{th2.primary, th2.xColor, th2.secondary, th2.oColor, th2.primary},
                    new float[]{0f, 0.25f, 0.5f, 0.75f, 1f}));
            c.drawCircle(scx, scy, sr, swatchPaint);
            swatchPaint.setShader(null);
            // glossy highlight + crisp rim give it a jewelled look
            c.drawCircle(scx - sr * 0.30f, scy - sr * 0.32f, sr * 0.34f, paintFill(0x55FFFFFF));
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(L(1.6f));
            line.setColor(Theme.alpha(0xFFFFFFFF, on ? 210 : 130));
            c.drawCircle(scx, scy, sr, line);
            text(c, Theme.NAMES[i], X(l + 150), Y(t + 102), 22, on ? 0xFFF2FBFF : 0xFF8FA6C8, "center", true, 0.06f, on ? 0.4f : 0f);
        }

        float y = 385 + themeRows * 150;   // content continues after the grid

        if (game.cfg.theme() == Theme.CUSTOM) {
            secondaryButton(c, "customize_theme", "CUSTOMIZE", 540, y + 60, 400, 100, th, 20);
            y += 130;
        }

        sectionLabel(c, "AUDIO", y + 40, th);
        slider(c, "music", "MUSIC", y + 110, game.cfg.music(), th, 0);
        slider(c, "sfx", "SOUND FX", y + 235, game.cfg.sfx(), th, 1);
        y += 320;

        sectionLabel(c, "FEEDBACK", y + 40, th);
        toggle(c, "vibration", "HAPTIC FEEDBACK", y + 100, game.cfg.vibration(), th, 2);
        y += 190;

        sectionLabel(c, "PERFORMANCE", y + 40, th);
        panel(c, 60, y + 55, 1020, y + 175, 26, 0x99080F1C, th.primary, 0.10f);
        text(c, "ANIMATION QUALITY", X(110), Y(y + 107), 30, 0xFFBFD3EA, "left", false, 0.06f, 0f);
        text(c, "Smoothness vs battery", X(110), Y(y + 142), 20, 0xFF6F87A8, "left", false, 0.04f, 0f);
        pill(c, "anim_0", "LOW", 620, y + 115, 120, 84, game.cfg.animQuality() == 0, th, 3);
        pill(c, "anim_1", "MED", 750, y + 115, 120, 84, game.cfg.animQuality() == 1, th, 4);
        pill(c, "anim_2", "HIGH", 880, y + 115, 120, 84, game.cfg.animQuality() == 2, th, 5);
        panel(c, 60, y + 185, 1020, y + 310, 26, 0x99080F1C, th.primary, 0.10f);
        text(c, "GRAPHICS QUALITY", X(110), Y(y + 239), 30, 0xFFBFD3EA, "left", false, 0.06f, 0f);
        text(c, "Glow & particles detail", X(110), Y(y + 274), 20, 0xFF6F87A8, "left", false, 0.04f, 0f);
        pill(c, "gfx_0", "LOW", 620, y + 247, 120, 84, game.cfg.gfxQuality() == 0, th, 6);
        pill(c, "gfx_1", "MED", 750, y + 247, 120, 84, game.cfg.gfxQuality() == 1, th, 7);
        pill(c, "gfx_2", "HIGH", 880, y + 247, 120, 84, game.cfg.gfxQuality() == 2, th, 8);
        y += 360;

        sectionLabel(c, "GAMEPLAY", y + 40, th);
        panel(c, 60, y + 60, 1020, y + 190, 26, 0x99080F1C, th.primary, 0.10f);
        text(c, "DEFAULT AI DIFFICULTY", X(110), Y(y + 117), 30, 0xFFBFD3EA, "left", false, 0.06f, 0f);
        text(c, "Used for VS AI & Play", X(110), Y(y + 152), 20, 0xFF6F87A8, "left", false, 0.04f, 0f);
        pill(c, "defdiff_0", "EASY", 620, y + 125, 120, 84, game.cfg.defaultDifficulty() == 0, th, 9);
        pill(c, "defdiff_1", "MED", 750, y + 125, 120, 84, game.cfg.defaultDifficulty() == 1, th, 10);
        pill(c, "defdiff_2", "HARD", 880, y + 125, 120, 84, game.cfg.defaultDifficulty() == 2, th, 11);
        y += 240;

        sectionLabel(c, "DISPLAY", y + 40, th);
        toggle(c, "fullscreen", "IMMERSIVE FULLSCREEN", y + 100, game.cfg.fullscreen(), th, 12);
        y += 190;

        sectionLabel(c, "ABOUT", y + 40, th);
        secondaryButton(c, "developer", "DEVELOPER", 540, y + 130, 700, 116, th, 9);
        text(c, "Kais Havery  •  v1.0.0", X(540), Y(y + 210), 26, 0xFF7E96BC, "center", false, 0.08f, 0f);
        y += 300;

        dangerButton(c, "reset_stats", "RESET ALL PROGRESS", 540, y + 30, 700, 116, th, 10);
        text(c, "On this device only", X(540), Y(y + 110), 24, 0xFF6F87A8, "center", false, 0.08f, 0f);
        y += 200;

        // Single exit affordance: BACK would just call closeSettings() like DONE.
        primaryButton(c, "settings_done", "DONE", 540, y + 40, 700, 132, 13);

        c.restoreToCount(save);
        drawScrollThumb(c, th);
    }

    /** Content bottom (after the DONE button) minus the 2160 design viewport. */
    private static final float SETTINGS_MAX_SCROLL = 620f;

    private void drawScrollThumb(Canvas c, Theme th) {
        float max = SETTINGS_MAX_SCROLL;
        float view = 1880f;
        float content = view + max;
        float frac = view / content;
        float thumbH = 220f * frac;
        float trackTop = 300f;
        float trackBot = 2100f;
        float pos = max <= 0f ? 0f : settingsScroll / max;
        float ty = trackTop + (trackBot - trackTop - thumbH) * pos;
        float lx = X(1035);
        float lw = L(10f);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(L(1.2f));
        line.setColor(0x33FFFFFF);
        c.drawLine(lx, Y(trackTop), lx, Y(trackBot), line);
        tmpRect.set(lx - lw / 2, Y(ty), lx + lw / 2, Y(ty + thumbH));
        c.drawRoundRect(tmpRect, lw / 2, lw / 2, paintFill(th.primary));
    }

    private void sectionLabel(Canvas c, String label, float y, Theme th) {
        text(c, label, X(60), Y(y), 30, th.primary, "left", false, 0.34f, 0.2f);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(L(1.4f));
        line.setColor(0x33FFFFFF);
        c.drawLine(X(60), Y(y + 18), X(1020), Y(y + 18), line);
    }

    private void slider(Canvas c, String id, String label, float y, float value, Theme th, int idx) {
        if ("music".equals(id)) { musicRowT = y - 26; musicRowB = y + 82; }
        else if ("sfx".equals(id)) { sfxRowT = y - 26; sfxRowB = y + 82; }
        float a = appear(idx);
        panel(c, 60, y - 26, 1020, y + 82, 26, 0x99080F1C, th.primary, 0.10f * a);
        addNode(id, 60, y - 26, 1020, y + 82);
        text(c, label, X(110), Y(y + 42), 30, 0xFFBFD3EA, "left", false, 0.08f, 0f);
        float l = X(560);
        float r = X(830);
        float cy = Y(y + 28);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeWidth(L(14));
        line.setColor(0x33FFFFFF);
        c.drawLine(l, cy, r, cy, line);
        line.setColor(th.primary);
        c.drawLine(l, cy, l + (r - l) * value, cy, line);
        drawGlowCircle(c, l + (r - l) * value, cy, L(12), th.primary, 26);
        text(c, Math.round(value * 100) + "%", X(985), Y(y + 42), 28, 0xFFEAF7FF, "right", true, 0.04f, 0.2f);
    }

    private void toggle(Canvas c, String id, String label, float y, boolean on, Theme th, int idx) {
        panel(c, 60, y - 26, 1020, y + 82, 26, 0x99080F1C, th.primary, 0.10f);
        addNode(id, 60, y - 26, 1020, y + 82);
        text(c, label, X(110), Y(y + 42), 30, 0xFFBFD3EA, "left", false, 0.06f, 0f);

        // Segmented OFF | ON switch: the selected half lights up in the theme colour.
        float segW = L(132f);
        float segH = L(76f);
        float gap = L(8f);
        float right = X(985);
        float cy = Y(y + 28);
        for (int i = 0; i < 2; i++) {
            boolean active = (i == 1) == on;
            float sl = right - (2 - i) * segW - (1 - i) * gap;
            tmpRect.set(sl, cy - segH / 2, sl + segW, cy + segH / 2);
            if (active) drawGlowCircle(c, sl + segW / 2, cy, segH * 0.62f, th.primary, 26);
            c.drawRoundRect(tmpRect, segH / 2, segH / 2,
                    paintFill(active ? Theme.alpha(th.primary, 0x66) : 0x22000000));
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(L(active ? 2.6f : 1.6f));
            line.setColor(active ? th.primary : 0x33FFFFFF);
            c.drawRoundRect(tmpRect, segH / 2, segH / 2, line);
            text(c, i == 1 ? "ON" : "OFF", sl + segW / 2, cy + L(10f), 24,
                    active ? 0xFFFFFFFF : 0xFF6F87A8, "center", true, 0.16f,
                    active ? 0.35f : 0f);
        }
    }

    // -------------------------------------------------------------------- game

    private void drawGame(Canvas c, long now, Theme th) {
        c.drawRect(0, 0, getWidth(), getHeight() * 0.26f, paintShader(topScrim));
        c.drawRect(0, getHeight() * 0.78f, getWidth(), getHeight(), paintShader(bottomScrim));

        boolean aiMatch = game.mode != Game.MODE_LOCAL;
        int active = game.turn;

        // player cards (larger: avatars are the focus)
        playerCard(c, 40, 56, 432, 276, Game.SYM_X, game.p1Name, game.scoreX,
                active == Game.SYM_X && game.winner == 0, th, true);
        playerCard(c, 648, 56, 1040, 276, Game.SYM_O, game.p2Name, game.scoreO,
                active == Game.SYM_O && game.winner == 0, th, false);

        // center column
        text(c, "ROUND " + game.round, X(540), Y(100), 22, 0xFFBFD3EA, "center", true, 0.14f, 0.2f);
        text(c, formatTime(game.elapsedMs), X(540), Y(152), 40, 0xFFF2FBFF, "center", true, 0.02f, 0.3f);
        String state;
        if (game.winner != 0) state = "ROUND OVER";
        else if (game.mode == Game.MODE_ONLINE) {
            state = game.isSpectator() ? "SPECTATING"
                    : game.humanCanPlay() ? "YOUR TURN" : "OPPONENT TURN";
            if (!game.onlineConnected) state = "RECONNECTING…";
        }
        else if (game.isAiControlled(game.turn)) state = aiMatch ? "AI COMPUTING" : "THINKING";
        else state = game.mode == Game.MODE_LOCAL ? "TAKE YOUR TURN" : "YOUR TURN";
        text(c, state, X(540), Y(322), 19, th.primary, "center", false, 0.30f, 0.35f);

        // turn indicator dots under the active card
        float head = game.turn == Game.SYM_X ? X(236) : X(844);
        drawGlowCircle(c, head, Y(284), L(7), game.turn == Game.SYM_X ? th.xColor : th.oColor, 22);

        // board X/O badges — both photos share a white background, so the letter
        // is the unambiguous source of truth for which disc is X vs O.
        if (renderer != null) {
            for (int i = 0; i < 9; i++) {
                int sym = game.cells[i];
                if (sym == 0) continue;
                float px = renderer.cellPx[i * 2];
                float py = renderer.cellPx[i * 2 + 1];
                if (px <= 0f || py <= 0f) continue;
                int color = sym == Game.SYM_X ? th.xColor : th.oColor;
                float br = L(24f);
                float off = L(44f);
                float bx = px + off;
                float by = py - off;
                drawGlowCircle(c, bx, by, br, color, 70);
                fill.setStyle(Paint.Style.FILL);
                fill.setShader(null);
                fill.setColor(0xE6061220);
                c.drawCircle(bx, by, br, fill);
                line.setStyle(Paint.Style.STROKE);
                line.setStrokeWidth(L(2.6f));
                line.setColor(color);
                c.drawCircle(bx, by, br, line);
                if (sym == Game.SYM_X) drawGlyphX(c, bx, by, br * 1.15f, color, 1f);
                else drawGlyphO(c, bx, by, br * 1.15f, color, 1f);
            }
        }

        // bottom controls
        float by = 1810;
        if (game.mode == Game.MODE_ONLINE) {
            // online is server-authoritative — no pause/restart, just leave
            ghostButton(c, "exit", "LEAVE ROOM", 540, by + 90, 700, 130, th, 11);
        } else {
            ghostButton(c, "pause", "PAUSE", 220, by + 90, 320, 130, th, 10);
            ghostButton(c, "restart", "RESTART", 540, by + 90, 320, 130, th, 11);
            ghostButton(c, "exit", "EXIT", 860, by + 90, 320, 130, th, 12);
        }

        if (game.mode == Game.MODE_AIVSAI) {
            text(c, "AUTO PLAY  •  SPECTATOR MODE", X(540), Y(1640), 20, th.primary, "center", false, 0.3f, 0.3f);
            pill(c, "speed_0", "SLOW", 330, 1720, 150, 62, game.aiSpeed == 0, th, 13);
            pill(c, "speed_1", "NORMAL", 500, 1720, 170, 62, game.aiSpeed == 1, th, 14);
            pill(c, "speed_2", "FAST", 690, 1720, 150, 62, game.aiSpeed == 2, th, 15);
        } else if (game.mode == Game.MODE_VSAI) {
            text(c, "AI LEVEL: " + TicTacToeAI.NAMES[game.aiLevel], X(540), Y(1745), 22,
                    0xFF7E96BC, "center", false, 0.24f, 0f);
        } else if (game.mode == Game.MODE_ONLINE) {
            String roleText = game.isSpectator() ? "SPECTATOR" : "ROLE " + game.onlineRole;
            if (game.onlineSpectators > 0) roleText += "  •  " + game.onlineSpectators + " WATCHING";
            String s2 = "ROOM " + game.onlineCode + "  •  " + roleText;
            if (!game.onlineConnected) {
                s2 += "  •  RECONNECTING…";
            } else {
                s2 += "  •  " + game.getConnectionQuality() + " (" + game.getAvgRttMs() + "ms)";
            }
            text(c, s2, X(540), Y(1745), 22, game.onlineConnected ? 0xFF7E96BC : 0xFFFF9DB0,
                    "center", false, 0.24f, 0f);
        } else {
            text(c, "PASS THE PHONE BETWEEN TURNS", X(540), Y(1745), 22, 0xFF7E96BC, "center", false, 0.24f, 0f);
        }

        // hint
        if (game.mode == Game.MODE_ONLINE && !game.onlineError.isEmpty()) {
            text(c, game.onlineError, X(540), Y(378), 22, 0xFFFF9DB0, "center", true, 0.06f, 0.4f);
        } else if (game.mode == Game.MODE_ONLINE && !game.onlineConnected) {
            text(c, "RESTORING LINK…", X(540), Y(378), 20, 0xFFFF9DB0, "center", false, 0.2f, 0.2f);
        } else if (game.winner == 0 && game.overlay == Game.OVERLAY_NONE && game.humanCanPlay()) {
            text(c, game.mode == Game.MODE_ONLINE ? "TAP A CELL — SERVER CONFIRMS" : "TAP A CELL TO DEPLOY",
                    X(540), Y(378), 20, 0x99A8BDDC, "center", false, 0.28f, 0f);
        }
    }

    private void playerCard(Canvas c, float l, float t, float r, float b, int symbol, String name,
                            int score, boolean active, Theme th, boolean leftSide) {
        int color = symbol == Game.SYM_X ? th.xColor : th.oColor;
        panel(c, l, t, r, b, 32, active ? 0xCC0B1A2A : 0x99070E1B, color, active ? 0.42f : 0.14f);
        if (active) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(SystemClock.uptimeMillis() / 220.0);
            drawGlowPanel(c, X(l), Y(t), X(r), Y(b), L(32), color, (int) (40 + 40 * pulse));
        }
        float gx = X(leftSide ? l + 72 : r - 72);
        float gy = Y((t + b) / 2 - 6);
        drawPlayerIcon(c, gx, gy, L(66), symbol, th);

        float tx = X(leftSide ? l + 152 : r - 152);
        String align = leftSide ? "left" : "right";
        // keep long names inside the card — shrink to the row's free width
        float nameSize = 28f;
        textPaint.setTextSize(L(nameSize));
        float nameW = textPaint.measureText(name);
        float maxW = L(leftSide ? (r - 24) - (l + 152) : (r - 152) - (l + 24));
        if (nameW > maxW && nameW > 0f) nameSize = 28f * maxW / nameW;
        text(c, name, tx, Y(t + 98), nameSize, active ? 0xFFF2FBFF : 0xFF9FB3D0, align, true, 0.03f, active ? 0.35f : 0f);
        text(c, symbol == Game.SYM_X ? "TEAM CYAN" : "TEAM VIOLET", tx, Y(t + 136), 18,
                0xFF6F87A8, align, false, 0.2f, 0f);
        text(c, String.valueOf(score), X(leftSide ? r - 46 : l + 46), Y(t + 200), 58,
                active ? 0xFFFFFFFF : 0xFFBFD3EA, leftSide ? "right" : "left", true, 0f, active ? 0.4f : 0f);
    }

    // ----------------------------------------------------------------- overlays

    private void drawPause(Canvas c, long now, Theme th) {
        c.drawRect(0, 0, getWidth(), getHeight(), paintFill(0xC802060F));
        float l = 90, t = 560, r = 990, b = 1620;
        panel(c, l, t, r, b, 48, 0xE607101E, th.primary, 0.36f);
        text(c, "PAUSED", X(540), Y(t + 130), 78, 0xFFF2FBFF, "center", true, 0.12f, 0.6f);
        text(c, "MATCH SUSPENDED", X(540), Y(t + 186), 22, th.primary, "center", false, 0.4f, 0.3f);
        drawGradientRule(c, 540, t + 226, 560, th, 0.6f);

        primaryButton(c, "resume_match", "RESUME", 540, t + 330, 780, 120, 0);
        secondaryButton(c, "restart", "RESTART MATCH", 540, t + 470, 780, 116, th, 1);
        secondaryButton(c, "pause_settings", "SETTINGS", 540, t + 610, 780, 116, th, 2);
        ghostButton(c, "exit", "EXIT TO MENU", 540, t + 750, 780, 110, th, 3);
        text(c, "Round " + game.round + "  •  " + game.scoreX + " : " + game.scoreO,
                X(540), Y(t + 900), 22, 0xFF7E96BC, "center", false, 0.2f, 0f);
    }

    private void drawResult(Canvas c, long now, Theme th) {
        c.drawRect(0, 0, getWidth(), getHeight(), paintFill(0xD0040814));
        float l = 80, t = 520, r = 1000, b = 1660;
        int accent = game.winner == Game.DRAW ? 0xFFB0BED4
                : (game.winner == Game.SYM_X ? th.xColor : th.oColor);
        panel(c, l, t, r, b, 48, 0xEE060E1B, accent, 0.4f);

        String title;
        String sub;
        if (game.winner == Game.DRAW) {
            title = "DRAW";
            sub = "PERFECT STALEMATE";
        } else if (game.mode == Game.MODE_VSAI) {
            title = game.winner == Game.SYM_X ? "VICTORY" : "DEFEAT";
            sub = game.winner == Game.SYM_X ? "YOU OUTPLAYED NEXUS" : "NEXUS TOOK THE ROUND";
        } else if (game.mode == Game.MODE_ONLINE && game.isSpectator()) {
            // neutral watcher — no side to win or lose
            title = "ROUND OVER";
            sub = (game.winner == Game.SYM_X ? game.p1Name : game.p2Name) + " TAKES THE ROUND";
        } else if (game.mode == Game.MODE_ONLINE) {
            boolean mine = game.winner == game.mySymbol();
            title = mine ? "VICTORY" : "DEFEAT";
            sub = mine ? "YOU OUTPLAYED YOUR OPPONENT" : "OPPONENT TOOK THE ROUND";
        } else {
            title = "WINNER";
            sub = (game.winner == Game.SYM_X ? game.p1Name : game.p2Name) + " TAKES THE ROUND";
        }
        text(c, title, X(540), Y(t + 150), 88, 0xFFFFFFFF, "center", true, 0.1f, 0.85f);
        text(c, sub, X(540), Y(t + 206), 22, accent, "center", false, 0.28f, 0.4f);

        if (game.winner == Game.DRAW) {
            drawPlayerIcon(c, X(350), Y(t + 360), L(68), Game.SYM_X, th);
            drawPlayerIcon(c, X(730), Y(t + 360), L(68), Game.SYM_O, th);
            text(c, game.p1Name, X(350), Y(t + 470), 24, 0xFFBFD3EA, "center", true, 0.04f, 0.2f);
            text(c, game.p2Name, X(730), Y(t + 470), 24, 0xFFBFD3EA, "center", true, 0.04f, 0.2f);
        } else {
            int winSym = game.winner;
            int loseSym = 3 - winSym;
            int winColor = winSym == Game.SYM_X ? th.xColor : th.oColor;
            String winName = winSym == Game.SYM_X ? game.p1Name : game.p2Name;
            String loseName = loseSym == Game.SYM_X ? game.p1Name : game.p2Name;
            drawPlayerIcon(c, X(350), Y(t + 360), L(92), winSym, th);
            drawPlayerIcon(c, X(730), Y(t + 360), L(56), loseSym, th);
            text(c, winName, X(350), Y(t + 500), 26, winColor, "center", true, 0.04f, 0.35f);
            text(c, "WINNER", X(350), Y(t + 530), 17, winColor, "center", false, 0.3f, 0.2f);
            text(c, loseName, X(730), Y(t + 452), 20, 0xFF8FA6C8, "center", false, 0.04f, 0f);
        }

        text(c, game.scoreX + "  —  " + game.scoreO, X(540), Y(t + 580), 74, 0xFFF2FBFF, "center", true, 0.06f, 0.5f);
        text(c, "ROUND " + game.round + "  •  " + formatTime(game.elapsedMs),
                X(540), Y(t + 635), 22, 0xFF7E96BC, "center", false, 0.2f, 0f);

        if (game.mode == Game.MODE_ONLINE) {
            if (game.isSpectator()) {
                // read-only — show the players' rematch votes as they land
                String wait;
                if (game.onlineRematchX && game.onlineRematchO) wait = "BOTH VOTED — STARTING…";
                else if (game.onlineRematchX) wait = "X VOTED — WAITING FOR O…";
                else if (game.onlineRematchO) wait = "O VOTED — WAITING FOR X…";
                else wait = "WAITING FOR THE PLAYERS…";
                text(c, wait, X(540), Y(t + 760), 28, th.primary,
                        "center", true, 0.14f, 0.35f);
                ghostButton(c, "exit", "MAIN MENU", 540, t + 895, 780, 108, th, 2);
            } else {
            // one action only — the server tallies both rematch votes
            boolean myVote = game.mySymbol() == Game.SYM_X ? game.onlineRematchX : game.onlineRematchO;
            boolean theirVote = game.mySymbol() == Game.SYM_X ? game.onlineRematchO : game.onlineRematchX;
            if (myVote) {
                text(c, theirVote ? "BOTH VOTED — STARTING…" : "REMATCH VOTED",
                        X(540), Y(t + 745), 28, th.primary, "center", true, 0.14f, 0.35f);
                text(c, theirVote ? "Next round is loading" : "Waiting for your opponent to vote",
                        X(540), Y(t + 795), 20, 0xFF7E96BC, "center", false, 0.1f, 0f);
                ghostButton(c, "exit", "MAIN MENU", 540, t + 895, 780, 108, th, 2);
            } else {
                if (theirVote) {
                    text(c, "OPPONENT WANTS A REMATCH", X(540), Y(t + 715), 24, accent,
                            "center", true, 0.2f, 0.3f);
                }
                secondaryButton(c, "rematch", "REMATCH", 540, t + 800, 780, 112, th, 1);
                ghostButton(c, "exit", "MAIN MENU", 540, t + 920, 780, 108, th, 2);
            }
            }
        } else {
            primaryButton(c, "again", "NEXT ROUND", 540, t + 730, 780, 116, 0);
            secondaryButton(c, "rematch", "NEW MATCH", 540, t + 860, 780, 112, th, 1);
            ghostButton(c, "exit", "MAIN MENU", 540, t + 980, 780, 108, th, 2);
        }

        if (game.mode == Game.MODE_AIVSAI) {
            text(c, "Next match starts automatically", X(540), Y(t + 1095), 20, 0xFF7E96BC, "center", false, 0.16f, 0f);
        }
    }

    // ------------------------------------------------------------------ widgets

    private void primaryButton(Canvas c, String id, String label, float cx, float cy, float w, float h, int idx) {
        float a = appear(idx);
        float l = cx - w / 2;
        float t = cy - h / 2;
        addNode(id, l, t + (1 - a) * 30, l + w, t + h + (1 - a) * 30);
        float yoff = (1 - a) * L(30);

        c.save();
        float press = id.equals(pressedId) ? 0.96f : 1f;
        c.translate(X(cx), Y(cy) + yoff);
        c.scale(press, press);
        c.translate(-X(cx), -(Y(cy) + yoff));

        drawGlowPanel(c, X(l), Y(t) + yoff, X(l + w), Y(t + h) + yoff, L(h / 2), thPrimary, 90);

        tmpRect.set(X(l), Y(t) + yoff, X(l + w), Y(t + h) + yoff);
        c.drawRoundRect(tmpRect, L(h / 2), L(h / 2), paintFill(0xFF25D9F5));
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(L(2.4f));
        line.setColor(0xAAFFFFFF);
        c.drawRoundRect(tmpRect, L(h / 2), L(h / 2), line);

        // inner top highlight
        tmpRect.set(X(l + 16), Y(t) + yoff + L(6), X(l + w - 16), Y(t) + yoff + L(h * 0.42f));
        c.drawRoundRect(tmpRect, L(h * 0.21f), L(h * 0.21f), paintFill(0x33FFFFFF));

        text(c, label, X(cx), Y(cy) + yoff + L(17), h * 0.42f, 0xFF02131C, "center", true, 0.12f, 0f);
        c.restore();
    }

    private void secondaryButton(Canvas c, String id, String label, float cx, float cy, float w, float h,
                                 Theme th, int idx) {
        float a = appear(idx);
        float l = cx - w / 2;
        float t = cy - h / 2;
        float yoff = (1 - a) * L(26);
        addNode(id, l, t + (1 - a) * 26, l + w, t + h + (1 - a) * 26);

        c.save();
        float press = id.equals(pressedId) ? 0.97f : 1f;
        c.translate(X(cx), Y(cy) + yoff);
        c.scale(press, press);
        c.translate(-X(cx), -(Y(cy) + yoff));

        panel(c, l, t, l + w, t + h, 30, 0xB20A1526, th.primary, 0.24f);
        text(c, label, X(cx), Y(cy) + yoff + L(11), h * 0.34f, 0xFFEAF7FF, "center", true, 0.10f, 0.25f);
        c.restore();
    }

    private void ghostButton(Canvas c, String id, String label, float cx, float cy, float w, float h,
                             Theme th, int idx) {
        float a = appear(idx);
        float l = cx - w / 2;
        float t = cy - h / 2;
        float yoff = (1 - a) * L(22);
        addNode(id, l, t + (1 - a) * 22, l + w, t + h + (1 - a) * 22);
        panel(c, l, t, l + w, t + h, 26, 0x66081020, th.primary, 0.16f);
        text(c, label, X(cx), Y(cy) + yoff + L(9), h * 0.32f, 0xFFBFD3EA, "center", false, 0.18f, 0.12f);
    }

    private void dangerButton(Canvas c, String id, String label, float cx, float cy, float w, float h, Theme th, int idx) {
        float a = appear(idx);
        float l = cx - w / 2;
        float t = cy - h / 2;
        float yoff = (1 - a) * L(26);
        addNode(id, l, t + (1 - a) * 26, l + w, t + h + (1 - a) * 26);
        panel(c, l, t + yoff, l + w, t + h + yoff, 28, 0x99220914, 0xFFFF5C7A, 0.22f * a);
        text(c, label, X(cx), Y(cy) + yoff + L(10), h * 0.28f, 0xFFFF9DB0, "center", true, 0.12f, 0.3f * a);
    }

    private void pill(Canvas c, String id, String label, float cx, float cy, float w, float h,
                      boolean selected, Theme th, int idx) {
        float l = cx - w / 2;
        float t = cy - h / 2;
        addNode(id, l, t, l + w, t + h);
        panel(c, l, t, l + w, t + h, h / 2,
                selected ? 0xCC0E2A3D : 0x77081020,
                selected ? th.primary : 0x66FFFFFF,
                selected ? 0.34f : 0.06f);
        text(c, label, X(cx), Y(cy + 9), h * 0.36f,
                selected ? 0xFFF2FBFF : 0xFF8FA6C8, "center", selected, 0.1f, selected ? 0.35f : 0f);
    }

    private void iconButton(Canvas c, String id, float cx, float cy, float size, Theme th) {
        addNode(id, cx - size * 0.7f, cy - size * 0.7f, cx + size * 0.7f, cy + size * 0.7f);
        float l = cx - size * 0.62f;
        float t = cy - size * 0.62f;
        panel(c, l, t, l + size * 1.24f, t + size * 1.24f, size * 0.42f, 0x99081020, th.primary, 0.18f);
        // gear
        float ccx = X(cx);
        float ccy = Y(cy);
        float rr = L(size * 0.26f);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(L(3.2f));
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setColor(0xFFEAF7FF);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4;
            float x0 = ccx + (float) Math.cos(a) * rr * 1.45f;
            float y0 = ccy + (float) Math.sin(a) * rr * 1.45f;
            float x1 = ccx + (float) Math.cos(a) * rr * 1.9f;
            float y1 = ccy + (float) Math.sin(a) * rr * 1.9f;
            c.drawLine(x0, y0, x1, y1, line);
        }
        c.drawCircle(ccx, ccy, rr, line);
    }

    private void card(Canvas c, float l, float t, float r, float b, Theme th, int idx) {
        float a = appear(idx);
        panel(c, l, t, r, b, 40, 0x99080F1C, th.primary, 0.18f * a);
        // corner brackets
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(L(2));
        line.setStrokeCap(Paint.Cap.SQUARE);
        line.setColor(th.primary & 0x00FFFFFF | (int) (0x66000000 * a));
        float k = L(26);
        c.drawLine(X(l + 14), Y(t + 14), X(l + 14) + k, Y(t + 14), line);
        c.drawLine(X(l + 14), Y(t + 14), X(l + 14), Y(t + 14) + k, line);
        c.drawLine(X(r - 14), Y(b - 14), X(r - 14) - k, Y(b - 14), line);
        c.drawLine(X(r - 14), Y(b - 14), X(r - 14), Y(b - 14) - k, line);
    }

    private void panel(Canvas c, float l, float t, float r, float b, float radius, int fillColor,
                       int borderColor, float glowAlpha) {
        tmpRect.set(X(l), Y(t), X(r), Y(b));
        float rad = L(radius);
        c.drawRoundRect(tmpRect, rad, rad, paintFill(fillColor));
        if (glowAlpha > 0.02f) {
            int baseA = (int) (255 * Math.min(1f, glowAlpha));
            line.setStyle(Paint.Style.STROKE);
            int a1 = (int) (baseA * 0.10f);
            line.setStrokeWidth(L(12));
            line.setColor(Theme.alpha(borderColor, a1));
            c.drawRoundRect(tmpRect, rad, rad, line);
            line.setStrokeWidth(L(5));
            line.setColor(Theme.alpha(borderColor, (int) (baseA * 0.22f)));
            c.drawRoundRect(tmpRect, rad, rad, line);
        }
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(L(1.6f));
        line.setColor(Theme.alpha(borderColor, 150));
        c.drawRoundRect(tmpRect, rad, rad, line);
    }

    private void drawGlowPanel(Canvas c, float l, float t, float r, float b, float radius, int color, int alpha) {
        tmpRect.set(l, t, r, b);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(L(16));
        line.setColor(Theme.alpha(color, (int) (alpha * 0.12f)));
        c.drawRoundRect(tmpRect, radius, radius, line);
        line.setStrokeWidth(L(8));
        line.setColor(Theme.alpha(color, (int) (alpha * 0.22f)));
        c.drawRoundRect(tmpRect, radius, radius, line);
    }

    private void drawGlowCircle(Canvas c, float cx, float cy, float r, int color, int alpha) {
        fill.setColor(Theme.alpha(color, Math.min(255, alpha)));
        c.drawCircle(cx, cy, r, fill);
        fill.setColor(Theme.alpha(color, Math.min(255, (int) (alpha * 0.4f))));
        c.drawCircle(cx, cy, r * 1.9f, fill);
        fill.setColor(Theme.alpha(color, Math.min(255, (int) (alpha * 0.16f))));
        c.drawCircle(cx, cy, r * 3.1f, fill);
    }

    private void ensureAvatars() {
        if (avatarsLoaded) return;
        avatarsLoaded = true;
        try {
            for (int i = 0; i < ICON_RES.length; i++) {
                avatars[i] = BitmapFactory.decodeResource(getResources(), ICON_RES[i]);
            }
        } catch (Exception ignored) {
        }
    }

    private int avatarForSymbol(int symbol) {
        int idx;
        if (game.mode == Game.MODE_ONLINE) {
            idx = symbol == Game.SYM_X ? game.p1Avatar : game.p2Avatar;
        } else if (game.mode == Game.MODE_VSAI && symbol == Game.SYM_O) {
            idx = game.cfg.aiAvatar();
        } else {
            idx = symbol == Game.SYM_X ? game.cfg.playerOneAvatar() : game.cfg.playerTwoAvatar();
        }
        if (idx < 0 || idx >= avatars.length) idx = 0;
        return idx;
    }

    /** Circular avatar for the player's chosen icon, with neon ring + X/O badge. */
    private void drawAvatar(Canvas c, float cx, float cy, float radius, int symbol, Theme th) {
        int idx = avatarForSymbol(symbol);
        drawIconCircle(c, cx, cy, radius, idx, symbol, th, true);
    }

    private void drawIconCircle(Canvas c, float cx, float cy, float radius, int iconIdx, int symbol, Theme th, boolean badge) {
        ensureAvatars();
        Bitmap bmp = (iconIdx >= 0 && iconIdx < avatars.length) ? avatars[iconIdx] : null;
        int color = symbol == Game.SYM_X ? th.xColor : th.oColor;
        if (bmp == null || bmp.isRecycled() || radius <= 0f) {
            if (symbol == Game.SYM_X) drawGlyphX(c, cx, cy, radius * 1.4f, color, 1f);
            else drawGlyphO(c, cx, cy, radius * 1.4f, color, 1f);
            return;
        }
        drawGlowCircle(c, cx, cy, radius, color, 46);
        int save = c.save();
        try {
            avatarClip.reset();
            avatarClip.addCircle(cx, cy, radius, Path.Direction.CW);
            c.clipPath(avatarClip);
            tmpRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
            c.drawBitmap(bmp, null, tmpRect, avatarPaint);
        } finally {
            c.restoreToCount(save);
        }
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(L(4f));
        line.setColor(color);
        c.drawCircle(cx, cy, radius, line);
        line.setStrokeWidth(L(1.6f));
        line.setColor(0xAAFFFFFF);
        c.drawCircle(cx, cy, radius - L(3f), line);
        if (badge) {
            float br = radius * 0.38f;
            float bx = cx + radius * 0.78f;
            float by = cy + radius * 0.78f;
            fill.setStyle(Paint.Style.FILL);
            fill.setShader(null);
            fill.setColor(0xE6061220);
            c.drawCircle(bx, by, br, fill);
            line.setStrokeWidth(L(2f));
            line.setColor(color);
            c.drawCircle(bx, by, br, line);
            if (symbol == Game.SYM_X) drawGlyphX(c, bx, by, br * 1.15f, color, 1f);
            else drawGlyphO(c, bx, by, br * 1.15f, color, 1f);
        }
    }

    private String avatarHint;
    private long avatarHintAt;

    private void drawIconRow(Canvas c, float y, int player, Theme th) {
        int selected = player == 1 ? game.cfg.playerOneAvatar() : game.cfg.playerTwoAvatar();
        // In pass-and-play the two humans must never share an icon.
        int taken = -1;
        if (game.screen == Game.Screen.LOCAL_SETUP) {
            taken = player == 1 ? game.cfg.playerTwoAvatar() : game.cfg.playerOneAvatar();
        }
        int sym = player == 1 ? Game.SYM_X : Game.SYM_O;
        drawIconRowFor(c, y, selected, sym, "icon_p" + player + "_", th, taken);
    }

    private void drawAiIconRow(Canvas c, float y, Theme th) {
        drawIconRowFor(c, y, game.cfg.aiAvatar(), Game.SYM_O, "icon_ai_", th, -1);
    }

    private void drawIconRowFor(Canvas c, float y, int selected, int sym, String prefix, Theme th,
                                int takenIdx) {
        for (int i = 0; i < ICON_NAMES.length; i++) {
            float cx = 165f + i * 150f;
            String id = prefix + i;
            addNode(id, cx - 55, y - 55, cx + 55, y + 55);
            boolean on = i == selected;
            drawIconCircle(c, X(cx), Y(y), L(on ? 44f : 38f), i, sym, th, false);
            if (on) {
                int col = sym == Game.SYM_X ? th.xColor : th.oColor;
                line.setStyle(Paint.Style.STROKE);
                line.setStrokeWidth(L(4f));
                line.setColor(0xFFFFFFFF);
                c.drawCircle(X(cx), Y(y), L(44f), line);
                line.setStrokeWidth(L(3f));
                line.setColor(col);
                c.drawCircle(X(cx), Y(y), L(48f), line);
                drawGlowCircle(c, X(cx), Y(y), L(44f), col, 22);
            }
            boolean taken = i == takenIdx;
            if (taken) {
                // Visible lock: the icon already belongs to the other player.
                fill.setStyle(Paint.Style.FILL);
                fill.setShader(null);
                fill.setColor(0xC0040A14);
                c.drawCircle(X(cx), Y(y), L(38f), fill);
                line.setStyle(Paint.Style.STROKE);
                line.setStrokeWidth(L(3f));
                line.setColor(0xFFFF6E8A);
                c.drawCircle(X(cx), Y(y), L(38f), line);
                line.setStrokeWidth(L(3.4f));
                c.drawLine(X(cx - 26), Y(y - 26), X(cx + 26), Y(y + 26), line);
            }
            text(c, ICON_NAMES[i], X(cx), Y(y + 66), 16,
                    taken ? 0xFFFF8FA6 : (on ? 0xFFF2FBFF : 0xFF8FA6C8),
                    "center", on && !taken, 0.18f, on && !taken ? 0.3f : 0f);
        }
    }

    private boolean isAiSide(int symbol) {
        // Visual only: spectator both-AI keeps glyphs; VS AI now shows the chosen AI icon.
        return game.mode == Game.MODE_AIVSAI;
    }

    /** Human side shows the chosen icon; spectator AI shows only the neon glyph. */
    private void drawPlayerIcon(Canvas c, float cx, float cy, float radius, int symbol, Theme th) {
        if (isAiSide(symbol)) {
            int color = symbol == Game.SYM_X ? th.xColor : th.oColor;
            if (symbol == Game.SYM_X) drawGlyphX(c, cx, cy, radius * 1.45f, color, 1f);
            else drawGlyphO(c, cx, cy, radius * 1.45f, color, 1f);
        } else {
            drawAvatar(c, cx, cy, radius, symbol, th);
        }
    }

    private void drawGlyphX(Canvas c, float cx, float cy, float size, int color, float alpha) {
        float d = size * 0.32f;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        int a = (int) (255 * clamp01(alpha));
        line.setColor(Theme.alpha(color, (int) (a * 0.22f)));
        line.setStrokeWidth(size * 0.30f);
        c.drawLine(cx - d, cy - d, cx + d, cy + d, line);
        c.drawLine(cx + d, cy - d, cx - d, cy + d, line);
        line.setColor(Theme.alpha(color, a));
        line.setStrokeWidth(size * 0.14f);
        c.drawLine(cx - d, cy - d, cx + d, cy + d, line);
        c.drawLine(cx + d, cy - d, cx - d, cy + d, line);
        line.setColor(Theme.alpha(0xFFFFFFFF, (int) (a * 0.75f)));
        line.setStrokeWidth(size * 0.05f);
        c.drawLine(cx - d, cy - d, cx + d, cy + d, line);
        c.drawLine(cx + d, cy - d, cx - d, cy + d, line);
    }

    private void drawGlyphO(Canvas c, float cx, float cy, float size, int color, float alpha) {
        int a = (int) (255 * clamp01(alpha));
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setColor(Theme.alpha(color, (int) (a * 0.20f)));
        line.setStrokeWidth(size * 0.30f);
        c.drawCircle(cx, cy, size * 0.34f, line);
        line.setColor(Theme.alpha(color, a));
        line.setStrokeWidth(size * 0.14f);
        c.drawCircle(cx, cy, size * 0.34f, line);
        line.setColor(Theme.alpha(0xFFFFFFFF, (int) (a * 0.7f)));
        line.setStrokeWidth(size * 0.04f);
        c.drawCircle(cx, cy, size * 0.34f, line);
    }

    private void drawGradientRule(Canvas c, float cx, float y, float width, Theme th, float alpha) {
        float l = X(cx - width / 2);
        float r = X(cx + width / 2);
        LinearGradient g = new LinearGradient(l, 0, r, 0,
                new int[]{0x00000000, Theme.alpha(th.primary, (int) (255 * alpha)), 0x00000000},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        fill.setShader(g);
        fill.setColor(0xFFFFFFFF);
        c.drawRect(l, Y(y), r, Y(y) + L(2f), fill);
        fill.setShader(null);
    }

    private void header(Canvas c, String title, String subtitle, Theme th) {
        c.drawRect(0, 0, getWidth(), getHeight() * 0.22f, paintShader(topScrim));
        addNode("back", 30, 46, 160, 166);
        panel(c, 40, 56, 148, 156, 34, 0x99081020, th.primary, 0.2f);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(L(5));
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setColor(0xFFEAF7FF);
        tmpPath.reset();
        tmpPath.moveTo(X(104), Y(88));
        tmpPath.lineTo(X(72), Y(106));
        tmpPath.lineTo(X(104), Y(124));
        c.drawPath(tmpPath, line);
        text(c, title, X(180), Y(112), 46, 0xFFF2FBFF, "left", true, 0.08f, 0.45f);
        text(c, subtitle, X(182), Y(146), 20, th.primary, "left", false, 0.32f, 0.2f);
        line.setStrokeWidth(L(1.2f));
        line.setStyle(Paint.Style.STROKE);
        line.setColor(0x33FFFFFF);
        c.drawLine(X(60), Y(272), X(1020), Y(272), line);
    }

    private float appear(int idx) {
        long dt = SystemClock.uptimeMillis() - screenSeenAt;
        float t = (dt - idx * 55f) / 320f;
        return clamp01(t) * clamp01(t) * (3 - 2 * clamp01(t));
    }

    private Paint paintFill(int color) {
        fill.setStyle(Paint.Style.FILL);
        fill.setShader(null);
        fill.setColor(color);
        return fill;
    }

    private Paint paintShader(Shader shader) {
        fill.setStyle(Paint.Style.FILL);
        fill.setShader(shader);
        fill.setColor(0xFFFFFFFF);
        return fill;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private void text(Canvas c, String str, float x, float baseline, float size, int color,
                      String align, boolean heavy, float tracking, float glow) {
        textPaint.setTypeface(heavy ? tfHeavy : tfMid);
        textPaint.setTextSize(size * s);
        textPaint.setLetterSpacing(tracking);
        textPaint.setTextAlign("center".equals(align) ? Paint.Align.CENTER
                : ("right".equals(align) ? Paint.Align.RIGHT : Paint.Align.LEFT));
        textPaint.setStyle(Paint.Style.FILL);
        textPaint.setColor(color);
        if (glow > 0.02f && game.cfg.animQuality() > 0) {
            glowPaint.set(textPaint);
            glowPaint.setStyle(Paint.Style.STROKE);
            glowPaint.setStrokeWidth(size * s * 0.09f);
            glowPaint.setColor(Theme.alpha(color, (int) (70 * glow)));
            c.drawText(str, x, baseline, glowPaint);
            glowPaint.setStrokeWidth(size * s * 0.035f);
            glowPaint.setColor(Theme.alpha(color, (int) (90 * glow)));
            c.drawText(str, x, baseline, glowPaint);
        }
        c.drawText(str, x, baseline, textPaint);
    }

    // ------------------------------------------------------------------- touch

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (game == null) return false;
        float vx = (e.getX() - ox) / s;
        float vy = (e.getY() - oy) / s;

        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                touchDownX = e.getX();
                touchDownY = e.getY();
                float cy0 = game.screen == Game.Screen.SETTINGS ? vy + settingsScroll : vy;
                pressedId = findNode(vx, cy0);
                activeSliderId = null;
                if (game.screen == Game.Screen.SETTINGS) {
                    // Rows come from the live layout, so scrolling never misplaces them.
                    if (musicRowB > musicRowT && inside(vx, cy0, 540, musicRowT, 1010, musicRowB)) {
                        activeSliderId = "music";
                    } else if (sfxRowB > sfxRowT && inside(vx, cy0, 540, sfxRowT, 1010, sfxRowB)) {
                        activeSliderId = "sfx";
                    }
                    settingsScrolling = activeSliderId == null;
                    scrollStartY = e.getY();
                    scrollStartValue = settingsScroll;
                }
                if (pressedId != null) {
                    game.audio.play(AudioEngine.TAP, 0.6f);
                    game.haptics.tap();
                    if (activeSliderId != null) applySlider(vx);
                }
                if (game.screen == Game.Screen.GAME && game.overlay == Game.OVERLAY_NONE) {
                    downCell = cellAt(e.getX(), e.getY());
                    touchCell = downCell;
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (activeSliderId != null) {
                    applySlider(vx);
                    invalidate();
                } else if (game.screen == Game.Screen.SETTINGS && settingsScrolling) {
                    float delta = (scrollStartY - e.getY()) / s;
                    float ns = scrollStartValue + delta;
                    if (ns < 0f) ns = 0f;
                    if (ns > SETTINGS_MAX_SCROLL) ns = SETTINGS_MAX_SCROLL;
                    if (Math.abs(ns - settingsScroll) > 0.5f) {
                        settingsScroll = ns;
                        invalidate();
                    }
                }
                if (game.screen == Game.Screen.GAME && downCell >= 0) {
                    touchCell = cellAt(e.getX(), e.getY());
                    game.hoverCell = touchCell;
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                float dx = Math.abs(e.getX() - touchDownX);
                float dy = Math.abs(e.getY() - touchDownY);
                float cyUp = game.screen == Game.Screen.SETTINGS ? vy + settingsScroll : vy;
                String id = findNode(vx, cyUp);
                if (game.screen == Game.Screen.SETTINGS && settingsScrolling && dy > 28 * s) {
                    settingsScrolling = false;
                    pressedId = null;
                    activeSliderId = null;
                    downCell = -1;
                    touchCell = -1;
                    game.hoverCell = -1;
                    invalidate();
                    return true;
                }
                settingsScrolling = false;
                if (game.screen == Game.Screen.GAME && game.overlay == Game.OVERLAY_NONE
                        && downCell >= 0 && dx < 40 * s && dy < 40 * s) {
                    int cell = cellAt(e.getX(), e.getY());
                    if (cell >= 0 && cell == downCell) {
                        game.play(cell);
                    }
                } else if (id != null && id.equals(pressedId) && activeSliderId == null) {
                    dispatch(id);
                }
                pressedId = null;
                activeSliderId = null;
                downCell = -1;
                touchCell = -1;
                game.hoverCell = -1;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                pressedId = null;
                activeSliderId = null;
                settingsScrolling = false;
                downCell = -1;
                touchCell = -1;
                game.hoverCell = -1;
                invalidate();
                return true;
            }
            default:
                return true;
        }
    }

    private void applySlider(float vx) {
        float l = 560;
        float r = 830;
        float v = clamp01((vx - l) / (r - l));
        if ("music".equals(activeSliderId)) {
            game.cfg.setMusic(Math.round(v * 100));
            game.audio.setVolumes(v, game.cfg.sfx());
            game.audio.setMusicEnabled(v > 0f);
        } else if ("sfx".equals(activeSliderId)) {
            game.cfg.setSfx(Math.round(v * 100));
            game.audio.setVolumes(game.cfg.music(), v);
        }
    }

    private boolean inside(float vx, float vy, float l, float t, float r, float b) {
        return vx >= l && vx <= r && vy >= t && vy <= b;
    }

    private String findNode(float vx, float vy) {
        for (int i = 0; i < nodeCount; i++) {
            if (vx >= nodeL[i] && vx <= nodeR[i] && vy >= nodeT[i] && vy <= nodeB[i]) {
                return nodeId[i];
            }
        }
        return null;
    }

    private void addNode(String id, float l, float t, float r, float b) {
        if (nodeCount >= nodeId.length) return;
        nodeId[nodeCount] = id;
        nodeL[nodeCount] = l;
        nodeT[nodeCount] = t;
        nodeR[nodeCount] = r;
        nodeB[nodeCount] = b;
        nodeCount++;
    }

    private int cellAt(float px, float py) {
        if (renderer == null) return -1;
        float[] cells = renderer.cellPx;
        float best = Float.MAX_VALUE;
        int bestIdx = -1;
        float radius = 0;
        float dx = cells[2] - cells[0];
        float dy = cells[3] - cells[1];
        float pitch = (float) Math.sqrt(dx * dx + dy * dy);
        if (pitch < 10f) pitch = getWidth() / 3f;
        radius = pitch * 0.52f;
        for (int i = 0; i < 9; i++) {
            float ddx = px - cells[i * 2];
            float ddy = py - cells[i * 2 + 1];
            float d = (float) Math.sqrt(ddx * ddx + ddy * ddy);
            if (d < best) {
                best = d;
                bestIdx = i;
            }
        }
        return best <= radius ? bestIdx : -1;
    }

    private void dispatch(String id) {
        game.haptics.tap();
        switch (id) {
            case "play_now":
                game.audio.play(AudioEngine.WHOOSH, 0.8f);
                if (game.hasSavedMatch) {
                    game.resumeSavedMatch();
                } else {
                    game.setScreen(Game.Screen.PLAYER_SETUP);
                }
                break;
            case "resume":
                game.audio.play(AudioEngine.WHOOSH, 0.8f);
                game.resumeSavedMatch();
                invalidate();
                break;
            case "resume_match":
                game.resumeGame();
                break;
            case "modes":
                game.setScreen(Game.Screen.MODES);
                break;
            case "multiplayer":
                game.setScreen(Game.Screen.ONLINE);
                break;
            case "howto":
                game.setScreen(Game.Screen.HOW_TO);
                break;
            case "leaderboard":
                game.setScreen(Game.Screen.LEADERBOARD);
                break;
            case "stats":
                game.setScreen(Game.Screen.STATS);
                break;
            case "settings":
                game.openSettings(Game.Screen.MENU);
                break;
            case "settings_top":
            case "pause_settings":
                game.openSettings(Game.Screen.GAME);
                break;
            case "settings_done":
                game.closeSettings();
                break;
            case "back":
                if (game.screen == Game.Screen.LOCAL_SETUP) {
                    game.setScreen(Game.Screen.MODES);
                } else if (game.screen == Game.Screen.PLAYER_SETUP) {
                    game.setScreen(Game.Screen.MODES);
                } else if (game.screen == Game.Screen.SETTINGS) {
                    game.closeSettings();
                } else if (game.screen == Game.Screen.ONLINE) {
                    game.onlineJustLeft = false;
                    game.setScreen(Game.Screen.MENU);
                } else {
                    game.setScreen(Game.Screen.MENU);
                }
                invalidate();
                break;
            case "back_dev":
                game.setScreen(Game.Screen.SETTINGS);
                invalidate();
                break;
            case "exit_app":
                game.audio.play(AudioEngine.BACK, 0.8f);
                if (getContext() instanceof MainActivity) {
                    ((MainActivity) getContext()).finish();
                }
                break;
            case "start_local":
                openLocalSetup();
                break;
            case "start_local_match":
                if (game.cfg.playerOneAvatar() == game.cfg.playerTwoAvatar()) {
                    avatarHint = "BOTH PLAYERS HAVE THE SAME ICON — PICK DIFFERENT ONES";
                    avatarHintAt = SystemClock.uptimeMillis();
                    game.haptics.tap();
                } else {
                    game.startMatch(Game.MODE_LOCAL);
                }
                break;
            case "start_ai":
                game.setScreen(Game.Screen.PLAYER_SETUP);
                break;
            case "start_ai_from_setup":
                game.startMatch(Game.MODE_VSAI);
                break;
            case "start_ai_vs_ai":
                game.startMatch(Game.MODE_AIVSAI);
                break;
            case "diff_0":
                game.aiLevel = 0;
                break;
            case "diff_1":
                game.aiLevel = 1;
                break;
            case "diff_2":
                game.aiLevel = 2;
                break;
            case "alpha_0":
                game.aiLevelX = 0;
                break;
            case "alpha_1":
                game.aiLevelX = 1;
                break;
            case "alpha_2":
                game.aiLevelX = 2;
                break;
            case "omega_0":
                game.aiLevelO = 0;
                break;
            case "omega_1":
                game.aiLevelO = 1;
                break;
            case "omega_2":
                game.aiLevelO = 2;
                break;
            case "speed_0":
                game.aiSpeed = 0;
                break;
            case "speed_1":
                game.aiSpeed = 1;
                break;
            case "speed_2":
                game.aiSpeed = 2;
                break;
            case "theme_0":
            case "theme_1":
            case "theme_2":
            case "theme_3":
            case "theme_4":
            case "theme_5":
            case "theme_6":
                game.cfg.setTheme(Integer.parseInt(id.substring(6)));
                game.audio.play(AudioEngine.TOGGLE, 0.7f);
                break;
            case "customize_theme":
                showCustomThemeDialog();
                break;
            case "anim_0":
            case "anim_1":
            case "anim_2":
                game.cfg.setAnimQuality(Integer.parseInt(id.substring(5)));
                break;
            case "gfx_0":
            case "gfx_1":
            case "gfx_2":
                game.cfg.setGfxQuality(Integer.parseInt(id.substring(4)));
                break;
            case "defdiff_0":
            case "defdiff_1":
            case "defdiff_2":
                game.cfg.setDefaultDifficulty(Integer.parseInt(id.substring(8)));
                game.aiLevel = game.cfg.defaultDifficulty();
                break;
            case "vibration":
                game.cfg.setVibration(!game.cfg.vibration());
                game.haptics.setEnabled(game.cfg.vibration());
                break;
            case "fullscreen":
                game.cfg.setFullscreen(!game.cfg.fullscreen());
                if (getContext() instanceof MainActivity) {
                    ((MainActivity) getContext()).reapplyImmersive();
                }
                break;
            case "reset_stats":
                confirmReset();
                break;
            case "pause":
                if (game.mode == Game.MODE_ONLINE) {
                    game.onlineError = "Online matches can't pause";
                } else {
                    game.pauseGame();
                }
                break;
            case "copy_code": {
                // Tapping the big room code copies it, ready to paste to a friend.
                Context ctx = getContext();
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && !game.onlineCode.isEmpty()) {
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("room code", game.onlineCode));
                    android.widget.Toast.makeText(ctx, "ROOM CODE COPIED",
                            android.widget.Toast.LENGTH_SHORT).show();
                }
                break;
            }
            case "resume_game":
                game.resumeGame();
                break;
            case "restart":
            case "restart_match":
                if (game.mode == Game.MODE_ONLINE) {
                    game.onlineError = "Use REMATCH to play again";
                } else {
                    game.restartMatch();
                }
                break;
            case "exit":
                if (game.mode == Game.MODE_ONLINE) {
                    game.leaveOnlineRoom();
                    game.goMenu(); // clears any result overlay before the menu
                    game.mode = Game.MODE_VSAI;
                } else {
                    game.goMenu();
                }
                break;
            case "again":
            case "rematch":
                if (game.mode == Game.MODE_ONLINE) {
                    game.rematchOnline();
                } else if ("again".equals(id)) {
                    game.playAgain();
                } else {
                    game.rematch();
                }
                break;
            case "online_create":
                game.createOnlineRoom();
                game.onlineJustLeft = false;
                game.onlineJustLeftSoundPlayed = false;
                break;
            case "online_join":
                promptOnlineCode();
                break;
            case "online_spectate":
                promptOnlineCodeSpectator();
                game.onlineJustLeft = false;
                game.onlineJustLeftSoundPlayed = false;
                break;
            case "online_leave":
                game.leaveOnlineRoom();
                game.mode = Game.MODE_VSAI;
                break;
            case "online_reconnect":
                game.setScreen(Game.Screen.ONLINE);
                break;
            case "name_p1":
                editName(1);
                break;
            case "name_p2":
                editName(2);
                break;
            case "name_online":
                // In-room identity is always PLAYER 1 on this device —
                // create/join send cfg.playerOne*, and that's what the
                // PLAYING AS label shows.
                editName(1);
                break;
            case "developer":
                game.setScreen(Game.Screen.DEV_INFO);
                break;
            default:
                if (id.startsWith("icon_p1_") || id.startsWith("icon_p2_")) {
                    boolean first = id.startsWith("icon_p1_");
                    int v = Integer.parseInt(id.substring(8));
                    int other = first ? game.cfg.playerTwoAvatar() : game.cfg.playerOneAvatar();
                    if (game.screen == Game.Screen.LOCAL_SETUP && v == other) {
                        // Refuse duplicates: both humans need their own icon.
                        avatarHint = first ? "PLAYER 2 ALREADY HAS THAT ICON — PICK ANOTHER"
                                : "PLAYER 1 ALREADY HAS THAT ICON — PICK ANOTHER";
                        avatarHintAt = SystemClock.uptimeMillis();
                        game.haptics.tap();
                    } else {
                        if (first) game.cfg.setPlayerOneAvatar(v);
                        else game.cfg.setPlayerTwoAvatar(v);
                        // Online: sync the icon pick to the server instantly.
                        if (first && game.mode == Game.MODE_ONLINE
                                && !game.onlineCode.isEmpty() && !game.isSpectator()) {
                            game.updateOnlineProfile(game.cfg.playerOne(), v);
                        }
                        game.audio.play(AudioEngine.TOGGLE, 0.7f);
                    }
                } else if (id.startsWith("icon_ai_")) {
                    int v = Integer.parseInt(id.substring(8));
                    if (game.cfg.playerOneAvatar() == v) game.cfg.setPlayerOneAvatar(game.cfg.aiAvatar());
                    game.cfg.setAiAvatar(v);
                    game.audio.play(AudioEngine.TOGGLE, 0.7f);
                }
                break;
        }
        invalidate();
    }

    private void openLocalSetup() {
        // Enter with distinct icons even if an older build saved a duplicate.
        if (game.cfg.playerOneAvatar() == game.cfg.playerTwoAvatar()) {
            game.cfg.setPlayerTwoAvatar((game.cfg.playerOneAvatar() + 1) % ICON_NAMES.length);
        }
        game.setScreen(Game.Screen.LOCAL_SETUP);
        invalidate();
    }

    /** Dark neon styling for system dialogs so they match the game theme. */
    private void styleNeonDialog(AlertDialog d, int positiveColor) {
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(0xF207101E));
        }
        int titleId = getContext().getResources().getIdentifier("alertTitle", "id", "android");
        TextView title = titleId != 0 ? (TextView) d.findViewById(titleId) : null;
        if (title != null) title.setTextColor(0xFFEAF7FF);
        TextView msg = (TextView) d.findViewById(android.R.id.message);
        if (msg != null) msg.setTextColor(0xFF9FB3D0);
        android.widget.Button pos = d.getButton(AlertDialog.BUTTON_POSITIVE);
        if (pos != null) pos.setTextColor(positiveColor);
        android.widget.Button neg = d.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (neg != null) neg.setTextColor(0xFF8FA6C8);
    }

    private void showNeon(AlertDialog d, int positiveColor) {
        d.setOnShowListener(dialog -> styleNeonDialog(d, positiveColor));
        d.show();
    }

    /** Neon text field styling shared by the input dialogs. */
    private void neonInput(EditText input) {
        input.setTextColor(0xFFEAF7FF);
        input.setHintTextColor(0xFF6F87A8);
        input.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF2FE7FF));
    }

    private void promptOnlineCode() {
        final EditText input = new EditText(getContext());
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        input.setHint("ABC123");
        neonInput(input);
        FrameLayout wrap = new FrameLayout(getContext());
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(input, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        AlertDialog d = new AlertDialog.Builder(getContext(), android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Enter room code")
                .setView(wrap)
                .setPositiveButton("JOIN", null) // validated in OnShowListener below
                .setNegativeButton("CANCEL", null)
                .create();
        d.setOnShowListener(dialog -> {
            styleNeonDialog(d, 0xFF2FE7FF);
            if (d.getWindow() != null) {
                d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
            }
            android.widget.Button join = d.getButton(AlertDialog.BUTTON_POSITIVE);
            join.setOnClickListener(v -> {
                String code = input.getText().toString().trim().toUpperCase();
                if (code.length() != 6) {
                    input.setError("Enter the full 6-letter code");
                    return; // keep the dialog open — error shows inside it
                }
                d.dismiss();
                game.joinOnlineRoom(code);
                game.audio.play(AudioEngine.TOGGLE, 0.7f);
                invalidate();
            });
        });
        d.show();
    }

    private void promptOnlineCodeSpectator() {
        final EditText input = new EditText(getContext());
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        input.setHint("ABC123");
        neonInput(input);
        FrameLayout wrap = new FrameLayout(getContext());
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(input, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        AlertDialog d = new AlertDialog.Builder(getContext(), android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Enter room code (Spectator)")
                .setView(wrap)
                .setPositiveButton("WATCH", null)
                .setNegativeButton("CANCEL", null)
                .create();
        d.setOnShowListener(dialog -> {
            styleNeonDialog(d, 0xFF8B5CF6);
            if (d.getWindow() != null) {
                d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
            }
            android.widget.Button join = d.getButton(AlertDialog.BUTTON_POSITIVE);
            join.setOnClickListener(v -> {
                String code = input.getText().toString().trim().toUpperCase();
                if (code.length() != 6) {
                    input.setError("Enter the full 6-letter code");
                    return;
                }
                d.dismiss();
                game.joinAsSpectator(code);
                game.audio.play(AudioEngine.TOGGLE, 0.7f);
                invalidate();
            });
        });
        d.show();
    }

    private void confirmReset() {
        AlertDialog d = new AlertDialog.Builder(getContext(), android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Reset progress?")
                .setMessage("All local statistics, streaks and leaderboard records will be erased.")
                .setPositiveButton("RESET", (dialog, which) -> {
                    game.stats.reset();
                    game.audio.play(AudioEngine.WHOOSH, 0.7f);
                    invalidate();
                })
                .setNegativeButton("CANCEL", null)
                .create();
        showNeon(d, 0xFFFF5C7A);
    }

    private void editName(int which) {
        final EditText input = new EditText(getContext());
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        input.setText(which == 1 ? game.cfg.playerOne() : game.cfg.playerTwo());
        input.setSelection(input.getText().length());
        input.setHint(which == 1 ? "PLAYER 1" : "PLAYER 2");
        neonInput(input);

        FrameLayout wrap = new FrameLayout(getContext());
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(input, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(getContext(), android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(which == 1 ? "Player 1 name" : "Player 2 name")
                .setView(wrap)
                .setPositiveButton("SAVE", (d, w) -> {
                    String n = input.getText().toString();
                    if (which == 1) {
                        game.cfg.setPlayerOne(SettingsStore.sanitize(n, "PLAYER 1"));
                    } else {
                        game.cfg.setPlayerTwo(SettingsStore.sanitize(n, "PLAYER 2"));
                    }
                    // Online: push the rename to the server so the opponent
                    // sees it live (spectators are read-only). The synced
                    // identity is PLAYER 1 — same as create/join send.
                    if (which == 1 && game.mode == Game.MODE_ONLINE
                            && !game.onlineCode.isEmpty() && !game.isSpectator()) {
                        game.updateOnlineProfile(game.cfg.playerOne(),
                                game.cfg.playerOneAvatar());
                    }
                    game.audio.play(AudioEngine.TOGGLE, 0.7f);
                    invalidate();
                })
                .setNegativeButton("CANCEL", null)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        showNeon(dialog, 0xFF2FE7FF);
    }

    private void showCustomThemeDialog() {
        float[] hsv = Theme.getCustomHSV();
        final float[] values = hsv.clone(); // [hueX, satX, valX, hueO, satO, valO]
        final String[] labels = {"X HUE", "X SAT", "X VAL", "O HUE", "O SAT", "O VAL"};
        final int[] colors = {0xFF2FE7FF, 0xFF2FE7FF, 0xFF2FE7FF, 0xFFB26BFF, 0xFFB26BFF, 0xFFB26BFF};

        LinearLayout container = new LinearLayout(getContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, 0, 0, 0);

        final TextView[] valueLabels = new TextView[6];
        final android.widget.SeekBar[] seekBars = new android.widget.SeekBar[6];

        for (int i = 0; i < 6; i++) {
            LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, 0, 0, (int)(8 * getResources().getDisplayMetrics().density));

            TextView label = new TextView(getContext());
            label.setText(labels[i]);
            label.setTextColor(colors[i]);
            label.setTypeface(tfHeavy);
            label.setTextSize(14);
            label.setLayoutParams(new LinearLayout.LayoutParams(
                    (int)(140 * getResources().getDisplayMetrics().density),
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            label.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.addView(label);

            valueLabels[i] = new TextView(getContext());
            valueLabels[i].setText(String.format(java.util.Locale.US, "%.0f%%", values[i] * 100f));
            valueLabels[i].setTextColor(0xFFCCCCCC);
            valueLabels[i].setTypeface(tfMid);
            valueLabels[i].setTextSize(14);
            valueLabels[i].setLayoutParams(new LinearLayout.LayoutParams(
                    (int)(70 * getResources().getDisplayMetrics().density),
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            valueLabels[i].setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.END);
            row.addView(valueLabels[i]);

            seekBars[i] = new android.widget.SeekBar(getContext());
            seekBars[i].setMax(1000);
            seekBars[i].setProgress((int)(values[i] * 1000f));
            seekBars[i].setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            final int idx = i;
            seekBars[i].setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(android.widget.SeekBar sb, int prog, boolean fromUser) {
                    if (!fromUser) return;
                    values[idx] = prog / 1000f;
                    valueLabels[idx].setText(String.format(java.util.Locale.US, "%.0f%%", values[idx] * 100f));
                    Theme.setCustomHSV(values[0], values[1], values[2], values[3], values[4], values[5]);
                    invalidate();
                }
                @Override public void onStartTrackingTouch(android.widget.SeekBar sb) {}
                @Override public void onStopTrackingTouch(android.widget.SeekBar sb) {}
            });
            row.addView(seekBars[i]);

            container.addView(row);
        }

        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        FrameLayout wrap = new FrameLayout(getContext());
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(container, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(getContext(), android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("CUSTOM THEME")
                .setView(wrap)
                .setPositiveButton("SAVE", (d, w) -> {
                    game.cfg.saveCustomTheme();
                    game.audio.play(AudioEngine.TOGGLE, 0.7f);
                    invalidate();
                })
                .setNegativeButton("CANCEL", (d, w) -> {
                    // Revert to saved values on cancel
                    float[] saved = Theme.getCustomHSV();
                    Theme.setCustomHSV(saved[0], saved[1], saved[2], saved[3], saved[4], saved[5]);
                    invalidate();
                })
                .create();

        showNeon(dialog, 0xFFFFD700);
    }

    private static String formatTime(long ms) {
        long total = ms / 1000;
        long m = total / 60;
        long ss = total % 60;
        return (m < 10 ? "0" : "") + m + ":" + (ss < 10 ? "0" : "") + ss;
    }
}
