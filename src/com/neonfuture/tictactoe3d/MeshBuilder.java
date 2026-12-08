package com.neonfuture.tictactoe3d;

/** Procedural mesh generation: rounded boxes, tori, planes and beams. */
public final class MeshBuilder {

    private MeshBuilder() {
    }

    private static final class FB {
        float[] a = new float[6 * 2048];
        int n;

        void vert(float x, float y, float z, float nx, float ny, float nz) {
            if (n + 6 > a.length) {
                float[] b = new float[a.length * 2];
                System.arraycopy(a, 0, b, 0, n);
                a = b;
            }
            a[n++] = x; a[n++] = y; a[n++] = z;
            a[n++] = nx; a[n++] = ny; a[n++] = nz;
        }

        void tri(float x0, float y0, float z0, float x1, float y1, float z1,
                 float x2, float y2, float z2, float nx, float ny, float nz) {
            vert(x0, y0, z0, nx, ny, nz);
            vert(x1, y1, z1, nx, ny, nz);
            vert(x2, y2, z2, nx, ny, nz);
        }

        void quad(float x0, float y0, float z0, float x1, float y1, float z1,
                  float x2, float y2, float z2, float x3, float y3, float z3,
                  float nx, float ny, float nz) {
            tri(x0, y0, z0, x1, y1, z1, x2, y2, z2, nx, ny, nz);
            tri(x0, y0, z0, x2, y2, z2, x3, y3, z3, nx, ny, nz);
        }

        void triN(float x0, float y0, float z0, float n0x, float n0y, float n0z,
                  float x1, float y1, float z1, float n1x, float n1y, float n1z,
                  float x2, float y2, float z2, float n2x, float n2y, float n2z) {
            vert(x0, y0, z0, n0x, n0y, n0z);
            vert(x1, y1, z1, n1x, n1y, n1z);
            vert(x2, y2, z2, n2x, n2y, n2z);
        }

        float[] array() {
            float[] r = new float[n];
            System.arraycopy(a, 0, r, 0, n);
            return r;
        }

        int verts() {
            return n / 6;
        }
    }

    private static int outline(float hw, float hd, float r, int seg,
                               float[] px, float[] pz, float[] nx, float[] nz) {
        float[][] centers = {
                {hw - r, hd - r}, {-hw + r, hd - r}, {-hw + r, -hd + r}, {hw - r, -hd + r}
        };
        int idx = 0;
        for (int c = 0; c < 4; c++) {
            float cx = centers[c][0];
            float cz = centers[c][1];
            double a0 = Math.toRadians(90.0 * c);
            for (int i = 0; i <= seg; i++) {
                double a = a0 + Math.toRadians(90.0) * i / seg;
                float ca = (float) Math.cos(a);
                float sa = (float) Math.sin(a);
                px[idx] = cx + ca * r;
                pz[idx] = cz + sa * r;
                nx[idx] = ca;
                nz[idx] = sa;
                idx++;
            }
        }
        return idx;
    }

    /**
     * Rounded, bevelled slab centred on the origin in XZ, sitting on y=0.
     */
    public static float[] roundedBox(float w, float h, float d, float radius, float bevel, int seg) {
        float hw = w * 0.5f;
        float hd = d * 0.5f;
        float r = Math.min(Math.min(radius, hw), hd);
        float bw = Math.max(hw - bevel, 0.002f);
        float bd = Math.max(hd - bevel, 0.002f);
        float br = Math.max(r - bevel, 0.002f);

        int n = 4 * (seg + 1);
        float[] ax = new float[n], az = new float[n], anx = new float[n], anz = new float[n];
        float[] bx = new float[n], bz = new float[n], bnx = new float[n], bnz = new float[n];
        float[] cx2 = new float[n], cz2 = new float[n], cnx = new float[n], cnz = new float[n];
        int cnt = outline(hw, hd, r, seg, ax, az, anx, anz);
        outline(bw, bd, r, seg, bx, bz, bnx, bnz);
        outline(bw, bd, br, seg, cx2, cz2, cnx, cnz);

        FB fb = new FB();
        float yWall = Math.max(h - bevel, 0.002f);

        // top cap
        for (int i = 0; i < cnt; i++) {
            int j = (i + 1) % cnt;
            fb.tri(0f, h, 0f, cx2[i], h, cz2[i], cx2[j], h, cz2[j], 0f, 1f, 0f);
        }
        // chamfer
        for (int i = 0; i < cnt; i++) {
            int j = (i + 1) % cnt;
            float nx = (cnx[i] + cnx[j]) * 0.5f;
            float nz = (cnz[i] + cnz[j]) * 0.5f;
            float nl = (float) Math.sqrt(nx * nx + 1.6f + nz * nz);
            fb.quad(bx[i], yWall, bz[i], bx[j], yWall, bz[j], cx2[j], h, cz2[j], cx2[i], h, cz2[i],
                    nx / nl, 1.26f / nl, nz / nl);
        }
        // side wall
        for (int i = 0; i < cnt; i++) {
            int j = (i + 1) % cnt;
            float nx = (anx[i] + anx[j]) * 0.5f;
            float nz = (anz[i] + anz[j]) * 0.5f;
            float nl = (float) Math.max(1e-4, Math.sqrt(nx * nx + nz * nz));
            fb.quad(ax[i], 0f, az[i], ax[j], 0f, az[j], bx[j], yWall, bz[j], bx[i], yWall, bz[i],
                    nx / nl, 0f, nz / nl);
        }
        // bottom cap
        for (int i = 0; i < cnt; i++) {
            int j = (i + 1) % cnt;
            fb.tri(0f, 0f, 0f, ax[j], 0f, az[j], ax[i], 0f, az[i], 0f, -1f, 0f);
        }
        return fb.array();
    }

    /** Hollow metallic ring used for the O symbol (axis along Y). */
    public static float[] torus(float majorR, float minorR, int segU, int segV) {
        FB fb = new FB();
        float[] p = new float[4];
        for (int i = 0; i < segU; i++) {
            double u0 = Math.PI * 2 * i / segU;
            double u1 = Math.PI * 2 * (i + 1) / segU;
            for (int j = 0; j < segV; j++) {
                double v0 = Math.PI * 2 * j / segV;
                double v1 = Math.PI * 2 * (j + 1) / segV;

                float x00 = (float) ((majorR + minorR * Math.cos(v0)) * Math.cos(u0));
                float z00 = (float) ((majorR + minorR * Math.cos(v0)) * Math.sin(u0));
                float y00 = (float) (minorR * Math.sin(v0));
                float x01 = (float) ((majorR + minorR * Math.cos(v1)) * Math.cos(u0));
                float z01 = (float) ((majorR + minorR * Math.cos(v1)) * Math.sin(u0));
                float y01 = (float) (minorR * Math.sin(v1));
                float x10 = (float) ((majorR + minorR * Math.cos(v0)) * Math.cos(u1));
                float z10 = (float) ((majorR + minorR * Math.cos(v0)) * Math.sin(u1));
                float y10 = (float) (minorR * Math.sin(v0));
                float x11 = (float) ((majorR + minorR * Math.cos(v1)) * Math.cos(u1));
                float z11 = (float) ((majorR + minorR * Math.cos(v1)) * Math.sin(u1));
                float y11 = (float) (minorR * Math.sin(v1));

                float nx00 = (float) (Math.cos(v0) * Math.cos(u0));
                float ny00 = (float) Math.sin(v0);
                float nz00 = (float) (Math.cos(v0) * Math.sin(u0));
                float nx01 = (float) (Math.cos(v1) * Math.cos(u0));
                float ny01 = (float) Math.sin(v1);
                float nz01 = (float) (Math.cos(v1) * Math.sin(u0));
                float nx10 = (float) (Math.cos(v0) * Math.cos(u1));
                float ny10 = (float) Math.sin(v0);
                float nz10 = (float) (Math.cos(v0) * Math.sin(u1));
                float nx11 = (float) (Math.cos(v1) * Math.cos(u1));
                float ny11 = (float) Math.sin(v1);
                float nz11 = (float) (Math.cos(v1) * Math.sin(u1));

                fb.triN(x00, y00, z00, nx00, ny00, nz00,
                        x01, y01, z01, nx01, ny01, nz01,
                        x11, y11, z11, nx11, ny11, nz11);
                fb.triN(x00, y00, z00, nx00, ny00, nz00,
                        x11, y11, z11, nx11, ny11, nz11,
                        x10, y10, z10, nx10, ny10, nz10);
                p[0] = 0f;
            }
        }
        return fb.array();
    }

    /** Thin horizontal plane centred on the origin (normal +Y). */
    public static float[] plane(float w, float d) {
        FB fb = new FB();
        float hw = w * 0.5f;
        float hd = d * 0.5f;
        fb.quad(-hw, 0f, -hd, hw, 0f, -hd, hw, 0f, hd, -hw, 0f, hd, 0f, 1f, 0f);
        return fb.array();
    }

    /** Cylinder rod used for beams and the X symbol bars (axis along X). */
    public static float[] rod(float length, float radius, int seg) {
        FB fb = new FB();
        float hl = length * 0.5f;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg;
            double a1 = Math.PI * 2 * (i + 1) / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            fb.quad(-hl, radius * s0, radius * c0, -hl, radius * s1, radius * c1,
                    hl, radius * s1, radius * c1, hl, radius * s0, radius * c0,
                    (c0 + c1) * 0.5f, 0f, (s0 + s1) * 0.5f);
        }
        // caps
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg;
            double a1 = Math.PI * 2 * (i + 1) / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            fb.tri(hl, 0f, 0f, hl, radius * s1, radius * c1, hl, radius * s0, radius * c0, 1f, 0f, 0f);
            fb.tri(-hl, 0f, 0f, -hl, radius * s0, radius * c0, -hl, radius * s1, radius * c1, -1f, 0f, 0f);
        }
        return fb.array();
    }

    /** Unit photo quad in XZ (y=0), 2 triangles, position + UV interleaved (5 floats/vertex). */
    public static float[] photoQuad() {
        float hw = 0.5f;
        float hd = 0.5f;
        return new float[]{
            // x, y, z, u, v — top of photo points north (-Z), left points west (-X)
            -hw, 0f, -hd, 0f, 0f,
            hw, 0f, -hd, 1f, 0f,
            hw, 0f, hd, 1f, 1f,
            -hw, 0f, -hd, 0f, 0f,
            hw, 0f, hd, 1f, 1f,
            -hw, 0f, hd, 0f, 1f,
        };
    }

    public static int vertexCount(float[] data) {
        return data.length / 6;
    }

    public static int uvVertexCount(float[] data) {
        return data.length / 5;
    }
}
