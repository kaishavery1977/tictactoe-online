package com.neonfuture.tictactoe3d;

/** Neon colour themes. X stays cyan, O stays violet for symbol recognition. */
public final class Theme {

    public static final int BLUE = 0;
    public static final int PURPLE = 1;
    public static final int GREEN = 2;
    public static final int SOLAR_FLARE = 3;
    public static final int SYNTHWAVE = 4;
    public static final int PLATINUM = 5;
    public static final int CUSTOM = 6;

    public static final String[] NAMES = {
            "NEON BLUE", "VIOLET STORM", "CYBER GREEN",
            "SOLAR FLARE", "SYNTHWAVE", "PLATINUM", "MY THEME"
    };

    public final int primary;
    public final int secondary;
    public final int xColor;
    public final int oColor;
    public final int glowA;
    public final int glowB;

    private Theme(int primary, int secondary, int xColor, int oColor, int glowA, int glowB) {
        this.primary = primary;
        this.secondary = secondary;
        this.xColor = xColor;
        this.oColor = oColor;
        this.glowA = glowA;
        this.glowB = glowB;
    }

    private static final Theme[] ALL = {
            // Original 3
            new Theme(0xFF2FE7FF, 0xFF8B5CF6, 0xFF2FE7FF, 0xFFB26BFF, 0xFF1E3CFF, 0xFF7A1BFF),
            new Theme(0xFFC77DFF, 0xFF4F7BFF, 0xFF63E9FF, 0xFFCB8CFF, 0xFF5B1BFF, 0xFF1F4BFF),
            new Theme(0xFF5BFFC8, 0xFF2BC9FF, 0xFF6CFFE0, 0xFFA07BFF, 0xFF00FFA8, 0xFF0080FF),
            // Solar Flare - Orange/Red
            new Theme(0xFFFF6B2F, 0xFFFF2F5F, 0xFFFF8A2F, 0xFFFF4F8F, 0xFFFF3F00, 0xFFFF003F),
            // Synthwave - Pink/Cyan
            new Theme(0xFFFF2FE7, 0xFF2FE7FF, 0xFF00FFFF, 0xFFFF2FC7, 0xFF8F00FF, 0xFF008FFF),
            // Platinum - White/Gold
            new Theme(0xFFF0F0F0, 0xFFFFD700, 0xFFB0E0FF, 0xFFFFD700, 0xFFE0E0E0, 0xFFB8860B),
            // Custom - placeholder, replaced at runtime
            new Theme(0xFF2FE7FF, 0xFF8B5CF6, 0xFF2FE7FF, 0xFFB26BFF, 0xFF1E3CFF, 0xFF7A1BFF)
    };

    // Custom theme storage (HSV values)
    private static float customHue = 0.55f;      // Default cyan
    private static float customSat = 1.0f;
    private static float customVal = 1.0f;
    private static float customHueO = 0.83f;     // Default violet for O
    private static float customSatO = 1.0f;
    private static float customValO = 1.0f;
    private static boolean customLoaded = false;

    // Crossfade state
    private static int currentTheme = 0;
    private static int targetTheme = 0;
    private static long crossfadeStart = 0;
    private static final int CROSSFADE_DURATION_MS = 300;

    public static Theme get(int index) {
        if (index < 0 || index >= ALL.length) index = 0;
        return ALL[index];
    }

    /** Get the current theme with crossfade applied. Call every frame. */
    public static Theme getCurrent() {
        Theme current = ALL[currentTheme];
        if (currentTheme == targetTheme || crossfadeStart == 0) {
            return current;
        }
        long now = android.os.SystemClock.uptimeMillis();
        float t = Math.min(1f, (now - crossfadeStart) / (float) CROSSFADE_DURATION_MS);
        // Smoothstep for nicer easing
        t = t * t * (3f - 2f * t);
        if (t >= 1f) {
            currentTheme = targetTheme;
            crossfadeStart = 0;
            return ALL[currentTheme];
        }
        Theme target = ALL[targetTheme];
        return new Theme(
                lerp(current.primary, target.primary, t),
                lerp(current.secondary, target.secondary, t),
                lerp(current.xColor, target.xColor, t),
                lerp(current.oColor, target.oColor, t),
                lerp(current.glowA, target.glowA, t),
                lerp(current.glowB, target.glowB, t)
        );
    }

    /** Start crossfade to a new theme. */
    public static void setTargetTheme(int index) {
        if (index < 0 || index >= ALL.length) index = 0;
        if (index == currentTheme) return;
        targetTheme = index;
        crossfadeStart = android.os.SystemClock.uptimeMillis();
    }

    /** Get current theme index (for UI). */
    public static int getCurrentIndex() {
        return currentTheme;
    }

    /** Get target theme index (for UI during crossfade). */
    public static int getTargetIndex() {
        return targetTheme;
    }

    /** Check if crossfade is in progress. */
    public static boolean isCrossfading() {
        return currentTheme != targetTheme && crossfadeStart > 0;
    }

    /** Reset crossfade state (e.g. on app start). */
    public static void init(int index) {
        currentTheme = index;
        targetTheme = index;
        crossfadeStart = 0;
    }

    public static float r(int color) {
        return ((color >> 16) & 0xFF) / 255f;
    }

    public static float g(int color) {
        return ((color >> 8) & 0xFF) / 255f;
    }

    public static float b(int color) {
        return (color & 0xFF) / 255f;
    }

    public static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    public static int lerp(int c0, int c1, float t) {
        if (t <= 0f) return c0;
        if (t >= 1f) return c1;
        int a = (int) (((c0 >>> 24) & 0xFF) + (((c1 >>> 24) & 0xFF) - ((c0 >>> 24) & 0xFF)) * t);
        int r = (int) (((c0 >> 16) & 0xFF) + (((c1 >> 16) & 0xFF) - ((c0 >> 16) & 0xFF)) * t);
        int g = (int) (((c0 >> 8) & 0xFF) + (((c1 >> 8) & 0xFF) - ((c0 >> 8) & 0xFF)) * t);
        int b = (int) ((c0 & 0xFF) + ((c1 & 0xFF) - (c0 & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // ============================= CUSTOM THEME =============================

    /** Load custom theme from SharedPreferences. */
    public static void loadCustom(android.content.SharedPreferences sp) {
        customHue = sp.getFloat("custom_hue", 0.55f);
        customSat = sp.getFloat("custom_sat", 1.0f);
        customVal = sp.getFloat("custom_val", 1.0f);
        customHueO = sp.getFloat("custom_hue_o", 0.83f);
        customSatO = sp.getFloat("custom_sat_o", 1.0f);
        customValO = sp.getFloat("custom_val_o", 1.0f);
        customLoaded = true;
        rebuildCustomTheme();
    }

    /** Save custom theme to SharedPreferences. */
    public static void saveCustom(android.content.SharedPreferences sp) {
        sp.edit()
                .putFloat("custom_hue", customHue)
                .putFloat("custom_sat", customSat)
                .putFloat("custom_val", customVal)
                .putFloat("custom_hue_o", customHueO)
                .putFloat("custom_sat_o", customSatO)
                .putFloat("custom_val_o", customValO)
                .apply();
    }

    /** Get current custom HSV values. */
    public static float[] getCustomHSV() {
        return new float[]{customHue, customSat, customVal, customHueO, customSatO, customValO};
    }

    /** Clamp float to [0, 1] via the shared text/math helper. */
    private static float clamp01(float v) {
        return GameText.clamp01(v);
    }

    /** Set custom HSV values and rebuild theme. */
    public static void setCustomHSV(float hue, float sat, float val, float hueO, float satO, float valO) {
        customHue = clamp01(hue);
        customSat = clamp01(sat);
        customVal = clamp01(val);
        customHueO = clamp01(hueO);
        customSatO = clamp01(satO);
        customValO = clamp01(valO);
        rebuildCustomTheme();
    }

    /** Convert HSV to ARGB int. */
    private static int hsvToArgb(float h, float s, float v) {
        float c = v * s;
        float x = c * (1 - Math.abs((h * 6f) % 2f - 1f));
        float m = v - c;
        float r, g, b;
        int sector = (int) (h * 6f);
        switch (sector) {
            case 0: r = c; g = x; b = 0; break;
            case 1: r = x; g = c; b = 0; break;
            case 2: r = 0; g = c; b = x; break;
            case 3: r = 0; g = x; b = c; break;
            case 4: r = x; g = 0; b = c; break;
            default: r = c; g = 0; b = x; break;
        }
        int ir = (int) ((r + m) * 255f);
        int ig = (int) ((g + m) * 255f);
        int ib = (int) ((b + m) * 255f);
        return 0xFF000000 | (ir << 16) | (ig << 8) | ib;
    }

    /** Rebuild the custom theme slot from HSV values. */
    private static void rebuildCustomTheme() {
        int xColor = hsvToArgb(customHue, customSat, customVal);
        int oColor = hsvToArgb(customHueO, customSatO, customValO);
        int primary = xColor;
        int secondary = oColor;
        // Glow colors are slightly darker/more saturated versions
        int glowA = hsvToArgb(customHue, Math.min(1f, customSat * 1.2f), customVal * 0.7f);
        int glowB = hsvToArgb(customHueO, Math.min(1f, customSatO * 1.2f), customValO * 0.7f);

        ALL[CUSTOM] = new Theme(primary, secondary, xColor, oColor, glowA, glowB);
        // If currently on custom theme, trigger crossfade to update
        if (currentTheme == CUSTOM) {
            crossfadeStart = android.os.SystemClock.uptimeMillis();
        }
    }

    /** Check if theme is custom. */
    public static boolean isCustom(int index) {
        return index == CUSTOM;
    }
}
