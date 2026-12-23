package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Zero-allocation, ultra-lightweight Low-Poly 3D meshes mapped to ONE 256x256 32x atlas (retro_toys_atlas.png):
 * 1. Water Ring Toss Console ("- WATER GAME -") — hollow frame (ZERO Z-fighting!), 2 pegs, 4 ring colors, animated D-pad & button!
 * 2. Kinetic Sand & Mini Knife — cream tray, 4-layer pastel sand block, separable animated front slice, mint mini knife!
 * 3. Crunchy Croissant Squishy — 100% watertight 9-ring curved crescent soft-body memory-foam mesh!
 * 4. 4-Key Mechanical Cat Keycap Clicker — White & Black bases, black cord + silver clasp, 4 independent cat keycaps!
 * 5. 4 Collectible Low-Poly Plushies (Blue Cat, White Cat, Purple Cat, Yellow Chick)!
 */
public final class RetroToysMesh {
    public record Quad(
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float u0, float v0, float u1, float v1
    ) {}

    // 1. Water Ring Toss
    public static final Quad[] WATER_CONSOLE_BODY;
    public static final Quad[] WATER_DPAD;
    public static final Quad[] WATER_ROUND_BTN;
    public static final Quad[][] WATER_RINGS = new Quad[4][]; // 0=Red, 1=Yellow, 2=Green, 3=Blue
    public static final Quad[] WATER_BUBBLE;

    // 2. Kinetic Sand & Knife
    public static final Quad[] SAND_TRAY_AND_MAIN;
    public static final Quad[] SAND_SLICE;
    public static final Quad[] SAND_KNIFE;

    // 3. 4-Key Mechanical Cat Clicker
    public static final Quad[] KEYCAP_BASE_WHITE;
    public static final Quad[] KEYCAP_BASE_BLACK;
    public static final Quad[][] CAT_KEYCAPS = new Quad[4][];

    // 4. 4 Collectible Plushies
    public static final Quad[][] PLUSHIES = new Quad[9][];

    // 5. Crisp Low-Poly 7-ring x 6-facet Curved Croissant Soft-Body scratch buffers (ZERO heap allocations per frame!)
    private static final int CROIS_RINGS = 7;
    private static final int CROIS_SEGS  = 8;
    private static final float[][][] CROIS_SCRATCH = new float[CROIS_RINGS][CROIS_SEGS][3];
    private static final float[][]   CROIS_CENTERS = new float[CROIS_RINGS][3];
    private static final float[] CROIS_CAP0 = new float[3];
    private static final float[] CROIS_CAP1 = new float[3];

    private static final Vector3f SCRATCH_NORM = new Vector3f();
    private static final Vector3f SCRATCH_E1   = new Vector3f();
    private static final Vector3f SCRATCH_E2   = new Vector3f();

    static {
        // ===== 1. OCTAGONAL WATER RING TOSS RETRO CONSOLE (Restored Chamfered 8-Sided Shape, 100% Bug-Free!) =====
        List<Quad> wc = new ArrayList<>();
        // 8-sided chamfered handheld outer contour (matching 2026-12-21_21.48.42.jpg!)
        float[][] outer = {
                {-0.200f,  0.145f}, { 0.200f,  0.145f},
                { 0.260f,  0.085f}, { 0.260f, -0.085f},
                { 0.200f, -0.145f}, {-0.200f, -0.145f},
                {-0.260f, -0.085f}, {-0.260f,  0.085f}
        };
        // 8 DISTINCT matching inner window corners (ZERO duplicate vertices, ZERO degenerate triangles!)
        float[][] winF = {
                {-0.122f,  0.105f}, { 0.122f,  0.105f},
                { 0.136f,  0.091f}, { 0.136f, -0.054f},
                { 0.122f, -0.068f}, {-0.122f, -0.068f},
                {-0.136f, -0.054f}, {-0.136f,  0.091f}
        };
        float zb = -0.044f, zf = 0.044f, zTank = -0.026f;
        float[][] rBack  = extrudeZ(outer, zb);
        float[][] rFront = extrudeZ(outer, zf);
        float[][] rWinF  = extrudeZ(winF, zf);
        float[][] rWinIn = extrudeZ(winF, zTank);

        // Outer beveled perimeter + solid closed back cap
        loftPx(wc, new float[][][]{rBack, rFront}, 192, 0, 32, 32, true, 0f, 0f, 0f);
        capRingPx(wc, rBack, new float[]{0f, 0f, zb}, 192, 0, 32, 32, true, 0f, 0f, 0f);

        // Clean 8-trapezoid hollow front bezel connecting outer -> winF (strictly +Z normal -> ZERO pinching!)
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) % 8;
            addQuadPx(wc, rFront[i], rWinF[i], rWinF[j], rFront[j], 192, 0, 32, 32, 0f, 0f, -0.5f);
        }

        // Recessed inner water tank walls (strictly inward-facing -> ZERO invisible walls!)
        loftPxInward(wc, new float[][][]{rWinF, rWinIn}, 192, 0, 32, 32, true, 0f, 0.018f, (zf + zTank) * 0.5f);

        // Sky-Blue Water Tank Backdrop sitting cleanly inside window at zTank + 0.001
        addQuadPx(wc,
                new float[]{-0.136f,  0.105f, zTank + 0.001f}, new float[]{-0.136f, -0.068f, zTank + 0.001f},
                new float[]{ 0.136f, -0.068f, zTank + 0.001f}, new float[]{ 0.136f,  0.105f, zTank + 0.001f},
                128, 0, 64, 32, 0f, 0.02f, -0.5f);

        // Crisp "- WATER GAME -" Front Bottom Bezel Plate (strictly proud at zf + 0.003 -> ZERO Z-fighting!)
        addQuadPx(wc,
                new float[]{-0.120f, -0.076f, zf + 0.003f}, new float[]{-0.120f, -0.136f, zf + 0.003f},
                new float[]{ 0.120f, -0.136f, zf + 0.003f}, new float[]{ 0.120f, -0.076f, zf + 0.003f},
                0, 0, 128, 32, 0f, -0.106f, -0.5f);

        // Two White Ring Accent Circles below D-pad & Round Button (strictly at zf + 0.003)
        addQuadPx(wc, new float[]{-0.222f, -0.026f, zf + 0.003f}, new float[]{-0.222f, -0.082f, zf + 0.003f}, new float[]{-0.166f, -0.082f, zf + 0.003f}, new float[]{-0.166f, -0.026f, zf + 0.003f}, 224, 32, 32, 32, -0.194f, -0.054f, -0.5f);
        addQuadPx(wc, new float[]{ 0.166f, -0.026f, zf + 0.003f}, new float[]{ 0.166f, -0.082f, zf + 0.003f}, new float[]{ 0.222f, -0.082f, zf + 0.003f}, new float[]{ 0.222f, -0.026f, zf + 0.003f}, 224, 32, 32, 32,  0.194f, -0.054f, -0.5f);

        // 2 Sculpted White Pegs centered at z = +0.010f inside the deep water chamber (-0.025 .. +0.044)!
        for (float px : new float[]{-0.068f, 0.068f}) {
            addBoxPx(wc, px - 0.018f, -0.066f, -0.004f, px + 0.018f, -0.050f, 0.024f, 0, 32, 32, 32);
            addBoxPx(wc, px - 0.0065f,-0.048f,  0.0035f, px + 0.0065f, 0.052f, 0.0165f, 0, 32, 32, 32);
        }
        WATER_CONSOLE_BODY = wc.toArray(Quad[]::new);

        // Sunny-Yellow Chunky '+' D-Pad (left) & Octagonal Round Button (right, strictly non-coplanar!)
        List<Quad> dp = new ArrayList<>();
        addBoxPx(dp, -0.208f, -0.004f, zf + 0.002f, -0.180f, 0.082f, zf + 0.025f, 224, 0, 32, 32);
        addBoxPx(dp, -0.236f,  0.025f, zf + 0.002f, -0.152f, 0.053f, zf + 0.024f, 224, 0, 32, 32);
        WATER_DPAD = dp.toArray(Quad[]::new);

        List<Quad> rb = new ArrayList<>();
        float[][] btn0 = ovalZAt(8, 0.194f, 0.038f, zf + 0.002f, 0.038f, 0.038f);
        float[][] btn1 = ovalZAt(8, 0.194f, 0.038f, zf + 0.025f, 0.034f, 0.034f);
        loftPx(rb, new float[][][]{btn0, btn1}, 224, 0, 32, 32, true, 0.194f, 0.038f, zf);
        capRingPx(rb, btn1, new float[]{0.194f, 0.038f, zf + 0.026f}, 224, 0, 32, 32, false, 0.194f, 0.038f, zf - 0.2f);
        WATER_ROUND_BTN = rb.toArray(Quad[]::new);

        // 4 Colorful 8-Sided Low-Poly Toroidal Rings (Mathematically Verified Outward CCW on ALL 4 Surfaces -> ZERO FLICKER!)
        int[] ringPx = {32, 64, 96, 128};
        for (int c = 0; c < 4; c++) {
            List<Quad> rg = new ArrayList<>();
            int segs = 8;
            float rOut = 0.0235f, rIn = 0.0130f, hh = 0.0072f;
            float[][] oT = ovalYAt(segs, 0f,  hh, 0f, rOut, rOut);
            float[][] oB = ovalYAt(segs, 0f, -hh, 0f, rOut, rOut);
            float[][] iT = ovalYAt(segs, 0f,  hh, 0f, rIn,  rIn);
            float[][] iB = ovalYAt(segs, 0f, -hh, 0f, rIn,  rIn);
            loftPx(rg,       new float[][][]{oB, oT}, ringPx[c], 32, 32, 32, true, 0f,  0.0f, 0f); // Outer wall (+radial)
            loftPx(rg,       new float[][][]{oT, iT}, ringPx[c], 32, 32, 32, true, 0f, -0.5f, 0f); // Top flat ring (+Y!)
            loftPxInward(rg, new float[][][]{iT, iB}, ringPx[c], 32, 32, 32, true, 0f,  0.0f, 0f); // Inner hole (-radial)
            loftPx(rg,       new float[][][]{iB, oB}, ringPx[c], 32, 32, 32, true, 0f,  0.5f, 0f); // Bottom flat ring (-Y!)
            WATER_RINGS[c] = rg.toArray(Quad[]::new);
        }

        List<Quad> wb = new ArrayList<>();
        addBoxPx(wb, -0.006f, -0.006f, -0.006f, 0.006f, 0.006f, 0.006f, 0, 32, 32, 32);
        WATER_BUBBLE = wb.toArray(Quad[]::new);

        // ===== 2. KINETIC SAND & MINI KNIFE =====
        List<Quad> ks = new ArrayList<>();
        // Sleek cream tray base (y: -0.10 .. -0.07)
        addBoxPx(ks, -0.22f, -0.100f, -0.17f, 0.22f, -0.072f, 0.17f, 128, 64, 32, 32);
        // Tray low rim
        addBoxPx(ks, -0.22f, -0.072f, -0.17f,  0.22f, -0.056f, -0.15f, 128, 64, 32, 32);
        addBoxPx(ks, -0.22f, -0.072f,  0.15f,  0.22f, -0.056f,  0.17f, 128, 64, 32, 32);
        addBoxPx(ks, -0.22f, -0.072f, -0.15f, -0.20f, -0.056f,  0.15f, 128, 64, 32, 32);
        addBoxPx(ks,  0.20f, -0.072f, -0.15f,  0.22f, -0.056f,  0.15f, 128, 64, 32, 32);
        // Main 4-Layer Pastel Rainbow Kinetic Sand Block (x: -0.14 .. +0.065, y: -0.072 .. +0.108)
        int[] sandPx = {96, 64, 32, 0}; // Bottom->Top: Lavender, Mint, Yellow, Pink
        for (int ly = 0; ly < 4; ly++) {
            float y0 = -0.072f + ly * 0.045f;
            float y1 = y0 + 0.045f;
            addBoxPx(ks, -0.145f, y0, -0.105f, 0.065f, y1, 0.105f, sandPx[ly], 64, 32, 32);
        }
        SAND_TRAY_AND_MAIN = ks.toArray(Quad[]::new);

        // Separable Front Slicable 4-Layer Sand Slab (local around x=0.065, y=-0.072 so it tilts cleanly outward!)
        List<Quad> sl = new ArrayList<>();
        for (int ly = 0; ly < 4; ly++) {
            float y0 = ly * 0.045f;
            float y1 = y0 + 0.045f;
            addBoxPx(sl, 0.001f, y0, -0.105f, 0.068f, y1, 0.105f, sandPx[ly], 64, 32, 32);
        }
        SAND_SLICE = sl.toArray(Quad[]::new);

        // Cute Pastel Mint-Handle Mini Knife/Spatula (local blade centered at x=0, blade edge along y=0!)
        List<Quad> kn = new ArrayList<>();
        // Glossy thin silver blade (z: -0.12 .. +0.11, y: 0.00 .. 0.062)
        addBoxPx(kn, -0.005f, 0.00f, -0.115f, 0.005f, 0.056f, 0.115f, 192, 64, 32, 32);
        // Pastel Mint ergonomic handle sticking forward (+Z)
        addBoxPx(kn, -0.014f, 0.022f, 0.115f, 0.014f, 0.064f, 0.245f, 160, 64, 32, 32);
        SAND_KNIFE = kn.toArray(Quad[]::new);

        // ===== 3. 4-KEY MECHANICAL CAT KEYCAP CLICKER (Exact match to image_d1ca43.jpg!) =====
        KEYCAP_BASE_WHITE = buildKeycapBase(224, 64);
        KEYCAP_BASE_BLACK = buildKeycapBase(160, 96);
        for (int k = 0; k < 4; k++) {
            List<Quad> cap = new ArrayList<>();
            // Classic sloped trapezoidal PBT keycap (base 0.104x0.104 -> top 0.078x0.078, height 0.068)
            float b = 0.052f, t = 0.039f, h = 0.068f;
            float[][] rB = {{-b, 0f,  b}, { b, 0f,  b}, { b, 0f, -b}, {-b, 0f, -b}};
            float[][] rT = {{-t, h,   t}, { t, h,   t}, { t, h,  -t}, {-t, h,  -t}};
            loftPx(cap, new float[][][]{rB, rT}, 128, 96, 32, 32, true, 0f, h * 0.5f, 0f);
            // Crisp 32x Cat Illustration on the top face!
            addQuadPx(cap, rT[3], rT[0], rT[1], rT[2], k * 32, 96, 32, 32, 0f, 0f, 0f);
            CAT_KEYCAPS[k] = cap.toArray(Quad[]::new);
        }

        // ===== 4. 9 COLLECTIBLE SQUARE ANIMAL PLUSHIES (Single-pass faces, zero flickering!) =====
        PLUSHIES[0] = buildHandPlushCat(   0, 128,  18, 128, false);
        PLUSHIES[1] = buildHandPlushCat(  36, 128,  54, 128, false);
        PLUSHIES[2] = buildHandPlushCat(  72, 128,  90, 128, false);
        PLUSHIES[3] = buildHandPlushChick(108,128, 126, 128);
        PLUSHIES[4] = buildHandPlushCapybara(0,148, 18, 148);
        PLUSHIES[5] = buildHandPlushBunny(  36,148, 54, 148);
        PLUSHIES[6] = buildHandPlushFrog(   72,148, 90, 148);
        PLUSHIES[7] = buildHandPlushPenguin(108,148,126,148);
        PLUSHIES[8] = buildHandPlushCat(   0, 168,  18, 168, true);
    }

    private static Quad[] buildKeycapBase(int px, int py) {
        List<Quad> out = new ArrayList<>();
        // Sleek 1x4 keyboard housing (x: -0.235..+0.235, y: -0.065..+0.015, z: -0.068..+0.068)
        addBoxPx(out, -0.235f, -0.065f, -0.068f,  0.235f, 0.015f,  0.068f, px, py, 32, 32);
        // Cute left-side black keychain cord loop + silver metal lobster clasp!
        addBoxPx(out, -0.278f, -0.036f, -0.010f, -0.235f, -0.022f, 0.010f, 224, 96, 32, 32);
        addBoxPx(out, -0.320f, -0.044f, -0.016f, -0.275f, -0.014f, 0.016f, 192, 96, 32, 32);
        return out.toArray(Quad[]::new);
    }

    private static void addPlushBox16(List<Quad> out, float x0, float y0, float z0, float x1, float y1, float z1, int fx, int fy, int bx, int by) {
        float cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f, cz = (z0 + z1) * 0.5f;
        addQuadPx(out, new float[]{x0, y1, z1}, new float[]{x0, y0, z1}, new float[]{x1, y0, z1}, new float[]{x1, y1, z1}, fx, fy, 16, 16, cx, cy, cz);
        addQuadPx(out, new float[]{x1, y1, z0}, new float[]{x1, y0, z0}, new float[]{x0, y0, z0}, new float[]{x0, y1, z0}, bx, by, 16, 16, cx, cy, cz);
        addQuadPx(out, new float[]{x1, y1, z1}, new float[]{x1, y0, z1}, new float[]{x1, y0, z0}, new float[]{x1, y1, z0}, bx, by, 16, 16, cx, cy, cz);
        addQuadPx(out, new float[]{x0, y1, z0}, new float[]{x0, y0, z0}, new float[]{x0, y0, z1}, new float[]{x0, y1, z1}, bx, by, 16, 16, cx, cy, cz);
        addQuadPx(out, new float[]{x0, y1, z0}, new float[]{x0, y1, z1}, new float[]{x1, y1, z1}, new float[]{x1, y1, z0}, bx, by, 16, 16, cx, cy, cz);
        addQuadPx(out, new float[]{x0, y0, z1}, new float[]{x0, y0, z0}, new float[]{x1, y0, z0}, new float[]{x1, y0, z1}, bx, by, 16, 16, cx, cy, cz);
    }

    private static Quad[] buildHandPlushCat(int fx, int fy, int bx, int by, boolean isStarJackpot) {
        List<Quad> out = new ArrayList<>();
        addPlushBox16(out, -0.138f, -0.125f, -0.112f, 0.138f, 0.125f, 0.112f, fx, fy, bx, by);
        addPlushBox16(out, -0.128f,  0.120f, -0.044f, -0.046f, 0.198f, 0.044f, bx, by, bx, by);
        addPlushBox16(out,  0.046f,  0.120f, -0.044f,  0.128f, 0.198f, 0.044f, bx, by, bx, by);
        if (isStarJackpot) {
            addPlushBox16(out, -0.036f, 0.120f, -0.032f, 0.036f, 0.192f, 0.032f, 108, 168, 108, 168);
            addPlushBox16(out, -0.058f, 0.138f, -0.022f, 0.058f, 0.174f, 0.022f, 108, 168, 108, 168);
            addPlushBox16(out, -0.018f, 0.188f, -0.018f, 0.018f, 0.218f, 0.018f, 108, 168, 108, 168);
        }
        return out.toArray(Quad[]::new);
    }

    private static Quad[] buildHandPlushChick(int fx, int fy, int bx, int by) {
        List<Quad> out = new ArrayList<>();
        addPlushBox16(out, -0.138f, -0.125f, -0.112f, 0.138f, 0.125f, 0.112f, fx, fy, bx, by);
        addPlushBox16(out, -0.032f, -0.032f,  0.107f, 0.032f, 0.010f, 0.152f, 36, 168, 36, 168);
        addPlushBox16(out, -0.168f, -0.068f, -0.056f,-0.133f, 0.030f, 0.056f, bx, by, bx, by);
        addPlushBox16(out,  0.133f, -0.068f, -0.056f, 0.168f, 0.030f, 0.056f, bx, by, bx, by);
        addPlushBox16(out, -0.032f,  0.120f, -0.028f, 0.032f, 0.174f, 0.028f, bx, by, bx, by);
        return out.toArray(Quad[]::new);
    }

    private static Quad[] buildHandPlushCapybara(int fx, int fy, int bx, int by) {
        List<Quad> out = new ArrayList<>();
        addPlushBox16(out, -0.142f, -0.125f, -0.118f, 0.142f, 0.118f, 0.118f, fx, fy, bx, by);
        addPlushBox16(out, -0.128f,  0.113f, -0.038f,-0.076f, 0.156f, 0.016f, bx, by, bx, by);
        addPlushBox16(out,  0.076f,  0.113f, -0.038f, 0.128f, 0.156f, 0.016f, bx, by, bx, by);
        addPlushBox16(out, -0.042f,  0.113f, -0.038f, 0.042f, 0.188f, 0.042f, 36, 168, 36, 168);
        addPlushBox16(out,  0.004f,  0.184f, -0.012f, 0.044f, 0.212f, 0.018f, 54, 168, 54, 168);
        return out.toArray(Quad[]::new);
    }

    private static Quad[] buildHandPlushBunny(int fx, int fy, int bx, int by) {
        List<Quad> out = new ArrayList<>();
        addPlushBox16(out, -0.138f, -0.125f, -0.112f, 0.138f, 0.120f, 0.112f, fx, fy, bx, by);
        addPlushBox16(out, -0.108f,  0.115f, -0.036f,-0.038f, 0.258f, 0.036f, 72, 168, bx, by);
        addPlushBox16(out,  0.038f,  0.115f, -0.036f, 0.108f, 0.258f, 0.036f, 72, 168, bx, by);
        return out.toArray(Quad[]::new);
    }

    private static Quad[] buildHandPlushFrog(int fx, int fy, int bx, int by) {
        List<Quad> out = new ArrayList<>();
        addPlushBox16(out, -0.138f, -0.125f, -0.112f, 0.138f, 0.112f, 0.112f, fx, fy, bx, by);
        addPlushBox16(out, -0.160f,  0.107f, -0.134f, 0.160f, 0.142f, 0.134f, 90, 168, 90, 168);
        addPlushBox16(out, -0.108f,  0.137f, -0.092f, 0.108f, 0.206f, 0.092f, 90, 168, 90, 168);
        return out.toArray(Quad[]::new);
    }

    private static Quad[] buildHandPlushPenguin(int fx, int fy, int bx, int by) {
        List<Quad> out = new ArrayList<>();
        addPlushBox16(out, -0.138f, -0.125f, -0.112f, 0.138f, 0.132f, 0.112f, fx, fy, bx, by);
        addPlushBox16(out, -0.034f, -0.026f,  0.107f, 0.034f, 0.016f, 0.156f, 36, 168, 36, 168);
        addPlushBox16(out, -0.168f, -0.086f, -0.060f,-0.133f, 0.044f, 0.060f, bx, by, bx, by);
        addPlushBox16(out,  0.133f, -0.086f, -0.060f, 0.168f, 0.044f, 0.060f, bx, by, bx, by);
        return out.toArray(Quad[]::new);
    }

    /**
     * Renders a crisp, faceted Low-Poly 7-ring x 6-sided Golden Crescent Croissant Squishy!
     * Bold low-poly bakery silhouette with proportional unstretched 32x flaky crust & caramel crease UVs + smooth thumb squish.
     */
    public static void renderCroissantSoftBody(float squish, VertexConsumer vc, PoseStack.Pose pose, int light, int overlay) {
        float sq = Math.max(0.0f, Math.min(1.15f, squish));
        float arcRad = (float) Math.toRadians(140.0);
        float curveR = 0.215f * (1.0f + sq * 0.06f);
        float[] ringScaleY = {0.36f, 0.72f, 0.94f, 1.18f, 0.94f, 0.72f, 0.36f};
        float[] ringScaleR = {0.34f, 0.70f, 0.92f, 1.12f, 0.92f, 0.70f, 0.34f};

        for (int i = 0; i < CROIS_RINGS; i++) {
            float u = i / (float) (CROIS_RINGS - 1);
            float xn = (u - 0.5f) * 2.0f;
            float theta = xn * (arcRad * 0.5f);
            float cx = (float) Math.sin(theta) * curveR;
            float cz = (float) (Math.cos(theta) * curveR - curveR * 0.72f);

            float radY = 0.098f * ringScaleY[i];
            float radR = 0.096f * ringScaleR[i];
            float press = (float) Math.exp(-(xn * xn) * 2.4) * sq;
            float nx = (float) Math.sin(theta);
            float nz = (float) Math.cos(theta);

            // Store TRUE ring interior spine center so outward normal test is 100% exact!
            float cyCenter = -press * 0.012f;
            CROIS_CENTERS[i][0] = cx;
            CROIS_CENTERS[i][1] = cyCenter;
            CROIS_CENTERS[i][2] = cz;

            for (int s = 0; s < CROIS_SEGS; s++) {
                double a = Math.PI / CROIS_SEGS + 2.0 * Math.PI * s / CROIS_SEGS;
                float ly = (float) Math.sin(a) * radY;
                float lr = (float) Math.cos(a) * radR;
                if (ly > 0f) ly *= (1.0f - press * 0.46f);
                else         ly *= (1.0f - press * 0.14f);
                lr *= (1.0f + press * 0.22f);
                ly += cyCenter;

                CROIS_SCRATCH[i][s][0] = cx + nx * lr;
                CROIS_SCRATCH[i][s][1] = ly;
                CROIS_SCRATCH[i][s][2] = cz + nz * lr;
            }
        }

        Matrix4f mat = pose.pose();
        Matrix3f normMat = pose.normal();

        // 6 watertight low-poly golden pastry segments — every single quad tested against TRUE spine center!
        for (int i = 0; i < CROIS_RINGS - 1; i++) {
            float[][] r0 = CROIS_SCRATCH[i];
            float[][] r1 = CROIS_SCRATCH[i + 1];
            int basePx = (i == 0 || i == 5) ? 192 : ((i == 2 || i == 3) ? 160 : 192);
            float mx = (CROIS_CENTERS[i][0] + CROIS_CENTERS[i + 1][0]) * 0.5f;
            float my = (CROIS_CENTERS[i][1] + CROIS_CENTERS[i + 1][1]) * 0.5f;
            float mz = (CROIS_CENTERS[i][2] + CROIS_CENTERS[i + 1][2]) * 0.5f;
            for (int s = 0; s < CROIS_SEGS; s++) {
                int sn = (s + 1) % CROIS_SEGS;
                emitDeformedPx(vc, mat, normMat, r1[s], r0[s], r0[sn], r1[sn], basePx + 2, 34, 28, 28, mx, my, mz, light, overlay);
            }
        }

        // Tapered low-poly horn caps (strictly outward away from adjacent interior ring center!)
        float[][] endL = CROIS_SCRATCH[0];
        float[][] endR = CROIS_SCRATCH[CROIS_RINGS - 1];
        CROIS_CAP0[0] = CROIS_CENTERS[0][0] - 0.026f;
        CROIS_CAP0[1] = CROIS_CENTERS[0][1] - 0.008f;
        CROIS_CAP0[2] = CROIS_CENTERS[0][2] - 0.018f;
        CROIS_CAP1[0] = CROIS_CENTERS[CROIS_RINGS - 1][0] + 0.026f;
        CROIS_CAP1[1] = CROIS_CENTERS[CROIS_RINGS - 1][1] - 0.008f;
        CROIS_CAP1[2] = CROIS_CENTERS[CROIS_RINGS - 1][2] - 0.018f;
        for (int s = 0; s < CROIS_SEGS; s++) {
            int sn = (s + 1) % CROIS_SEGS;
            emitDeformedPx(vc, mat, normMat, CROIS_CAP0, endL[sn], endL[s], endL[s], 194, 34, 28, 28,
                    CROIS_CENTERS[1][0], CROIS_CENTERS[1][1], CROIS_CENTERS[1][2], light, overlay);
            emitDeformedPx(vc, mat, normMat, CROIS_CAP1, endR[s], endR[sn], endR[sn], 194, 34, 28, 28,
                    CROIS_CENTERS[CROIS_RINGS - 2][0], CROIS_CENTERS[CROIS_RINGS - 2][1], CROIS_CENTERS[CROIS_RINGS - 2][2], light, overlay);
        }
    }

    private static void emitDeformedPx(
            VertexConsumer vc, Matrix4f mat, Matrix3f normMat,
            float[] p0, float[] p1, float[] p2, float[] p3,
            int px, int py, int pw, int ph,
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
        if (SCRATCH_NORM.dot(cx - rx, cy - ry, cz - rz) < 0f) {
            SCRATCH_NORM.negate();
            float[] t0 = p0; p0 = p3; p3 = t0;
            float[] t1 = p1; p1 = p2; p2 = t1;
        }
        SCRATCH_NORM.mul(normMat);
        if (SCRATCH_NORM.lengthSquared() > 1e-6f) SCRATCH_NORM.normalize();

        float pad = 0.002f;
        float u0 = px / 256.0f + pad, u1 = (px + pw) / 256.0f - pad;
        float v0 = py / 256.0f + pad, v1 = (py + ph) / 256.0f - pad;
        float key = SCRATCH_NORM.x * 0.20f + SCRATCH_NORM.y * 0.60f + SCRATCH_NORM.z * 0.35f;
        int sh = Math.round(Math.max(0.76f, Math.min(1.0f, 0.88f + key * 0.16f)) * 255f);
        vc.addVertex(mat, p0[0], p0[1], p0[2]).setColor(sh, sh, sh, 255).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(SCRATCH_NORM.x, SCRATCH_NORM.y, SCRATCH_NORM.z);
        vc.addVertex(mat, p1[0], p1[1], p1[2]).setColor(sh, sh, sh, 255).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(SCRATCH_NORM.x, SCRATCH_NORM.y, SCRATCH_NORM.z);
        vc.addVertex(mat, p2[0], p2[1], p2[2]).setColor(sh, sh, sh, 255).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(SCRATCH_NORM.x, SCRATCH_NORM.y, SCRATCH_NORM.z);
        vc.addVertex(mat, p3[0], p3[1], p3[2]).setColor(sh, sh, sh, 255).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(SCRATCH_NORM.x, SCRATCH_NORM.y, SCRATCH_NORM.z);
    }

    public static void renderPart(Quad[] quads, VertexConsumer vc, PoseStack.Pose pose, int light, int overlay) {
        Matrix4f mat = pose.pose();
        Matrix3f normMat = pose.normal();
        Vector3f n = SCRATCH_NORM;
        for (Quad q : quads) {
            n.set(q.nx, q.ny, q.nz).mul(normMat);
            if (n.lengthSquared() > 1e-6f) n.normalize();
            vc.addVertex(mat, q.x0, q.y0, q.z0).setColor(255, 255, 255, 255).setUv(q.u0, q.v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x1, q.y1, q.z1).setColor(255, 255, 255, 255).setUv(q.u0, q.v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x2, q.y2, q.z2).setColor(255, 255, 255, 255).setUv(q.u1, q.v1).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            vc.addVertex(mat, q.x3, q.y3, q.z3).setColor(255, 255, 255, 255).setUv(q.u1, q.v0).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
        }
    }

    private static float[][] extrudeZ(float[][] xy, float z) {
        float[][] out = new float[xy.length][3];
        for (int i = 0; i < xy.length; i++) out[i] = new float[]{xy[i][0], xy[i][1], z};
        return out;
    }

    private static float[][] ovalYAt(int n, float cx, float y, float cz, float rx, float rz) {
        float[][] out = new float[n][3];
        for (int i = 0; i < n; i++) {
            double a = 2.0 * Math.PI * i / n;
            out[i] = new float[]{cx + (float) Math.cos(a) * rx, y, cz + (float) Math.sin(a) * rz};
        }
        return out;
    }

    private static float[][] ovalZAt(int n, float cx, float cy, float z, float rx, float ry) {
        float[][] out = new float[n][3];
        for (int i = 0; i < n; i++) {
            double a = 2.0 * Math.PI * i / n;
            out[i] = new float[]{cx + (float) Math.cos(a) * rx, cy + (float) Math.sin(a) * ry, z};
        }
        return out;
    }

    /**
     * Proportional texel-density box builder (64px per 1.0 item unit): every face gets exact square pixels with ZERO stretching!
     */
    private static void addBoxPx(List<Quad> out, float x0, float y0, float z0, float x1, float y1, float z1, int px, int py, int pw, int ph) {
        float cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f, cz = (z0 + z1) * 0.5f;
        float dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0), dz = Math.abs(z1 - z0);
        int ux = Math.max(1, Math.min(pw, Math.round(dx * 64.0f)));
        int uy = Math.max(1, Math.min(ph, Math.round(dy * 64.0f)));
        int uz = Math.max(1, Math.min(pw, Math.round(dz * 64.0f)));
        int uzH = Math.max(1, Math.min(ph, Math.round(dz * 64.0f)));

        addQuadPx(out, new float[]{x0, y1, z1}, new float[]{x0, y0, z1}, new float[]{x1, y0, z1}, new float[]{x1, y1, z1}, px, py, ux, uy, cx, cy, cz);
        addQuadPx(out, new float[]{x1, y1, z0}, new float[]{x1, y0, z0}, new float[]{x0, y0, z0}, new float[]{x0, y1, z0}, px, py, ux, uy, cx, cy, cz);
        addQuadPx(out, new float[]{x1, y1, z1}, new float[]{x1, y0, z1}, new float[]{x1, y0, z0}, new float[]{x1, y1, z0}, px, py, uz, uy, cx, cy, cz);
        addQuadPx(out, new float[]{x0, y1, z0}, new float[]{x0, y0, z0}, new float[]{x0, y0, z1}, new float[]{x0, y1, z1}, px, py, uz, uy, cx, cy, cz);
        addQuadPx(out, new float[]{x0, y1, z0}, new float[]{x0, y1, z1}, new float[]{x1, y1, z1}, new float[]{x1, y1, z0}, px, py, ux, uzH, cx, cy, cz);
        addQuadPx(out, new float[]{x0, y0, z1}, new float[]{x0, y0, z0}, new float[]{x1, y0, z0}, new float[]{x1, y0, z1}, px, py, ux, uzH, cx, cy, cz);
    }

    private static void addSpherePx(List<Quad> out, float cx, float cy, float cz, float rx, float ry, float rz, int segs, int rings, int px, int py, int pw, int ph) {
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
        loftPx(out, ringArr, px, py, pw, ph, true, cx, cy, cz);
        float[] bot = {cx, cy - ry, cz}, top = {cx, cy + ry, cz};
        for (int s = 0; s < segs; s++) {
            int j = (s + 1) % segs;
            addQuadPx(out, bot, ringArr[0][j], ringArr[0][s], ringArr[0][s], px, py, pw, ph, cx, cy, cz);
            addQuadPx(out, top, ringArr[rings - 2][s], ringArr[rings - 2][j], ringArr[rings - 2][j], px, py, pw, ph, cx, cy, cz);
        }
    }

    private static void loftPx(List<Quad> out, float[][][] rings, int px, int py, int pw, int ph, boolean closed, float rx, float ry, float rz) {
        for (int r = 0; r < rings.length - 1; r++) {
            float[][] a = rings[r], b = rings[r + 1];
            int count = closed ? a.length : a.length - 1;
            for (int i = 0; i < count; i++) {
                int j = (i + 1) % a.length;
                addQuadPx(out, b[i], a[i], a[j], b[j], px, py, pw, ph, rx, ry, rz);
            }
        }
    }

    private static void loftPxInward(List<Quad> out, float[][][] rings, int px, int py, int pw, int ph, boolean closed, float rx, float ry, float rz) {
        for (int r = 0; r < rings.length - 1; r++) {
            float[][] a = rings[r], b = rings[r + 1];
            int count = closed ? a.length : a.length - 1;
            for (int i = 0; i < count; i++) {
                int j = (i + 1) % a.length;
                addQuadPxInward(out, b[i], a[i], a[j], b[j], px, py, pw, ph, rx, ry, rz);
            }
        }
    }

    private static void addQuadPxInward(List<Quad> out, float[] p0, float[] p1, float[] p2, float[] p3, int px, int py, int pw, int ph, float rx, float ry, float rz) {
        Vector3f v0 = new Vector3f(p0[0], p0[1], p0[2]);
        Vector3f v1 = new Vector3f(p1[0], p1[1], p1[2]);
        Vector3f v2 = new Vector3f(p2[0], p2[1], p2[2]);
        Vector3f v3 = new Vector3f(p3[0], p3[1], p3[2]);
        Vector3f n = new Vector3f(v1).sub(v0).cross(new Vector3f(v2).sub(v0));
        if (n.lengthSquared() < 1e-8f) n.set(0, 1, 0); else n.normalize();
        float cx = (p0[0] + p1[0] + p2[0] + p3[0]) * 0.25f;
        float cy = (p0[1] + p1[1] + p2[1] + p3[1]) * 0.25f;
        float cz = (p0[2] + p1[2] + p2[2] + p3[2]) * 0.25f;
        // Point INWARD toward (rx, ry, rz) for interior tank/ring walls!
        if (n.dot(cx - rx, cy - ry, cz - rz) > 0) {
            n.negate();
            Vector3f t0 = v0; v0 = v3; v3 = t0;
            Vector3f t1 = v1; v1 = v2; v2 = t1;
        }
        float pad = 0.002f;
        float u0 = px / 256.0f + pad, u1 = (px + pw) / 256.0f - pad;
        float v0t = py / 256.0f + pad, v1t = (py + ph) / 256.0f - pad;
        out.add(new Quad(v0.x, v0.y, v0.z, v1.x, v1.y, v1.z, v2.x, v2.y, v2.z, v3.x, v3.y, v3.z, n.x, n.y, n.z, u0, v0t, u1, v1t));
    }

    private static void capRingPx(List<Quad> out, float[][] ring, float[] center, int px, int py, int pw, int ph, boolean flip, float rx, float ry, float rz) {
        for (int i = 0; i < ring.length; i++) {
            int j = (i + 1) % ring.length;
            if (flip) addQuadPx(out, center, ring[i], ring[j], ring[j], px, py, pw, ph, rx, ry, rz);
            else      addQuadPx(out, center, ring[j], ring[i], ring[i], px, py, pw, ph, rx, ry, rz);
        }
    }

    private static void addQuadPx(List<Quad> out, float[] p0, float[] p1, float[] p2, float[] p3, int px, int py, int pw, int ph, float rx, float ry, float rz) {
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

        float pad = 0.002f;
        float u0 = px / 256.0f + pad, u1 = (px + pw) / 256.0f - pad;
        float v0t = py / 256.0f + pad, v1t = (py + ph) / 256.0f - pad;
        out.add(new Quad(v0.x, v0.y, v0.z, v1.x, v1.y, v1.z, v2.x, v2.y, v2.z, v3.x, v3.y, v3.z, n.x, n.y, n.z, u0, v0t, u1, v1t));
    }
}
