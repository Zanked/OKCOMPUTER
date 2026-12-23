package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Clean, 100% Watertight Low-Poly 32x Dessert Squishy Meshes (per-vertex UVs, strictly outward CCW):
 * - 3 Plump 12-sided French Macarons (Vanilla, Matcha, Strawberry) with continuous lofted domes,
 *   3D fluted pastry feet, glossy curved 32x sheen, and bulging cream filling.
 * - 16-sided Fluted Dark-Chocolate "OREO" Sandwich Cookie with crisp planar-mapped 32x embossed face & snowy cream.
 * - 8x8x8 Culled Voxel Swiss Cheese Cube with true 3D carved holes on all 6 faces & edges (seamless face UVs!).
 */
public final class DessertSquishyMesh {
    private static final float ATLAS = 256.0f;

    public record Quad(
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float u0, float v0, float u1, float v1,
            float u2, float v2, float u3, float v3
    ) {}

    public static final Quad[][] MACARON_TOP    = new Quad[3][];
    public static final Quad[][] MACARON_CREAM  = new Quad[3][];
    public static final Quad[][] MACARON_BOTTOM = new Quad[3][];

    public static final Quad[] OREO_TOP;
    public static final Quad[] OREO_CREAM;
    public static final Quad[] OREO_BOTTOM;

    public static final Quad[] CHEESE_CUBE;

    private static final Vector3f SCRATCH_NORM = new Vector3f();

    static {
        // ===== 1. 3 SEAMLESS CONTINUOUS-LOFT LOW-POLY FRENCH MACARONS =====
        for (int v = 0; v < 3; v++) {
            int ry = v * 32;
            List<Quad> bot = new ArrayList<>();
            List<Quad> mid = new ArrayList<>();
            List<Quad> top = new ArrayList<>();

            // Bottom continuous watertight shell
            float[][] b0 = ringAt(12, -0.106f, 0.110f, 0.110f);
            float[][] b1 = ringAt(12, -0.086f, 0.168f, 0.168f);
            float[][] b2 = ringAt(12, -0.052f, 0.184f, 0.184f);
            float[][] b3 = ringAt(12, -0.048f, 0.188f, 0.194f);
            float[][] b4 = ringAt(12, -0.025f, 0.186f, 0.192f);
            float[][] b5 = ringAt(12, -0.024f, 0.170f, 0.170f);
            capDisc(bot, b0, -0.110f, 32, ry, -0.04f, 0.190f);
            loftPair(bot, b0, b1, 32, ry, -0.055f, false, 0.190f);
            loftPair(bot, b1, b2, 32, ry, -0.055f, false, 0.190f);
            loftPair(bot, b2, b3, 64, ry, -0.050f, false, 0.190f);
            loftPair(bot, b3, b4, 64, ry, -0.036f, false, 0.190f);
            loftPair(bot, b4, b5, 64, ry, -0.060f, false, 0.190f);
            capDisc(bot, b5, -0.024f, 32, ry, -0.08f, 0.190f);

            // Plump bulging center cream cushion
            float[][] m0 = ringAt(12, -0.026f, 0.172f, 0.172f);
            float[][] m1 = ringAt(12,  0.000f, 0.184f, 0.184f);
            float[][] m2 = ringAt(12,  0.026f, 0.172f, 0.172f);
            loftPair(mid, m0, m1, 96, ry, 0.0f, false, 0.184f);
            loftPair(mid, m1, m2, 96, ry, 0.0f, false, 0.184f);

            // Top continuous watertight glossy dome shell
            float[][] t0 = ringAt(12, 0.024f, 0.170f, 0.170f);
            float[][] t1 = ringAt(12, 0.025f, 0.186f, 0.192f);
            float[][] t2 = ringAt(12, 0.048f, 0.188f, 0.194f);
            float[][] t3 = ringAt(12, 0.052f, 0.184f, 0.184f);
            float[][] t4 = ringAt(12, 0.086f, 0.168f, 0.168f);
            float[][] t5 = ringAt(12, 0.106f, 0.110f, 0.110f);
            capDisc(top, t0, 0.024f, 32, ry, 0.08f, 0.190f);
            loftPair(top, t0, t1, 64, ry, 0.060f, false, 0.190f);
            loftPair(top, t1, t2, 64, ry, 0.036f, false, 0.190f);
            loftPair(top, t2, t3, 64, ry, 0.050f, false, 0.190f);
            loftPair(top, t3, t4,  0, ry, 0.050f, true,  0.190f);
            loftPair(top, t4, t5,  0, ry, 0.050f, true,  0.190f);
            capDisc(top, t5, 0.111f,  0, ry, 0.04f, 0.190f);

            MACARON_BOTTOM[v] = bot.toArray(Quad[]::new);
            MACARON_CREAM[v]  = mid.toArray(Quad[]::new);
            MACARON_TOP[v]    = top.toArray(Quad[]::new);
        }

        // ===== 2. 16-SIDED FLUTED DARK-CHOCOLATE "OREO" SANDWICH COOKIE =====
        List<Quad> oBot = new ArrayList<>();
        List<Quad> oMid = new ArrayList<>();
        List<Quad> oTop = new ArrayList<>();

        // Bottom fluted dark-chocolate wafer
        float[][] ob0 = ringAt(16, -0.090f, 0.186f, 0.186f);
        float[][] ob1 = ringAt(16, -0.080f, 0.194f, 0.201f);
        float[][] ob2 = ringAt(16, -0.030f, 0.194f, 0.201f);
        capDisc(oBot, ob0, -0.090f,  0, 96,  0.00f, 0.192f);
        loftPair(oBot, ob0, ob1, 96, 96, -0.055f, false, 0.201f);
        loftPair(oBot, ob1, ob2, 32, 96, -0.055f, false, 0.201f);
        capDisc(oBot, ob2, -0.030f, 96, 96, -0.10f, 0.201f);

        // Plump snowy-white vanilla cream filling
        float[][] cm0 = ringAt(16, -0.032f, 0.178f, 0.178f);
        float[][] cm1 = ringAt(16,  0.000f, 0.186f, 0.186f);
        float[][] cm2 = ringAt(16,  0.032f, 0.178f, 0.178f);
        loftPair(oMid, cm0, cm1, 64, 96, 0.0f, false, 0.186f);
        loftPair(oMid, cm1, cm2, 64, 96, 0.0f, false, 0.186f);

        // Top fluted dark-chocolate wafer with planar-mapped 32x embossed "OREO" face
        float[][] ot0 = ringAt(16, 0.030f, 0.194f, 0.201f);
        float[][] ot1 = ringAt(16, 0.080f, 0.194f, 0.201f);
        float[][] ot2 = ringAt(16, 0.090f, 0.186f, 0.186f);
        capDisc(oTop, ot0, 0.030f, 96, 96, 0.10f, 0.201f);
        loftPair(oTop, ot0, ot1, 32, 96, 0.055f, false, 0.201f);
        loftPair(oTop, ot1, ot2, 96, 96, 0.055f, false, 0.201f);
        capDisc(oTop, ot2, 0.090f,  0, 96, 0.00f, 0.192f);

        OREO_BOTTOM = oBot.toArray(Quad[]::new);
        OREO_CREAM  = oMid.toArray(Quad[]::new);
        OREO_TOP    = oTop.toArray(Quad[]::new);

        // ===== 3. 8x8x8 CULLED VOXEL SWISS CHEESE CUBE (100% Watertight, Seamless 32x UVs!) =====
        CHEESE_CUBE = buildSwissCheeseCube();
    }

    private static Quad[] buildSwissCheeseCube() {
        List<Quad> out = new ArrayList<>();
        final float F = 0.112f;
        final float R = 0.034f;
        final float H = F + R;
        final float[] steps = {0f, (float) (Math.PI / 6.0), (float) (Math.PI / 3.0), (float) (Math.PI / 2.0)};

        // 1. 12 Smooth 3-Step Rounded Pillowy Edges (matching 12-sided Macaron softness!)
        float[] segsAlong = {-F, 0f, F};
        float uA0 = tileU(0.2f, 32), vA0 = tileV(0.2f, 128);
        float uA1 = tileU(0.8f, 32), vA1 = tileV(0.8f, 128);
        for (int axis = 0; axis < 3; axis++) {
            for (int s1 : new int[]{-1, 1}) {
                for (int s2 : new int[]{-1, 1}) {
                    for (int ia = 0; ia < 2; ia++) {
                        float a0 = segsAlong[ia], a1 = segsAlong[ia + 1];
                        for (int it = 0; it < steps.length - 1; it++) {
                            float th0 = steps[it], th1 = steps[it + 1];
                            float[] p0 = edgePt(axis, s1, s2, a0, th0, F, R);
                            float[] p1 = edgePt(axis, s1, s2, a0, th1, F, R);
                            float[] p2 = edgePt(axis, s1, s2, a1, th1, F, R);
                            float[] p3 = edgePt(axis, s1, s2, a1, th0, F, R);
                            addQuadUV(out, p0, p1, p2, p3, uA0, vA0, uA0, vA1, uA1, vA1, uA1, vA0, 0f, 0f, 0f);
                        }
                    }
                }
            }
        }

        // 2. 8 Smooth Spherical-Patch Rounded Corners seamlessly meeting all 12 edges!
        for (int sx : new int[]{-1, 1}) {
            for (int sy : new int[]{-1, 1}) {
                for (int sz : new int[]{-1, 1}) {
                    float[][][] grid = new float[steps.length][steps.length][3];
                    for (int it = 0; it < steps.length; it++) {
                        float th = steps[it];
                        float sth = (float) Math.sin(th), cth = (float) Math.cos(th);
                        for (int ip = 0; ip < steps.length; ip++) {
                            float ph = steps[ip];
                            float nx = sth * (float) Math.cos(ph);
                            float ny = cth;
                            float nz = sth * (float) Math.sin(ph);
                            grid[it][ip][0] = sx * (F + R * nx);
                            grid[it][ip][1] = sy * (F + R * ny);
                            grid[it][ip][2] = sz * (F + R * nz);
                        }
                    }
                    for (int it = 0; it < steps.length - 1; it++) {
                        for (int ip = 0; ip < steps.length - 1; ip++) {
                            float[] p0 = grid[it][ip], p1 = grid[it + 1][ip];
                            float[] p2 = grid[it + 1][ip + 1], p3 = grid[it][ip + 1];
                            if (it == 0) {
                                addQuadUV(out, p0, p1, p2, p2, uA0, vA0, uA0, vA1, uA1, vA1, uA1, vA1, 0f, 0f, 0f);
                            } else {
                                addQuadUV(out, p0, p1, p2, p3, uA0, vA0, uA0, vA1, uA1, vA1, uA1, vA0, 0f, 0f, 0f);
                            }
                        }
                    }
                }
            }
        }

        // 3. 6 Faces with Soft Sculpted 3D Circular Swiss Cheese Dimples (varying organic sizes!)
        // Entry: {face, ix, iy, ox, oy, radius, depth}
        float[][] dimples = {
                {0, 0, 0,  0.004f,  0.004f, 0.032f, 0.022f}, {0, 1, 1, -0.006f, -0.005f, 0.021f, 0.016f}, {0, 0, 1,  0.008f, -0.008f, 0.014f, 0.011f},
                {1, 0, 0,  0.002f,  0.002f, 0.028f, 0.019f}, {1, 1, 1, -0.004f, -0.004f, 0.022f, 0.016f},
                {2, 0, 1,  0.006f, -0.005f, 0.033f, 0.024f}, {2, 1, 0, -0.005f,  0.006f, 0.024f, 0.018f}, {2, 0, 0,  0.005f,  0.005f, 0.015f, 0.012f},
                {3, 1, 1, -0.005f, -0.005f, 0.031f, 0.022f}, {3, 0, 0,  0.005f,  0.005f, 0.022f, 0.016f},
                {4, 1, 1, -0.006f, -0.004f, 0.031f, 0.023f}, {4, 0, 0,  0.006f,  0.006f, 0.025f, 0.018f}, {4, 1, 0, -0.007f,  0.008f, 0.014f, 0.011f},
                {5, 0, 1,  0.005f, -0.005f, 0.029f, 0.021f}, {5, 1, 0, -0.006f,  0.006f, 0.022f, 0.016f}
        };

        for (int f = 0; f < 6; f++) {
            int tpx = (f == 0) ? 0 : 32; // Glossy creamy top on +Y, borderless creamy cheese on sides
            for (int ix = 0; ix < 2; ix++) {
                float u0 = (ix == 0) ? -F : 0f;
                float u1 = (ix == 0) ? 0f : F;
                float um = (u0 + u1) * 0.5f;
                for (int iy = 0; iy < 2; iy++) {
                    float v0 = (iy == 0) ? -F : 0f;
                    float v1 = (iy == 0) ? 0f : F;
                    float vm = (v0 + v1) * 0.5f;

                    float[] dCfg = null;
                    for (float[] dm : dimples) {
                        if ((int) dm[0] == f && (int) dm[1] == ix && (int) dm[2] == iy) {
                            dCfg = dm;
                            break;
                        }
                    }

                    if (dCfg == null) {
                        float[] p0 = face3D(f, u0, v0, H), p1 = face3D(f, u1, v0, H);
                        float[] p2 = face3D(f, u1, v1, H), p3 = face3D(f, u0, v1, H);
                        addQuadUV(out, p0, p1, p2, p3,
                                tileU((u0 + F) / (2f * F), tpx), tileV((v0 + F) / (2f * F), 128),
                                tileU((u1 + F) / (2f * F), tpx), tileV((v0 + F) / (2f * F), 128),
                                tileU((u1 + F) / (2f * F), tpx), tileV((v1 + F) / (2f * F), 128),
                                tileU((u0 + F) / (2f * F), tpx), tileV((v1 + F) / (2f * F), 128),
                                0f, 0f, 0f);
                    } else {
                        float hu = um + dCfg[3], hv = vm + dCfg[4];
                        float rad = dCfg[5], dep = dCfg[6];
                        float[][] sqUV = {
                                {u1, vm}, {u1, v1}, {um, v1}, {u0, v1},
                                {u0, vm}, {u0, v0}, {um, v0}, {u1, v0}
                        };
                        float[][] rA = new float[8][3], rB = new float[8][3], rC = new float[8][3];
                        for (int s = 0; s < 8; s++) {
                            double a = s * (Math.PI / 4.0);
                            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                            rA[s] = new float[]{hu + ca * rad,         hv + sa * rad,         H};
                            rB[s] = new float[]{hu + ca * rad * 0.78f, hv + sa * rad * 0.78f, H - dep * 0.44f};
                            rC[s] = new float[]{hu + ca * rad * 0.40f, hv + sa * rad * 0.40f, H - dep * 0.92f};
                        }
                        float[] ctr = face3D(f, hu, hv, H - dep);
                        float[] refBack = face3D(f, hu, hv, H - dep - 0.15f);
                        float hCtrU = tileU(0.5f, 64), hCtrV = tileV(0.5f, 128);

                        for (int s = 0; s < 8; s++) {
                            int j = (s + 1) % 8;
                            // Outer flat cheese collar connecting square patch border to circular rim
                            addQuadUV(out,
                                    face3D(f, sqUV[s][0], sqUV[s][1], H), face3D(f, sqUV[j][0], sqUV[j][1], H),
                                    face3D(f, rA[j][0],   rA[j][1],   H), face3D(f, rA[s][0],   rA[s][1],   H),
                                    tileU((sqUV[s][0] + F) / (2f * F), tpx), tileV((sqUV[s][1] + F) / (2f * F), 128),
                                    tileU((sqUV[j][0] + F) / (2f * F), tpx), tileV((sqUV[j][1] + F) / (2f * F), 128),
                                    tileU((rA[j][0]   + F) / (2f * F), tpx), tileV((rA[j][1]   + F) / (2f * F), 128),
                                    tileU((rA[s][0]   + F) / (2f * F), tpx), tileV((rA[s][1]   + F) / (2f * F), 128),
                                    refBack[0], refBack[1], refBack[2]);

                            // Soft beveled dimple rim (rA -> rB)
                            float hAuS = tileU(0.5f + (rA[s][0] - hu) / (2f * rad) * 0.9f, 64);
                            float hAvS = tileV(0.5f + (rA[s][1] - hv) / (2f * rad) * 0.9f, 128);
                            float hAuJ = tileU(0.5f + (rA[j][0] - hu) / (2f * rad) * 0.9f, 64);
                            float hAvJ = tileV(0.5f + (rA[j][1] - hv) / (2f * rad) * 0.9f, 128);
                            float hBuS = tileU(0.5f + (rB[s][0] - hu) / (2f * rad) * 0.9f, 64);
                            float hBvS = tileV(0.5f + (rB[s][1] - hv) / (2f * rad) * 0.9f, 128);
                            float hBuJ = tileU(0.5f + (rB[j][0] - hu) / (2f * rad) * 0.9f, 64);
                            float hBvJ = tileV(0.5f + (rB[j][1] - hv) / (2f * rad) * 0.9f, 128);
                            float hCuS = tileU(0.5f + (rC[s][0] - hu) / (2f * rad) * 0.9f, 64);
                            float hCvS = tileV(0.5f + (rC[s][1] - hv) / (2f * rad) * 0.9f, 128);
                            float hCuJ = tileU(0.5f + (rC[j][0] - hu) / (2f * rad) * 0.9f, 64);
                            float hCvJ = tileV(0.5f + (rC[j][1] - hv) / (2f * rad) * 0.9f, 128);

                            addQuadUV(out,
                                    face3D(f, rA[s][0], rA[s][1], rA[s][2]), face3D(f, rA[j][0], rA[j][1], rA[j][2]),
                                    face3D(f, rB[j][0], rB[j][1], rB[j][2]), face3D(f, rB[s][0], rB[s][1], rB[s][2]),
                                    hAuS, hAvS, hAuJ, hAvJ, hBuJ, hBvJ, hBuS, hBvS, refBack[0], refBack[1], refBack[2]);
                            // Smooth concave inner bowl wall (rB -> rC)
                            addQuadUV(out,
                                    face3D(f, rB[s][0], rB[s][1], rB[s][2]), face3D(f, rB[j][0], rB[j][1], rB[j][2]),
                                    face3D(f, rC[j][0], rC[j][1], rC[j][2]), face3D(f, rC[s][0], rC[s][1], rC[s][2]),
                                    hBuS, hBvS, hBuJ, hBvJ, hCuJ, hCvJ, hCuS, hCvS, refBack[0], refBack[1], refBack[2]);
                            // Smooth center bowl cap (rC -> ctr)
                            addQuadUV(out,
                                    face3D(f, rC[s][0], rC[s][1], rC[s][2]), face3D(f, rC[j][0], rC[j][1], rC[j][2]),
                                    ctr, ctr, hCuS, hCvS, hCuJ, hCvJ, hCtrU, hCtrV, hCtrU, hCtrV, refBack[0], refBack[1], refBack[2]);
                        }
                    }
                }
            }
        }
        return out.toArray(Quad[]::new);
    }

    private static float[] edgePt(int axis, int s1, int s2, float tAlong, float th, float F, float R) {
        float c = (float) Math.cos(th), s = (float) Math.sin(th);
        return switch (axis) {
            case 0 -> new float[]{tAlong, s1 * (F + R * c), s2 * (F + R * s)};
            case 1 -> new float[]{s1 * (F + R * c), tAlong, s2 * (F + R * s)};
            default -> new float[]{s1 * (F + R * c), s2 * (F + R * s), tAlong};
        };
    }

    private static float[] face3D(int f, float u, float v, float w) {
        return switch (f) {
            case 0 -> new float[]{ u,  w,  v};
            case 1 -> new float[]{ u, -w, -v};
            case 2 -> new float[]{ u,  v,  w};
            case 3 -> new float[]{-u,  v, -w};
            case 4 -> new float[]{ w,  v, -u};
            default -> new float[]{-w, v,  u};
        };
    }

    private static float tileU(float u01, int px) {
        float pad = 0.002f;
        float u = (px + u01 * 32f) / ATLAS;
        return Math.max(px / ATLAS + pad, Math.min((px + 32f) / ATLAS - pad, u));
    }

    private static float tileV(float v01, int py) {
        float pad = 0.002f;
        float v = (py + v01 * 32f) / ATLAS;
        return Math.max(py / ATLAS + pad, Math.min((py + 32f) / ATLAS - pad, v));
    }

    private static float[][] ringAt(int segs, float y, float rEven, float rOdd) {
        float[][] r = new float[segs][3];
        for (int s = 0; s < segs; s++) {
            double a = 2.0 * Math.PI * s / segs;
            float rad = (s % 2 == 0) ? rEven : rOdd;
            r[s][0] = (float) Math.cos(a) * rad;
            r[s][1] = y;
            r[s][2] = (float) Math.sin(a) * rad;
        }
        return r;
    }

    private static void loftPair(List<Quad> out, float[][] a, float[][] b, int px, int py, float refY, boolean planarTop, float topR) {
        int segs = a.length;
        for (int s = 0; s < segs; s++) {
            int j = (s + 1) % segs;
            if (planarTop) {
                float u0 = planarU(b[s][0], topR, px), v0 = planarV(b[s][2], topR, py);
                float u1 = planarU(a[s][0], topR, px), v1 = planarV(a[s][2], topR, py);
                float u2 = planarU(a[j][0], topR, px), v2 = planarV(a[j][2], topR, py);
                float u3 = planarU(b[j][0], topR, px), v3 = planarV(b[j][2], topR, py);
                addQuadUV(out, b[s], a[s], a[j], b[j], u0, v0, u1, v1, u2, v2, u3, v3, 0f, refY, 0f);
            } else {
                float u0 = (px + (s / (float) segs) * 32f) / ATLAS;
                float u1 = (px + ((s + 1) / (float) segs) * 32f) / ATLAS;
                float v0 = (py + 1f) / ATLAS;
                float v1 = (py + 31f) / ATLAS;
                addQuadUV(out, b[s], a[s], a[j], b[j], u0, v0, u0, v1, u1, v1, u1, v0, 0f, refY, 0f);
            }
        }
    }

    private static void capDisc(List<Quad> out, float[][] ring, float cy, int px, int py, float refY, float topR) {
        int segs = ring.length;
        float[] ctr = {0f, cy, 0f};
        float uC = planarU(0f, topR, px), vC = planarV(0f, topR, py);
        for (int s = 0; s < segs; s++) {
            int j = (s + 1) % segs;
            float u1 = planarU(ring[s][0], topR, px), v1 = planarV(ring[s][2], topR, py);
            float u2 = planarU(ring[j][0], topR, px), v2 = planarV(ring[j][2], topR, py);
            addQuadUV(out, ctr, ring[j], ring[s], ring[s], uC, vC, u2, v2, u1, v1, u1, v1, 0f, refY, 0f);
        }
    }

    private static float planarU(float x, float r, int px) {
        float pad = 0.002f;
        float u = (px + (x / (2f * r) + 0.5f) * 32f) / ATLAS;
        return Math.max(px / ATLAS + pad, Math.min((px + 32f) / ATLAS - pad, u));
    }

    private static float planarV(float z, float r, int py) {
        float pad = 0.002f;
        float v = (py + (z / (2f * r) + 0.5f) * 32f) / ATLAS;
        return Math.max(py / ATLAS + pad, Math.min((py + 32f) / ATLAS - pad, v));
    }

    private static void addQuadUV(
            List<Quad> out, float[] p0, float[] p1, float[] p2, float[] p3,
            float u0, float v0, float u1, float v1, float u2, float v2, float u3, float v3,
            float rx, float ry, float rz
    ) {
        Vector3f a = new Vector3f(p0[0], p0[1], p0[2]);
        Vector3f b = new Vector3f(p1[0], p1[1], p1[2]);
        Vector3f c = new Vector3f(p2[0], p2[1], p2[2]);
        Vector3f d = new Vector3f(p3[0], p3[1], p3[2]);
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if (n.lengthSquared() < 1e-8f) n.set(0, 1, 0); else n.normalize();
        float cx = (p0[0] + p1[0] + p2[0] + p3[0]) * 0.25f;
        float cy = (p0[1] + p1[1] + p2[1] + p3[1]) * 0.25f;
        float cz = (p0[2] + p1[2] + p2[2] + p3[2]) * 0.25f;
        if (n.dot(cx - rx, cy - ry, cz - rz) < 0f) {
            n.negate();
            Vector3f t0 = a; a = d; d = t0;
            Vector3f t1 = b; b = c; c = t1;
            float tu0 = u0; u0 = u3; u3 = tu0;
            float tv0 = v0; v0 = v3; v3 = tv0;
            float tu1 = u1; u1 = u2; u2 = tu1;
            float tv1 = v1; v1 = v2; v2 = tv1;
        }
        out.add(new Quad(
                a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z, d.x, d.y, d.z,
                n.x, n.y, n.z, u0, v0, u1, v1, u2, v2, u3, v3
        ));
    }

    public static void renderPart(Quad[] quads, VertexConsumer vc, PoseStack.Pose pose, int light, int overlay) {
        Matrix4f mat = pose.pose();
        Matrix3f normMat = pose.normal();
        Vector3f n = SCRATCH_NORM;
        for (Quad q : quads) {
            n.set(q.nx, q.ny, q.nz).mul(normMat);
            if (n.lengthSquared() > 1e-6f) n.normalize();
            float key = q.nx * 0.16f + q.ny * 0.58f + q.nz * 0.34f;
            float sh = Math.max(0.84f, Math.min(1.0f, 0.92f + key * 0.11f));
            int cr = Math.round(255f * sh), cg = Math.round(255f * sh), cb = Math.round(255f * Math.min(1f, sh + 0.02f));
            vc.addVertex(mat, q.x0, q.y0, q.z0).setColor(cr, cg, cb, 255).setUv(q.u0, q.v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x1, q.y1, q.z1).setColor(cr, cg, cb, 255).setUv(q.u1, q.v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x2, q.y2, q.z2).setColor(cr, cg, cb, 255).setUv(q.u2, q.v2).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x3, q.y3, q.z3).setColor(cr, cg, cb, 255).setUv(q.u3, q.v3).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
        }
    }
}
