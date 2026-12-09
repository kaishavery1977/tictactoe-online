package com.neonfuture.tictactoe3d;

import java.util.Locale;

/**
 * Small pure formatting helpers shared by settings, UI and tests.
 * Kept Android-free so the behaviour can be verified on a plain JVM.
 */
public final class GameText {

    private GameText() {
    }

    /** Clamps a value into the inclusive range [0, 1]. NaN is treated as 0. */
    public static float clamp01(float v) {
        if (Float.isNaN(v) || v < 0f) return 0f;
        return v > 1f ? 1f : v;
    }

    /** Clamps an integer into the inclusive range [lo, hi]. */
    public static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    /**
     * Normalizes a player name for display/storage: trims whitespace,
     * falls back when blank/null, truncates to 12 characters and upper-cases.
     */
    public static String sanitizeName(String name, String fallback) {
        if (name == null) return fallback;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return fallback;
        if (trimmed.length() > 12) trimmed = trimmed.substring(0, 12);
        return trimmed.toUpperCase(Locale.US);
    }

    /** Formats milliseconds as MM:SS, matching the in-game timer. */
    public static String formatTime(long ms) {
        long totalSeconds = Math.max(0L, ms / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return (minutes < 10 ? "0" : "") + minutes + ":" + (seconds < 10 ? "0" : "") + seconds;
    }
}
