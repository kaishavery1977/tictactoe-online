package com.neonfuture.tictactoe3d;

/**
 * Minimal column-major 4x4 matrix helpers for the OpenGL ES renderer.
 * Only touched from the GL thread (a single static scratch buffer is used).
 */
public final class Mat4 {

    private static final float[] TMP = new float[16];

    private Mat4() {
    }

    public static void identity(float[] m) {
        for (int i = 0; i < 16; i++) m[i] = 0f;
        m[0] = 1f;
        m[5] = 1f;
        m[10] = 1f;
        m[15] = 1f;
    }

    /** out = a * b. {@code out} may alias {@code a} or {@code b}. */
    public static void multiply(float[] out, float[] a, float[] b) {
        float[] t = TMP;
        for (int c = 0; c < 4; c++) {
            int o = c * 4;
            for (int r = 0; r < 4; r++) {
                t[o + r] = a[r] * b[o] + a[4 + r] * b[o + 1] + a[8 + r] * b[o + 2] + a[12 + r] * b[o + 3];
            }
        }
        System.arraycopy(t, 0, out, 0, 16);
    }

    public static void perspective(float[] m, float fovYRad, float aspect, float near, float far) {
        float f = (float) (1.0 / Math.tan(fovYRad * 0.5));
        for (int i = 0; i < 16; i++) m[i] = 0f;
        m[0] = f / aspect;
        m[5] = f;
        m[10] = (far + near) / (near - far);
        m[11] = -1f;
        m[14] = 2f * far * near / (near - far);
    }

    public static void lookAt(float[] m,
                              float ex, float ey, float ez,
                              float cx, float cy, float cz,
                              float ux, float uy, float uz) {
        float fx = cx - ex, fy = cy - ey, fz = cz - ez;
        float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (fl < 1e-5f) fl = 1f;
        fx /= fl; fy /= fl; fz /= fl;

        float sx = fy * uz - fz * uy;
        float sy = fz * ux - fx * uz;
        float sz = fx * uy - fy * ux;
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-5f) {
            sx = 1f; sy = 0f; sz = 0f;
            sl = 1f;
        }
        sx /= sl; sy /= sl; sz /= sl;

        float ux2 = sy * fz - sz * fy;
        float uy2 = sz * fx - sx * fz;
        float uz2 = sx * fy - sy * fx;

        m[0] = sx;  m[1] = ux2; m[2] = -fx; m[3] = 0f;
        m[4] = sy;  m[5] = uy2; m[6] = -fy; m[7] = 0f;
        m[8] = sz;  m[9] = uz2; m[10] = -fz; m[11] = 0f;
        m[12] = -(sx * ex + sy * ey + sz * ez);
        m[13] = -(ux2 * ex + uy2 * ey + uz2 * ez);
        m[14] = fx * ex + fy * ey + fz * ez;
        m[15] = 1f;
    }

    public static void setTranslation(float[] m, float x, float y, float z) {
        identity(m);
        m[12] = x;
        m[13] = y;
        m[14] = z;
    }

    public static void setScale(float[] m, float x, float y, float z) {
        identity(m);
        m[0] = x;
        m[5] = y;
        m[10] = z;
    }

    public static void setRotationX(float[] m, float degrees) {
        identity(m);
        double r = Math.toRadians(degrees);
        float c = (float) Math.cos(r), s = (float) Math.sin(r);
        m[5] = c; m[6] = s; m[9] = -s; m[10] = c;
    }

    public static void setRotationY(float[] m, float degrees) {
        identity(m);
        double r = Math.toRadians(degrees);
        float c = (float) Math.cos(r), s = (float) Math.sin(r);
        m[0] = c; m[2] = -s; m[8] = s; m[10] = c;
    }

    public static void setRotationZ(float[] m, float degrees) {
        identity(m);
        double r = Math.toRadians(degrees);
        float c = (float) Math.cos(r), s = (float) Math.sin(r);
        m[0] = c; m[1] = s; m[4] = -s; m[5] = c;
    }

    /** Convenience: TRS with Euler Y then X rotation. */
    public static void compose(float[] out, float tx, float ty, float tz, float rx, float ry, float rz, float scale) {
        float[] t = new float[16];
        float[] r = new float[16];
        float[] r2 = new float[16];
        float[] s = new float[16];
        setTranslation(t, tx, ty, tz);
        setRotationY(r, ry);
        setRotationX(r2, rx);
        multiply(r, r, r2);
        setRotationZ(r2, rz);
        multiply(r, r, r2);
        setScale(s, scale, scale, scale);
        multiply(out, t, r);
        multiply(out, out, s);
    }

    public static void transformPoint(float[] m, float x, float y, float z, float[] out) {
        out[0] = m[0] * x + m[4] * y + m[8] * z + m[12];
        out[1] = m[1] * x + m[5] * y + m[9] * z + m[13];
        out[2] = m[2] * x + m[6] * y + m[10] * z + m[14];
        out[3] = m[3] * x + m[7] * y + m[11] * z + m[15];
    }
}
