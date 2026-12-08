package com.neonfuture.tictactoe3d;

import android.opengl.GLES30;

/** A static triangle mesh (position + normal) living in a VAO. */
public final class Mesh {

    public final int vao;
    public final int vbo;
    public final int vertexCount;

    private Mesh(int vao, int vbo, int count) {
        this.vao = vao;
        this.vbo = vbo;
        this.vertexCount = count;
    }

    public static Mesh of(float[] data, int vertexCount) {
        int[] ids = GlUtil.uploadMesh(data, vertexCount);
        return new Mesh(ids[0], ids[1], vertexCount);
    }

    public static Mesh ofUV(float[] data, int vertexCount) {
        int[] ids = GlUtil.uploadUV(data, vertexCount);
        return new Mesh(ids[0], ids[1], vertexCount);
    }

    public void draw() {
        GLES30.glBindVertexArray(vao);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount);
        GLES30.glBindVertexArray(0);
    }

    public void release() {
        GLES30.glDeleteVertexArrays(1, new int[]{vao}, 0);
        GLES30.glDeleteBuffers(1, new int[]{vbo}, 0);
    }
}
