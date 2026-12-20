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

    private static final int WHITE = 0xFFFFFFFF;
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

    private static void stampDisc(int cx, int cy, int d, int c) {
        int lo = -(d - 1) / 2, hi = d / 2;
        for (int dy = lo; dy <= hi; dy++) for (int dx = lo; dx <= hi; dx++) if (inDisc(dx, dy, d)) set(cx + dx, cy + dy, c);
    }

    private void stamp(int x, int y) {
        switch (tool) {
            case PENCIL -> set(x, y, color());
            case ERASER -> stampDisc(x, y, size + 1, WHITE);
            case SPRAY -> {
                int r = size + 2, n = r * r / 2 + 2, c = color();
                for (int i = 0; i < n; i++) {
                    int dx = rnd.nextInt(2 * r + 1) - r, dy = rnd.nextInt(2 * r + 1) - r;
                    if (dx * dx + dy * dy <= r * r) set(x + dx, y + dy, c);
                }
            }
            default -> stampDisc(x, y, size, color());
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
    private static final int TB = 22;

    private void layout() {
        railX = 6;
        railY = TB + 6;
        railH = 106;
        palX = w - 29;
        palY = TB + 6;
        int areaX = railX + 46 + 8, areaW = palX - 8 - areaX, areaY = TB + 6, areaH = h - areaY - 6;
        zoom = Math.max(1, Math.min(areaW / CW, areaH / CH));
        cvX = areaX + (areaW - CW * zoom) / 2;
        cvY = areaY + (areaH - CH * zoom) / 2;
        sliderX = 86;
        sliderGap = 8;
        sliderW = (w - 44 - sliderX - 2 * sliderGap) / 3;
    }

    private boolean onCanvas(int mx, int my) {
        return in(cvX, cvY, CW * zoom, CH * zoom, mx, my);
    }

    /** Кнопки тулбара: отмена, возврат (слева), очистить, сохранить (справа). */
    private int[] barButton(int k) {
        return switch (k) {
            case 0 -> new int[] {46, 4, 14, 14};
            case 1 -> new int[] {62, 4, 14, 14};
            case 2 -> new int[] {w - 36, 4, 14, 14};
            default -> new int[] {w - 20, 4, 14, 14};
        };
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        layout();
        rect(g, 0, 0, w, h, winR, Theme.BG);
        rect(g, 0, 0, w, TB + 1, winR, Theme.BG2, TL | TR);
        fill(g, 0, TB, w, 1, Theme.SEP);
        toolbar(g, mx, my);
        rail(g, mx, my);
        palette(g, mx, my);
        canvas(g, mx, my);
        if (grab >= 0) valueTip(g);
        if (!toast.isEmpty() && System.currentTimeMillis() - toastAt < 1800) {
            int tw = com.retrotech.client.os.OsDraw.width(toast, true) + 18, tx = cvX + CW * zoom / 2 - tw / 2, ty = cvY + CH * zoom - 20;
            rect(g, tx, ty, tw, 14, 7, 0xE61D1D1F);
            text(g, toast, tx + 9, ty + 3, WHITE, true, tw);
        }
    }

    private void toolbar(GuiGraphics g, int mx, int my) {
        Sprite[] gl = {OsAtlas.G_REPLY, OsAtlas.G_FORWARD, OsAtlas.G_TRASH, OsAtlas.G_DOWN};
        for (int k = 0; k < 4; k++) {
            int[] b = barButton(k);
            boolean off = k == 0 && UNDO.isEmpty() || k == 1 && REDO.isEmpty();
            boolean over = !off && in(b[0], b[1], b[2], b[3], mx, my);
            if (over) rect(g, b[0], b[1], b[2], b[3], 4, Theme.HOVER);
            glyphCentered(g, gl[k], b[0] + 7, b[1] + 7, off ? Theme.TEXT3 : k == 3 ? Theme.ACCENT : Theme.TEXT2);
        }
        fill(g, 80, 6, 1, 10, Theme.SEP);
        fill(g, w - 40, 6, 1, 10, Theme.SEP);
        String[] lab = {"H", "S", "B"};
        for (int k = 0; k < 3; k++) {
            int x = sliderX + k * (sliderW + sliderGap), tx = x + 10, tw = sliderW - 12, ty = 8, th = 6;
            text(g, lab[k], x, 7, Theme.TEXT3, true, 8);
            for (int i = 0; i < tw; i += 2) {
                float t = i / (float) Math.max(1, tw - 1);
                int c = 0xFF000000 | switch (k) {
                    case 0 -> Mth.hsvToRgb(t, 0.85F, 1);
                    case 1 -> Mth.hsvToRgb(hue, t, bri);
                    default -> Mth.hsvToRgb(hue, sat, t);
                };
                int run = Math.min(2, tw - i);
                boolean end = i < 2 || i >= tw - 2;               // скруглённые концы дорожки
                fill(g, tx + i, ty + (end ? 1 : 0), run, th - (end ? 2 : 0), c);
            }
            outline(g, tx - 1, ty - 1, tw + 2, th + 2, 3, Theme.alpha(0xFF000000, 0x22));
            float v = k == 0 ? hue : k == 1 ? sat : bri;
            int kx = tx + Math.round(v * (tw - 1));
            disc(g, kx - 4, ty - 2, 10, 0x40000000);
            disc(g, kx - 4, ty - 3, 10, WHITE);
            disc(g, kx - 2, ty - 1, 6, 0xFF000000 | Mth.hsvToRgb(hue, sat, bri));
        }
    }

    /** Значение под ползунком, пока его тянут: «212°» или «85%». */
    private void valueTip(GuiGraphics g) {
        int k = grab, x = sliderX + k * (sliderW + sliderGap) + 10, tw = sliderW - 12;
        float v = k == 0 ? hue : k == 1 ? sat : bri;
        String val = k == 0 ? Math.round(v * 360) + "°" : Math.round(v * 100) + "%";
        int bw = com.retrotech.client.os.OsDraw.width(val, true) + 10, bx = x + Math.round(v * (tw - 1)) - bw / 2;
        bx = Mth.clamp(bx, 4, w - bw - 4);
        rect(g, bx, TB + 3, bw, 12, 6, 0xE61D1D1F);
        text(g, val, bx + 5, TB + 6, WHITE, true, bw);
    }

    private void rail(GuiGraphics g, int mx, int my) {
        shadow(g, railX, railY, 46, railH, 6, 22);
        rect(g, railX, railY, 46, railH, 6, Theme.CARD);
        outline(g, railX, railY, 46, railH, 6, Theme.BORDER);
        int col = color();
        for (int t = 0; t < 8; t++) {
            int x = railX + 3 + (t % 2) * 21, y = railY + 4 + (t / 2) * 20;
            boolean on = tool == t, over = in(x, y, 19, 18, mx, my);
            if (on) rect(g, x, y, 19, 18, 5, Theme.ACCENT);
            else if (over) rect(g, x, y, 19, 18, 5, Theme.HOVER);
            icon(g, t, x + 4, y + 3, on ? WHITE : Theme.TEXT, col);
        }
        int y = railY + 4 + 4 * 20 + 2;
        fill(g, railX + 6, y - 2, 34, 1, Theme.SEP);
        boolean m1 = in(railX + 3, y + 2, 13, 14, mx, my), m2 = in(railX + 30, y + 2, 13, 14, mx, my);
        rect(g, railX + 3, y + 2, 13, 14, 5, m1 ? Theme.CONTROL2 : Theme.CONTROL);
        rect(g, railX + 30, y + 2, 13, 14, 5, m2 ? Theme.CONTROL2 : Theme.CONTROL);
        fill(g, railX + 7, y + 9, 5, 1, Theme.TEXT);
        fill(g, railX + 34, y + 9, 5, 1, Theme.TEXT);
        fill(g, railX + 36, y + 7, 1, 5, Theme.TEXT);
        textCentered(g, String.valueOf(size), railX + 23, y + 6, Theme.TEXT, true, 14);
    }

    private void palette(GuiGraphics g, int mx, int my) {
        int ph = Math.min(h - palY - 6, 108);
        shadow(g, palX, palY, 23, ph, 6, 22);
        rect(g, palX, palY, 23, ph, 6, Theme.CARD);
        outline(g, palX, palY, 23, ph, 6, Theme.BORDER);
        int col = color();
        disc(g, palX + 3, palY + 4, 17, Theme.BORDER);                       // «колодец» текущего цвета, как в macOS
        disc(g, palX + 4, palY + 5, 15, WHITE);
        disc(g, palX + 6, palY + 7, 11, col);
        fill(g, palX + 9, palY + 9, 3, 1, Theme.mix(col, WHITE, 0.55F));
        fill(g, palX + 4, palY + 26, 15, 1, Theme.SEP);
        for (int i = 0; i < PALETTE.length; i++) {
            int x = palX + 3 + (i % 2) * 10, y = palY + 30 + (i / 2) * 9;
            if (y + 8 > palY + ph) break;
            int c = 0xFF000000 | PALETTE[i];
            boolean on = c == col, over = in(x, y, 8, 8, mx, my);
            if (on || over) disc(g, x - 1, y - 1, 10, on ? Theme.ACCENT : Theme.CONTROL2);
            disc(g, x, y, 8, c);
            fill(g, x + 2, y + 1, 2, 1, Theme.mix(c, WHITE, 0.4F));
        }
    }

    private void canvas(GuiGraphics g, int mx, int my) {
        int cw = CW * zoom, ch = CH * zoom;
        shadow(g, cvX - 1, cvY - 1, cw + 2, ch + 2, 2, 46);
        fill(g, cvX - 1, cvY - 1, cw + 2, ch + 2, Theme.BORDER);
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
        blit(g, TEX, cvX, cvY, cw, ch, 0, 0, CW, CH, CW, CH);              // blit сам сбрасывает накопленные заливки: холст поверх рамки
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
        int x = sliderX + k * (sliderW + sliderGap) + 10, bw = sliderW - 12;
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
            if (in(x - 1, 2, sliderW + 2, 18, mx, my)) {
                grab = k;
                slider(k, mx);
                os.click();
                return true;
            }
        }
        for (int k = 0; k < 4; k++) {
            int[] b = barButton(k);
            if (!in(b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, mx, my)) continue;
            os.click();
            switch (k) {
                case 0 -> undo();
                case 1 -> redo();
                case 2 -> clear();
                default -> save();
            }
            return true;
        }
        for (int t = 0; t < 8; t++) {
            if (in(railX + 3 + (t % 2) * 21, railY + 4 + (t / 2) * 20, 19, 18, mx, my)) {
                tool = t;
                os.click();
                return true;
            }
        }
        int y = railY + 4 + 4 * 20 + 2;
        if (in(railX + 3, y + 2, 13, 14, mx, my)) {
            size = Math.max(1, size - 1);
            os.click();
            return true;
        }
        if (in(railX + 30, y + 2, 13, 14, mx, my)) {
            size = Math.min(16, size + 1);
            os.click();
            return true;
        }
        for (int i = 0; i < PALETTE.length; i++) {
            if (in(palX + 2 + (i % 2) * 10, palY + 29 + (i / 2) * 9, 10, 9, mx, my)) {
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
