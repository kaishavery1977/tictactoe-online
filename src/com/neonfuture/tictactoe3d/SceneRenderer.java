package com.neonfuture.tictactoe3d;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.os.SystemClock;
import android.util.Log;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Renders the whole holographic scene: nebula background, glass board,
 * photo player discs (Rocket=X, Cat=O by default), particles and the winning laser.
 */
public final class SceneRenderer implements GLSurfaceView.Renderer {

    private static final String TAG = "NeonGl";

    private final Game game;
    private final Context appContext;

    // ------------------------------------------------------------- programs
    private int bgProgram;
    private int surfaceProgram;
    private int particleProgram;
    private int texProgram;
    private int bgVao;

    // Bloom programs
    private int bloomExtractProgram;
    private int bloomBlurHProgram;
    private int bloomBlurVProgram;
    private int bloomCompositeProgram;
    private int bloomVao;

    private int sMVP;
    private int sModel;
    private int sCam;
    private int sColor;
    private int sRim;
    private int sLight;
    private int sEmissive;
    private int sAlpha;
    private int sRimPower;
    private int sSpec;
    private int sTime;

    private int bTime;
    private int bA;
    private int bB;
    private int bBg;
    private int bAspect;
    private int bIntensity;

    private int tMVP;
    private int tTex;
    private int tColor;
    private int tAlpha;
    private int tEmissive;

    // Bloom uniforms
    private int beThreshold;
    private int bhTex, bhTexelSize;
    private int bvTex, bvTexelSize;
    private int bcSceneTex, bcBloomTex, bcIntensity, bcExposure;

    // ------------------------------------------------------------- geometry
    private Mesh tileMesh;
    private Mesh plateMesh;
    private Mesh rodMesh;
    private Mesh ringMesh;
    private Mesh planeMesh;
    private Mesh thinRingMesh;
    private Mesh photoQuad;
    private int[] texIcons = new int[6];
    private boolean texReady;

    // Bloom FBO
    private int sceneFbo;
    private int sceneColorTex;
    private int sceneDepthTex;
    private int bloomFbo1;
    private int bloomTex1;
    private int bloomFbo2;
    private int bloomTex2;
    private boolean bloomReady;
    private int sceneDepthRbo;
    private int bloomSourceTex;
    private int bloomAddProgram;
    private int baTex, baIntensity;
    private boolean bloomUsable = true;
    private boolean bloomTested;
    private int bloomDownsample = 2; // 1/2 resolution for bloom

    private final ParticleSystem particles = new ParticleSystem();

    private final float[] proj = new float[16];
    private final float[] view = new float[16];
    private final float[] viewProj = new float[16];
    private final float[] model = new float[16];
    private final float[] mvp = new float[16];
    private final float[] tmpA = new float[16];
    private final float[] tmpB = new float[16];
    private final float[] beamModel = new float[16];
    private final float[] pt = new float[4];

    private int width = 1;
    private int height = 1;
    private long startMs;
    private long lastFrameMs;
    private float timeSec;

    private float camDist = 1.45f;
    private float camPitch = 48f;
    private float camYaw = 0f;
    private float camLookY = 1.6f;
    private float shake = 0f;

    /** Projected cell centres in pixels, [x0,y0,x1,y1,...]. */
    public final float[] cellPx = new float[18];
    public volatile float boardTopPx;
    public volatile float boardBottomPx;
    public volatile boolean ready;

    private long lastPlacedAt = -1;
    private int lastDustSlot = -1;
    private long lastWinAt = -1;
    private int lastWinner = 0;
    private boolean sceneInit;

    public SceneRenderer(Game game, Context context) {
        this.game = game;
        this.appContext = context.getApplicationContext();
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        startMs = SystemClock.uptimeMillis();
        lastFrameMs = startMs;

        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthFunc(GLES30.GL_LEQUAL);
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        GLES30.glClearColor(0.012f, 0.018f, 0.043f, 1f);

        bgProgram = GlUtil.program(BG_VERT, BG_FRAG, "bg");
        surfaceProgram = GlUtil.program(SURFACE_VERT, SURFACE_FRAG, "surface");
        particleProgram = GlUtil.program(PARTICLE_VERT, PARTICLE_FRAG, "particle");
        texProgram = GlUtil.program(TEX_VERT, TEX_FRAG, "tex");

        int[] vaos = new int[1];
        GLES30.glGenVertexArrays(1, vaos, 0);
        bgVao = vaos[0];

        float[] tile = MeshBuilder.roundedBox(0.99f, 0.16f, 0.99f, 0.17f, 0.04f, 4);
        tileMesh = Mesh.of(tile, MeshBuilder.vertexCount(tile));
        float[] plate = MeshBuilder.roundedBox(3.62f, 0.12f, 3.62f, 0.34f, 0.05f, 6);
        plateMesh = Mesh.of(plate, MeshBuilder.vertexCount(plate));
        float[] rod = MeshBuilder.rod(1f, 0.085f, 14);
        rodMesh = Mesh.of(rod, MeshBuilder.vertexCount(rod));
        float[] ring = MeshBuilder.torus(0.26f, 0.072f, 44, 12);
        ringMesh = Mesh.of(ring, MeshBuilder.vertexCount(ring));
        // Slightly inside the plate so the under-glow never spills past its rim.
        float[] plane = MeshBuilder.plane(3.3f, 3.3f);
        planeMesh = Mesh.of(plane, MeshBuilder.vertexCount(plane));
        // Radius kept under the plate half-width (1.81) so the ring stays on the board.
        float[] thin = MeshBuilder.torus(1.66f, 0.011f, 96, 6);
        thinRingMesh = Mesh.of(thin, MeshBuilder.vertexCount(thin));
        float[] pq = MeshBuilder.photoQuad();
        photoQuad = Mesh.ofUV(pq, MeshBuilder.uvVertexCount(pq));
        int[] res = {R.drawable.icon_rocket, R.drawable.icon_cat, R.drawable.icon_star,
                R.drawable.icon_robot, R.drawable.icon_neon_x, R.drawable.icon_neon_o};
        for (int i = 0; i < res.length; i++) texIcons[i] = loadTexture(res[i]);
        texReady = texIcons[0] != 0 && photoQuad != null;
        Log.i(TAG, "photo discs texReady=" + texReady + " tex0=" + texIcons[0] + " tex1=" + texIcons[1]);

        particles.init(particleProgram);

        // --- Bloom setup ---
        setupBloom();
        initBloomShaders();

        sMVP = GlUtil.uniform(surfaceProgram, "uMVP");
        sModel = GlUtil.uniform(surfaceProgram, "uModel");
        sCam = GlUtil.uniform(surfaceProgram, "uCam");
        sColor = GlUtil.uniform(surfaceProgram, "uColor");
        sRim = GlUtil.uniform(surfaceProgram, "uRim");
        sLight = GlUtil.uniform(surfaceProgram, "uLight");
        sEmissive = GlUtil.uniform(surfaceProgram, "uEmissive");
        sAlpha = GlUtil.uniform(surfaceProgram, "uAlpha");
        sRimPower = GlUtil.uniform(surfaceProgram, "uRimPower");
        sSpec = GlUtil.uniform(surfaceProgram, "uSpec");
        sTime = GlUtil.uniform(surfaceProgram, "uTime");

        tMVP = GlUtil.uniform(texProgram, "uMVP");
        tTex = GlUtil.uniform(texProgram, "uTex");
        tColor = GlUtil.uniform(texProgram, "uColor");
        tAlpha = GlUtil.uniform(texProgram, "uAlpha");
        tEmissive = GlUtil.uniform(texProgram, "uEmissive");

        bTime = GlUtil.uniform(bgProgram, "uTime");
        bA = GlUtil.uniform(bgProgram, "uA");
        bB = GlUtil.uniform(bgProgram, "uB");
        bBg = GlUtil.uniform(bgProgram, "uBg");
        bAspect = GlUtil.uniform(bgProgram, "uAspect");
        bIntensity = GlUtil.uniform(bgProgram, "uIntensity");

        sceneInit = true;
        ready = true;
    }

    // ------------------------------------------------------------ bloom setup
    private void setupBloom() {
        // Scene FBO (full resolution)
        int[] fbos = new int[1];
        GLES30.glGenFramebuffers(1, fbos, 0);
        sceneFbo = fbos[0];

        int[] texs = new int[1];
        GLES30.glGenTextures(1, texs, 0);
        sceneColorTex = texs[0];
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, width, height, 0,
                GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);

        // Depth as a RENDERBUFFER: a depth *texture* attachment reported a complete
        // FBO on this Adreno GPU but silently failed every depth-tested draw, which
        // is exactly what made the board disappear inside the offscreen pass.
        int[] rbos = new int[1];
        GLES30.glGenRenderbuffers(1, rbos, 0);
        sceneDepthRbo = rbos[0];
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, sceneDepthRbo);
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, width, height);

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D, sceneColorTex, 0);
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
                GLES30.GL_RENDERBUFFER, sceneDepthRbo);
        int status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);

        // Bloom FBOs (downsampled)
        int bw = width / bloomDownsample;
        int bh = height / bloomDownsample;

        GLES30.glGenFramebuffers(1, fbos, 0);
        bloomFbo1 = fbos[0];
        GLES30.glGenTextures(1, texs, 0);
        bloomTex1 = texs[0];
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTex1);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, bw, bh, 0,
                GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo1);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D, bloomTex1, 0);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);

        GLES30.glGenFramebuffers(1, fbos, 0);
        bloomFbo2 = fbos[0];
        GLES30.glGenTextures(1, texs, 0);
        bloomTex2 = texs[0];
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTex2);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, bw, bh, 0,
                GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo2);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D, bloomTex2, 0);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);

        // Fullscreen quad VAO for bloom passes
        float[] quad = new float[]{
                -1f, -1f, 0f, 1f,
                3f, -1f, 2f, 1f,
                -1f, 3f, 0f, 2f
        };
        int[] vaos = new int[1];
        GLES30.glGenVertexArrays(1, vaos, 0);
        bloomVao = vaos[0];
        GLES30.glBindVertexArray(bloomVao);
        int[] vbo = new int[1];
        GLES30.glGenBuffers(1, vbo, 0);
        java.nio.FloatBuffer fb = java.nio.ByteBuffer.allocateDirect(quad.length * 4)
                .order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(quad); fb.position(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0]);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quad.length * 4, fb, GLES30.GL_STATIC_DRAW);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8);
        GLES30.glBindVertexArray(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);

        // The finished window frame is copied into this texture, so bloom never
        // needs a depth buffer of its own.
        GLES30.glGenTextures(1, texs, 0);
        bloomSourceTex = texs[0];
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomSourceTex);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, width, height, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);

        bloomReady = (status == GLES30.GL_FRAMEBUFFER_COMPLETE);
        bloomUsable = bloomReady;
        bloomTested = false;
        Log.i(TAG, "bloomReady=" + bloomReady + " sceneFbo=" + sceneFbo + " bloomFbo1=" + bloomFbo1);
    }

    private void initBloomShaders() {
        bloomExtractProgram = GlUtil.program(BLOOM_EXTRACT_VERT, BLOOM_EXTRACT_FRAG, "bloomExtract");
        bloomBlurHProgram = GlUtil.program(BLOOM_BLUR_VERT, BLOOM_BLUR_H_FRAG, "bloomBlurH");
        bloomBlurVProgram = GlUtil.program(BLOOM_BLUR_VERT, BLOOM_BLUR_V_FRAG, "bloomBlurV");
        bloomCompositeProgram = GlUtil.program(BLOOM_COMPOSITE_VERT, BLOOM_COMPOSITE_FRAG, "bloomComposite");
        bloomAddProgram = GlUtil.program(BLOOM_QUAD_VERT, BLOOM_ADD_FRAG, "bloomAdd");
        baTex = GlUtil.uniform(bloomAddProgram, "uBloomTex");
        baIntensity = GlUtil.uniform(bloomAddProgram, "uIntensity");

        beThreshold = GlUtil.uniform(bloomExtractProgram, "uThreshold");
        bhTex = GlUtil.uniform(bloomBlurHProgram, "uTex");
        bhTexelSize = GlUtil.uniform(bloomBlurHProgram, "uTexelSize");
        bvTex = GlUtil.uniform(bloomBlurVProgram, "uTex");
        bvTexelSize = GlUtil.uniform(bloomBlurVProgram, "uTexelSize");
        bcSceneTex = GlUtil.uniform(bloomCompositeProgram, "uSceneTex");
        bcBloomTex = GlUtil.uniform(bloomCompositeProgram, "uBloomTex");
        bcIntensity = GlUtil.uniform(bloomCompositeProgram, "uIntensity");
        bcExposure = GlUtil.uniform(bloomCompositeProgram, "uExposure");
    }

    private void resizeBloom(int w, int h) {
        width = Math.max(1, w);
        height = Math.max(1, h);

        // Recreate scene FBO
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, width, height, 0,
                GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null);
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, sceneDepthRbo);
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, width, height);

        // Recreate bloom FBOs
        int bw = width / bloomDownsample;
        int bh = height / bloomDownsample;
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTex1);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, bw, bh, 0,
                GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTex2);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, bw, bh, 0,
                GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null);

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomSourceTex);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, width, height, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        resizeBloom(w, h);
        width = Math.max(1, w);
        height = Math.max(1, h);
        GLES30.glViewport(0, 0, width, height);
        float aspect = (float) width / (float) height;
        Mat4.perspective(proj, (float) Math.toRadians(42.0), aspect, 0.1f, 80f);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = SystemClock.uptimeMillis();
        float dt = (now - lastFrameMs) / 1000f;
        lastFrameMs = now;
        if (dt > 0.1f) dt = 0.1f;
        if (dt < 0f) dt = 0f;
        timeSec += dt;

        if (!sceneInit) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
            return;
        }

        Theme th = Theme.getCurrent();
        int gfx = game.cfg.gfxQuality();
        int anim = game.cfg.animQuality();

        boolean boardVisible = game.screen == Game.Screen.GAME || game.screen == Game.Screen.MENU;
        updateCamera(dt);

        // ---- particles & FX triggers
        particles.update(dt);
        if (boardVisible) triggerEffects(now, th, anim);
        else particles.clear();

        // ===== SCENE =====
        // Render into the HDR target when bloom is usable. If that target comes
        // back blank on this GPU, permanently fall back to drawing the scene
        // straight into the window so the 3D content is never lost.
        // The scene always renders straight to the window, so 3D content can never
        // be lost to an offscreen target. Bloom is then added on top of the finished
        // frame: it can only brighten, and any failure simply means "no glow".
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glViewport(0, 0, width, height);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        renderScene(th, gfx, anim, boardVisible, now);

        if (bloomReady && bloomUsable && gfx >= 1) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomSourceTex);
            GLES30.glCopyTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
            renderBloom(gfx);
            compositeBloomAdditive(gfx);
        }

        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    /** Background + camera + board pass. The target framebuffer must be bound. */
    private void renderScene(Theme th, int gfx, int anim, boolean boardVisible, long now) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        drawBackground(th, gfx);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);

        Mat4.lookAt(view,
                camEyeX, camEyeY, camEyeZ,
                0f, camLookY, 0f,
                0f, 1f, 0f);
        Mat4.multiply(viewProj, proj, view);

        boolean inGame = game.screen == Game.Screen.GAME;
        float dim = inGame ? 1f : 0.78f;

        if (boardVisible) {
            drawBoard(th, now, dim, anim);
            projectCells();
            // glow particles on top of the board
            particles.draw(viewProj, height / (2f * (float) Math.tan(Math.toRadians(21.0))));
        }
    }

    /** Samples the centre of the bound target; true when nothing was drawn. */
    private boolean sceneIsBlank() {
        java.nio.FloatBuffer px = java.nio.ByteBuffer.allocateDirect(16)
                .order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
        GLES30.glReadPixels(width / 2, height / 2, 1, 1, GLES30.GL_RGBA, GLES30.GL_FLOAT, px);
        return (px.get(0) + px.get(1) + px.get(2)) < 0.002f;
    }

    private void renderBloom(int gfx) {
        int bw = width / bloomDownsample;
        int bh = height / bloomDownsample;
        float texelX = 1f / bw;
        float texelY = 1f / bh;
        float threshold = gfx >= 2 ? 1.05f : 1.15f; // only real neon highlights bloom
        float intensity = gfx >= 2 ? 1.2f : 0.8f;

        // --- Extract bright pixels ---
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo1);
        GLES30.glViewport(0, 0, bw, bh);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT);
        GLES30.glUseProgram(bloomExtractProgram);
        GLES30.glUniform1f(beThreshold, threshold);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomSourceTex);
        GLES30.glUniform1i(GlUtil.uniform(bloomExtractProgram, "uSceneTex"), 0);
        GLES30.glBindVertexArray(bloomVao);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);

        // --- Blur horizontal ---
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo2);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT);
        GLES30.glUseProgram(bloomBlurHProgram);
        GLES30.glUniform1i(bhTex, 0);
        GLES30.glUniform2f(bhTexelSize, texelX, 0f);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTex1);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);

        // --- Blur vertical ---
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo1);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT);
        GLES30.glUseProgram(bloomBlurVProgram);
        GLES30.glUniform1i(bvTex, 0);
        GLES30.glUniform2f(bvTexelSize, 0f, texelY);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTex2);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);

        // Second blur pass for smoother bloom (optional, only on HIGH)
        if (gfx >= 2) {
            // Horizontal
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo2);
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT);
            GLES30.glUseProgram(bloomBlurHProgram);
            GLES30.glUniform1i(bhTex, 0);
            GLES30.glUniform2f(bhTexelSize, texelX, 0f);
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTex1);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);

            // Vertical
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFbo1);
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT);
            GLES30.glUseProgram(bloomBlurVProgram);
            GLES30.glUniform1i(bvTex, 0);
            GLES30.glUniform2f(bvTexelSize, 0f, texelY);
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTex2);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
        }

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
    }

    /** Adds the blurred highlights over the already-rendered frame. */
    private void compositeBloomAdditive(int gfx) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glViewport(0, 0, width, height);
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE);
        GLES30.glUseProgram(bloomAddProgram);
        GLES30.glUniform1i(baTex, 0);
        GLES30.glUniform1f(baIntensity, gfx >= 2 ? 0.55f : 0.3f);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTex1);
        GLES30.glBindVertexArray(bloomVao);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
        GLES30.glBindVertexArray(0);
        GLES30.glDisable(GLES30.GL_BLEND);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
    }

    private void compositeBloom(int gfx) {
        float intensity = gfx >= 2 ? 1.2f : 0.8f;
        float exposure = 1.0f;

        GLES30.glUseProgram(bloomCompositeProgram);
        GLES30.glUniform1i(bcSceneTex, 0);
        GLES30.glUniform1i(bcBloomTex, 1);
        GLES30.glUniform1f(bcIntensity, intensity);
        GLES30.glUniform1f(bcExposure, exposure);

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTex1); // Final blurred result in bloomTex1

        GLES30.glBindVertexArray(bloomVao);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
    }

    private void blitSceneToScreen() {
        // Simple blit without bloom (LOW graphics or fallback)
        GLES30.glUseProgram(bloomCompositeProgram); // Reuse composite shader with zero bloom
        GLES30.glUniform1i(bcSceneTex, 0);
        GLES30.glUniform1i(bcBloomTex, 1);
        GLES30.glUniform1f(bcIntensity, 0f);
        GLES30.glUniform1f(bcExposure, 1.0f);

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0);

        GLES30.glBindVertexArray(bloomVao);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
    }

    // ------------------------------------------------------------------ camera

    private float camEyeX, camEyeY, camEyeZ;

    private void updateCamera(float dt) {
        boolean inGame = game.screen == Game.Screen.GAME;
        boolean inMenu = game.screen == Game.Screen.MENU;
        float targetDist = inGame ? 1.16f : (inMenu ? 1.70f : 1.42f);
        float targetPitch = inGame ? 57f : 51f;
        // menu look raised slightly so the board sits lower on screen —
        // keeps its top edge clear of the EXIT APP button on the menu.
        float targetLook = inGame ? 0.15f : (inMenu ? 4.82f : 1.75f);
        float targetYaw = inGame
                ? 0f
                : (float) (Math.sin(timeSec * 0.22) * 7.0);

        float k = 1f - (float) Math.exp(-dt * 2.6f);
        camDist += (targetDist - camDist) * k;
        camPitch += (targetPitch - camPitch) * k;
        camLookY += (targetLook - camLookY) * k;
        camYaw += (targetYaw - camYaw) * k;

        float radius = 11.6f * camDist;
        double pitch = Math.toRadians(camPitch);
        double yaw = Math.toRadians(camYaw);
        camEyeX = (float) (Math.sin(yaw) * Math.cos(pitch) * radius);
        camEyeY = (float) (Math.sin(pitch) * radius) + 0.4f;
        camEyeZ = (float) (Math.cos(yaw) * Math.cos(pitch) * radius);

        if (shake > 0.001f) {
            camEyeX += (float) (Math.sin(timeSec * 90f) * shake * 0.25f);
            camEyeY += (float) (Math.cos(timeSec * 77f) * shake * 0.2f);
            shake *= 0.9f;
        }
    }

    private void drawBackground(Theme th, int gfx) {
        GLES30.glUseProgram(bgProgram);
        GLES30.glUniform1f(bTime, timeSec);
        GLES30.glUniform1f(bAspect, (float) width / (float) height);
        GLES30.glUniform1f(bIntensity, gfx >= 1 ? 1f : 0.55f);
        GLES30.glUniform3f(bA, Theme.r(th.glowA), Theme.g(th.glowA), Theme.b(th.glowA));
        GLES30.glUniform3f(bB, Theme.r(th.glowB), Theme.g(th.glowB), Theme.b(th.glowB));
        GLES30.glUniform3f(bBg, 0.015f, 0.024f, 0.055f);
        GLES30.glDepthMask(false);
        GLES30.glBindVertexArray(bgVao);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
        GLES30.glBindVertexArray(0);
        GLES30.glDepthMask(true);
    }

    // ------------------------------------------------------------------- board

    private static float cellX(int i) {
        return (i % 3 - 1) * 1.06f;
    }

    private static float cellZ(int i) {
        return (i / 3 - 1) * 1.06f;
    }

    private void drawBoard(Theme th, long now, float dim, int anim) {
        boolean inGame = game.screen == Game.Screen.GAME;

        // base plate
        Mat4.compose(model, 0f, -0.24f, 0f, 0f, 0f, 0f, 1f);
        drawSurface(plateMesh, 1f, 0xFF03070E, th.primary, 0.02f, 0.45f, false);

        // energy underlay
        float e = 0.5f + 0.5f * (float) Math.sin(timeSec * 1.4);
        Mat4.compose(model, 0f, -0.175f, 0f, 0f, 0f, 0f, 1f);
        drawSurface(planeMesh, (0.045f + 0.02f * e) * dim, th.primary, th.secondary, 0.12f + 0.06f * e, 0f, true);

        // decorative rings engraved on the plate rim (menu showpiece only)
        if (anim >= 1 && !inGame) {
            Mat4.compose(model, 0f, -0.168f, 0f, 0f, timeSec * 8f, 0f, 1f);
            drawSurface(thinRingMesh, 0.20f * dim, th.primary, th.primary, 0.30f, 0f, true);
            Mat4.compose(model, 0f, -0.163f, 0f, 0f, -timeSec * 5f, 0f, 0.86f);
            drawSurface(thinRingMesh, 0.13f * dim, th.secondary, th.secondary, 0.22f, 0f, true);
        }

        // tiles
        for (int i = 0; i < 9; i++) {
            float x = cellX(i);
            float z = cellZ(i);
            boolean occupied = game.cells[i] != 0;
            boolean hovered = game.hoverCell == i && game.humanCanPlay();
            boolean winning = game.winLine != null && contains(game.winLine, i);
            float bob = (float) Math.sin(timeSec * 1.2 + i * 0.62) * 0.006f;
            float lift = hovered ? 0.055f : (winning ? 0.02f : 0f);

            int rim = winning ? 0xFFFFFFFF : th.primary;
            int fill = occupied ? 0xFF040C16 : 0xFF061220;
            if (hovered) fill = 0xFF0A1E2E;

            Mat4.compose(model, x, lift + bob, z, 0f, 0f, 0f, 1f);
            drawSurface(tileMesh, 1f, fill, rim, occupied ? 0.05f : 0.03f, 0.5f, false);

            // neon edge halo
            float halo = winning ? (0.13f + 0.10f * (float) Math.sin(timeSec * 7f))
                    : (hovered ? 0.075f : 0.032f);
            drawSurface(tileMesh, halo * dim, rim, rim, 0f, 0f, true);

            // corner ticks to suggest a glass frame
            float tickAlpha = winning ? 0.5f : (hovered ? 0.4f : 0.16f);
            drawCornerTicks(x, z, rim, tickAlpha * dim);
        }

        // symbols
        for (int i = 0; i < 9; i++) {
            if (game.cells[i] == 0) continue;
            drawSymbol(i, th, now, dim, anim);
        }

        // Winning laser: only while a round is actually decided. Without the winner
        // guard a stale line could be painted across a fresh board.
        if (game.winner != 0 && game.winLine != null && game.winAt > 0 && game.laserAnimStart > 0) {
            float age = (now - game.laserAnimStart) / 1000f;
            if (age >= 0f) drawLaser(game.winLine, age, th);
        }

        if (!inGame) {
            // soft "hologram projector" beam under the menu board
            Mat4.compose(model, 0f, -3.2f, 0f, 0f, 0f, 0f, 1f);
            drawSurface(planeMesh, 0.05f, th.primary, th.primary, 0.3f, 0f, true);
        }
    }

    /** Deterministic 0..1 hash so dust placement needs no per-frame random state. */
    private static float dustHash(int n) {
        int x = n * 374761393 + 668265263;
        x = (x ^ (x >>> 13)) * 1274126177;
        x = x ^ (x >>> 16);
        return (x & 0x7fffffff) / (float) 0x7fffffff;
    }

    private static boolean contains(int[] arr, int v) {
        for (int a : arr) if (a == v) return true;
        return false;
    }

    private void drawCornerTicks(float cx, float cz, int color, float alpha) {
        // small glowing dots at the tile corners
        float s = 0.40f;
        for (int k = 0; k < 4; k++) {
            float dx = (k % 2 == 0) ? -s : s;
            float dz = (k < 2) ? -s : s;
            Mat4.compose(model, cx + dx, 0.178f, cz + dz, 0f, 0f, 0f, 0.012f);
            drawSurface(planeMesh, alpha * 0.5f, color, color, 0.8f, 0f, true);
        }
    }

    private void drawSymbol(int i, Theme th, long now, float dim, int anim) {
        float x = cellX(i);
        float z = cellZ(i);
        long t = game.cellAt[i];
        float scale = 1f;
        float y = 0.30f;
        float spin = 0f;
        float flash = 0f;
        if (t > 0) {
            float age = (now - t) / 1000f;
            float k = Math.max(0f, Math.min(1f, age / 0.5f));
            scale = easeOutBack(k);
            y = 0.30f + (1f - k) * 0.55f;
            spin = (1f - k) * -190f;
            flash = 1f - k;
        }
        boolean winning = game.winLine != null && contains(game.winLine, i);
        float pulse = winning ? (0.55f + 0.45f * (float) Math.sin(timeSec * 7.5 + i)) : 0f;
        float bob = (float) Math.sin(timeSec * 1.5f + i * 0.9f) * 0.008f;
        float emissive = 0.16f + flash * 0.9f + pulse * 0.5f;

        // Photo discs: both sides show chosen icons (VS AI uses the AI pick for O);
        // only spectator (both AI) falls back to neon rods/rings.
        boolean aiSide = game.mode == Game.MODE_AIVSAI;
        if (!aiSide && texReady && photoQuad != null && texIcons[0] != 0) {
            int sym = game.cells[i];
            int idx;
            if (game.mode == Game.MODE_ONLINE) {
                idx = sym == Game.SYM_X ? game.p1Avatar : game.p2Avatar;
            } else if (game.mode == Game.MODE_VSAI && sym == Game.SYM_O) {
                idx = game.cfg.aiAvatar();
            } else {
                idx = sym == Game.SYM_X ? game.cfg.playerOneAvatar() : game.cfg.playerTwoAvatar();
            }
            int tex = (idx >= 0 && idx < texIcons.length) ? texIcons[idx] : 0;
            if (tex != 0) {
                int color = sym == Game.SYM_X ? th.xColor : th.oColor;
                float size = 0.70f * scale;
                // team glow underlay (tile-tinted) so X vs O stay readable at a glance
                Mat4.compose(model, x, 0.20f + bob, z, 0f, 0f, 0f, size * 1.12f / 3.9f);
                Mat4.multiply(mvp, viewProj, model);
                applySurface(mvp, model, (0.18f + flash * 0.18f + pulse * 0.16f) * dim,
                        color, color, 0f, 0f, true);
                planeMesh.draw();
                Mat4.compose(model, x, y + bob, z, 0f, 0f, 0f, size);
                Mat4.multiply(mvp, viewProj, model);
                applyTexture(mvp, tex, color, dim, emissive);
                photoQuad.draw();
                return;
            }
        }

        if (game.cells[i] == Game.SYM_X) {
            int color = th.xColor;
            int rim = 0xFF9BEEFF;
            for (int b = 0; b < 2; b++) {
                float rot = (b == 0 ? 45f : -45f) + spin;
                Mat4.compose(model, x, y + bob, z, 0f, rot, 0f, 0.62f * scale);
                Mat4.multiply(mvp, viewProj, model);
                applySurface(mvp, model, 1f, color, rim, 0.18f + emissive * 0.5f, 0.55f, false);
                rodMesh.draw();
            }
            // glow pass
            for (int b = 0; b < 2; b++) {
                float rot = (b == 0 ? 45f : -45f) + spin;
                Mat4.compose(model, x, y + bob, z, 0f, rot, 0f, 0.62f * scale * 1.02f);
                Mat4.multiply(mvp, viewProj, model);
                applySurface(mvp, model, (0.09f + flash * 0.22f + pulse * 0.12f) * dim, color, color, 0f, 0f, true);
                rodMesh.draw();
            }
        } else if (game.cells[i] == Game.SYM_O) {
            int color = th.oColor;
            int rim = 0xFFDDBBFF;
            // Flat O lying on the tile like the X discs (same footprint, same height)
            Mat4.compose(model, x, 0.24f + bob, z, 0f, 0f, 0f, 1.08f * scale);
            Mat4.multiply(mvp, viewProj, model);
            applySurface(mvp, model, 1f, color, rim, 0.16f + emissive * 0.5f, 0.55f, false);
            ringMesh.draw();

            Mat4.compose(model, x, 0.24f + bob, z, 0f, 0f, 0f, 1.08f * scale * 1.03f);
            Mat4.multiply(mvp, viewProj, model);
            applySurface(mvp, model, (0.10f + flash * 0.22f + pulse * 0.12f) * dim, color, color, 0f, 0f, true);
            ringMesh.draw();

            // inner core spark
            Mat4.compose(model, x, 0.24f + bob, z, 0f, 0f, 0f, 0.012f * scale);
            float core = 0.10f + flash * 0.22f + pulse * 0.14f;
            Mat4.multiply(mvp, viewProj, model);
            applySurface(mvp, model, core * dim, color, color, 0f, 0f, true);
            planeMesh.draw();
        }
    }

    private void drawLaser(int[] line, float age, Theme th) {
        if (age < 0f) return;
        // Animate with easeOutBack over 320ms for satisfying "draw" effect
        float k = Math.min(1f, age / 0.32f);
        float grow = easeOutBack(k);
        float a0 = line[0];
        float a2 = line[2];
        float x0 = cellX((int) a0), z0 = cellZ((int) a0);
        float x1 = cellX((int) a2), z1 = cellZ((int) a2);
        float mx = (x0 + x1) * 0.5f;
        float mz = (z0 + z1) * 0.5f;
        float dx = x1 - x0;
        float dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        float angle = (float) Math.toDegrees(Math.atan2(-dz, dx));
        float width = 0.055f + 0.025f * (float) Math.sin(timeSec * 9f);

        Mat4.setTranslation(tmpA, mx, 0.46f, mz);
        Mat4.setRotationY(tmpB, angle);
        Mat4.multiply(tmpA, tmpA, tmpB);
        Mat4.setScale(tmpB, len * grow, width * 4f, width * 4f);
        Mat4.multiply(beamModel, tmpA, tmpB);

        Mat4.multiply(mvp, viewProj, beamModel);
        applySurface(mvp, beamModel, 0.5f, th.primary, th.primary, 1.4f, 0f, true);
        rodMesh.draw();

        Mat4.setScale(tmpB, len * grow, width, width);
        Mat4.multiply(beamModel, tmpA, tmpB);
        Mat4.multiply(mvp, viewProj, beamModel);
        applySurface(mvp, beamModel, 0.95f, 0xFFFFFFFF, 0xFFFFFFFF, 2.2f, 0f, true);
        rodMesh.draw();
    }

    // ---------------------------------------------------------------- surfaces

    private void drawSurface(Mesh mesh, float alpha, int color, int rim, float emissive, float spec, boolean additive) {
        Mat4.multiply(mvp, viewProj, model);
        applySurface(mvp, model, alpha, color, rim, emissive, spec, additive);
        mesh.draw();
    }

    private void applySurface(float[] mvpM, float[] modelM, float alpha, int color, int rim,
                              float emissive, float spec, boolean additive) {
        GLES30.glUseProgram(surfaceProgram);
        GLES30.glUniformMatrix4fv(sMVP, 1, false, mvpM, 0);
        GLES30.glUniformMatrix4fv(sModel, 1, false, modelM, 0);
        GLES30.glUniform3f(sCam, camEyeX, camEyeY, camEyeZ);
        GLES30.glUniform3f(sColor, Theme.r(color), Theme.g(color), Theme.b(color));
        GLES30.glUniform3f(sRim, Theme.r(rim), Theme.g(rim), Theme.b(rim));
        GLES30.glUniform3f(sLight, -0.32f, 0.86f, 0.38f);
        GLES30.glUniform1f(sEmissive, emissive);
        GLES30.glUniform1f(sAlpha, Math.max(0f, Math.min(1f, alpha)));
        GLES30.glUniform1f(sRimPower, 2.6f);
        GLES30.glUniform1f(sSpec, spec);
        GLES30.glUniform1f(sTime, timeSec);
        if (additive) {
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
            GLES30.glDepthMask(false);
        } else if (alpha < 0.999f) {
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
            GLES30.glDepthMask(false);
        } else {
            GLES30.glDisable(GLES30.GL_BLEND);
            GLES30.glDepthMask(true);
        }
    }

    private void applyTexture(float[] mvpM, int tex, int color, float alpha, float emissive) {
        GLES30.glUseProgram(texProgram);
        GLES30.glUniformMatrix4fv(tMVP, 1, false, mvpM, 0);
        GLES30.glUniform3f(tColor, Theme.r(color), Theme.g(color), Theme.b(color));
        GLES30.glUniform1f(tAlpha, Math.max(0f, Math.min(1f, alpha)));
        GLES30.glUniform1f(tEmissive, emissive);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex);
        GLES30.glUniform1i(tTex, 0);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDepthMask(true);
    }

    // -------------------------------------------------------------------- fx

    private void triggerEffects(long now, Theme th, int anim) {
        if (game.lastMoveAt > 0 && game.lastMoveAt != lastPlacedAt && game.lastMoveCell >= 0) {
            lastPlacedAt = game.lastMoveAt;
            int i = game.lastMoveCell;
            int sym = game.cells[i];
            int color = sym == Game.SYM_X ? th.xColor : th.oColor;
            int n = anim == 0 ? 10 : (anim == 1 ? 20 : 30);
            particles.burst(cellX(i), 0.36f, cellZ(i), Theme.r(color), Theme.g(color), Theme.b(color),
                    n, 2.1f, 1.4f, 0.16f, 0.55f);
            particles.sparkleRing(cellX(i), 0.20f, cellZ(i), Theme.r(color), Theme.g(color), Theme.b(color),
                    anim == 0 ? 8 : 16, 0.30f, 0.12f, 0.45f);
        }

        if (game.winAt > 0 && game.winAt != lastWinAt) {
            lastWinAt = game.winAt;
            int[] line = game.winLine;
            if (line != null) {
                for (int c = 0; c < 3; c++) {
                    int i = line[c];
                    int color = game.winner == Game.SYM_X ? th.xColor : th.oColor;
                    int n = anim == 0 ? 18 : (anim == 1 ? 34 : 52);
                    particles.burst(cellX(i), 0.4f, cellZ(i), Theme.r(color), Theme.g(color), Theme.b(color),
                            n, 3.4f, 2.6f, 0.2f, 1.1f);
                    particles.sparkleRing(cellX(i), 0.12f, cellZ(i),
                            Theme.r(th.primary), Theme.g(th.primary), Theme.b(th.primary),
                            anim == 0 ? 10 : 20, 0.42f, 0.14f, 0.9f);
                }
                shake = 0.6f;
            }
            lastWinner = game.winner;
        }

        // ambient dust: scattered motes drifting up over the board. They are
        // emitted at random spots inside the plate (half-width 1.81), never along a
        // path, so they read as dust instead of a ring arc peeking past the board.
        if (anim >= 1 && particles.count() < 130) {
            int slot = (int) (timeSec * 8f);
            if (slot != lastDustSlot) {
                lastDustSlot = slot;
                float a = dustHash(slot) * 6.2831853f;
                float rad = 0.30f + 1.15f * dustHash(slot + 4096);
                float y = 0.25f + 0.85f * dustHash(slot + 8192);
                particles.spawn((float) Math.cos(a) * rad, y, (float) Math.sin(a) * rad,
                        0.015f, 0.10f, 0.01f,
                        Theme.r(th.primary), Theme.g(th.primary), Theme.b(th.primary),
                        0.075f, 3.0f, 0.02f, 0.995f);
            }
        }
    }

    // -------------------------------------------------------------- projection

    private void projectCells() {
        for (int i = 0; i < 9; i++) {
            Mat4.transformPoint(viewProj, cellX(i), 0.05f, cellZ(i), pt);
            float w = pt[3] <= 0.0001f ? 0.0001f : pt[3];
            float nx = pt[0] / w;
            float ny = pt[1] / w;
            cellPx[i * 2] = (nx * 0.5f + 0.5f) * width;
            cellPx[i * 2 + 1] = (1f - (ny * 0.5f + 0.5f)) * height;
        }
        // board vertical extents (for HUD safe layout on odd aspect ratios)
        float top = Float.MAX_VALUE;
        float bottom = -Float.MAX_VALUE;
        for (int i = 0; i < 9; i++) {
            top = Math.min(top, cellPx[i * 2 + 1]);
            bottom = Math.max(bottom, cellPx[i * 2 + 1]);
        }
        boardTopPx = top;
        boardBottomPx = bottom;
    }

    private int loadTexture(int resId) {
        Bitmap bmp = null;
        try {
            bmp = BitmapFactory.decodeResource(appContext.getResources(), resId);
        } catch (Exception e) {
            Log.w(TAG, "decodeResource failed res=" + resId, e);
            return 0;
        }
        if (bmp == null) {
            Log.w(TAG, "bitmap null res=" + resId);
            return 0;
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        java.nio.ByteBuffer buf = java.nio.ByteBuffer.allocateDirect(w * h * 4)
                .order(java.nio.ByteOrder.nativeOrder());
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            buf.put((byte) ((p >> 16) & 0xFF));
            buf.put((byte) ((p >> 8) & 0xFF));
            buf.put((byte) (p & 0xFF));
            buf.put((byte) ((p >> 24) & 0xFF));
        }
        buf.position(0);
        int[] ids = new int[1];
        GLES30.glGenTextures(1, ids, 0);
        int tex = ids[0];
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, w, h, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0);
        bmp.recycle();
        int err = GLES30.glGetError();
        if (err != GLES30.GL_NO_ERROR) Log.w(TAG, "texture upload glError=" + Integer.toHexString(err));
        return tex;
    }

    private static float easeOutBack(float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        float c1 = 2.2f;
        float c3 = c1 + 1f;
        float p = t - 1f;
        return 1f + c3 * p * p * p + c1 * p * p;
    }

    // ----------------------------------------------------------------- shaders

    private static final String BG_VERT = ""
            + "#version 300 es\n"
            + "out vec2 vUv;\n"
            + "void main(){\n"
            + "  vec2 p;\n"
            + "  if (gl_VertexID == 0) p = vec2(-1.0,-1.0);\n"
            + "  else if (gl_VertexID == 1) p = vec2(3.0,-1.0);\n"
            + "  else p = vec2(-1.0,3.0);\n"
            + "  gl_Position = vec4(p, 0.0, 1.0);\n"
            + "  vUv = p * 0.5 + 0.5;\n"
            + "}\n";

    private static final String BG_FRAG = ""
            + "#version 300 es\n"
            + "precision highp float;\n"
            + "in vec2 vUv;\n"
            + "out vec4 frag;\n"
            + "uniform float uTime, uAspect, uIntensity;\n"
            + "uniform vec3 uA, uB, uBg;\n"
            + "float hash(vec2 p){ return fract(sin(dot(p, vec2(127.1,311.7)))*43758.5453); }\n"
            + "void main(){\n"
            + "  vec2 uv = vUv;\n"
            + "  vec3 col = uBg * (0.5 + 0.75*uv.y);\n"
            + "  float t = uTime;\n"
            + "  float g1 = exp(-length((uv - vec2(0.18,0.88))*vec2(1.1,1.5))*3.0);\n"
            + "  float g2 = exp(-length((uv - vec2(0.86,0.32))*vec2(1.0,1.6))*3.2);\n"
            + "  col += uA * g1 * 0.34 * uIntensity;\n"
            + "  col += uB * g2 * 0.30 * uIntensity;\n"
            + "  for (int i=0;i<3;i++){\n"
            + "    float fi = float(i);\n"
            + "    float base = 0.70 - fi*0.20;\n"
            + "    float wob = 0.11*sin(uv.x*2.4 + t*0.20 + fi*1.9) + 0.05*sin(uv.x*5.0 - t*0.14 + fi*2.7);\n"
            + "    float d = abs(uv.y - (base + wob));\n"
            + "    vec3 c = mix(uA, uB, fi*0.5);\n"
            + "    col += c * smoothstep(0.10, 0.02, d) * (0.13 - 0.03*fi) * uIntensity;\n"
            + "    col += c * smoothstep(0.28, 0.0, d) * 0.035 * uIntensity;\n"
            + "  }\n"
            + "  vec2 gp = abs(fract(uv*vec2(13.0,21.0))-0.5);\n"
            + "  col += uA * smoothstep(0.47,0.5,max(gp.x,gp.y)) * 0.018 * uIntensity;\n"
            + "  float vig = smoothstep(1.35, 0.30, length((uv-0.5)*vec2(uAspect,1.0)));\n"
            + "  col *= 0.5 + 0.5*vig;\n"
            + "  col += (hash(uv*vec2(1024.0,1024.0)+t)*2.0-1.0)*0.010;\n"
            + "  frag = vec4(max(col, 0.0), 1.0);\n"
            + "}\n";

    private static final String SURFACE_VERT = ""
            + "#version 300 es\n"
            + "layout(location=0) in vec3 aPos;\n"
            + "layout(location=1) in vec3 aNor;\n"
            + "uniform mat4 uMVP, uModel;\n"
            + "out vec3 vPos, vNor;\n"
            + "void main(){\n"
            + "  vec4 wp = uModel * vec4(aPos,1.0);\n"
            + "  vPos = wp.xyz;\n"
            + "  vNor = mat3(uModel) * aNor;\n"
            + "  gl_Position = uMVP * vec4(aPos,1.0);\n"
            + "}\n";

    private static final String SURFACE_FRAG = ""
            + "#version 300 es\n"
            + "precision highp float;\n"
            + "in vec3 vPos, vNor;\n"
            + "out vec4 frag;\n"
            + "uniform vec3 uCam, uColor, uRim, uLight;\n"
            + "uniform float uEmissive, uAlpha, uRimPower, uSpec, uTime;\n"
            + "void main(){\n"
            + "  vec3 N = normalize(vNor);\n"
            + "  vec3 V = normalize(uCam - vPos);\n"
            + "  float ndv = max(dot(N,V), 0.0);\n"
            + "  float fres = pow(1.0 - ndv, uRimPower);\n"
            + "  vec3 L = normalize(uLight);\n"
            + "  float diff = max(dot(N,L), 0.0);\n"
            + "  vec3 H = normalize(L+V);\n"
            + "  float spec = pow(max(dot(N,H),0.0), 88.0);\n"
            + "  vec3 col = uColor * (0.14 + 0.62*diff);\n"
            + "  col += uRim * (fres*1.15 + fres*fres*0.5);\n"
            + "  col += vec3(1.0,0.98,1.0) * spec * uSpec;\n"
            + "  col += uColor * uEmissive;\n"
            + "  frag = vec4(col, uAlpha);\n"
            + "}\n";

    private static final String PARTICLE_VERT = ""
            + "#version 300 es\n"
            + "layout(location=0) in vec3 aPos;\n"
            + "layout(location=1) in float aSize;\n"
            + "layout(location=2) in vec4 aColor;\n"
            + "uniform mat4 uMVP;\n"
            + "uniform float uPixelScale;\n"
            + "out vec4 vColor;\n"
            + "void main(){\n"
            + "  vec4 p = uMVP * vec4(aPos,1.0);\n"
            + "  gl_Position = p;\n"
            + "  gl_PointSize = clamp(aSize * uPixelScale / max(0.001, p.w), 1.0, 96.0);\n"
            + "  vColor = aColor;\n"
            + "}\n";

    private static final String PARTICLE_FRAG = ""
            + "#version 300 es\n"
            + "precision highp float;\n"
            + "in vec4 vColor;\n"
            + "out vec4 frag;\n"
            + "void main(){\n"
            + "  vec2 d = gl_PointCoord - 0.5;\n"
            + "  float r = length(d)*2.0;\n"
            + "  float a = smoothstep(1.0, 0.0, r);\n"
            + "  a *= a;\n"
            + "  frag = vec4(vColor.rgb, vColor.a * a);\n"
            + "}\n";

    private static final String TEX_VERT = ""
            + "#version 300 es\n"
            + "layout(location=0) in vec3 aPos;\n"
            + "layout(location=1) in vec2 aUv;\n"
            + "uniform mat4 uMVP;\n"
            + "out vec2 vUv;\n"
            + "void main(){\n"
            + "  vUv = aUv;\n"
            + "  gl_Position = uMVP * vec4(aPos, 1.0);\n"
            + "}\n";

    private static final String TEX_FRAG = ""
            + "#version 300 es\n"
            + "precision highp float;\n"
            + "in vec2 vUv;\n"
            + "out vec4 frag;\n"
            + "uniform sampler2D uTex;\n"
            + "uniform vec3 uColor;\n"
            + "uniform float uAlpha, uEmissive;\n"
            + "void main(){\n"
            + "  float r = length(vUv - 0.5) * 2.0;\n"
            + "  float circle = smoothstep(1.0, 0.965, r);\n"
            + "  vec3 tex = texture(uTex, vUv).rgb;\n"
            + "  float ring = smoothstep(0.68, 0.84, r) * (1.0 - smoothstep(0.92, 1.0, r));\n"
            + "  vec3 col = mix(tex, uColor, 0.16);\n"
            + "  col *= (0.92 + uEmissive * 0.45);\n"
            + "  col += uColor * ring * 2.8;\n"
            + "  col += uColor * uEmissive * 0.10;\n"
            + "  float a = circle * uAlpha;\n"
            + "  if (a < 0.01) discard;\n"
            + "  frag = vec4(col, a);\n"
            + "}\n";

    // ============================= BLOOM SHADERS =============================

    // Fullscreen triangle vertex shader (shared)
    private static final String BLOOM_QUAD_VERT = ""
            + "#version 300 es\n"
            + "layout(location=0) in vec2 aPos;\n"
            + "layout(location=1) in vec2 aUv;\n"
            + "out vec2 vUv;\n"
            + "void main(){\n"
            + "  vUv = aUv;\n"
            + "  gl_Position = vec4(aPos, 0.0, 1.0);\n"
            + "}\n";

    // Extract bright pixels above threshold
    private static final String BLOOM_EXTRACT_VERT = BLOOM_QUAD_VERT;

    private static final String BLOOM_EXTRACT_FRAG = ""
            + "#version 300 es\n"
            + "precision highp float;\n"
            + "in vec2 vUv;\n"
            + "out vec4 frag;\n"
            + "uniform sampler2D uSceneTex;\n"
            + "uniform float uThreshold;\n"
            + "void main(){\n"
            + "  vec3 color = texture(uSceneTex, vUv).rgb;\n"
            + "  float maxComp = max(max(color.r, color.g), color.b);\n"
            + "  if (maxComp > uThreshold) {\n"
            + "    frag = vec4(color * (maxComp - uThreshold) / maxComp, 1.0);\n"
            + "  } else {\n"
            + "    frag = vec4(0.0);\n"
            + "  }\n"
            + "}\n";

    // Horizontal blur
    private static final String BLOOM_BLUR_VERT = BLOOM_QUAD_VERT;

    private static final String BLOOM_BLUR_H_FRAG = ""
            + "#version 300 es\n"
            + "precision highp float;\n"
            + "in vec2 vUv;\n"
            + "out vec4 frag;\n"
            + "uniform sampler2D uTex;\n"
            + "uniform vec2 uTexelSize;\n"
            + "void main(){\n"
            + "  vec3 sum = texture(uTex, vUv).rgb * 0.2270270270;\n"
            + "  sum += texture(uTex, vUv + vec2(-4.0, 0.0) * uTexelSize).rgb * 0.1945945946;\n"
            + "  sum += texture(uTex, vUv + vec2(-3.0, 0.0) * uTexelSize).rgb * 0.1216216216;\n"
            + "  sum += texture(uTex, vUv + vec2(-2.0, 0.0) * uTexelSize).rgb * 0.0540540541;\n"
            + "  sum += texture(uTex, vUv + vec2(-1.0, 0.0) * uTexelSize).rgb * 0.0162162162;\n"
            + "  sum += texture(uTex, vUv + vec2( 1.0, 0.0) * uTexelSize).rgb * 0.0162162162;\n"
            + "  sum += texture(uTex, vUv + vec2( 2.0, 0.0) * uTexelSize).rgb * 0.0540540541;\n"
            + "  sum += texture(uTex, vUv + vec2( 3.0, 0.0) * uTexelSize).rgb * 0.1216216216;\n"
            + "  sum += texture(uTex, vUv + vec2( 4.0, 0.0) * uTexelSize).rgb * 0.1945945946;\n"
            + "  frag = vec4(sum, 1.0);\n"
            + "}\n";

    // Vertical blur
    private static final String BLOOM_BLUR_V_FRAG = ""
            + "#version 300 es\n"
            + "precision highp float;\n"
            + "in vec2 vUv;\n"
            + "out vec4 frag;\n"
            + "uniform sampler2D uTex;\n"
            + "uniform vec2 uTexelSize;\n"
            + "void main(){\n"
            + "  vec3 sum = texture(uTex, vUv).rgb * 0.2270270270;\n"
            + "  sum += texture(uTex, vUv + vec2(0.0, -4.0) * uTexelSize).rgb * 0.1945945946;\n"
            + "  sum += texture(uTex, vUv + vec2(0.0, -3.0) * uTexelSize).rgb * 0.1216216216;\n"
            + "  sum += texture(uTex, vUv + vec2(0.0, -2.0) * uTexelSize).rgb * 0.0540540541;\n"
            + "  sum += texture(uTex, vUv + vec2(0.0, -1.0) * uTexelSize).rgb * 0.0162162162;\n"
            + "  sum += texture(uTex, vUv + vec2(0.0,  1.0) * uTexelSize).rgb * 0.0162162162;\n"
            + "  sum += texture(uTex, vUv + vec2(0.0,  2.0) * uTexelSize).rgb * 0.0540540541;\n"
            + "  sum += texture(uTex, vUv + vec2(0.0,  3.0) * uTexelSize).rgb * 0.1216216216;\n"
            + "  sum += texture(uTex, vUv + vec2(0.0,  4.0) * uTexelSize).rgb * 0.1945945946;\n"
            + "  frag = vec4(sum, 1.0);\n"
            + "}\n";

    // Composite scene + bloom
    private static final String BLOOM_ADD_FRAG = ""
            + "#version 300 es\n"
            + "precision highp float;\n"
            + "in vec2 vUv;\n"
            + "out vec4 frag;\n"
            + "uniform sampler2D uBloomTex;\n"
            + "uniform float uIntensity;\n"
            + "void main(){\n"
            + "  frag = vec4(texture(uBloomTex, vUv).rgb * uIntensity, 1.0);\n"
            + "}\n";

    private static final String BLOOM_COMPOSITE_VERT = BLOOM_QUAD_VERT;

    private static final String BLOOM_COMPOSITE_FRAG = ""
            + "#version 300 es\n"
            + "precision highp float;\n"
            + "in vec2 vUv;\n"
            + "out vec4 frag;\n"
            + "uniform sampler2D uSceneTex;\n"
            + "uniform sampler2D uBloomTex;\n"
            + "uniform float uIntensity;\n"
            + "uniform float uExposure;\n"
            + "void main(){\n"
            + "  vec3 scene = texture(uSceneTex, vUv).rgb;\n"
            + "  vec3 bloom = texture(uBloomTex, vUv).rgb;\n"
            + "  vec3 color = scene + bloom * uIntensity;\n"
            + "  // Tonemap (Reinhard)\n"
            + "  color = color * uExposure / (color * uExposure + vec3(1.0));\n"
            + "  // Gamma correction\n"
            + "  color = pow(color, vec3(1.0/2.2));\n"
            + "  frag = vec4(color, 1.0);\n"
            + "}\n";
}
