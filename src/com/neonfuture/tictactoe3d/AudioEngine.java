package com.neonfuture.tictactoe3d;

import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;

import java.util.ArrayList;
import java.util.Random;

/**
 * Fully procedural audio: an ambient synth music loop plus a small mixer for
 * overlapping SFX voices. No external audio assets are required.
 */
public final class AudioEngine {

    public static final int TAP = 0;
    public static final int PLACE_X = 1;
    public static final int PLACE_O = 2;
    public static final int WIN = 3;
    public static final int LOSE = 4;
    public static final int DRAW = 5;
    public static final int BACK = 6;
    public static final int TOGGLE = 7;
    public static final int ERROR = 8;
    public static final int WHOOSH = 9;
    public static final int ROUND = 10;

    private static final int SR = 44100;
    private static final int MUSIC_SR = 22050;
    // Makeup gain on the SFX bus; the limiter keeps it clean when voices overlap.
    private static final float MASTER_SFX = 1.45f;
    // The music bed sits under the effects at equal slider settings.
    private static final float MUSIC_BED = 0.70f;

    private final short[][] sfx = new short[11][];
    private final ArrayList<Voice> voices = new ArrayList<>();
    private final Random noiseRng = new Random(7421);

    private AudioTrack sfxTrack;
    private AudioTrack musicTrack;
    private Thread mixerThread;
    private Thread musicThread;

    private volatile boolean running = true;
    private volatile float sfxVolume = 0.8f;
    private volatile float musicVolume = 0.5f;
    private volatile boolean musicEnabled = true;
    private volatile boolean suspended = false;
    private volatile boolean focusPaused = false;
    private short[] musicLoop;

    private AudioManager audioManager;
    private Object focusRequest;

    private final AudioManager.OnAudioFocusChangeListener focusListener =
            new AudioManager.OnAudioFocusChangeListener() {
                @Override
                public void onAudioFocusChange(int change) {
                    if (change == AudioManager.AUDIOFOCUS_LOSS
                            || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                        focusPaused = true;
                        pauseTracks();
                    } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
                        focusPaused = false;
                        playTracks();
                    }
                }
            };

    private static final class Voice {
        short[] data;
        int pos;
        float gain;
    }

    public AudioEngine() {
        try {
            buildSfxBank();
            startMixer();
            startMusic();
        } catch (Throwable t) {
            running = false;
        }
    }

    public void setVolumes(float music, float effects) {
        musicVolume = SettingsStore.clamp01(music);
        sfxVolume = SettingsStore.clamp01(effects);
        if (musicTrack != null) {
            try {
                musicTrack.setVolume(musicEnabled ? musicVolume * MUSIC_BED : 0f);
            } catch (Exception ignored) {
            }
        }
    }

    public void setMusicEnabled(boolean on) {
        musicEnabled = on;
        if (musicTrack != null) {
            try {
                musicTrack.setVolume(on ? musicVolume * MUSIC_BED : 0f);
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Holds audio focus while the game is audible. Without it some ROMs (MIUI/HyperOS
     * audio hardening in particular) mute or heavily duck game audio even at full volume.
     */
    public void attachAudioManager(AudioManager manager) {
        audioManager = manager;
        maximizeMediaVolume();
        requestFocus();
    }

    /** Raised once at launch so game audio actually plays at the stream's full level. */
    private void maximizeMediaVolume() {
        if (audioManager == null) return;
        try {
            int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            if (cur < max) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, max, 0);
            }
        } catch (Throwable ignored) {
        }
    }

    private void requestFocus() {
        if (audioManager == null || focusRequest != null) return;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                AudioFocusRequest req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build())
                        .setOnAudioFocusChangeListener(focusListener)
                        .build();
                if (audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    focusRequest = req;
                }
            } else if (audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                focusRequest = focusListener;
            }
        } catch (Throwable ignored) {
        }
    }

    private void abandonFocus() {
        Object req = focusRequest;
        focusRequest = null;
        if (audioManager == null || req == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 26 && req instanceof AudioFocusRequest) {
                audioManager.abandonAudioFocusRequest((AudioFocusRequest) req);
            } else {
                audioManager.abandonAudioFocus(focusListener);
            }
        } catch (Throwable ignored) {
        }
    }

    private void playTracks() {
        if (suspended || focusPaused) return;
        if (sfxTrack != null) {
            try {
                sfxTrack.play();
            } catch (Exception ignored) {
            }
        }
        if (musicTrack != null) {
            try {
                musicTrack.play();
            } catch (Exception ignored) {
            }
        }
    }

    private void pauseTracks() {
        if (sfxTrack != null) {
            try {
                sfxTrack.pause();
            } catch (Exception ignored) {
            }
        }
        if (musicTrack != null) {
            try {
                musicTrack.pause();
            } catch (Exception ignored) {
            }
        }
    }

    public void suspend() {
        suspended = true;
        pauseTracks();
        abandonFocus();
    }

    public void resume() {
        suspended = false;
        focusPaused = false;
        requestFocus();
        playTracks();
    }

    public void play(int effect) {
        play(effect, 1f);
    }

    public void play(int effect, float gain) {
        if (!running || effect < 0 || effect >= sfx.length) return;
        short[] data = sfx[effect];
        if (data == null) return;
        synchronized (voices) {
            if (voices.size() > 6) voices.remove(0);
            Voice v = new Voice();
            v.data = data;
            v.gain = gain;
            voices.add(v);
        }
    }

    private void startMixer() {
        sfxTrack = buildTrack(SR, AudioAttributes.CONTENT_TYPE_SONIFICATION, 22050 * 2);
        if (sfxTrack == null) return;
        try {
            sfxTrack.setVolume(1f);
            sfxTrack.play();
        } catch (Exception ignored) {
        }
        mixerThread = new Thread(new Runnable() {
            @Override
            public void run() {
                float[] mix = new float[1024];
                short[] out = new short[1024];
                while (running) {
                    if (suspended) {
                        sleep(30);
                        continue;
                    }
                    for (int i = 0; i < mix.length; i++) mix[i] = 0f;
                    float vol = sfxVolume * MASTER_SFX / 32768f;
                    synchronized (voices) {
                        for (int vi = voices.size() - 1; vi >= 0; vi--) {
                            Voice v = voices.get(vi);
                            int n = Math.min(mix.length, v.data.length - v.pos);
                            float g = v.gain * vol;
                            for (int i = 0; i < n; i++) mix[i] += v.data[v.pos + i] * g;
                            v.pos += n;
                            if (v.pos >= v.data.length) voices.remove(vi);
                        }
                    }
                    for (int i = 0; i < out.length; i++) {
                        out[i] = (short) (softLimit(mix[i]) * 32767f);
                    }
                    try {
                        sfxTrack.write(out, 0, out.length);
                    } catch (Exception e) {
                        break;
                    }
                }
            }
        }, "neon-sfx");
        mixerThread.start();
    }

    private void startMusic() {
        musicThread = new Thread(new Runnable() {
            @Override
            public void run() {
                musicLoop = synthesizeMusic();
                musicTrack = buildTrack(MUSIC_SR, AudioAttributes.CONTENT_TYPE_MUSIC, 44100);
                if (musicTrack == null) return;
                try {
                    musicTrack.setVolume(musicVolume * MUSIC_BED);
                    musicTrack.play();
                } catch (Exception ignored) {
                }
                int offset = 0;
                while (running) {
                    if (suspended) {
                        sleep(40);
                        continue;
                    }
                    try {
                        int n = Math.min(2048, musicLoop.length - offset);
                        musicTrack.write(musicLoop, offset, n);
                        offset += n;
                        if (offset >= musicLoop.length) offset = 0;
                    } catch (Exception e) {
                        break;
                    }
                }
            }
        }, "neon-music");
        musicThread.start();
    }

    private static AudioTrack buildTrack(int sampleRate, int contentType, int bufferBytes) {
        try {
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(contentType)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(Math.max(bufferBytes, 8192))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            return t;
        } catch (Throwable t) {
            return null;
        }
    }

    public void release() {
        running = false;
        suspended = true;
        abandonFocus();
        try {
            if (sfxTrack != null) {
                sfxTrack.pause();
                sfxTrack.flush();
                sfxTrack.release();
            }
        } catch (Exception ignored) {
        }
        try {
            if (musicTrack != null) {
                musicTrack.pause();
                musicTrack.flush();
                musicTrack.release();
            }
        } catch (Exception ignored) {
        }
        sfxTrack = null;
        musicTrack = null;
    }

    /** Soft-knee limiter: loud material is driven hard without hard-clip crackle. */
    private static float softLimit(float x) {
        if (x > 1.9f) x = 1.9f;
        if (x < -1.9f) x = -1.9f;
        float y = (float) Math.tanh(x * 1.3f) / 0.8617f;
        if (y > 0.99f) y = 0.99f;
        if (y < -0.99f) y = -0.99f;
        return y;
    }

    private static void sleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    // ---------------------------------------------------------------- synthesis

    private void buildSfxBank() {
        Random rnd = noiseRng;

        float[] b = buffer(0.11);
        tone(b, 0.0, 0.09, 1500, 2200, 0.30, 0.004, 2.6, 0);
        noise(b, 0.0, 0.02, 0.10, 3.0, rnd);
        // `gain` is the per-effect mix level: taps sit low, placements and the
        // win jingle sit on top of the bus.
        sfx[TAP] = pcm(b, 0.52f);

        b = buffer(0.34);
        tone(b, 0.0, 0.30, 420, 2400, 0.26, 0.006, 2.0, 0);
        tone(b, 0.02, 0.26, 640, 3200, 0.14, 0.01, 2.4, 1);
        tone(b, 0.0, 0.28, 210, 420, 0.18, 0.01, 2.0, 0);
        noise(b, 0.05, 0.22, 0.06, 2.0, rnd);
        sfx[PLACE_X] = pcm(b, 0.85f);

        b = buffer(0.40);
        tone(b, 0.0, 0.36, 300, 780, 0.30, 0.012, 1.9, 0);
        tone(b, 0.01, 0.34, 302, 790, 0.18, 0.02, 2.0, 0);
        tone(b, 0.03, 0.30, 150, 390, 0.16, 0.02, 2.0, 0);
        noise(b, 0.06, 0.24, 0.05, 2.4, rnd);
        sfx[PLACE_O] = pcm(b, 0.90f);

        b = buffer(1.25);
        double[] notes = {523.25, 659.25, 783.99, 1046.5};
        for (int i = 0; i < notes.length; i++) {
            double st = i * 0.10;
            tone(b, st, 0.70, notes[i], notes[i], 0.22, 0.004, 2.2, 0);
            tone(b, st, 0.60, notes[i] * 2, notes[i] * 2, 0.08, 0.006, 2.6, 0);
        }
        tone(b, 0.0, 1.20, 130.8, 130.8, 0.16, 0.02, 1.8, 1);
        for (int i = 0; i < 16; i++) {
            double st = 0.28 + i * 0.045;
            tone(b, st, 0.18, 2200 + i * 180, 2600 + i * 200, 0.035, 0.002, 3.0, 0);
        }
        sfx[WIN] = pcm(b, 1.00f);

        b = buffer(1.05);
        double[] down = {392.0, 311.1, 233.1};
        for (int i = 0; i < down.length; i++) {
            tone(b, i * 0.16, 0.55, down[i], down[i] * 0.985, 0.20, 0.01, 1.8, 1);
            tone(b, i * 0.16, 0.5, down[i] / 2, down[i] / 2, 0.12, 0.02, 1.8, 0);
        }
        noise(b, 0.32, 0.55, 0.035, 2.2, rnd);
        sfx[LOSE] = pcm(b, 0.90f);

        b = buffer(0.62);
        tone(b, 0.0, 0.30, 440, 440, 0.22, 0.01, 2.0, 0);
        tone(b, 0.16, 0.40, 554.37, 554.37, 0.20, 0.01, 2.0, 0);
        tone(b, 0.0, 0.6, 220, 220, 0.10, 0.02, 1.8, 0);
        sfx[DRAW] = pcm(b, 0.80f);

        b = buffer(0.16);
        tone(b, 0.0, 0.12, 420, 220, 0.22, 0.004, 2.4, 0);
        sfx[BACK] = pcm(b, 0.50f);

        b = buffer(0.10);
        tone(b, 0.0, 0.07, 1200, 1200, 0.20, 0.002, 3.2, 2);
        sfx[TOGGLE] = pcm(b, 0.45f);

        b = buffer(0.20);
        tone(b, 0.0, 0.16, 140, 110, 0.28, 0.004, 2.0, 2);
        sfx[ERROR] = pcm(b, 0.70f);

        b = buffer(0.55);
        noise(b, 0.0, 0.5, 0.10, 1.6, rnd);
        tone(b, 0.02, 0.4, 180, 900, 0.10, 0.15, 1.6, 0);
        sfx[WHOOSH] = pcm(b, 0.70f);

        b = buffer(0.85);
        tone(b, 0.0, 0.70, 880, 880, 0.16, 0.02, 2.2, 0);
        tone(b, 0.0, 0.70, 1320, 1320, 0.10, 0.03, 2.4, 0);
        tone(b, 0.0, 0.5, 440, 440, 0.10, 0.02, 2.0, 1);
        sfx[ROUND] = pcm(b, 0.85f);
    }

    private static float[] buffer(double seconds) {
        return new float[(int) (seconds * SR) + 1];
    }

    private static void tone(float[] buf, double start, double duration, double f0, double f1,
                            double amp, double attack, double decayPow, int wave) {
        int s = (int) (start * SR);
        int n = (int) (duration * SR);
        double phase = 0;
        for (int i = 0; i < n; i++) {
            int idx = s + i;
            if (idx < 0 || idx >= buf.length) break;
            double t = n <= 1 ? 0 : (double) i / (n - 1);
            double f = f0 + (f1 - f0) * t;
            phase += 2.0 * Math.PI * f / SR;
            double env = Math.min(1.0, i / Math.max(1.0, attack * SR));
            env *= Math.pow(1.0 - t, decayPow);
            double v;
            double ph = phase % (2 * Math.PI);
            switch (wave) {
                case 1:
                    v = (ph / Math.PI) - 1.0; // saw
                    break;
                case 2:
                    v = ph < Math.PI ? 1.0 : -1.0; // square
                    break;
                case 3:
                    v = 1.0 - 4.0 * Math.abs(ph / (2 * Math.PI) - 0.5);
                    break;
                default:
                    v = Math.sin(phase);
            }
            buf[idx] += (float) (v * env * amp);
        }
    }

    private static void noise(float[] buf, double start, double duration, double amp,
                              double decayPow, Random rnd) {
        int s = (int) (start * SR);
        int n = (int) (duration * SR);
        float lp = 0f;
        for (int i = 0; i < n; i++) {
            int idx = s + i;
            if (idx < 0 || idx >= buf.length) break;
            double t = n <= 1 ? 0 : (double) i / (n - 1);
            float white = (rnd.nextFloat() * 2f - 1f);
            lp += (white - lp) * 0.35f;
            double env = Math.pow(1.0 - t, decayPow) * Math.min(1.0, i / (0.01 * SR));
            buf[idx] += (float) (lp * env * amp);
        }
    }

    private static short[] pcm(float[] buf, float gain) {
        // Normalise each effect to near full scale so nothing plays at a whisper,
        // then saturate gently to add harmonics the phone speaker can reproduce.
        float peak = 0f;
        for (int i = 0; i < buf.length; i++) {
            float a = Math.abs(buf[i]);
            if (a > peak) peak = a;
        }
        float norm = peak > 0.0001f ? (0.94f * gain) / peak : 1f;
        short[] out = new short[buf.length];
        for (int i = 0; i < buf.length; i++) {
            float v = (float) Math.tanh(buf[i] * norm * 1.5f);
            if (v > 0.99f) v = 0.99f;
            if (v < -0.99f) v = -0.99f;
            out[i] = (short) (v * 32767f);
        }
        return out;
    }

    private static void padNote(float[] buf, double start, double duration, double freq, float amp) {
        int s = (int) (start * MUSIC_SR);
        int n = (int) (duration * MUSIC_SR);
        double phase = 0;
        for (int i = 0; i < n; i++) {
            int idx = s + i;
            if (idx < 0 || idx >= buf.length) break;
            double t = (double) i / n;
            double env = Math.sin(Math.PI * Math.min(1.0, t * 1.05)) * (0.65 + 0.35 * Math.sin(t * Math.PI * 2));
            double f = freq * (1.0 + 0.0012 * Math.sin(i * 0.00007));
            phase += 2.0 * Math.PI * f / MUSIC_SR;
            double v = Math.sin(phase) + 0.35 * Math.sin(phase * 2.0) + 0.12 * Math.sin(phase * 3.0);
            buf[idx] += (float) (v * env * amp);
        }
    }

    private static void pluck(float[] buf, double start, double freq, float amp) {
        int s = (int) (start * MUSIC_SR);
        int n = (int) (0.55 * MUSIC_SR);
        double phase = 0;
        for (int i = 0; i < n; i++) {
            int idx = s + i;
            if (idx < 0 || idx >= buf.length) break;
            double t = (double) i / n;
            double env = Math.pow(1.0 - t, 3.4) * Math.min(1.0, i / (0.005 * MUSIC_SR));
            phase += 2.0 * Math.PI * freq / MUSIC_SR;
            double v = Math.sin(phase) + 0.3 * Math.sin(phase * 3.0);
            buf[idx] += (float) (v * env * amp);
        }
    }

    private static short[] synthesizeMusic() {
        int sr = MUSIC_SR;
        double barSec = 4.0;
        int bars = 4;
        float[] buf = new float[(int) (barSec * bars * sr)];
        double[] roots = {110.0, 87.31, 130.81, 98.0};
        int[] thirds = {3, 4, 4, 4};
        double[] scale = {0, 2, 3, 5, 7, 8, 10};

        for (int bar = 0; bar < bars; bar++) {
            double t0 = bar * barSec;
            double root = roots[bar];
            // pad chord
            double[] degrees = {0, 7, 12, thirds[bar], 19};
            for (int d : new int[]{0, 1, 2, 3, 4}) {
                double semis = degrees[d];
                double f = root * Math.pow(2.0, semis / 12.0);
                padNote(buf, t0, barSec + 1.6, f, d < 3 ? 0.055f : 0.032f);
                padNote(buf, t0, barSec + 1.6, f * 1.004, d < 3 ? 0.035f : 0.02f);
            }
            padNote(buf, t0, barSec + 1.6, root * 0.5, 0.05f);
            // arpeggio
            for (int step = 0; step < 16; step++) {
                double st = t0 + step * (barSec / 16.0);
                int deg = (int) scale[(step * 3 + bar) % scale.length];
                double f = root * 2.0 * Math.pow(2.0, deg / 12.0);
                pluck(buf, st, f, step % 4 == 0 ? 0.075f : 0.045f);
            }
            // slow bass pulse on each beat
            for (int beat = 0; beat < 4; beat++) {
                toneMusicSine(buf, t0 + beat * 1.0, 0.9, root * 0.5, 0.09f);
            }
        }

        // gentle loop fades
        int fade = (int) (0.35 * sr);
        for (int i = 0; i < fade && i < buf.length; i++) {
            float f = (float) i / fade;
            buf[i] *= f;
            buf[buf.length - 1 - i] *= f;
        }
        float peak = 0f;
        for (int i = 0; i < buf.length; i++) {
            float a = Math.abs(buf[i]);
            if (a > peak) peak = a;
        }
        float norm = peak > 0.0001f ? 1f / peak : 1f;
        short[] out = new short[buf.length];
        for (int i = 0; i < buf.length; i++) {
            // Bus compression: lifts the pads and keeps the plucks from clipping.
            float v = (float) Math.tanh(buf[i] * norm * 1.45f) / 0.8951f;
            if (v > 0.99f) v = 0.99f;
            if (v < -0.99f) v = -0.99f;
            out[i] = (short) (v * 32000f);
        }
        return out;
    }

    private static void toneMusicSine(float[] buf, double start, double dur, double freq, float amp) {
        int s = (int) (start * MUSIC_SR);
        int n = (int) (dur * MUSIC_SR);
        double phase = 0;
        for (int i = 0; i < n; i++) {
            int idx = s + i;
            if (idx < 0 || idx >= buf.length) break;
            double t = (double) i / n;
            double env = Math.pow(1.0 - t, 2.2) * Math.min(1.0, i / (0.02 * MUSIC_SR));
            phase += 2.0 * Math.PI * freq / MUSIC_SR;
            buf[idx] += (float) (Math.sin(phase) * env * amp);
        }
    }
}
