package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class SweetToysMesh {
    public record Quad(
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float u0, float v0, float u1, float v1,
            int cr, int cg, int cb
    ) {}

    public static final Quad[] TAMA_BODY;
    public static final Quad[][] TAMA_LCD = new Quad[4][];
    public static final Quad[][] TAMA_BTN_IDLE = new Quad[3][];
    public static final Quad[][] TAMA_BTN_ACTIVE = new Quad[3][];
    public static final float[][] TAMA_BTN_XY = {
            {-0.080f, -0.114f},
            { 0.000f, -0.128f},
            { 0.080f, -0.114f}
    };

    public static final Quad[] SLIME_JAR_BASE;
    public static final Quad[] SLIME_JAR_LID;
    public static final Quad[] SLIME_JAR_BLOB;

    public static final Quad[][] GUMMY_BEARS = new Quad[4][];

    public static final Quad[] COTTON_CANDY_STICK;
    public static final Quad[][] COTTON_CANDY_PUFF = new Quad[4][];

    private static final Vector3f SCRATCH_NORM = new Vector3f();

    static {
        // ===== 1. TAMAGOTCHI =====
        List<Quad> tb = new ArrayList<>();
        float[][] egg = {
                {-0.072f,  0.195f}, { 0.072f,  0.195f},
                { 0.168f,  0.075f}, { 0.168f, -0.095f},
                { 0.088f, -0.188f}, {-0.088f, -0.188f},
                {-0.168f, -0.095f}, {-0.168f,  0.075f}
        };
        float[][] bzOut = {
                {-0.078f,  0.132f}, { 0.078f,  0.132f},
                { 0.112f,  0.098f}, { 0.112f, -0.036f},
                { 0.078f, -0.068f}, {-0.078f, -0.068f},
                {-0.112f, -0.036f}, {-0.112f,  0.098f}
        };
        float[][] bzIn = {
                {-0.066f,  0.116f}, { 0.066f,  0.116f},
                { 0.094f,  0.088f}, { 0.094f, -0.026f},
                { 0.066f, -0.052f}, {-0.066f, -0.052f},
                {-0.094f, -0.026f}, {-0.094f,  0.088f}
        };
        float zb = -0.056f, zf = 0.056f;
        float[][] rBack  = extrudeZ(egg, zb);
        float[][] rFront = extrudeZ(egg, zf);
        float[][] rBo0   = extrudeZ(bzOut, zf);
        float[][] rBo1   = extrudeZ(bzOut, zf + 0.012f);
        float[][] rBi1   = extrudeZ(bzIn,  zf + 0.012f);
        float[][] rBiRec = extrudeZ(bzIn,  zf + 0.004f);

        loft(tb, new float[][][]{rBack, rFront}, 5, true, 0f, 0f, 0f, false);
        capRing(tb, rBack, new float[]{0f, 0f, zb}, 5, true, 0f, 0f, 0f, false);
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) % 8;
            int frontTile = (i == 1 || i == 7) ? 9 : 4;
            addQuad(tb, rFront[i], rBo0[i], rBo0[j], rFront[j], frontTile, 0f, 0f, -0.2f, false);
        }
        loft(tb, new float[][][]{rBo0, rBo1, rBi1, rBiRec}, 6, true, 0f, 0.03f, zf, false);
        addBox(tb, -0.032f, 0.190f, -0.028f, 0.032f, 0.218f, 0.028f, 5, false);
        addBox(tb, -0.040f, 0.215f, -0.036f, 0.040f, 0.278f, 0.036f, 6, false);
        TAMA_BODY = tb.toArray(Quad[]::new);

        for (int f = 0; f < 4; f++) {
            List<Quad> lcd = new ArrayList<>();
            addQuad(lcd,
                    new float[]{-0.094f,  0.116f, zf + 0.0045f},
                    new float[]{-0.094f, -0.052f, zf + 0.0045f},
                    new float[]{ 0.094f, -0.052f, zf + 0.0045f},
                    new float[]{ 0.094f,  0.116f, zf + 0.0045f},
                    f, 0f, 0.03f, -0.2f, false);
            TAMA_LCD[f] = lcd.toArray(Quad[]::new);
        }

        for (int b = 0; b < 3; b++) {
            float bx = TAMA_BTN_XY[b][0], by = TAMA_BTN_XY[b][1];
            List<Quad> bi = new ArrayList<>(), ba = new ArrayList<>();
            addBox(bi, bx - 0.024f, by - 0.020f, zf + 0.001f, bx + 0.024f, by + 0.020f, zf + 0.028f, 7, false);
            addBox(ba, bx - 0.024f, by - 0.020f, zf + 0.001f, bx + 0.024f, by + 0.020f, zf + 0.028f, 8, false);
            TAMA_BTN_IDLE[b] = bi.toArray(Quad[]::new);
            TAMA_BTN_ACTIVE[b] = ba.toArray(Quad[]::new);
        }

        // ===== 2. SLIME JAR =====
        List<Quad> jar = new ArrayList<>();
        float[][] j0 = ovalYAt(10, 0f, -0.150f, 0f, 0.122f, 0.122f);
        float[][] j1 = ovalYAt(10, 0f, -0.115f, 0f, 0.168f, 0.168f);
        float[][] j2 = ovalYAt(10, 0f, -0.020f, 0f, 0.172f, 0.172f);
        float[][] j3 = ovalYAt(10, 0f,  0.048f, 0f, 0.135f, 0.135f);
        float[][] j4 = ovalYAt(10, 0f,  0.072f, 0f, 0.118f, 0.118f);
        loft(jar, new float[][][]{j0, j1, j2, j3, j4}, 5, true, 0f, -0.04f, 0f, true);
        capRing(jar, j0, new float[]{0f, -0.154f, 0f}, 5, false, 0f, 0f, 0f, true);
        capRing(jar, j4, new float[]{0f,  0.070f, 0f}, 11, true, 0f, 0f, 0f, true);

        float sxC = 0.078f, syC = -0.042f, szC = 0.148f;
        float[][] starB = new float[10][3];
        float[][] starF = new float[10][3];
        for (int i = 0; i < 10; i++) {
            double ang = Math.toRadians(90.0 + i * 36.0);
            float rad = (i % 2 == 0) ? 0.042f : 0.019f;
            float px = sxC + (float) Math.cos(ang) * rad * 0.90f;
            float py = syC + (float) Math.sin(ang) * rad;
            float pz = szC - (float) Math.cos(ang) * rad * 0.35f;
            starB[i] = new float[]{px - 0.004f, py, pz - 0.004f};
            starF[i] = new float[]{px + 0.008f, py, pz + 0.012f};
        }
        loft(jar, new float[][][]{starB, starF}, 7, true, sxC, syC, szC, false);
        capRing(jar, starF, new float[]{sxC + 0.010f, syC, szC + 0.014f}, 7, true, sxC, syC, szC - 0.05f, false);
        SLIME_JAR_BASE = jar.toArray(Quad[]::new);

        List<Quad> lid = new ArrayList<>();
        float[][] l0 = ovalYAt(10, 0f, 0.068f, 0f, 0.138f, 0.138f);
        float[][] l1 = ovalYAt(10, 0f, 0.132f, 0f, 0.138f, 0.138f);
        float[][] l2 = ovalYAt(10, 0f, 0.148f, 0f, 0.122f, 0.122f);
        loft(lid, new float[][][]{l0, l1, l2}, 6, true, 0f, 0.10f, 0f, false);
        capRing(lid, l0, new float[]{0f, 0.068f, 0f}, 6, false, 0f, 0.12f, 0f, false);
        capRing(lid, l2, new float[]{0f, 0.150f, 0f}, 10, true, 0f, 0.10f, 0f, false);
        SLIME_JAR_LID = lid.toArray(Quad[]::new);

        List<Quad> blob = new ArrayList<>();
        addSphere(blob, 0f, 0.055f, 0f, 0.098f, 0.095f, 0.098f, 8, 4, 8, true);
        addSphere(blob, 0.032f, 0.125f, 0.018f, 0.048f, 0.046f, 0.048f, 6, 3, 8, true);
        SLIME_JAR_BLOB = blob.toArray(Quad[]::new);

        // ===== 3. BOLD FLAT-FACETED LOW-POLY GUMMY BEARS (Exact match to image_fddbdb.jpg!) =====
        for (int v = 0; v < 4; v++) {
            List<Quad> gb = new ArrayList<>();
            float[][] t0 = ovalYAt(8, 0f, -0.175f, 0.002f, 0.106f, 0.088f);
            float[][] t1 = ovalYAt(8, 0f, -0.135f, 0.000f, 0.132f, 0.108f);
            float[][] t2 = ovalYAt(8, 0f, -0.055f, 0.000f, 0.118f, 0.102f);
            float[][] t3 = ovalYAt(8, 0f,  0.032f, -0.002f, 0.112f, 0.094f);
            float[][] t4 = ovalYAt(8, 0f,  0.068f, -0.004f, 0.092f, 0.082f);
            loft(gb, new float[][][]{t0, t1, t2, t3, t4}, v, true, 0f, -0.05f, 0f, true);
            capRing(gb, t0, new float[]{0f, -0.178f, 0f}, v, false, 0f, 0f, 0f, true);

            float[][] h0 = ovalYAt(8, 0f, 0.062f, 0.002f, 0.096f, 0.088f);
            float[][] h1 = ovalYAt(8, 0f, 0.108f, 0.006f, 0.132f, 0.108f);
            float[][] h2 = ovalYAt(8, 0f, 0.178f, 0.002f, 0.128f, 0.106f);
            float[][] h3 = ovalYAt(8, 0f, 0.232f, -0.004f, 0.088f, 0.080f);
            float[][] h4 = ovalYAt(8, 0f, 0.246f, -0.006f, 0.044f, 0.042f);
            loft(gb, new float[][][]{h0, h1, h2, h3, h4}, v, true, 0f, 0.15f, 0f, true);
            capRing(gb, h4, new float[]{0f, 0.248f, -0.006f}, v, true, 0f, 0.15f, 0f, true);

            float[][] sn0 = chamferBoxZ(0.000f, 0.128f, 0.072f, 0.052f, 0.044f, 0.015f);
            float[][] sn1 = chamferBoxZ(0.000f, 0.126f, 0.126f, 0.038f, 0.030f, 0.010f);
            loft(gb, new float[][][]{sn0, sn1}, v, true, 0f, 0.128f, 0.07f, true);
            capRing(gb, sn1, new float[]{0f, 0.126f, 0.130f}, v, true, 0f, 0.128f, 0.07f, true);

            for (int s : new int[]{-1, 1}) {
                float ex = s * 0.086f;
                float[][] e0 = chamferBoxZ(ex, 0.228f, -0.028f, 0.042f, 0.044f, 0.014f);
                float[][] e1 = chamferBoxZ(ex, 0.232f,  0.028f, 0.032f, 0.034f, 0.010f);
                loft(gb, new float[][][]{e0, e1}, v, true, ex, 0.228f, 0f, true);
                capRing(gb, e0, new float[]{ex, 0.228f, -0.030f}, v, true, ex, 0.228f, 0f, true);
                capRing(gb, e1, new float[]{ex, 0.232f,  0.030f}, v, false, ex, 0.228f, 0f, true);

                float[][] a0 = chamferBoxZ(s * 0.106f, 0.006f, 0.020f, 0.042f, 0.048f, 0.013f);
                float[][] a1 = chamferBoxZ(s * 0.076f, 0.000f, 0.118f, 0.036f, 0.040f, 0.011f);
                loft(gb, new float[][][]{a0, a1}, v, true, s * 0.09f, 0.003f, 0.06f, true);
                capRing(gb, a1, new float[]{s * 0.070f, -0.002f, 0.124f}, v, true, s * 0.09f, 0.003f, 0.06f, true);

                float[][] lA = chamferBoxZ(s * 0.074f, -0.132f, 0.025f, 0.048f, 0.046f, 0.014f);
                float[][] lB = chamferBoxZ(s * 0.072f, -0.134f, 0.126f, 0.042f, 0.040f, 0.012f);
                loft(gb, new float[][][]{lA, lB}, v, true, s * 0.073f, -0.133f, 0.07f, true);
                capRing(gb, lB, new float[]{s * 0.072f, -0.134f, 0.132f}, v, true, s * 0.073f, -0.133f, 0.07f, true);
            }
            GUMMY_BEARS[v] = gb.toArray(Quad[]::new);
        }

        // ===== 4. STYLISH SQUARE VOXEL-CLOUD COTTON CANDY ON A PAPER CONE STICK =====
        List<Quad> stick = new ArrayList<>();
        addBox(stick, -0.014f, -0.245f, -0.014f, 0.014f, 0.055f, 0.014f, 9, false);
        addBox(stick, -0.024f,  0.000f, -0.024f, 0.024f, 0.036f, 0.024f, 9, false); // Cute collar wrapper
        COTTON_CANDY_STICK = stick.toArray(Quad[]::new);

        for (int f = 0; f < 4; f++) {
            List<Quad> puff = new ArrayList<>();
            int tile = 12 + f;
            // Cute sculpted square Minecraft-style pastel cotton candy cloud (non-coplanar stepped cubes!)
            addBox(puff, -0.105f, 0.035f, -0.105f, 0.105f, 0.235f, 0.105f, tile, true); // Plump main square core
            addBox(puff, -0.132f, 0.062f, -0.078f, 0.132f, 0.195f, 0.078f, tile, true); // Fluffy X-axis side puffs
            addBox(puff, -0.078f, 0.068f, -0.132f, 0.078f, 0.200f, 0.132f, tile, true); // Fluffy Z-axis front/back puffs
            addBox(puff, -0.072f, 0.232f, -0.072f, 0.072f, 0.285f, 0.072f, tile, true); // Soft square top tuft
            addBox(puff, -0.036f, 0.282f, -0.036f, 0.036f, 0.312f, 0.036f, tile, true); // Tiny swirl peak!
            COTTON_CANDY_PUFF[f] = puff.toArray(Quad[]::new);
        }
    }

    public static void renderPart(Quad[] quads, VertexConsumer vc, PoseStack.Pose pose, int light, int overlay) {
        Matrix4f mat = pose.pose();
        Matrix3f normMat = pose.normal();
        Vector3f n = SCRATCH_NORM;
        for (Quad q : quads) {
            n.set(q.nx, q.ny, q.nz).mul(normMat);
            if (n.lengthSquared() > 1e-6f) n.normalize();
            vc.addVertex(mat, q.x0, q.y0, q.z0).setColor(q.cr, q.cg, q.cb, 255).setUv(q.u0, q.v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x1, q.y1, q.z1).setColor(q.cr, q.cg, q.cb, 255).setUv(q.u0, q.v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x2, q.y2, q.z2).setColor(q.cr, q.cg, q.cb, 255).setUv(q.u1, q.v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x3, q.y3, q.z3).setColor(q.cr, q.cg, q.cb, 255).setUv(q.u1, q.v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
        }
    }

    private static float[][] extrudeZ(float[][] xy, float z) {
        float[][] out = new float[xy.length][3];
        for (int i = 0; i < xy.length; i++) out[i] = new float[]{xy[i][0], xy[i][1], z};
        return out;
    }

    private static float[][] chamferBoxZ(float cx, float cy, float z, float hx, float hy, float ch) {
        return new float[][]{
                {cx - hx + ch, cy + hy, z}, {cx + hx - ch, cy + hy, z},
                {cx + hx, cy + hy - ch, z}, {cx + hx, cy - hy + ch, z},
                {cx + hx - ch, cy - hy, z}, {cx - hx + ch, cy - hy, z},
                {cx - hx, cy - hy + ch, z}, {cx - hx, cy + hy - ch, z}
        };
    }

    private static float[][] ovalYAt(int n, float cx, float y, float cz, float rx, float rz) {
        float[][] out = new float[n][3];
        for (int i = 0; i < n; i++) {
            double a = Math.PI / n + 2.0 * Math.PI * i / n;
            out[i] = new float[]{cx + (float) Math.cos(a) * rx, y, cz + (float) Math.sin(a) * rz};
        }
        return out;
    }

    private static void addBox(List<Quad> out, float x0, float y0, float z0, float x1, float y1, float z1, int tile, boolean facetShade) {
        float cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f, cz = (z0 + z1) * 0.5f;
        addQuad(out, new float[]{x0, y1, z1}, new float[]{x0, y0, z1}, new float[]{x1, y0, z1}, new float[]{x1, y1, z1}, tile, cx, cy, cz, facetShade);
        addQuad(out, new float[]{x1, y1, z0}, new float[]{x1, y0, z0}, new float[]{x0, y0, z0}, new float[]{x0, y1, z0}, tile, cx, cy, cz, facetShade);
        addQuad(out, new float[]{x1, y1, z1}, new float[]{x1, y0, z1}, new float[]{x1, y0, z0}, new float[]{x1, y1, z0}, tile, cx, cy, cz, facetShade);
        addQuad(out, new float[]{x0, y1, z0}, new float[]{x0, y0, z0}, new float[]{x0, y0, z1}, new float[]{x0, y1, z1}, tile, cx, cy, cz, facetShade);
        addQuad(out, new float[]{x0, y1, z0}, new float[]{x0, y1, z1}, new float[]{x1, y1, z1}, new float[]{x1, y1, z0}, tile, cx, cy, cz, facetShade);
        addQuad(out, new float[]{x0, y0, z1}, new float[]{x0, y0, z0}, new float[]{x1, y0, z0}, new float[]{x1, y0, z1}, tile, cx, cy, cz, facetShade);
    }

    private static void addSphere(List<Quad> out, float cx, float cy, float cz, float rx, float ry, float rz, int segs, int rings, int tile, boolean facetShade) {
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
        loft(out, ringArr, tile, true, cx, cy, cz, facetShade);
        float[] bot = {cx, cy - ry, cz}, top = {cx, cy + ry, cz};
        for (int s = 0; s < segs; s++) {
            int j = (s + 1) % segs;
            addTri(out, bot, ringArr[0][j], ringArr[0][s], tile, cx, cy, cz, facetShade);
            addTri(out, top, ringArr[rings - 2][s], ringArr[rings - 2][j], tile, cx, cy, cz, facetShade);
        }
    }

    private static void loft(List<Quad> out, float[][][] rings, int tile, boolean closed, float rx, float ry, float rz, boolean facetShade) {
        for (int r = 0; r < rings.length - 1; r++) {
            float[][] a = rings[r], b = rings[r + 1];
            int count = closed ? a.length : a.length - 1;
            for (int i = 0; i < count; i++) {
                int j = (i + 1) % a.length;
                addQuad(out, b[i], a[i], a[j], b[j], tile, rx, ry, rz, facetShade);
            }
        }
    }

    private static void capRing(List<Quad> out, float[][] ring, float[] center, int tile, boolean flip, float rx, float ry, float rz, boolean facetShade) {
        for (int i = 0; i < ring.length; i++) {
            int j = (i + 1) % ring.length;
            if (flip) addTri(out, center, ring[i], ring[j], tile, rx, ry, rz, facetShade);
            else      addTri(out, center, ring[j], ring[i], tile, rx, ry, rz, facetShade);
        }
    }

    private static void addQuad(List<Quad> out, float[] p0, float[] p1, float[] p2, float[] p3, int tile, float rx, float ry, float rz, boolean facetShade) {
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
            if (facetShade) {
                Vector3f t0 = v0; v0 = v3; v3 = t0;
                Vector3f t1 = v1; v1 = v2; v2 = t1;
            }
        }

        int cr = 255, cg = 255, cb = 255;
        if (facetShade) {
            // Smooth whole-object glossy jelly/candy lighting (bright specular sheen on top-front, soft luminous bottom!)
            float key = n.x * 0.22f + n.y * 0.68f + n.z * 0.48f;
            float shade = Math.max(0.78f, Math.min(1.0f, 0.89f + key * 0.16f));
            cr = cg = cb = Math.round(shade * 255f);
        }

        int col = tile % 4, row = tile / 4;
        float pad = 0.008f;
        float u0 = col * 0.25f + pad, u1 = (col + 1) * 0.25f - pad;
        float v0t = row * 0.25f + pad, v1t = (row + 1) * 0.25f - pad;
        out.add(new Quad(v0.x, v0.y, v0.z, v1.x, v1.y, v1.z, v2.x, v2.y, v2.z, v3.x, v3.y, v3.z, n.x, n.y, n.z, u0, v0t, u1, v1t, cr, cg, cb));
    }

    private static void addTri(List<Quad> out, float[] p0, float[] p1, float[] p2, int tile, float rx, float ry, float rz, boolean facetShade) {
        addQuad(out, p0, p1, p2, p2, tile, rx, ry, rz, facetShade);
    }
}
