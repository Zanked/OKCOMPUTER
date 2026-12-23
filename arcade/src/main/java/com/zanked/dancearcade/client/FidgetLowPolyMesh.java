package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Precomputed, zero-allocation Low-Poly 3D meshes for all 4 Antistress Fidget Toys:
 * 1. Mesh Slime Ball (with 12 dynamic bulging slime droplets!)
 * 2. Rainbow Pop-It (true hollow rounded tray + 16 independent poppable domes, zero Z-fighting!)
 * 3. Taba Cat Paw (plump white-lilac paw cushion + 5 raised soft-pink jelly pads!)
 * 4. Butter Squishy (100% WATERTIGHT, SEAMLESS 7-ring soft-body memory-foam stick with zero cracks!)
 *
 * Uses ONE 128x128 (4x4 grid of 32x32 tiles) texture atlas!
 */
public final class FidgetLowPolyMesh {
    public record Quad(
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float u0, float v0, float u1, float v1
    ) {}

    // 1. Mesh Slime Ball
    public static final Quad[] MESH_BALL;
    public static final Quad[] SLIME_BULGE;
    public static final float[][] SLIME_BULGE_POS = {
            { 0.21f,  0.07f,  0.08f}, {-0.21f,  0.07f,  0.08f},
            { 0.08f,  0.07f,  0.21f}, {-0.08f,  0.07f,  0.21f},
            { 0.08f,  0.07f, -0.21f}, {-0.08f,  0.07f, -0.21f},
            { 0.21f, -0.06f, -0.07f}, {-0.21f, -0.06f, -0.07f},
            { 0.14f, -0.07f,  0.16f}, {-0.14f, -0.07f,  0.16f},
            { 0.00f, -0.11f, -0.19f}, { 0.00f,  0.13f,  0.17f}
    };

    // 2. Rainbow Pop-It (4x4 = 16 bubbles)
    public static final Quad[] POPIT_TRAY;
    public static final Quad[][] POPIT_DOME_UP = new Quad[4][];
    public static final Quad[][] POPIT_DOME_DOWN = new Quad[4][];
    public static final float[][] POPIT_BUBBLE_XZ = new float[16][2];

    // 3. Taba Cat Paw
    public static final Quad[] TABA_PAW;
    public static final Quad[] TABA_PAW_PADS;

    // 4. Butter Squishy (Watertight 7-ring connected soft-body mesh, zero allocation per frame!)
    private static final int BUTTER_RINGS = 7;
    private static final float BUTTER_HX = 0.275f;
    private static final float BUTTER_HY = 0.095f;
    private static final float BUTTER_HZ = 0.095f;
    private static final float BUTTER_BEV = 0.024f;
    private static final float[][] BUTTER_YZ_PROF = {
            { BUTTER_HY - BUTTER_BEV,  BUTTER_HZ},
            { BUTTER_HY,               BUTTER_HZ - BUTTER_BEV},
            { BUTTER_HY,              -BUTTER_HZ + BUTTER_BEV},
            { BUTTER_HY - BUTTER_BEV, -BUTTER_HZ},
            {-BUTTER_HY + BUTTER_BEV, -BUTTER_HZ},
            {-BUTTER_HY,              -BUTTER_HZ + BUTTER_BEV},
            {-BUTTER_HY,               BUTTER_HZ - BUTTER_BEV},
            {-BUTTER_HY + BUTTER_BEV,  BUTTER_HZ}
    };
    private static final float[][][] BUTTER_SCRATCH = new float[BUTTER_RINGS][8][3];
    private static final float[] BUTTER_CAP0 = new float[3];
    private static final float[] BUTTER_CAP1 = new float[3];

    // 5. Chocolate Bar Squishy (3x5 beveled milk chocolate bar, zero-allocation soft-body!)
    private static final float CHOC_HX = 0.148f;
    private static final float CHOC_HZ = 0.245f;
    private static final float CHOC_Y_BOT = -0.042f;
    private static final float CHOC_Y_MID =  0.008f;
    private static final float CHOC_Y_TOP =  0.048f;
    private static final float[] CHOC_XS = {-CHOC_HX, -CHOC_HX / 3.0f, CHOC_HX / 3.0f, CHOC_HX};
    private static final float[] CHOC_ZS = {-CHOC_HZ, -CHOC_HZ * 0.6f, -CHOC_HZ * 0.2f, CHOC_HZ * 0.2f, CHOC_HZ * 0.6f, CHOC_HZ};
    private static final float[] CP0 = new float[3], CP1 = new float[3], CP2 = new float[3], CP3 = new float[3], CREF = new float[3];

    private static final Vector3f SCRATCH_NORM = new Vector3f();
    private static final Vector3f SCRATCH_E1 = new Vector3f();
    private static final Vector3f SCRATCH_E2 = new Vector3f();

    static {
        // ===== 1. MESH SLIME BALL =====
        List<Quad> meshBall = new ArrayList<>();
        addSphere(meshBall, 0f, 0f, 0f, 0.22f, 0.21f, 0.22f, 12, 7, 0);
        float[][] c0 = ovalYAt(8, 0f, 0.195f, 0f, 0.068f, 0.068f);
        float[][] c1 = ovalYAt(8, 0f, 0.252f, 0f, 0.072f, 0.072f);
        float[][] c2 = ovalYAt(8, 0f, 0.268f, 0f, 0.056f, 0.056f);
        loft(meshBall, new float[][][]{c0, c1, c2}, 1, true, 0f, 0.22f, 0f);
        capRing(meshBall, c2, new float[]{0f, 0.270f, 0f}, 1, true, 0f, 0.22f, 0f);
        MESH_BALL = meshBall.toArray(Quad[]::new);

        List<Quad> bulge = new ArrayList<>();
        addSphere(bulge, 0f, 0f, 0f, 0.068f, 0.068f, 0.068f, 8, 5, 2);
        SLIME_BULGE = bulge.toArray(Quad[]::new);

        // ===== 2. RAINBOW POP-IT =====
        List<Quad> tray = new ArrayList<>();
        float[][] outBot = roundedRect(-0.048f, 0.235f, 0.235f, 0.052f, 2);
        float[][] outMid = roundedRect( 0.000f, 0.250f, 0.250f, 0.058f, 2);
        float[][] outTop = roundedRect( 0.048f, 0.235f, 0.235f, 0.052f, 2);
        float[][] inTop  = roundedRect( 0.048f, 0.200f, 0.200f, 0.032f, 2);
        float[][] inWallT= roundedRect( 0.024f, 0.200f, 0.200f, 0.032f, 2);
        float[][] inBot  = roundedRect(-0.048f, 0.200f, 0.200f, 0.032f, 2);
        float[][] inWallB= roundedRect(-0.024f, 0.200f, 0.200f, 0.032f, 2);

        loft(tray, new float[][][]{outBot, outMid, outTop}, 12, true, 0f, 0f, 0f);
        loft(tray, new float[][][]{outTop, inTop}, 12, true, 0f, -0.2f, 0f);
        loft(tray, new float[][][]{inTop, inWallT}, 12, true, 0f, 0.036f, 0f);
        loft(tray, new float[][][]{inBot, outBot}, 12, true, 0f, 0.2f, 0f);
        loft(tray, new float[][][]{inWallB, inBot}, 12, true, 0f, -0.036f, 0f);

        int[] rowTiles = {4, 5, 6, 7};
        for (int row = 0; row < 4; row++) {
            float z0 = -0.198f + row * 0.099f;
            float z1 = z0 + 0.099f;
            int tile = rowTiles[row];
            addQuad(tray, new float[]{-0.198f, 0.024f, z0}, new float[]{-0.198f, 0.024f, z1}, new float[]{0.198f, 0.024f, z1}, new float[]{0.198f, 0.024f, z0}, tile, 0f, -0.2f, 0f);
            addQuad(tray, new float[]{-0.198f, -0.024f, z1}, new float[]{-0.198f, -0.024f, z0}, new float[]{0.198f, -0.024f, z0}, new float[]{0.198f, -0.024f, z1}, tile, 0f, 0.2f, 0f);

            List<Quad> up = new ArrayList<>();
            addDome(up, 0f, 0.024f, 0f, 0.039f, 0.039f, 0.044f, 8, tile);
            POPIT_DOME_UP[row] = up.toArray(Quad[]::new);

            List<Quad> down = new ArrayList<>();
            addDome(down, 0f, 0.024f, 0f, 0.036f, 0.036f, -0.018f, 8, tile);
            addDome(down, 0f, -0.024f, 0f, 0.039f, 0.039f, -0.042f, 8, tile);
            POPIT_DOME_DOWN[row] = down.toArray(Quad[]::new);

            for (int col = 0; col < 4; col++) {
                int idx = row * 4 + col;
                POPIT_BUBBLE_XZ[idx][0] = -0.145f + col * 0.0966f;
                POPIT_BUBBLE_XZ[idx][1] = (z0 + z1) * 0.5f;
            }
        }
        POPIT_TRAY = tray.toArray(Quad[]::new);

        // ===== 3. TABA CAT PAW SQUISHY (Silky White Base + Translucent Pink Jelly Toe Beans!) =====
        List<Quad> paw = new ArrayList<>();
        List<Quad> pads = new ArrayList<>();
        addSphere(paw, 0f, 0f, 0.055f, 0.225f, 0.082f, 0.185f, 12, 6, 3);
        float[][] toes = {{-0.175f, -0.075f}, {-0.064f, -0.160f}, {0.064f, -0.160f}, {0.175f, -0.075f}};
        for (float[] toe : toes) {
            addSphere(paw,  toe[0], 0.002f, toe[1], 0.078f, 0.072f, 0.082f, 10, 5, 3);
            addSphere(pads, toe[0], 0.066f, toe[1], 0.046f, 0.028f, 0.052f, 8, 4, 8);
        }
        addSphere(pads,  0.000f, 0.078f, 0.055f, 0.105f, 0.030f, 0.082f, 10, 4, 8);
        addSphere(pads, -0.056f, 0.074f, 0.095f, 0.064f, 0.028f, 0.056f, 8, 4, 8);
        addSphere(pads,  0.056f, 0.074f, 0.095f, 0.064f, 0.028f, 0.056f, 8, 4, 8);
        TABA_PAW = paw.toArray(Quad[]::new);
        TABA_PAW_PADS = pads.toArray(Quad[]::new);
    }

    /**
     * Renders a 100% WATERTIGHT, SEAMLESS 7-ring soft-body Butter Squishy stick!
     * Smooth memory-foam thumb indent in the center + volume-preserving side cushion bulge,
     * with zero cracks, zero floating slices, and zero heap allocations per frame.
     */
    public static void renderButterSoftBody(float squish, VertexConsumer vc, PoseStack.Pose pose, int light, int overlay) {
        float sq = Math.max(0.0f, Math.min(1.15f, squish));
        float xStretch = 1.0f + sq * 0.085f;

        // 1. Compute smoothly deformed vertices for all 7 connected rings
        for (int i = 0; i < BUTTER_RINGS; i++) {
            float u = i / (float) (BUTTER_RINGS - 1); // 0.0 .. 1.0
            float xn = (u - 0.5f) * 2.0f;             // -1.0 .. +1.0
            float press = (float) Math.exp(-(xn * xn) * 2.8) * sq;
            float endTaper = (i == 0 || i == BUTTER_RINGS - 1) ? 0.91f : 1.0f;
            float x = xn * BUTTER_HX * xStretch;

            for (int k = 0; k < 8; k++) {
                float y = BUTTER_YZ_PROF[k][0] * endTaper;
                float z = BUTTER_YZ_PROF[k][1] * endTaper;
                // Top presses softly into a plush thumb dimple; bottom stays cradled; sides puff out gently!
                if (y > 0f) {
                    y = y * (1.0f - press * 0.46f);
                } else {
                    y = y * (1.0f - press * 0.14f);
                }
                z = z * (1.0f + press * 0.22f);
                y -= press * 0.013f;

                BUTTER_SCRATCH[i][k][0] = x;
                BUTTER_SCRATCH[i][k][1] = y;
                BUTTER_SCRATCH[i][k][2] = z;
            }
        }

        Matrix4f mat = pose.pose();
        Matrix3f normMat = pose.normal();

        // 2. Emit 6 seamless lofted segments (8 quads per segment = 48 quads)
        for (int s = 0; s < BUTTER_RINGS - 1; s++) {
            float[][] r0 = BUTTER_SCRATCH[s];
            float[][] r1 = BUTTER_SCRATCH[s + 1];
            float uFrac0 = s / (float) (BUTTER_RINGS - 1);
            float uFrac1 = (s + 1) / (float) (BUTTER_RINGS - 1);
            float segMidX = (r0[0][0] + r1[0][0]) * 0.5f;

            for (int k = 0; k < 8; k++) {
                int kn = (k + 1) % 8;
                boolean isFrontLabel = (k == 7);
                boolean isBackLabel  = (k == 3);
                int tile = (isFrontLabel || isBackLabel) ? 9 : ((k == 1) ? 13 : 10);

                if (isFrontLabel) {
                    emitDeformedQuad(vc, mat, normMat, r0[kn], r0[k], r1[k], r1[kn], tile, uFrac0, uFrac1, segMidX, 0f, 0f, light, overlay);
                } else if (isBackLabel) {
                    emitDeformedQuad(vc, mat, normMat, r1[k], r1[kn], r0[kn], r0[k], tile, 1.0f - uFrac1, 1.0f - uFrac0, segMidX, 0f, 0f, light, overlay);
                } else {
                    emitDeformedQuad(vc, mat, normMat, r0[k], r0[kn], r1[kn], r1[k], tile, 0.0f, 1.0f, segMidX, 0f, 0f, light, overlay);
                }
            }
        }

        // 3. Emit folded-wrapper end caps (16 triangles, tile 11)
        float xLeft  = BUTTER_SCRATCH[0][0][0];
        float xRight = BUTTER_SCRATCH[BUTTER_RINGS - 1][0][0];
        BUTTER_CAP0[0] = xLeft - 0.004f;  BUTTER_CAP0[1] = 0f; BUTTER_CAP0[2] = 0f;
        BUTTER_CAP1[0] = xRight + 0.004f; BUTTER_CAP1[1] = 0f; BUTTER_CAP1[2] = 0f;
        float[][] endL = BUTTER_SCRATCH[0];
        float[][] endR = BUTTER_SCRATCH[BUTTER_RINGS - 1];
        for (int k = 0; k < 8; k++) {
            int kn = (k + 1) % 8;
            emitDeformedQuad(vc, mat, normMat, BUTTER_CAP0, endL[kn], endL[k], endL[k], 11, 0f, 1f, xLeft + 0.05f, 0f, 0f, light, overlay);
            emitDeformedQuad(vc, mat, normMat, BUTTER_CAP1, endR[k], endR[kn], endR[kn], 11, 0f, 1f, xRight - 0.05f, 0f, 0f, light, overlay);
        }
    }

    /**
     * Renders a 100% WATERTIGHT, SEAMLESS 3x5 Beveled Milk Chocolate Bar Squishy!
     * Exact match to the classic 15-square beveled chocolate bar; when squeezed, all 15 pips &
     * base flex and dimple smoothly into plush slow-rising foam with zero cracks or allocations.
     */
    public static void renderChocolateSoftBody(float squish, VertexConsumer vc, PoseStack.Pose pose, int light, int overlay) {
        float sq = Math.max(0.0f, Math.min(1.15f, squish));
        Matrix4f mat = pose.pose();
        Matrix3f normMat = pose.normal();

        // 1. Subdivided 3x5 Base Deck (groove floor + underside)
        for (int ix = 0; ix < 3; ix++) {
            float x0 = CHOC_XS[ix], x1 = CHOC_XS[ix + 1];
            float mx = (x0 + x1) * 0.5f;
            for (int iz = 0; iz < 5; iz++) {
                float z0 = CHOC_ZS[iz], z1 = CHOC_ZS[iz + 1];
                float mz = (z0 + z1) * 0.5f;
                // Groove top deck (tile 15 deep cocoa)
                emitChocQuad(vc, mat, normMat, sq, x0, CHOC_Y_MID, z0, x0, CHOC_Y_MID, z1, x1, CHOC_Y_MID, z1, x1, CHOC_Y_MID, z0, 15, mx, -0.20f, mz, light, overlay);
                // Underside (tile 15)
                emitChocQuad(vc, mat, normMat, sq, x0, CHOC_Y_BOT, z1, x0, CHOC_Y_BOT, z0, x1, CHOC_Y_BOT, z0, x1, CHOC_Y_BOT, z1, 15, mx,  0.20f, mz, light, overlay);
            }
        }

        // 2. Outer Base Walls (subdivided along grid so edges bend seamlessly!)
        for (int ix = 0; ix < 3; ix++) {
            float x0 = CHOC_XS[ix], x1 = CHOC_XS[ix + 1];
            float mx = (x0 + x1) * 0.5f;
            emitChocQuad(vc, mat, normMat, sq, x0, CHOC_Y_MID, -CHOC_HZ, x1, CHOC_Y_MID, -CHOC_HZ, x1, CHOC_Y_BOT, -CHOC_HZ, x0, CHOC_Y_BOT, -CHOC_HZ, 15, mx, -0.02f, 0f, light, overlay);
            emitChocQuad(vc, mat, normMat, sq, x1, CHOC_Y_MID,  CHOC_HZ, x0, CHOC_Y_MID,  CHOC_HZ, x0, CHOC_Y_BOT,  CHOC_HZ, x1, CHOC_Y_BOT,  CHOC_HZ, 15, mx, -0.02f, 0f, light, overlay);
        }
        for (int iz = 0; iz < 5; iz++) {
            float z0 = CHOC_ZS[iz], z1 = CHOC_ZS[iz + 1];
            float mz = (z0 + z1) * 0.5f;
            emitChocQuad(vc, mat, normMat, sq, -CHOC_HX, CHOC_Y_MID, z1, -CHOC_HX, CHOC_Y_MID, z0, -CHOC_HX, CHOC_Y_BOT, z0, -CHOC_HX, CHOC_Y_BOT, z1, 15, 0f, -0.02f, mz, light, overlay);
            emitChocQuad(vc, mat, normMat, sq,  CHOC_HX, CHOC_Y_MID, z0,  CHOC_HX, CHOC_Y_MID, z1,  CHOC_HX, CHOC_Y_BOT, z1,  CHOC_HX, CHOC_Y_BOT, z0, 15, 0f, -0.02f, mz, light, overlay);
        }

        // 3. 15 Beveled Trapezoidal Chocolate Pips (3 cols x 5 rows)
        final float gap = 0.0055f;
        final float bev = 0.0155f;
        for (int ix = 0; ix < 3; ix++) {
            float bx0 = CHOC_XS[ix] + gap, bx1 = CHOC_XS[ix + 1] - gap;
            float tx0 = bx0 + bev, tx1 = bx1 - bev;
            float cx = (bx0 + bx1) * 0.5f;
            for (int iz = 0; iz < 5; iz++) {
                float bz0 = CHOC_ZS[iz] + gap, bz1 = CHOC_ZS[iz + 1] - gap;
                float tz0 = bz0 + bev, tz1 = bz1 - bev;
                float cz = (bz0 + bz1) * 0.5f;

                // Flat glossy-matte milk chocolate top (tile 14)
                emitChocQuad(vc, mat, normMat, sq, tx0, CHOC_Y_TOP, tz0, tx0, CHOC_Y_TOP, tz1, tx1, CHOC_Y_TOP, tz1, tx1, CHOC_Y_TOP, tz0, 14, cx, CHOC_Y_BOT, cz, light, overlay);
                // 4 Crisp sloped bevel sides (tile 15 deep cocoa)
                emitChocQuad(vc, mat, normMat, sq, tx0, CHOC_Y_TOP, tz1, bx0, CHOC_Y_MID, bz1, bx1, CHOC_Y_MID, bz1, tx1, CHOC_Y_TOP, tz1, 15, cx, CHOC_Y_MID, cz, light, overlay);
                emitChocQuad(vc, mat, normMat, sq, tx1, CHOC_Y_TOP, tz0, bx1, CHOC_Y_MID, bz0, bx0, CHOC_Y_MID, bz0, tx0, CHOC_Y_TOP, tz0, 15, cx, CHOC_Y_MID, cz, light, overlay);
                emitChocQuad(vc, mat, normMat, sq, tx0, CHOC_Y_TOP, tz0, bx0, CHOC_Y_MID, bz0, bx0, CHOC_Y_MID, bz1, tx0, CHOC_Y_TOP, tz1, 15, cx, CHOC_Y_MID, cz, light, overlay);
                emitChocQuad(vc, mat, normMat, sq, tx1, CHOC_Y_TOP, tz1, bx1, CHOC_Y_MID, bz1, bx1, CHOC_Y_MID, bz0, tx1, CHOC_Y_TOP, tz0, 15, cx, CHOC_Y_MID, cz, light, overlay);
            }
        }
    }

    private static void deformChoc(float x, float y, float z, float sq, float[] out) {
        if (sq <= 1e-5f) {
            out[0] = x; out[1] = y; out[2] = z;
            return;
        }
        float nx = x / CHOC_HX;
        float nz = z / CHOC_HZ;
        float press = (float) Math.exp(-(nx * nx * 1.15 + nz * nz * 2.15)) * sq;
        float x2 = x * (1.0f + press * 0.12f + sq * 0.03f);
        float z2 = z * (1.0f + press * 0.10f + sq * 0.035f);
        float y2 = y;
        if (y > CHOC_Y_BOT) {
            // Strictly monotonic vertical compression -> pip tops ALWAYS stay above pip base (ZERO normal inversion!)
            y2 = CHOC_Y_BOT + (y - CHOC_Y_BOT) * (1.0f - press * 0.42f);
        }
        y2 -= press * 0.010f;
        y2 += (nz * nz) * sq * 0.012f;
        out[0] = x2; out[1] = y2; out[2] = z2;
    }

    private static void emitChocQuad(
            VertexConsumer vc, Matrix4f mat, Matrix3f normMat, float sq,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3,
            int tile, float rx, float ry, float rz, int light, int overlay
    ) {
        deformChoc(x0, y0, z0, sq, CP0);
        deformChoc(x1, y1, z1, sq, CP1);
        deformChoc(x2, y2, z2, sq, CP2);
        deformChoc(x3, y3, z3, sq, CP3);
        // Deform interior reference point identically so squished pip normals NEVER flip upside-down & darken!
        if (ry >= CHOC_Y_BOT - 0.02f && ry <= CHOC_Y_TOP + 0.02f) {
            deformChoc(rx, ry, rz, sq, CREF);
        } else {
            CREF[0] = rx; CREF[1] = ry; CREF[2] = rz;
        }
        emitDeformedQuad(vc, mat, normMat, CP0, CP1, CP2, CP3, tile, 0.0f, 1.0f, CREF[0], CREF[1], CREF[2], light, overlay);
    }

    private static void emitDeformedQuad(
            VertexConsumer vc, Matrix4f mat, Matrix3f normMat,
            float[] p0, float[] p1, float[] p2, float[] p3,
            int tile, float uFrac0, float uFrac1,
            float rx, float ry, float rz, int light, int overlay
    ) {
        SCRATCH_E1.set(p1[0] - p0[0], p1[1] - p0[1], p1[2] - p0[2]);
        SCRATCH_E2.set(p2[0] - p0[0], p2[1] - p0[1], p2[2] - p0[2]);
        SCRATCH_NORM.set(SCRATCH_E1).cross(SCRATCH_E2);
        if (SCRATCH_NORM.lengthSquared() < 1e-8f) SCRATCH_NORM.set(0, 1, 0);
        else SCRATCH_NORM.normalize();

        float cx = (p0[0] + p1[0] + p2[0] + p3[0]) * 0.25f;
        float cy = (p0[1] + p1[1] + p2[1] + p3[1]) * 0.25f;
        float cz = (p0[2] + p1[2] + p2[2] + p3[2]) * 0.25f;
        if (SCRATCH_NORM.dot(cx - rx, cy - ry, cz - rz) < 0f) SCRATCH_NORM.negate();
        SCRATCH_NORM.mul(normMat);
        if (SCRATCH_NORM.lengthSquared() > 1e-6f) SCRATCH_NORM.normalize();

        int col = tile % 4, row = tile / 4;
        float pad = 0.004f;
        float tileU0 = col * 0.25f + pad;
        float tileW  = 0.25f - pad * 2f;
        float u0 = tileU0 + tileW * uFrac0;
        float u1 = tileU0 + tileW * uFrac1;
        float v0 = row * 0.25f + pad;
        float v1 = (row + 1) * 0.25f - pad;

        vc.addVertex(mat, p0[0], p0[1], p0[2]).setColor(255, 255, 255, 255).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(SCRATCH_NORM.x, SCRATCH_NORM.y, SCRATCH_NORM.z);
        vc.addVertex(mat, p1[0], p1[1], p1[2]).setColor(255, 255, 255, 255).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(SCRATCH_NORM.x, SCRATCH_NORM.y, SCRATCH_NORM.z);
        vc.addVertex(mat, p2[0], p2[1], p2[2]).setColor(255, 255, 255, 255).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(SCRATCH_NORM.x, SCRATCH_NORM.y, SCRATCH_NORM.z);
        vc.addVertex(mat, p3[0], p3[1], p3[2]).setColor(255, 255, 255, 255).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(SCRATCH_NORM.x, SCRATCH_NORM.y, SCRATCH_NORM.z);
    }

    public static void renderPart(Quad[] quads, VertexConsumer vc, PoseStack.Pose pose, int light, int overlay) {
        Matrix4f mat = pose.pose();
        Matrix3f normMat = pose.normal();
        Vector3f n = SCRATCH_NORM;
        for (Quad q : quads) {
            n.set(q.nx, q.ny, q.nz).mul(normMat);
            if (n.lengthSquared() > 1e-6f) n.normalize();
            float key = q.nx * 0.20f + q.ny * 0.65f + q.nz * 0.40f;
            float sh = Math.max(0.82f, Math.min(1.0f, 0.91f + key * 0.13f));
            int cr = Math.round(255f * sh);
            int cg = Math.round(255f * sh);
            int cb = Math.round(255f * Math.min(1.0f, sh + 0.025f));
            vc.addVertex(mat, q.x0, q.y0, q.z0).setColor(cr, cg, cb, 255).setUv(q.u0, q.v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x1, q.y1, q.z1).setColor(cr, cg, cb, 255).setUv(q.u0, q.v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x2, q.y2, q.z2).setColor(cr, cg, cb, 255).setUv(q.u1, q.v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x3, q.y3, q.z3).setColor(cr, cg, cb, 255).setUv(q.u1, q.v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
        }
    }

    private static void addSphere(List<Quad> out, float cx, float cy, float cz, float rx, float ry, float rz, int segs, int rings, int tile) {
        float[][][] ringArr = new float[rings - 1][segs][3];
        for (int r = 1; r < rings; r++) {
            double phi = Math.PI * r / rings;
            float y = cy - (float) Math.cos(phi) * ry;
            float rad = (float) Math.sin(phi);
            for (int s = 0; s < segs; s++) {
                double theta = 2.0 * Math.PI * s / segs;
                ringArr[r - 1][s] = new float[]{cx + (float) Math.cos(theta) * rx * rad, y, cz + (float) Math.sin(theta) * rz * rad};
            }
        }
        loft(out, ringArr, tile, true, cx, cy, cz);
        float[] bot = {cx, cy - ry, cz};
        float[] top = {cx, cy + ry, cz};
        for (int s = 0; s < segs; s++) {
            int j = (s + 1) % segs;
            addTri(out, bot, ringArr[0][j], ringArr[0][s], tile, cx, cy, cz);
            addTri(out, top, ringArr[rings - 2][s], ringArr[rings - 2][j], tile, cx, cy, cz);
        }
    }

    private static void addDome(List<Quad> out, float cx, float cy, float cz, float rx, float rz, float h, int segs, int tile) {
        float[][] r0 = ovalYAt(segs, cx, cy, cz, rx, rz);
        float[][] r1 = ovalYAt(segs, cx, cy + h * 0.65f, cz, rx * 0.72f, rz * 0.72f);
        float[][] r2 = ovalYAt(segs, cx, cy + h, cz, rx * 0.28f, rz * 0.28f);
        float refY = cy;
        loft(out, new float[][][]{r0, r1, r2}, tile, true, cx, refY, cz);
        capRing(out, r2, new float[]{cx, cy + h * 1.04f, cz}, tile, h > 0, cx, refY, cz);
    }

    private static float[][] roundedRect(float y, float hx, float hz, float r, int segCorner) {
        List<float[]> pts = new ArrayList<>();
        float[][] corners = {
                { hx - r,  hz - r, 0f},
                {-hx + r,  hz - r, 90f},
                {-hx + r, -hz + r, 180f},
                { hx - r, -hz + r, 270f}
        };
        for (float[] c : corners) {
            for (int k = 0; k <= segCorner; k++) {
                double a = Math.toRadians(c[2] + k * (90.0 / segCorner));
                pts.add(new float[]{c[0] + (float) Math.cos(a) * r, y, c[1] + (float) Math.sin(a) * r});
            }
        }
        return pts.toArray(float[][]::new);
    }

    private static float[][] ovalYAt(int n, float cx, float y, float cz, float rx, float rz) {
        float[][] out = new float[n][3];
        for (int i = 0; i < n; i++) {
            double a = 2.0 * Math.PI * i / n;
            out[i] = new float[]{cx + (float) Math.cos(a) * rx, y, cz + (float) Math.sin(a) * rz};
        }
        return out;
    }

    private static void loft(List<Quad> out, float[][][] rings, int tile, boolean closed, float rx, float ry, float rz) {
        for (int r = 0; r < rings.length - 1; r++) {
            float[][] a = rings[r], b = rings[r + 1];
            int count = closed ? a.length : a.length - 1;
            for (int i = 0; i < count; i++) {
                int j = (i + 1) % a.length;
                addQuad(out, b[i], a[i], a[j], b[j], tile, rx, ry, rz);
            }
        }
    }

    private static void capRing(List<Quad> out, float[][] ring, float[] center, int tile, boolean flip, float rx, float ry, float rz) {
        for (int i = 0; i < ring.length; i++) {
            int j = (i + 1) % ring.length;
            if (flip) addTri(out, center, ring[i], ring[j], tile, rx, ry, rz);
            else      addTri(out, center, ring[j], ring[i], tile, rx, ry, rz);
        }
    }

    private static void addQuad(List<Quad> out, float[] p0, float[] p1, float[] p2, float[] p3, int tile, float rx, float ry, float rz) {
        Vector3f v0 = new Vector3f(p0[0], p0[1], p0[2]);
        Vector3f v1 = new Vector3f(p1[0], p1[1], p1[2]);
        Vector3f v2 = new Vector3f(p2[0], p2[1], p2[2]);
        Vector3f v3 = new Vector3f(p3[0], p3[1], p3[2]);
        Vector3f n = new Vector3f(v1).sub(v0).cross(new Vector3f(v2).sub(v0));
        if (n.lengthSquared() < 1e-8f) n.set(0, 1, 0);
        else n.normalize();
        float cx = (p0[0] + p1[0] + p2[0] + p3[0]) * 0.25f;
        float cy = (p0[1] + p1[1] + p2[1] + p3[1]) * 0.25f;
        float cz = (p0[2] + p1[2] + p2[2] + p3[2]) * 0.25f;
        if (n.dot(cx - rx, cy - ry, cz - rz) < 0) {
            n.negate();
            Vector3f t0 = v0; v0 = v3; v3 = t0;
            Vector3f t1 = v1; v1 = v2; v2 = t1;
        }

        int col = tile % 4, row = tile / 4;
        float pad = 0.004f;
        float u0 = col * 0.25f + pad, u1 = (col + 1) * 0.25f - pad;
        float v0t = row * 0.25f + pad, v1t = (row + 1) * 0.25f - pad;
        out.add(new Quad(v0.x, v0.y, v0.z, v1.x, v1.y, v1.z, v2.x, v2.y, v2.z, v3.x, v3.y, v3.z, n.x, n.y, n.z, u0, v0t, u1, v1t));
    }

    private static void addTri(List<Quad> out, float[] p0, float[] p1, float[] p2, int tile, float rx, float ry, float rz) {
        addQuad(out, p0, p1, p2, p2, tile, rx, ry, rz);
    }
}
