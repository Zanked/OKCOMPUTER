package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.retrotech.RetroTech;
import com.retrotech.client.camera.Photos;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.SpriteBatch;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.OsAtlas;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Random;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Рисовалка: пиксельный холст 144x96. Слева — инструменты (карандаш, кисть, спрей, ластик, линия, рамка, заливка,
 * пипетка), сверху — ползунки оттенка, насыщенности и яркости, справа — палитра. Отмена и возврат (Ctrl+Z / Ctrl+Y),
 * сохранение в «Фото». Холст живёт, пока открыта игра: окно закрыли и открыли — рисунок на месте.
 * Холст — одна текстура: обновляется только когда что-то нарисовано, а рисуется одним квадом.
 */
public final class PaintApp implements OsApp {
    private static final int CW = 144, CH = 96, HISTORY = 40, SAVE_SCALE = 4;
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "os/paint");

    private static final int BG = 0xFFEFEEE9, PANEL = 0xFFFAFAF8, PANEL_EDGE = 0xFFD9D8D2, INK = 0xFF1D1D1F, INK2 = 0xFF8E8E93,
            HOT = 0xFFFF2D55, WHITE = 0xFFFFFFFF;
    /** PICO-8: 16 цветов, которые хорошо сочетаются в пикселях. */
    private static final int[] PALETTE = {0x000000, 0x1D2B53, 0x7E2553, 0x008751, 0xAB5236, 0x5F574F, 0xC2C3C7, 0xFFF1E8,
            0xFF004D, 0xFFA300, 0xFFEC27, 0x00E436, 0x29ADFF, 0x83769C, 0xFF77A8, 0xFFCCAA};
    private static final int PENCIL = 0, BRUSH = 1, SPRAY = 2, ERASER = 3, LINE = 4, RECT = 5, FILL = 6, PICK = 7;

    // холст живёт между открытиями окна
    private static final int[] PX = new int[CW * CH];
    private static final ArrayDeque<int[]> UNDO = new ArrayDeque<>(), REDO = new ArrayDeque<>();
    private static final int[] STACK = new int[CW * CH * 4];
    private static boolean fresh = true;
    private static int tool = PENCIL, size = 3;
    private static float hue = 0.97F, sat = 0.9F, bri = 1F;

    private final OsScreen os;
    private int w = 392, h = 256;
    private DynamicTexture tex;
    private boolean dirty = true;
    private final Random rnd = new Random(7);

    // геометрия кадра
    private int railX, railY, railH, palX, palY, cvX, cvY, zoom = 1, sliderX, sliderW, sliderGap;
    // ввод
    private int grab = -1;
    private boolean stroking;
    private int lastX, lastY, startX, startY;
    private int[] base;
    private int hoverX = -1, hoverY = -1;
    private String toast = "";
    private long toastAt;

    public PaintApp(OsScreen os) {
        this.os = os;
        if (fresh) {
            java.util.Arrays.fill(PX, WHITE);
            fresh = false;
        }
    }

    @Override public String title() { return tr("os.retrotech.app.paint"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 392; }
    @Override public int defaultHeight() { return 256; }
    @Override public int minWidth() { return 300; }
    @Override public int minHeight() { return 212; }
    @Override public boolean grabbing() { return grab >= 0; }

    @Override
    public void opened() {
        dirty = true;
    }

    @Override
    public void closed() {
        stroking = false;
        grab = -1;
        if (tex != null) {
            Minecraft.getInstance().getTextureManager().release(TEX);
            tex = null;
        }
    }

    // ------------------------------------------------------------------ цвет
    private static int color() {
        return 0xFF000000 | Mth.hsvToRgb(hue, sat, bri);
    }

    private static void setColor(int argb) {
        float r = (argb >> 16 & 0xFF) / 255F, g = (argb >> 8 & 0xFF) / 255F, b = (argb & 0xFF) / 255F;
        float mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b)), d = mx - mn;
        float hh = 0;
        if (d > 0) {
            if (mx == r) hh = ((g - b) / d) % 6;
            else if (mx == g) hh = (b - r) / d + 2;
            else hh = (r - g) / d + 4;
            hh /= 6;
            if (hh < 0) hh += 1;
        }
        hue = hh;
        sat = mx == 0 ? 0 : d / mx;
        bri = mx;
    }

    // ------------------------------------------------------------------ рисование в массив
    private static void set(int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < CW && y < CH) PX[y * CW + x] = c;
    }

    private static boolean inDisc(int dx, int dy, int d) {
        if (d <= 1) return true;
        float c = ((-(d - 1) / 2) + d / 2) / 2F;
        float ex = dx - c, ey = dy - c;
        return ex * ex + ey * ey <= d * d / 4F - 0.5F;
    }

    private static void disc(int cx, int cy, int d, int c) {
        int lo = -(d - 1) / 2, hi = d / 2;
        for (int dy = lo; dy <= hi; dy++) for (int dx = lo; dx <= hi; dx++) if (inDisc(dx, dy, d)) set(cx + dx, cy + dy, c);
    }

    private void stamp(int x, int y) {
        switch (tool) {
            case PENCIL -> set(x, y, color());
            case ERASER -> disc(x, y, size + 1, WHITE);
            case SPRAY -> {
                int r = size + 2, n = r * r / 2 + 2, c = color();
                for (int i = 0; i < n; i++) {
                    int dx = rnd.nextInt(2 * r + 1) - r, dy = rnd.nextInt(2 * r + 1) - r;
                    if (dx * dx + dy * dy <= r * r) set(x + dx, y + dy, c);
                }
            }
            default -> disc(x, y, size, color());
        }
    }

    private void line(int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            stamp(x0, y0);
            if (x0 == x1 && y0 == y1) break;
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    private void shape(int x0, int y0, int x1, int y1) {
        if (tool == LINE) {
            line(x0, y0, x1, y1);
            return;
        }
        line(x0, y0, x1, y0);
        line(x1, y0, x1, y1);
        line(x1, y1, x0, y1);
        line(x0, y1, x0, y0);
    }

    private static void flood(int x, int y, int c) {
        int target = PX[y * CW + x];
        if (target == c) return;
        int sp = 0;
        STACK[sp++] = y * CW + x;
        while (sp > 0) {
            int i = STACK[--sp];
            if (PX[i] != target) continue;
            PX[i] = c;
            int cx = i % CW, cy = i / CW;
            if (cx > 0 && PX[i - 1] == target) STACK[sp++] = i - 1;
            if (cx < CW - 1 && PX[i + 1] == target) STACK[sp++] = i + 1;
            if (cy > 0 && PX[i - CW] == target) STACK[sp++] = i - CW;
            if (cy < CH - 1 && PX[i + CW] == target) STACK[sp++] = i + CW;
        }
    }

    // ------------------------------------------------------------------ история
    private static void remember(int[] snapshot) {
        UNDO.push(snapshot);
        while (UNDO.size() > HISTORY) UNDO.removeLast();
        REDO.clear();
    }

    private void undo() {
        if (UNDO.isEmpty()) return;
        REDO.push(PX.clone());
        System.arraycopy(UNDO.pop(), 0, PX, 0, PX.length);
        dirty = true;
    }

    private void redo() {
        if (REDO.isEmpty()) return;
        UNDO.push(PX.clone());
        System.arraycopy(REDO.pop(), 0, PX, 0, PX.length);
        dirty = true;
    }

    private void clear() {
        remember(PX.clone());
        java.util.Arrays.fill(PX, WHITE);
        dirty = true;
        say(tr("os.retrotech.paint.cleared"));
    }

    private void say(String s) {
        toast = s;
        toastAt = System.currentTimeMillis();
    }

    private void save() {
        int[] copy = PX.clone();
        Minecraft mc = Minecraft.getInstance();
        File dir = new File(mc.gameDirectory, "screenshots");
        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date());
        say(tr("os.retrotech.paint.saved"));
        Util.ioPool().execute(() -> {
            try (NativeImage out = new NativeImage(NativeImage.Format.RGBA, CW * SAVE_SCALE, CH * SAVE_SCALE, false)) {
                for (int y = 0; y < CH * SAVE_SCALE; y++) {
                    for (int x = 0; x < CW * SAVE_SCALE; x++) out.setPixelRGBA(x, y, abgr(copy[(y / SAVE_SCALE) * CW + x / SAVE_SCALE]));
                }
                dir.mkdirs();
                File f = new File(dir, "drawing_" + stamp + ".png");
                for (int i = 2; f.exists(); i++) f = new File(dir, "drawing_" + stamp + "_" + i + ".png");
                out.writeToFile(f);
            } catch (Exception e) {
                System.err.println("[RetroTech] paint save failed: " + e);
            }
            mc.execute(() -> Photos.version++);
        });
    }

    private static int abgr(int argb) {
        return 0xFF000000 | (argb & 0xFF) << 16 | (argb >> 8 & 0xFF) << 8 | (argb >> 16 & 0xFF);
    }

    // ------------------------------------------------------------------ раскладка
    private void layout() {
        railX = 5;
        railY = 26;
        railH = Math.min(h - railY - 5, 150);
        palX = w - 27;
        palY = 26;
        int areaX = railX + 46 + 6, areaW = palX - 6 - areaX, areaY = 26, areaH = h - areaY - 6;
        zoom = Math.max(1, Math.min(areaW / CW, areaH / CH));
        cvX = areaX + (areaW - CW * zoom) / 2;
        cvY = areaY + (areaH - CH * zoom) / 2;
        sliderX = 46;
        sliderGap = 6;
        sliderW = (w - 8 - sliderX - 2 * sliderGap) / 3;
    }

    private boolean onCanvas(int mx, int my) {
        return in(cvX, cvY, CW * zoom, CH * zoom, mx, my);
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        layout();
        rect(g, 0, 0, w, h, winR, BG);
        sliders(g);
        rail(g, mx, my);
        palette(g, mx, my);
        canvas(g, mx, my);
        if (!toast.isEmpty() && System.currentTimeMillis() - toastAt < 1800) {
            int tw = com.retrotech.client.os.OsDraw.width(toast, true) + 16, tx = cvX + CW * zoom / 2 - tw / 2, ty = cvY + CH * zoom - 18;
            rect(g, tx, ty, tw, 13, 4, 0xE61D1D1F);
            text(g, toast, tx + 8, ty + 3, WHITE, true, tw);
        }
    }

    private void sliders(GuiGraphics g) {
        for (int k = 0; k < 3; k++) {
            int x = sliderX + k * (sliderW + sliderGap), y = 5, bw = sliderW - 28, bh = 12;
            rect(g, x - 1, y - 1, sliderW - 25, bh + 2, 2, PANEL_EDGE);
            for (int i = 0; i < bw; i += 2) {
                float t = i / (float) Math.max(1, bw - 1);
                int c = 0xFF000000 | switch (k) {
                    case 0 -> Mth.hsvToRgb(t, 1, 1);
                    case 1 -> Mth.hsvToRgb(hue, t, bri);
                    default -> Mth.hsvToRgb(hue, sat, t);
                };
                fill(g, x + i, y, Math.min(2, bw - i), bh, c);
            }
            float v = k == 0 ? hue : k == 1 ? sat : bri;
            int kx = x + Math.round(v * (bw - 1));
            fill(g, kx - 1, y - 2, 4, bh + 4, INK);
            fill(g, kx, y - 1, 2, bh + 2, WHITE);
            rect(g, x + bw + 2, y - 1, 24, bh + 2, 2, PANEL);
            String val = k == 0 ? Math.round(hue * 360) + "°" : Math.round((k == 1 ? sat : bri) * 100) + "%";
            textCentered(g, val, x + bw + 14, y + 2, INK, false, 22);
        }
    }

    private void rail(GuiGraphics g, int mx, int my) {
        rect(g, railX, railY, 46, railH, 5, PANEL);
        outline(g, railX, railY, 46, railH, 5, PANEL_EDGE);
        int col = color();
        for (int t = 0; t < 8; t++) {
            int x = railX + 2 + (t % 2) * 22, y = railY + 3 + (t / 2) * 20;
            boolean on = tool == t, over = in(x, y, 20, 18, mx, my);
            if (on) rect(g, x, y, 20, 18, 3, HOT);
            else if (over) rect(g, x, y, 20, 18, 3, 0xFFEDEDEF);
            icon(g, t, x + 4, y + 3, on ? WHITE : INK, col);
        }
        int y = railY + 3 + 4 * 20 + 1;
        fill(g, railX + 5, y - 2, 36, 1, PANEL_EDGE);
        // размер: − 3 +
        boolean m1 = in(railX + 2, y + 1, 12, 13, mx, my), m2 = in(railX + 32, y + 1, 12, 13, mx, my);
        rect(g, railX + 2, y + 1, 12, 13, 3, m1 ? 0xFFE2E2E6 : 0xFFEDEDEF);
        rect(g, railX + 32, y + 1, 12, 13, 3, m2 ? 0xFFE2E2E6 : 0xFFEDEDEF);
        fill(g, railX + 5, y + 7, 6, 1, INK);
        fill(g, railX + 35, y + 7, 6, 1, INK);
        fill(g, railX + 38, y + 4, 1, 7, INK);
        textCentered(g, String.valueOf(size), railX + 23, y + 4, INK, true, 14);
        int by = y + 17;
        if (by + 18 > railY + railH) return;
        Sprite[] gl = {OsAtlas.G_REPLY, OsAtlas.G_FORWARD, OsAtlas.G_TRASH, OsAtlas.G_DOWN};
        for (int k = 0; k < 4; k++) {
            int x = railX + 2 + (k % 2) * 22, yy = by + (k / 2) * 20;
            boolean over = in(x, yy, 20, 18, mx, my);
            boolean off = k == 0 && UNDO.isEmpty() || k == 1 && REDO.isEmpty();
            rect(g, x, yy, 20, 18, 3, over && !off ? 0xFFE2E2E6 : 0xFFEDEDEF);
            glyphCentered(g, gl[k], x + 10, yy + 9, off ? 0xFFC4C4C8 : k == 3 ? HOT : INK);
        }
    }

    private void palette(GuiGraphics g, int mx, int my) {
        int ph = Math.min(h - palY - 5, 108);
        rect(g, palX, palY, 23, ph, 5, PANEL);
        outline(g, palX, palY, 23, ph, 5, PANEL_EDGE);
        int col = color();
        rect(g, palX + 2, palY + 3, 19, 15, 3, INK);
        rect(g, palX + 3, palY + 4, 17, 13, 2, col);
        fill(g, palX + 5, palY + 5, 6, 1, Theme.mix(col, WHITE, 0.45F));
        for (int i = 0; i < PALETTE.length; i++) {
            int x = palX + 2 + (i % 2) * 10, y = palY + 22 + (i / 2) * 10;
            if (y + 9 > palY + ph) break;
            int c = 0xFF000000 | PALETTE[i];
            boolean on = c == col, over = in(x, y, 9, 9, mx, my);
            fill(g, x, y, 9, 9, c);
            fill(g, x, y, 9, 1, Theme.mix(c, WHITE, 0.3F));
            if (on || over) {
                fill(g, x - 1, y - 1, 11, 1, on ? WHITE : INK2);
                fill(g, x - 1, y + 9, 11, 1, on ? WHITE : INK2);
                fill(g, x - 1, y, 1, 9, on ? WHITE : INK2);
                fill(g, x + 9, y, 1, 9, on ? WHITE : INK2);
            }
        }
    }

    private void canvas(GuiGraphics g, int mx, int my) {
        int cw = CW * zoom, ch = CH * zoom;
        rect(g, cvX - 1, cvY - 1, cw + 2, ch + 2, 1, INK);
        fill(g, cvX + 2, cvY + ch + 1, cw, 2, 0x26000000);
        if (tex == null) {
            tex = new DynamicTexture(new NativeImage(NativeImage.Format.RGBA, CW, CH, false));
            Minecraft.getInstance().getTextureManager().register(TEX, tex);
            dirty = true;
        }
        if (dirty) {
            NativeImage im = tex.getPixels();
            if (im != null) {
                for (int y = 0; y < CH; y++) for (int x = 0; x < CW; x++) im.setPixelRGBA(x, y, abgr(PX[y * CW + x]));
                tex.upload();
            }
            dirty = false;
        }
        SpriteBatch.add(g, TEX, CW, CH, cvX, cvY, cw, ch, 0, 0, CW, CH, faded(WHITE));
        SpriteBatch.flush();
        // след кисти под курсором
        hoverX = onCanvas(mx, my) ? (mx - cvX) / zoom : -1;
        hoverY = onCanvas(mx, my) ? (my - cvY) / zoom : -1;
        if (hoverX >= 0 && tool != FILL && tool != PICK && !stroking) {
            int d = tool == PENCIL ? 1 : tool == ERASER ? size + 1 : size, r = tool == SPRAY ? size + 2 : -1;
            if (r > 0) outline(g, cvX + (hoverX - r) * zoom, cvY + (hoverY - r) * zoom, (2 * r + 1) * zoom, (2 * r + 1) * zoom, 0, 0x66000000);
            else if (d <= 12) {
                int lo = -(d - 1) / 2, hi = d / 2;
                for (int dy = lo; dy <= hi; dy++) {
                    for (int dx = lo; dx <= hi; dx++) {
                        int px = hoverX + dx, py = hoverY + dy;
                        if (px < 0 || py < 0 || px >= CW || py >= CH || !inDisc(dx, dy, d)) continue;
                        fill(g, cvX + px * zoom, cvY + py * zoom, zoom, zoom, 0x59000000);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ значки инструментов (12x12, чистым пикселем)
    private static void dot(GuiGraphics g, int x, int y, int w, int h, int c) {
        fill(g, x, y, w, h, c);
    }

    private static void pline(GuiGraphics g, int x0, int y0, int x1, int y1, int t, int c) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            fill(g, x0, y0, t, t, c);
            if (x0 == x1 && y0 == y1) break;
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    private static void icon(GuiGraphics g, int t, int x, int y, int ink, int acc) {
        switch (t) {
            case PENCIL -> {
                pline(g, x + 3, y + 8, x + 9, y + 2, 2, ink);
                dot(g, x + 1, y + 9, 2, 2, acc);
                dot(g, x + 10, y + 1, 2, 2, ink);
            }
            case BRUSH -> {
                pline(g, x + 5, y + 6, x + 10, y + 1, 2, ink);
                dot(g, x + 2, y + 7, 3, 4, acc);
                dot(g, x + 1, y + 8, 5, 2, acc);
                dot(g, x + 4, y + 6, 2, 2, ink);
            }
            case SPRAY -> {
                dot(g, x + 2, y + 5, 5, 7, ink);
                dot(g, x + 3, y + 3, 3, 2, ink);
                dot(g, x + 4, y + 1, 1, 2, ink);
                dot(g, x + 3, y + 7, 3, 2, acc);
                dot(g, x + 8, y + 2, 1, 1, acc);
                dot(g, x + 10, y + 1, 1, 1, acc);
                dot(g, x + 10, y + 4, 1, 1, acc);
                dot(g, x + 8, y + 5, 1, 1, acc);
                dot(g, x + 11, y + 6, 1, 1, acc);
            }
            case ERASER -> {
                dot(g, x + 1, y + 4, 10, 6, ink);
                dot(g, x + 1, y + 4, 4, 6, 0xFFFF8FA3);
                dot(g, x + 1, y + 9, 10, 1, ink);
            }
            case LINE -> {
                pline(g, x + 2, y + 9, x + 9, y + 2, 2, ink);
                dot(g, x, y + 9, 3, 3, ink);
                dot(g, x + 9, y, 3, 3, ink);
            }
            case RECT -> {
                dot(g, x + 1, y + 2, 10, 2, ink);
                dot(g, x + 1, y + 8, 10, 2, ink);
                dot(g, x + 1, y + 2, 2, 8, ink);
                dot(g, x + 9, y + 2, 2, 8, ink);
            }
            case FILL -> {
                dot(g, x + 2, y + 4, 7, 7, ink);
                dot(g, x + 3, y + 3, 5, 1, ink);
                dot(g, x + 4, y + 1, 1, 2, ink);
                dot(g, x + 3, y + 6, 5, 3, acc);
                dot(g, x + 10, y + 6, 2, 3, acc);
                dot(g, x + 10, y + 9, 2, 2, acc);
            }
            default -> {                                                   // пипетка
                pline(g, x + 2, y + 9, x + 8, y + 3, 2, ink);
                dot(g, x + 8, y + 1, 4, 4, ink);
                dot(g, x + 1, y + 10, 2, 2, acc);
            }
        }
    }

    // ------------------------------------------------------------------ ввод
    private void slider(int k, int mx) {
        int x = sliderX + k * (sliderW + sliderGap), bw = sliderW - 28;
        float v = Mth.clamp((mx - x) / (float) Math.max(1, bw - 1), 0F, 1F);
        if (k == 0) hue = v >= 0.999F ? 0.999F : v;
        else if (k == 1) sat = v;
        else bri = v;
    }

    private int cell(int mx, int my) {
        int x = (mx - cvX) / zoom, y = (my - cvY) / zoom;
        return Math.max(0, Math.min(CH - 1, y)) * CW + Math.max(0, Math.min(CW - 1, x));
    }

    @Override
    public boolean click(int mx, int my) {
        layout();
        for (int k = 0; k < 3; k++) {
            int x = sliderX + k * (sliderW + sliderGap);
            if (in(x - 2, 2, sliderW - 25, 18, mx, my)) {
                grab = k;
                slider(k, mx);
                os.click();
                return true;
            }
        }
        for (int t = 0; t < 8; t++) {
            if (in(railX + 2 + (t % 2) * 22, railY + 3 + (t / 2) * 20, 20, 18, mx, my)) {
                tool = t;
                os.click();
                return true;
            }
        }
        int y = railY + 3 + 4 * 20 + 1;
        if (in(railX + 2, y + 1, 12, 13, mx, my)) {
            size = Math.max(1, size - 1);
            os.click();
            return true;
        }
        if (in(railX + 32, y + 1, 12, 13, mx, my)) {
            size = Math.min(16, size + 1);
            os.click();
            return true;
        }
        int by = y + 17;
        for (int k = 0; k < 4 && by + 18 <= railY + railH; k++) {
            if (!in(railX + 2 + (k % 2) * 22, by + (k / 2) * 20, 20, 18, mx, my)) continue;
            os.click();
            switch (k) {
                case 0 -> undo();
                case 1 -> redo();
                case 2 -> clear();
                default -> save();
            }
            return true;
        }
        for (int i = 0; i < PALETTE.length; i++) {
            if (in(palX + 2 + (i % 2) * 10, palY + 22 + (i / 2) * 10, 9, 9, mx, my)) {
                setColor(0xFF000000 | PALETTE[i]);
                os.click();
                return true;
            }
        }
        if (onCanvas(mx, my)) {
            beginStroke(mx, my);
            return true;
        }
        return false;
    }

    private void beginStroke(int mx, int my) {
        int x = (mx - cvX) / zoom, y = (my - cvY) / zoom;
        if (tool == PICK) {
            setColor(PX[cell(mx, my)]);
            return;
        }
        remember(PX.clone());
        stroking = true;
        startX = lastX = x;
        startY = lastY = y;
        if (tool == FILL) {
            flood(x, y, color());
            stroking = false;
        } else if (tool == LINE || tool == RECT) {
            base = PX.clone();
            shape(x, y, x, y);
        } else stamp(x, y);
        dirty = true;
    }

    @Override
    public void drag(int mx, int my) {
        if (grab >= 0) {
            slider(grab, mx);
            return;
        }
        int x = Mth.clamp((mx - cvX) / zoom, 0, CW - 1), y = Mth.clamp((my - cvY) / zoom, 0, CH - 1);
        if (mx < cvX) x = 0;
        if (my < cvY) y = 0;
        if (tool == PICK && onCanvas(mx, my)) {
            setColor(PX[cell(mx, my)]);
            return;
        }
        if (!stroking) return;
        if (tool == LINE || tool == RECT) {
            System.arraycopy(base, 0, PX, 0, PX.length);
            shape(startX, startY, x, y);
        } else {
            line(lastX, lastY, x, y);
        }
        lastX = x;
        lastY = y;
        dirty = true;
    }

    @Override
    public void release() {
        grab = -1;
        stroking = false;
        base = null;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (delta == 0) return false;
        size = Mth.clamp(size + (delta > 0 ? 1 : -1), 1, 16);
        return true;
    }

    @Override
    public boolean key(int key, int mods) {
        boolean ctrl = (mods & (2 | 8)) != 0;
        if (ctrl && key == InputConstants.KEY_Z) {
            if ((mods & 1) != 0) redo();
            else undo();
            return true;
        }
        if (ctrl && key == InputConstants.KEY_Y) {
            redo();
            return true;
        }
        if (ctrl && key == InputConstants.KEY_S) {
            save();
            return true;
        }
        if (ctrl) return false;
        int t = switch (key) {
            case InputConstants.KEY_P -> PENCIL;
            case InputConstants.KEY_B -> BRUSH;
            case InputConstants.KEY_S -> SPRAY;
            case InputConstants.KEY_E -> ERASER;
            case InputConstants.KEY_L -> LINE;
            case InputConstants.KEY_R -> RECT;
            case InputConstants.KEY_F -> FILL;
            case InputConstants.KEY_I -> PICK;
            default -> -1;
        };
        if (t >= 0) {
            tool = t;
            return true;
        }
        if (key == InputConstants.KEY_LBRACKET) {
            size = Math.max(1, size - 1);
            return true;
        }
        if (key == InputConstants.KEY_RBRACKET) {
            size = Math.min(16, size + 1);
            return true;
        }
        return false;
    }
}
