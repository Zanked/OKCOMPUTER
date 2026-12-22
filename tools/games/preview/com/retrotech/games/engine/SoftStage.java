package com.retrotech.games.engine;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** Программный Stage для проверок без Minecraft: рисует тот же кадр, что и видеокарта, в обычную картинку 480x320. */
public final class SoftStage implements Stage {
    public static final int W = Cam.W, H = Cam.H;
    public final int[] rgb = new int[W * H];
    private final float[] zb = new float[W * H];
    private final Model md;
    private final int[] scene, ui;
    private final int sw, sh, uw, uh;
    private final float[] view = new float[16], mv = new float[16];
    private float F = Cam.F, fog = 1, far = Cam.FAR;
    private Air air;
    private boolean bend = true;
    /** Местность: вторая модель и её картинка. */
    private Model land;
    private String landSheet;
    private int[] landTex;
    private int lw, lh;
    /** Окно, в которое рисуем: экран или его половина. */
    private int vx, vy, vw = W, vh = H;

    @Override
    public void land(Model m, String sheet) {
        land = m;
        if (m == null || sheet.equals(landSheet)) return;
        landSheet = sheet;
        try {
            BufferedImage a = ImageIO.read(new File(root, "textures/" + sheet + ".png"));
            lw = a.getWidth();
            lh = a.getHeight();
            landTex = a.getRGB(0, 0, lw, lh, null, 0, lw);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Какие детали не рисовать: без неба щели между кусками земли видны сразу. */
    public java.util.function.IntPredicate skip = id -> false;

    /**
     * Щели: пустые точки (без неба — розовые), у которых в паре точек по обе стороны одна и та же поверхность — на близкой
     * глубине. Просветы между далёкими друг от друга предметами не в счёт.
     */
    public int cracks;
    /** Считать щели в каждом кадре, как только готово 3D. */
    public boolean hunt;
    /** С какой строки экрана искать: выше дороги просветы между флажками и ветками — это нормально. */
    public int top;

    private int hunt() {
        boolean mark = true;
        int n = 0;
        int[] was = rgb.clone();
        for (int y = Math.max(3, top); y < H - 3; y++) for (int x = 3; x < W - 3; x++) {
            if (was[y * W + x] != 0xFFFF00FF) continue;
            boolean hit = false;
            for (int[] d : new int[][] {{1, 0}, {0, 1}}) {
                int a = 0, b = 0;
                for (int k = 1; k <= 3 && a == 0; k++) if (was[(y - d[1] * k) * W + x - d[0] * k] != 0xFFFF00FF) a = k;
                for (int k = 1; k <= 3 && b == 0; k++) if (was[(y + d[1] * k) * W + x + d[0] * k] != 0xFFFF00FF) b = k;
                if (a == 0 || b == 0 || a + b > 4) continue;
                float za = zb[(y - d[1] * a) * W + x - d[0] * a], zc = zb[(y + d[1] * b) * W + x + d[0] * b];
                hit |= Math.abs(za - zc) < 0.06F * Math.min(za, zc);
            }
            if (!hit) continue;
            n++;
            if (mark) rgb[y * W + x] = 0xFF00FF00;
        }
        return n;
    }

    /** Ничего не рисовать (пока игра просто проматывается к нужному месту). */
    public boolean off;
    /** Статистика кадра: деталей, треугольников, картинок интерфейса. */
    public int parts, tris, glyphs, quads;

    private final File root;

    public SoftStage(Model md, File sceneTex, File uiTex) throws Exception {
        this.md = md;
        root = sceneTex.getParentFile().getParentFile().getParentFile();
        BufferedImage a = ImageIO.read(sceneTex), b = ImageIO.read(uiTex);
        sw = a.getWidth();
        sh = a.getHeight();
        uw = b.getWidth();
        uh = b.getHeight();
        scene = a.getRGB(0, 0, sw, sh, null, 0, sw);
        ui = b.getRGB(0, 0, uw, uh, null, 0, uw);
    }

    @Override
    public void begin(Cam cam) {
        if (off) return;
        Arrays.fill(rgb, 0xFFFF00FF);                       // дырка в сцене сразу бросится в глаза
        Arrays.fill(zb, Float.MAX_VALUE);
        parts = tris = glyphs = quads = 0;
        again(cam);
    }

    @Override
    public void again(Cam cam) {
        if (off) return;
        vx = cam.vx;
        vy = cam.vy;
        vw = cam.vw;
        vh = cam.vh;
        cam.view(view);
        F = cam.f;
        far = cam.far * cam.deep;
        air = cam.air;
        fog = 1;
        bend = true;
    }

    @Override
    public void air(float k, boolean on) {
        fog = k;
        bend = on;
    }

    private void curve(float[] v) {
        if (air == null || !bend) return;
        for (int j = 0; j < 15; j += 5) {
            float d = Math.max(0, -v[j + 2]);
            v[j] += air.bendX * d * d;
            v[j + 1] -= air.bendY * d * d;
        }
    }

    private static float[] mul(float[] a, float[] b, float[] o) {
        for (int c = 0; c < 4; c++) for (int r = 0; r < 4; r++) o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
        return o;
    }

    private boolean spirit;

    @Override
    public void ghost(int id, float[] m, int color) {
        spirit = true;
        part(id, m, color, false);
        spirit = false;
    }

    @Override
    public void part(int id, float[] m, int color, boolean blend) {
        if (off || skip.test(id)) return;
        boolean far = id >= LAND;
        Model md = far ? land : this.md;
        int[] scene = far ? landTex : this.scene;
        int sw = far ? lw : this.sw, sh = far ? lh : this.sh;
        int k = (id & LAND - 1) * 2 + (blend ? 1 : 0), n = md.count[k], at = md.first[k] * Model.FLOATS;
        if (n == 0) return;
        parts++;
        mul(view, m, mv);
        float[] v = new float[15];
        for (int i = 0; i < n; i += 3) {
            for (int j = 0; j < 3; j++) {
                int p = at + (i + j) * 5;
                float x = md.data[p], y = md.data[p + 1], z = md.data[p + 2];
                v[j * 5] = mv[0] * x + mv[4] * y + mv[8] * z + mv[12];
                v[j * 5 + 1] = mv[1] * x + mv[5] * y + mv[9] * z + mv[13];
                v[j * 5 + 2] = mv[2] * x + mv[6] * y + mv[10] * z + mv[14];
                v[j * 5 + 3] = md.data[p + 3] * sw;
                v[j * 5 + 4] = md.data[p + 4] * sh;
            }
            curve(v);
            misty = air != null && fog > 0;
            tri(v, scene, sw, sh, color, blend || spirit);
            misty = false;
        }
    }

    @Override
    public void quad(float[] p, Spr s, int color) {
        if (off) return;
        quads++;
        float[][] c = new float[4][5];
        float[][] uv = {{s.u(), s.v()}, {s.u() + s.w(), s.v()}, {s.u() + s.w(), s.v() + s.h()}, {s.u(), s.v() + s.h()}};
        for (int i = 0; i < 4; i++) {
            float x = p[i * 3], y = p[i * 3 + 1], z = p[i * 3 + 2];
            for (int r = 0; r < 3; r++) c[i][r] = view[r] * x + view[4 + r] * y + view[8 + r] * z + view[12 + r];
            c[i][3] = uv[i][0];
            c[i][4] = uv[i][1];
        }
        float[] v = new float[15];
        for (int[] t : new int[][] {{0, 1, 2}, {0, 2, 3}}) {
            for (int j = 0; j < 3; j++) System.arraycopy(c[t[j]], 0, v, j * 5, 5);
            curve(v);
            tri(v, ui, uw, uh, color, true);
        }
    }

    private boolean misty;

    private int mist(int c, float d) {
        if (!misty) return c;
        float t = (float) Math.pow(Math.max(0, Math.min(1, (d - air.near) / (air.far - air.near))), 1.1) * air.max * fog;
        return Ui.mix(c, c & 0xFF000000 | air.color & 0xFFFFFF, t);
    }

    private static float[][] clip(float[] v) {
        float[][] in = {Arrays.copyOfRange(v, 0, 5), Arrays.copyOfRange(v, 5, 10), Arrays.copyOfRange(v, 10, 15)}, out = new float[4][];
        int n = 0;
        for (int i = 0; i < 3; i++) {
            float[] a = in[i], b = in[(i + 1) % 3];
            boolean ia = a[2] < -Cam.NEAR, ib = b[2] < -Cam.NEAR;
            if (ia) out[n++] = a;
            if (ia != ib) {
                float t = (-Cam.NEAR - a[2]) / (b[2] - a[2]);
                float[] q = new float[5];
                for (int k = 0; k < 5; k++) q[k] = a[k] + (b[k] - a[k]) * t;
                out[n++] = q;
            }
        }
        return Arrays.copyOf(out, n);
    }

    private void tri(float[] v, int[] tex, int tw, int th, int color, boolean blend) {
        tris++;
        float[][] c = clip(v);
        for (int k = 1; k + 1 < c.length; k++) raster(c[0], c[k], c[k + 1], tex, tw, th, color, blend);
    }

    private void raster(float[] a, float[] b, float[] c, int[] tex, int tw, int th, int color, boolean blend) {
        float ia = -1 / a[2], ib = -1 / b[2], ic = -1 / c[2];
        float mx = vx + vw / 2F, my = vy + vh / 2F, ax = mx + a[0] * ia * F, ay = my - a[1] * ia * F, bx = mx + b[0] * ib * F, by = my - b[1] * ib * F, cx = mx + c[0] * ic * F, cy = my - c[1] * ic * F;
        float d = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy);
        if (Math.abs(d) < 1e-9F) return;
        int x0 = Math.max(vx, (int) Math.floor(Math.min(ax, Math.min(bx, cx)))), x1 = Math.min(vx + vw - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, cx))));
        int y0 = Math.max(vy, (int) Math.floor(Math.min(ay, Math.min(by, cy)))), y1 = Math.min(vy + vh - 1, (int) Math.ceil(Math.max(ay, Math.max(by, cy))));
        for (int y = y0; y <= y1; y++)
            for (int x = x0; x <= x1; x++) {
                float px = x + 0.5F, py = y + 0.5F, u = ((by - cy) * (px - cx) + (cx - bx) * (py - cy)) / d, w = ((cy - ay) * (px - cx) + (ax - cx) * (py - cy)) / d, g = 1 - u - w;
                if (u < 0 || w < 0 || g < 0) continue;
                float iz = u * ia + w * ib + g * ic, z = 1 / iz;
                int o = y * W + x;
                if (z > zb[o] || z > far) continue;
                int tu = (int) Math.floor((u * a[3] * ia + w * b[3] * ib + g * c[3] * ic) * z), tv = (int) Math.floor((u * a[4] * ia + w * b[4] * ib + g * c[4] * ic) * z);
                int t = tex[Math.max(0, Math.min(th - 1, tv)) * tw + Math.max(0, Math.min(tw - 1, tu))];
                if (t >>> 24 == 0) continue;
                if (!blend) {
                    zb[o] = z;
                    rgb[o] = mist(0xFF000000 | over(0, t | 0xFF000000, color | 0xFF000000), z);
                } else if (misty) rgb[o] = over(rgb[o], mist(t & 0xFF000000 | over(0, t | 0xFF000000, color | 0xFF000000) & 0xFFFFFF, z), color & 0xFF000000 | 0xFFFFFF);
                else rgb[o] = over(rgb[o], t, color);
            }
    }

    /** Цвет t, умноженный на c, поверх d. */
    static int over(int d, int t, int c) {
        int al = (t >>> 24) * (c >>> 24) / 255, o = 0xFF000000;
        for (int s = 0; s < 24; s += 8) {
            int q = (t >> s & 255) * (c >> s & 255) / 255, p = d >> s & 255;
            o |= (p + (q - p) * al / 255 & 255) << s;
        }
        return o;
    }

    @Override
    public void spark(float x, float y, float w, float h, float depth, Spr s, int color) {
        if (off) return;
        quads++;
        blit(s.u(), s.v(), s.w(), s.h(), x, y, w, h, color, depth, vx, vy, vx + vw, vy + vh);
    }

    @Override
    public void end() {
        if (hunt && !off) cracks = hunt();
    }

    @Override
    public void glyph(int u, int v, int gw, int gh, float x, float y, float w, float h, int color) {
        if (off) return;
        glyphs++;
        blit(u, v, gw, gh, x, y, w, h, color, -1, 0, 0, W, H);
    }

    private void blit(int u, int v, int gw, int gh, float x, float y, float w, float h, int color, float depth, int cx0, int cy0, int cx1, int cy1) {
        int x0 = Math.max(cx0, (int) Math.ceil(x - 0.5F)), y0 = Math.max(cy0, (int) Math.ceil(y - 0.5F));
        for (int py = y0; py < cy1 && py + 0.5F < y + h; py++)
            for (int px = x0; px < cx1 && px + 0.5F < x + w; px++) {
                int o = py * W + px;
                if (depth >= 0 && depth > zb[o]) continue;
                int tu = u + Math.min(gw - 1, (int) ((px + 0.5F - x) / w * gw)), tv = v + Math.min(gh - 1, (int) ((py + 0.5F - y) / h * gh)), t = ui[tv * uw + tu];
                if (t >>> 24 != 0) rgb[o] = over(rgb[o], t, color);
            }
    }

    public BufferedImage image(int k) {
        BufferedImage im = new BufferedImage(W * k, H * k, BufferedImage.TYPE_INT_RGB);
        int[] row = new int[W * k];
        for (int y = 0; y < H * k; y++) {
            for (int x = 0; x < W * k; x++) row[x] = rgb[y / k * W + x / k];
            im.setRGB(0, y, W * k, 1, row, 0, W * k);
        }
        return im;
    }

    public void save(String file, int k) throws Exception {
        ImageIO.write(image(k), "png", new File(file));
    }
}
