package com.neonfuture.tictactoe3d;

import android.opengl.GLES30;
import android.util.Log;

/** Small OpenGL ES 3.0 helper set: shader compilation and buffer objects. */
public final class GlUtil {

    private static final String TAG = "NeonGl";

    private GlUtil() {
    }

    public static int compile(int type, String source, String label) {
        int shader = GLES30.glCreateShader(type);
        if (shader == 0) {
            throw new RuntimeException("glCreateShader failed for " + label);
        }
        GLES30.glShaderSource(shader, source);
        GLES30.glCompileShader(shader);
        int[] ok = new int[1];
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES30.glGetShaderInfoLog(shader);
            GLES30.glDeleteShader(shader);
            Log.e(TAG, "Shader compile failed (" + label + "): " + log);
            throw new RuntimeException("Shader compile failed: " + label + "\n" + log);
        }
        return shader;
    }

    public static int program(String vertexSrc, String fragmentSrc, String label) {
        int vs = compile(GLES30.GL_VERTEX_SHADER, vertexSrc, label + ".vert");
        int fs = compile(GLES30.GL_FRAGMENT_SHADER, fragmentSrc, label + ".frag");
        int p = GLES30.glCreateProgram();
        GLES30.glAttachShader(p, vs);
        GLES30.glAttachShader(p, fs);
        GLES30.glLinkProgram(p);
        int[] ok = new int[1];
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0);
        GLES30.glDeleteShader(vs);
        GLES30.glDeleteShader(fs);
        if (ok[0] == 0) {
            String log = GLES30.glGetProgramInfoLog(p);
            GLES30.glDeleteProgram(p);
            Log.e(TAG, "Program link failed (" + label + "): " + log);
            throw new RuntimeException("Program link failed: " + label + "\n" + log);
        }
        return p;
    }

    public static int uniform(int program, String name) {
        return GLES30.glGetUniformLocation(program, name);
    }

    /** Uploads interleaved vertex data (pos.xyz, normal.xyz) into a VAO/VBO pair. */
    public static int[] uploadMesh(float[] data, int vertexCount) {
        int[] ids = new int[2];
        GLES30.glGenVertexArrays(1, ids, 0);
        int vbo = 0;
        int[] vb = new int[1];
        GLES30.glGenBuffers(1, vb, 0);
        vbo = vb[0];
        GLES30.glBindVertexArray(ids[0]);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo);
        java.nio.FloatBuffer fb = java.nio.ByteBuffer
                .allocateDirect(data.length * 4)
                .order(java.nio.ByteOrder.nativeOrder())
                .asFloatBuffer();
        fb.put(data, 0, vertexCount * 6);
        fb.position(0);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertexCount * 6 * 4, fb, GLES30.GL_STATIC_DRAW);

        int stride = 6 * 4;
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4);
        GLES30.glBindVertexArray(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);

        ids[1] = vbo;
        return ids;
    }

    /** Uploads interleaved vertex data (pos.xyz, uv.xy) into a VAO/VBO pair. */
    public static int[] uploadUV(float[] data, int vertexCount) {
        int[] ids = new int[2];
        GLES30.glGenVertexArrays(1, ids, 0);
        int vbo = 0;
        int[] vb = new int[1];
        GLES30.glGenBuffers(1, vb, 0);
        vbo = vb[0];
        GLES30.glBindVertexArray(ids[0]);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo);
        java.nio.FloatBuffer fb = java.nio.ByteBuffer
                .allocateDirect(data.length * 4)
                .order(java.nio.ByteOrder.nativeOrder())
                .asFloatBuffer();
        fb.put(data, 0, vertexCount * 5);
        fb.position(0);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertexCount * 5 * 4, fb, GLES30.GL_STATIC_DRAW);

        int stride = 5 * 4;
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, stride, 3 * 4);
        GLES30.glBindVertexArray(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);

        ids[1] = vbo;
        return ids;
    }

    public static void checkError(String where) {
        int e = GLES30.glGetError();
        if (e != GLES30.GL_NO_ERROR) {
            Log.w(TAG, "GL error " + Integer.toHexString(e) + " at " + where);
        }
    }
}
