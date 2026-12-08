package com.neonfuture.tictactoe3d;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/** Haptic feedback with a user-controlled on/off switch. */
public final class Haptics {

    private Vibrator vibrator;
    private boolean enabled = true;

    public Haptics(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (vm != null) vibrator = vm.getDefaultVibrator();
            } else {
                vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            }
        } catch (Exception ignored) {
            vibrator = null;
        }
    }

    public void setEnabled(boolean on) {
        enabled = on;
    }

    private void run(long ms, int amplitude) {
        if (!enabled || vibrator == null || !vibrator.hasVibrator()) return;
        try {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, Math.max(1, Math.min(255, amplitude))));
        } catch (Exception ignored) {
        }
    }

    private void runPattern(long[] timings, int[] amps) {
        if (!enabled || vibrator == null || !vibrator.hasVibrator()) return;
        try {
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amps, -1));
        } catch (Exception ignored) {
        }
    }

    public void tap() {
        run(10, 60);
    }

    public void place() {
        run(24, 140);
    }

    public void win() {
        runPattern(new long[]{0, 30, 45, 30, 45, 80}, new int[]{0, 150, 0, 200, 0, 255});
    }

    public void draw() {
        runPattern(new long[]{0, 40, 50, 40}, new int[]{0, 110, 0, 110});
    }

    public void error() {
        run(35, 200);
    }
}
