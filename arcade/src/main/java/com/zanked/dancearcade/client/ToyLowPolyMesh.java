package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Precomputed, zero-allocation Low-Poly 3D meshes for:
 * - Squeaky Toy Hammer (mapped to whac_atlas.png)
 * - 4 Minecraft Mob-Head 32x Bubble Wands (mapped to 128x128 bubble_wand_atlas.png with EXACT 1:1 square pixels!)
 * - Iridescent Low-Poly Soap Bubble Sphere (unit radius)
 */
public final class ToyLowPolyMesh {
    public record Quad(
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float u0, float v0, float u1, float v1
    ) {}

    public static final Quad[] HAMMER_HANDLE;
    public static final Quad[] HAMMER_HEAD_LEFT;
    public static final Quad[] HAMMER_HEAD_RIGHT;

    // 4 Mob-Head 32x Bubble Wands (0=Pink Chicken, 1=Mint Calico Cat, 2=Yellow Creeper, 3=Blue Enderman)
    public static final Quad[][] BUBBLE_WANDS = new Quad[4][];
    public static final Quad[] SOAP_BUBBLE;

    private static final Vector3f SCRATCH_NORM = new Vector3f();

    static {
        // ===== 1. SQUEAKY TOY HAMMER =====
        List<Quad> handle = new ArrayList<>();
        float[][] hSpecs = {
                {-0.26f, 0.016f}, {-0.23f, 0.032f}, {-0.20f, 0.025f}, {-0.16f, 0.044f},
                {-0.08f, 0.046f}, {-0.02f, 0.038f}, { 0.01f, 0.028f}, { 0.14f, 0.028f}, { 0.18f, 0.032f}
        };
        float[][][] hRings = new float[hSpecs.length][][];
        for (int i = 0; i < hSpecs.length; i++) hRings[i] = ovalYAt(8, 0f, hSpecs[i][0], 0f, hSpecs[i][1], hSpecs[i][1]);
        loft(handle, hRings, 1, true, 0f, -0.05f, 0f, 8);
        capRing(handle, hRings[0], new float[]{0f, -0.268f, 0f}, 1, false, 0f, 0f, 0f, 8);
        capRing(handle, hRings[hRings.length - 1], new float[]{0f, 0.185f, 0f}, 1, true, 0f, 0f, 0f, 8);

        float[][] hubSpecs = {{-0.072f, 0.072f}, {-0.058f, 0.082f}, {0.058f, 0.082f}, {0.072f, 0.072f}};
        float[][][] hubRings = new float[hubSpecs.length][][];
        for (int i = 0; i < hubSpecs.length; i++) hubRings[i] = ovalXAt(10, hubSpecs[i][0], 0.20f, 0f, hubSpecs[i][1], hubSpecs[i][1]);
        loft(handle, hubRings, 1, true, 0f, 0.20f, 0f, 8);
        HAMMER_HANDLE = handle.toArray(Quad[]::new);

        float[] xs = {0.000f, 0.020f, 0.037f, 0.054f, 0.072f, 0.090f, 0.107f, 0.127f, 0.138f};
        float[] rs = {0.074f, 0.087f, 0.074f, 0.087f, 0.074f, 0.089f, 0.089f, 0.076f, 0.050f};
        List<Quad> headR = new ArrayList<>();
        List<Quad> headL = new ArrayList<>();
        float[][][] rr = new float[xs.length][][];
        float[][][] rl = new float[xs.length][][];
        for (int i = 0; i < xs.length; i++) {
            rr[i] = ovalXAt(10,  xs[i], 0f, 0f, rs[i], rs[i]);
            rl[i] = ovalXAt(10, -xs[xs.length - 1 - i], 0f, 0f, rs[xs.length - 1 - i], rs[xs.length - 1 - i]);
        }
        loft(headR, rr, 11, true, 0.05f, 0f, 0f, 8);
        capRing(headR, rr[rr.length - 1], new float[]{0.142f, 0f, 0f}, 11, true, 0.05f, 0f, 0f, 8);
        loft(headL, rl, 11, true, -0.05f, 0f, 0f, 8);
        capRing(headL, rl[0], new float[]{-0.142f, 0f, 0f}, 11, false, -0.05f, 0f, 0f, 8);
        HAMMER_HEAD_RIGHT = headR.toArray(Quad[]::new);
        HAMMER_HEAD_LEFT = headL.toArray(Quad[]::new);

        // ===== 2. 4 MINECRAFT MOB-HEAD BUBBLE WANDS (128x128 atlas, EXACT 1.000:1.000 SQUARE PIXELS!) =====
        // Scale: 1 pixel = 0.008 world units -> 16px head = 0.128 cube; 4x32px tube facet = 0.0337 x 0.270!
        for (int v = 0; v < 4; v++) {
            List<Quad> w = new ArrayList<>();
            int ox = v * 32;

            // Bottom foot nub: r=0.032, h=0.024 -> 4x3 px per facet!
            addOctCylPx128(w, -0.244f, -0.220f, 0.032f, ox, 38, 3, true, false);
            // Main 8-sided bubble tube: r=0.044 (facet=0.0337), h=0.270 (1:8.0) -> 4x32 px per facet (EXACT 1:8.0!)
            addOctCylPx128(w, -0.220f,  0.050f, 0.044f, ox,  0, 32, true, false);
            // Chunky collar: r=0.056 (facet=0.0428), h=0.064 (4:6.0) -> 4x6 px per facet (EXACT 4:6.0!)
            addOctCylPx128(w,  0.050f,  0.114f, 0.056f, ox, 32,  6, true, true);

            // Square 16x16 Minecraft Mob Head Cube (0.128 x 0.128 x 0.128 -> 1px = 0.008 exact match to tube!)
            int headY = 64 + v * 16;
            addMobHeadCubePx128(w, -0.064f, 0.114f, -0.064f, 0.064f, 0.242f, 0.064f, 0, headY, 16, headY);

            if (v == 0) {
                // CHICKEN: protruding square orange beak + red wattle (exact 1:1 pixel ratio!)
                addMobHeadCubePx128(w, -0.036f, 0.146f, 0.064f, 0.036f, 0.172f, 0.100f, 32, 64, 32, 64);
                addMobHeadCubePx128(w, -0.018f, 0.114f, 0.064f, 0.018f, 0.146f, 0.086f, 48, 64, 48, 64);
            } else if (v == 1) {
                // CALICO CAT: 2 chunky square ears on top (peach inner front + ginger sides/back!)
                addMobHeadCubePx128(w, -0.064f, 0.242f, -0.016f, -0.024f, 0.274f, 0.024f, 32, 80, 48, 80);
                addMobHeadCubePx128(w,  0.024f, 0.242f, -0.016f,  0.064f, 0.274f, 0.024f, 32, 80, 48, 80);
            }
            BUBBLE_WANDS[v] = w.toArray(Quad[]::new);
        }

        // ===== 3. IRIDESCENT UNIT-RADIUS SOAP BUBBLE SPHERE =====
        List<Quad> bub = new ArrayList<>();
        addSphere(bub, 0f, 0f, 0f, 1.0f, 1.0f, 1.0f, 10, 6, 0, 1);
        SOAP_BUBBLE = bub.toArray(Quad[]::new);
    }

    private static void addOctCylPx128(List<Quad> out, float y0, float y1, float r, int ox, int py, int ph, boolean capBot, boolean capTop) {
        float[][] rb = new float[8][3];
        float[][] rt = new float[8][3];
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 8.0 + 2.0 * Math.PI * i / 8.0;
            float x = (float) Math.cos(a) * r;
            float z = (float) Math.sin(a) * r;
            rb[i] = new float[]{x, y0, z};
            rt[i] = new float[]{x, y1, z};
        }
        float ym = (y0 + y1) * 0.5f;
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) % 8;
            addQuadPx128(out, rt[i], rb[i], rb[j], rt[j], ox + i * 4, py, 4, ph, 0f, ym, 0f);
        }
        if (capBot) {
            float[] cBot = {0f, y0, 0f};
            for (int i = 0; i < 8; i++) {
                int j = (i + 1) % 8;
                addQuadPx128(out, cBot, rb[j], rb[i], rb[i], ox, 41, 16, 7, 0f, y1, 0f);
            }
        }
        if (capTop) {
            float[] cTop = {0f, y1, 0f};
            for (int i = 0; i < 8; i++) {
                int j = (i + 1) % 8;
                addQuadPx128(out, cTop, rt[i], rt[j], rt[j], ox, 41, 16, 7, 0f, y0, 0f);
            }
        }
    }

    private static void addMobHeadCubePx128(List<Quad> out, float x0, float y0, float z0, float x1, float y1, float z1, int frontX, int frontY, int sideX, int sideY) {
        float cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f, cz = (z0 + z1) * 0.5f;
        addQuadPx128(out, new float[]{x0, y1, z1}, new float[]{x0, y0, z1}, new float[]{x1, y0, z1}, new float[]{x1, y1, z1}, frontX, frontY, 16, 16, cx, cy, cz);
        addQuadPx128(out, new float[]{x1, y1, z0}, new float[]{x1, y0, z0}, new float[]{x0, y0, z0}, new float[]{x0, y1, z0}, sideX, sideY, 16, 16, cx, cy, cz);
        addQuadPx128(out, new float[]{x1, y1, z1}, new float[]{x1, y0, z1}, new float[]{x1, y0, z0}, new float[]{x1, y1, z0}, sideX, sideY, 16, 16, cx, cy, cz);
        addQuadPx128(out, new float[]{x0, y1, z0}, new float[]{x0, y0, z0}, new float[]{x0, y0, z1}, new float[]{x0, y1, z1}, sideX, sideY, 16, 16, cx, cy, cz);
        addQuadPx128(out, new float[]{x0, y1, z0}, new float[]{x0, y1, z1}, new float[]{x1, y1, z1}, new float[]{x1, y1, z0}, sideX, sideY, 16, 16, cx, cy, cz);
        addQuadPx128(out, new float[]{x0, y0, z1}, new float[]{x0, y0, z0}, new float[]{x1, y0, z0}, new float[]{x1, y0, z1}, sideX, sideY, 16, 16, cx, cy, cz);
    }

    private static void addQuadPx128(List<Quad> out, float[] p0, float[] p1, float[] p2, float[] p3, int px, int py, int pw, int ph, float rx, float ry, float rz) {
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
        if (n.dot(cx - rx, cy - ry, cz - rz) < 0) n.negate();

        float pad = 0.0010f;
        float u0 = px / 128.0f + pad, u1 = (px + pw) / 128.0f - pad;
        float v0t = py / 128.0f + pad, v1t = (py + ph) / 128.0f - pad;
        out.add(new Quad(v0.x, v0.y, v0.z, v1.x, v1.y, v1.z, v2.x, v2.y, v2.z, v3.x, v3.y, v3.z, n.x, n.y, n.z, u0, v0t, u1, v1t));
    }

    public static void renderPart(Quad[] quads, VertexConsumer vc, PoseStack.Pose pose, int light, int overlay) {
        renderPartTinted(quads, vc, pose, light, overlay, 255, 255, 255, 255);
    }

    public static void renderPartTinted(Quad[] quads, VertexConsumer vc, PoseStack.Pose pose, int light, int overlay, int r, int g, int b, int a) {
        Matrix4f mat = pose.pose();
        Matrix3f normMat = pose.normal();
        Vector3f n = SCRATCH_NORM;
        for (Quad q : quads) {
            n.set(q.nx, q.ny, q.nz).mul(normMat);
            if (n.lengthSquared() > 1e-6f) n.normalize();
            vc.addVertex(mat, q.x0, q.y0, q.z0).setColor(r, g, b, a).setUv(q.u0, q.v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x1, q.y1, q.z1).setColor(r, g, b, a).setUv(q.u0, q.v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x2, q.y2, q.z2).setColor(r, g, b, a).setUv(q.u1, q.v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x3, q.y3, q.z3).setColor(r, g, b, a).setUv(q.u1, q.v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
        }
    }

    private static void addSphere(List<Quad> out, float cx, float cy, float cz, float rx, float ry, float rz, int segs, int rings, int tile, int grid) {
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
        loft(out, ringArr, tile, true, cx, cy, cz, grid);
        float[] bot = {cx, cy - ry, cz};
        float[] top = {cx, cy + ry, cz};
        for (int s = 0; s < segs; s++) {
            int j = (s + 1) % segs;
            addTri(out, bot, ringArr[0][j], ringArr[0][s], tile, cx, cy, cz, grid);
            addTri(out, top, ringArr[rings - 2][s], ringArr[rings - 2][j], tile, cx, cy, cz, grid);
        }
    }

    private static float[][] ovalYAt(int n, float cx, float y, float cz, float rx, float rz) {
        float[][] out = new float[n][3];
        for (int i = 0; i < n; i++) {
            double a = 2.0 * Math.PI * i / n;
            out[i] = new float[]{cx + (float) Math.cos(a) * rx, y, cz + (float) Math.sin(a) * rz};
        }
        return out;
    }

    private static float[][] ovalXAt(int n, float x, float cy, float cz, float ry, float rz) {
        float[][] out = new float[n][3];
        for (int i = 0; i < n; i++) {
            double a = 2.0 * Math.PI * i / n;
            out[i] = new float[]{x, cy + (float) Math.cos(a) * ry, cz + (float) Math.sin(a) * rz};
        }
        return out;
    }

    private static void loft(List<Quad> out, float[][][] rings, int tile, boolean closed, float rx, float ry, float rz, int grid) {
        for (int r = 0; r < rings.length - 1; r++) {
            float[][] a = rings[r], b = rings[r + 1];
            int count = closed ? a.length : a.length - 1;
            for (int i = 0; i < count; i++) {
                int j = (i + 1) % a.length;
                addQuad(out, b[i], a[i], a[j], b[j], tile, rx, ry, rz, grid);
            }
        }
    }

    private static void capRing(List<Quad> out, float[][] ring, float[] center, int tile, boolean flip, float rx, float ry, float rz, int grid) {
        for (int i = 0; i < ring.length; i++) {
            int j = (i + 1) % ring.length;
            if (flip) addTri(out, center, ring[i], ring[j], tile, rx, ry, rz, grid);
            else      addTri(out, center, ring[j], ring[i], tile, rx, ry, rz, grid);
        }
    }

    private static void addQuad(List<Quad> out, float[] p0, float[] p1, float[] p2, float[] p3, int tile, float rx, float ry, float rz, int grid) {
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
        if (n.dot(cx - rx, cy - ry, cz - rz) < 0) n.negate();

        float step = 1.0f / grid;
        int col = tile % grid, row = tile / grid;
        float pad = grid > 1 ? 0.004f : 0.0f;
        float u0 = col * step + pad, u1 = (col + 1) * step - pad;
        float v0t = row * step + pad, v1t = (row + 1) * step - pad;
        out.add(new Quad(v0.x, v0.y, v0.z, v1.x, v1.y, v1.z, v2.x, v2.y, v2.z, v3.x, v3.y, v3.z, n.x, n.y, n.z, u0, v0t, u1, v1t));
    }

    private static void addTri(List<Quad> out, float[] p0, float[] p1, float[] p2, int tile, float rx, float ry, float rz, int grid) {
        addQuad(out, p0, p1, p2, p2, tile, rx, ry, rz, grid);
    }
}
