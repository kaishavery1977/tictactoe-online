package com.neonfuture.tictactoe3d;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/** Persisted user preferences. */
public final class SettingsStore {

    private static final String FILE = "neon_settings";

    private final SharedPreferences sp;
    private final byte[] deviceSecret;

    public SettingsStore(Context context) {
        sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        // Per-install random key used to obfuscate the online room token at
        // rest. Combined with allowBackup=false in the manifest, a pulled
        // SharedPreferences file no longer yields a usable token.
        String stored = sp.getString("deviceSecret", "");
        if (stored == null || stored.isEmpty()) {
            byte[] fresh = new byte[32];
            new SecureRandom().nextBytes(fresh);
            deviceSecret = fresh;
            sp.edit().putString("deviceSecret",
                    Base64.encodeToString(fresh, Base64.NO_WRAP)).apply();
        } else {
            byte[] decoded;
            try { decoded = Base64.decode(stored, Base64.NO_WRAP); }
            catch (IllegalArgumentException e) { decoded = new byte[0]; }
            deviceSecret = decoded;
        }
    }

    /** XOR-obfuscate a secret with the device key (reversible only on-device). */
    private String obfuscate(String value) {
        if (value == null || value.isEmpty() || deviceSecret.length == 0) return value;
        byte[] in = value.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[in.length];
        for (int i = 0; i < in.length; i++) out[i] = (byte) (in[i] ^ deviceSecret[i % deviceSecret.length]);
        return "x1:" + Base64.encodeToString(out, Base64.NO_WRAP);
    }

    private String deobfuscate(String stored) {
        if (stored == null || stored.isEmpty()) return "";
        if (deviceSecret.length == 0 || !stored.startsWith("x1:")) return stored; // legacy plain value
        try {
            byte[] in = Base64.decode(stored.substring(3), Base64.NO_WRAP);
            byte[] out = new byte[in.length];
            for (int i = 0; i < in.length; i++) out[i] = (byte) (in[i] ^ deviceSecret[i % deviceSecret.length]);
            return new String(out, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    public int theme() {
        return clamp(sp.getInt("theme", 0), 0, Theme.CUSTOM);
    }

    public void setTheme(int v) {
        int clamped = clamp(v, 0, Theme.CUSTOM);
        sp.edit().putInt("theme", clamped).apply();
        Theme.setTargetTheme(clamped);
    }

    /** Load custom theme HSV values from preferences. */
    public void loadCustomTheme() {
        Theme.loadCustom(sp);
    }

    /** Save custom theme HSV values to preferences. */
    public void saveCustomTheme() {
        Theme.saveCustom(sp);
    }

    public float music() {
        return clamp(sp.getInt("music", 50), 0, 100) / 100f;
    }

    public void setMusic(int v) {
        sp.edit().putInt("music", clamp(v, 0, 100)).apply();
    }

    public float sfx() {
        return clamp(sp.getInt("sfx", 80), 0, 100) / 100f;
    }

    public void setSfx(int v) {
        sp.edit().putInt("sfx", clamp(v, 0, 100)).apply();
    }

    public boolean vibration() {
        return sp.getBoolean("vibration", true);
    }

    public void setVibration(boolean v) {
        sp.edit().putBoolean("vibration", v).apply();
    }

    public int animQuality() {
        return clamp(sp.getInt("anim", 2), 0, 2);
    }

    public void setAnimQuality(int v) {
        sp.edit().putInt("anim", clamp(v, 0, 2)).apply();
    }

    public int gfxQuality() {
        return clamp(sp.getInt("gfx", 2), 0, 2);
    }

    public void setGfxQuality(int v) {
        sp.edit().putInt("gfx", clamp(v, 0, 2)).apply();
    }

    public boolean fullscreen() {
        return sp.getBoolean("fullscreen", true);
    }

    public void setFullscreen(boolean v) {
        sp.edit().putBoolean("fullscreen", v).apply();
    }

    public int defaultDifficulty() {
        return clamp(sp.getInt("difficulty", 1), 0, 2);
    }

    public void setDefaultDifficulty(int v) {
        sp.edit().putInt("difficulty", clamp(v, 0, 2)).apply();
    }

    public String playerOne() {
        return sp.getString("p1", "PLAYER 1");
    }

    public void setPlayerOne(String n) {
        sp.edit().putString("p1", sanitize(n, "PLAYER 1")).apply();
    }

    public String playerTwo() {
        return sp.getString("p2", "PLAYER 2");
    }

    public void setPlayerTwo(String n) {
        sp.edit().putString("p2", sanitize(n, "PLAYER 2")).apply();
    }

    public int playerOneAvatar() {
        return clamp(sp.getInt("av1", 0), 0, 5);
    }

    public void setPlayerOneAvatar(int v) {
        sp.edit().putInt("av1", clamp(v, 0, 5)).apply();
    }

    public int playerTwoAvatar() {
        return clamp(sp.getInt("av2", 1), 0, 5);
    }

    public void setPlayerTwoAvatar(int v) {
        sp.edit().putInt("av2", clamp(v, 0, 5)).apply();
    }

    public int aiAvatar() {
        return clamp(sp.getInt("avAi", 3), 0, 5);
    }

    public void setAiAvatar(int v) {
        sp.edit().putInt("avAi", clamp(v, 0, 5)).apply();
    }

    public String onlineUrl() {
        return sp.getString("onlineUrl", "https://tictactoe-online-3t9c.onrender.com");
    }

    public void setOnlineUrl(String u) {
        if (u == null) return;
        String t = u.trim();
        if (t.length() == 0) return;
        sp.edit().putString("onlineUrl", t).apply();
    }

    public String onlineCode() {
        return sp.getString("olCode", "");
    }

    public String onlineToken() {
        return deobfuscate(sp.getString("olToken", ""));
    }

    public String onlineRole() {
        return sp.getString("olRole", "");
    }

    public void setOnlineSession(String code, String token, String role) {
        sp.edit().putString("olCode", code == null ? "" : code)
                .putString("olToken", obfuscate(token))
                .putString("olRole", role == null ? "" : role).apply();
    }

    public void clearOnlineSession() {
        sp.edit().putString("olCode", "").putString("olToken", "").putString("olRole", "")
                .apply();
    }

    public static String sanitize(String name, String fallback) {
        if (name == null) return fallback;
        String t = name.trim();
        if (t.length() == 0) return fallback;
        if (t.length() > 12) t = t.substring(0, 12);
        return t.toUpperCase(java.util.Locale.US);
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}
