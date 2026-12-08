package com.neonfuture.tictactoe3d;

import android.opengl.GLES30;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/** Additive glow point-sprite particles (bursts, ambient dust, energy trails). */
public final class ParticleSystem {

    public static final int CAPACITY = 1100;

    private final float[] px = new float[CAPACITY];
    private final float[] py = new float[CAPACITY];
    private final float[] pz = new float[CAPACITY];
    private final float[] vx = new float[CAPACITY];
    private final float[] vy = new float[CAPACITY];
    private final float[] vz = new float[CAPACITY];
    private final float[] size = new float[CAPACITY];
    private final float[] size0 = new float[CAPACITY];
    private final float[] r = new float[CAPACITY];
    private final float[] g = new float[CAPACITY];
    private final float[] b = new float[CAPACITY];
    private final float[] life = new float[CAPACITY];
    private final float[] maxLife = new float[CAPACITY];
    private final float[] grav = new float[CAPACITY];
    private final float[] drag = new float[CAPACITY];

    private int count;

    private final FloatBuffer buffer;
    private final float[] staging = new float[CAPACITY * 8];
    private int vao;
    private int vbo;
    private int program;
    private int uMVP;
    private int uPix;
    private int ready;

    public ParticleSystem() {
        buffer = ByteBuffer.allocateDirect(staging.length * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
    }

    public void init(int program) {
        this.program = program;
        uMVP = GlUtil.uniform(program, "uMVP");
        uPix = GlUtil.uniform(program, "uPixelScale");
        int[] ids = new int[2];
        GLES30.glGenVertexArrays(1, ids, 0);
        vao = ids[0];
        int[] vb = new int[1];
        GLES30.glGenBuffers(1, vb, 0);
        vbo = vb[0];
        GLES30.glBindVertexArray(vao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, staging.length * 4, null, GLES30.GL_DYNAMIC_DRAW);
        int stride = 8 * 4;
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, stride, 3 * 4);
        GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, stride, 4 * 4);
        GLES30.glBindVertexArray(0);
        ready = 1;
    }

    public void clear() {
        count = 0;
    }

    public void spawn(float x, float y, float z, float dx, float dy, float dz,
                      float cr, float cg, float cb, float sz, float lifetime, float gravity, float dragFactor) {
        if (count >= CAPACITY) return;
        int i = count++;
        px[i] = x; py[i] = y; pz[i] = z;
        vx[i] = dx; vy[i] = dy; vz[i] = dz;
        r[i] = cr; g[i] = cg; b[i] = cb;
        size0[i] = sz; size[i] = sz;
        life[i] = lifetime; maxLife[i] = lifetime;
        grav[i] = gravity; drag[i] = dragFactor;
    }

    public void burst(float x, float y, float z, float cr, float cg, float cb,
                      int n, float speed, float spreadY, float sz, float lifetime) {
        float seed = (x + y * 7.3f + z * 3.1f) * 13.7f;
        for (int i = 0; i < n; i++) {
            float a = i * 2.399963f;
            float rr = 0.35f + ((i * 37) % 100) / 100f;
            float sa = (float) Math.sin(a + seed) * rr;
            float ca = (float) Math.cos(a + seed) * rr;
            float s = speed * (0.55f + ((i * 53) % 100) / 140f);
            spawn(x + ca * 0.05f, y + ((i % 5) - 2) * 0.012f, z + sa * 0.05f,
                    ca * s, spreadY * (0.35f + ((i * 29) % 100) / 90f), sa * s,
                    cr, cg, cb, sz * (0.6f + ((i * 17) % 100) / 120f), lifetime, -1.3f, 0.965f);
        }
    }

    public void sparkleRing(float x, float y, float z, float cr, float cg, float cb,
                            int n, float radius, float sz, float lifetime) {
        for (int i = 0; i < n; i++) {
            float a = (float) (Math.PI * 2 * i / n);
            float ca = (float) Math.cos(a);
            float sa = (float) Math.sin(a);
            spawn(x + ca * radius, y, z + sa * radius,
                    ca * 0.9f, 0.55f, sa * 0.9f, cr, cg, cb, sz, lifetime, -0.4f, 0.94f);
        }
    }

    public void update(float dt) {
        if (dt > 0.08f) dt = 0.08f;
        for (int i = count - 1; i >= 0; i--) {
            life[i] -= dt;
            if (life[i] <= 0f) {
                int last = --count;
                if (i != last) {
                    px[i] = px[last]; py[i] = py[last]; pz[i] = pz[last];
                    vx[i] = vx[last]; vy[i] = vy[last]; vz[i] = vz[last];
                    size[i] = size[last]; size0[i] = size0[last];
                    r[i] = r[last]; g[i] = g[last]; b[i] = b[last];
                    life[i] = life[last]; maxLife[i] = maxLife[last];
                    grav[i] = grav[last]; drag[i] = drag[last];
                }
                continue;
            }
            vx[i] *= drag[i];
            vy[i] = vy[i] * drag[i] + grav[i] * dt;
            vz[i] *= drag[i];
            px[i] += vx[i] * dt;
            py[i] += vy[i] * dt;
            pz[i] += vz[i] * dt;
            float t = life[i] / maxLife[i];
            size[i] = size0[i] * (0.35f + 0.65f * t);
        }
    }

    public void draw(float[] mvp, float pixelScale) {
        if (ready == 0 || count == 0) return;
        int o = 0;
        for (int i = 0; i < count; i++) {
            float t = life[i] / maxLife[i];
            float alpha = t * t * 0.9f;
            staging[o++] = px[i];
            staging[o++] = py[i];
            staging[o++] = pz[i];
            staging[o++] = size[i];
            staging[o++] = r[i];
            staging[o++] = g[i];
            staging[o++] = b[i];
            staging[o++] = alpha;
        }
        buffer.clear();
        buffer.put(staging, 0, o);
        buffer.position(0);

        GLES30.glUseProgram(program);
        GLES30.glUniformMatrix4fv(uMVP, 1, false, mvp, 0);
        GLES30.glUniform1f(uPix, pixelScale);
        GLES30.glBindVertexArray(vao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo);
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, o * 4, buffer);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
        GLES30.glDepthMask(false);
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, count);
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);
        GLES30.glBindVertexArray(0);
    }

    public int count() {
        return count;
    }
}
