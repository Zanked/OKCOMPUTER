package com.retrotech.client.os;

import com.retrotech.client.os.gen.OsAtlas;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.imageio.ImageIO;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Замена рисования ОС для просмотра без игры: те же вызовы, но в массив пикселей. Ширины букв — как у шрифта Minecraft. */
public final class OsDraw {
    public static final int W = 480, H = 320, TL = 1, TR = 2, BL = 4, BR = 8, ALL = 15;
    public static int winR = 3;
    public static float fade = 1;
    public static String root = ".", lang = "ru";
    private static final int[][] CORNER = {{}, {1}, {2, 1}, {3, 1, 1}, {4, 2, 1, 1}, {5, 3, 2, 1, 1}};
    private static final Map<String, ResourceLocation> TEX = new HashMap<>();
    private static final Map<String, int[]> IMG = new HashMap<>();
    private static final Map<String, int[]> SIZE = new HashMap<>();
    private static final Map<Character, Integer> ADV = new HashMap<>();
    private static final Map<Character, String[]> GLYPH = new HashMap<>();
    private static final Map<String, Map<String, String>> LANG = new HashMap<>();
    /** Не красить пиксели, только считать (для быстрых проверок). */
    public static boolean off;
    /** Строки, вылезшие за край холста. */
    public static final TreeSet<String> OUTSIDE = new TreeSet<>();
    /** Для проверки: обрезанные строки и ключи без перевода, показанные ключи. */
    public static final TreeSet<String> CUT = new TreeSet<>(), MISSING = new TreeSet<>();
    public static final TreeMap<String, Integer> USED = new TreeMap<>();

    public static ResourceLocation tex(String name) {
        return TEX.computeIfAbsent(name, ResourceLocation::new);
    }

    private static int[] image(ResourceLocation t) {
        return IMG.computeIfAbsent(t.name(), n -> {
            if (n.startsWith("dyn/")) throw new RuntimeException("нет текстуры " + n);
            try {
                BufferedImage b = ImageIO.read(new File(root + "/src/main/resources/assets/retrotech/textures/gui/os/" + n + ".png"));
                SIZE.put(n, new int[] {b.getWidth(), b.getHeight()});
                return b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth());
            } catch (Exception e) {
                throw new RuntimeException(n, e);
            }
        });
    }

    /** Текстура, нарисованная на ходу. */
    public static void put(ResourceLocation t, int[] px, int size) {
        IMG.put(t.name(), px);
        SIZE.put(t.name(), new int[] {size, size});
    }

    public static void drop(ResourceLocation t) {
        IMG.remove(t.name());
        SIZE.remove(t.name());
        TEX.remove(t.name());
    }

    private static Map<String, String> strings() {
        return LANG.computeIfAbsent(lang, l -> {
            Map<String, String> m = new HashMap<>();
            try {
                for (String s : Files.readAllLines(Path.of(root + "/src/main/resources/assets/retrotech/lang/" + (l.equals("ru") ? "ru_ru" : "en_us") + ".json"))) {
                    var q = java.util.regex.Pattern.compile("^\\s*\"([^\"]+)\": \"(.*)\",?$").matcher(s);
                    if (q.find()) m.put(q.group(1), q.group(2).replace("\\\"", "\"").replace("\\n", "\n"));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return m;
        });
    }

    public static String tr(String key, Object... args) {
        String s = strings().get(key);
        USED.merge(key, 1, Integer::sum);
        if (s == null) {
            MISSING.add(lang + " " + key);
            return key;
        }
        return args.length == 0 ? s.replace("%%", "%") : String.format(s, args);
    }

    private static void font() {
        if (!ADV.isEmpty()) return;
        try {
            String s = Files.readString(Path.of(root + "/tools/mc_font_widths.json"));
            var q = java.util.regex.Pattern.compile("\"((?:\\\\u[0-9a-fA-F]{4}|\\\\.|[^\"\\\\]))\": (\\d+)").matcher(s);
            while (q.find()) {
                String c = q.group(1);
                char ch = c.startsWith("\\u") ? (char) Integer.parseInt(c.substring(2), 16) : c.startsWith("\\") ? c.charAt(1) : c.charAt(0);
                ADV.put(ch, Integer.parseInt(q.group(2)));
            }
            String[] all = Files.readString(Path.of(root + "/tools/puzzles/preview/font.txt")).split("\n");
            for (String l : all) if (l.length() > 2) GLYPH.put(l.charAt(0), l.substring(2).split("/", -1));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // ------------------------------------------------------------------ пиксели
    private static void quad(GuiGraphics g, int[] src, int sw, float x, float y, float w, float h, float u, float v, float uw, float vh, int color) {
        color = faded(color);
        int ca = color >>> 24;
        if (ca == 0 || w <= 0 || h <= 0) return;
        g.quads++;
        if (off) return;
        var p = g.pose();
        float x0 = p.x + x * p.sx, y0 = p.y + y * p.sy, x1 = x0 + w * p.sx, y1 = y0 + h * p.sy;
        for (int py = Math.max(0, (int) Math.ceil(y0 - 0.5F)); py < Math.min(g.h, (int) Math.ceil(y1 - 0.5F)); py++)
            for (int px = Math.max(0, (int) Math.ceil(x0 - 0.5F)); px < Math.min(g.w, (int) Math.ceil(x1 - 0.5F)); px++) {
                int c = color;
                if (src != null) {
                    int tx = (int) (u + (px + 0.5F - x0) / (x1 - x0) * uw), ty = (int) (v + (py + 0.5F - y0) / (y1 - y0) * vh);
                    int s = src[ty * sw + tx], a = (s >>> 24) * ca / 255;
                    if (a == 0) continue;
                    c = a << 24 | (s >> 16 & 255) * (color >> 16 & 255) / 255 << 16 | (s >> 8 & 255) * (color >> 8 & 255) / 255 << 8 | (s & 255) * (color & 255) / 255;
                }
                int a = c >>> 24, i = py * g.w + px, d = g.px[i];
                if (a == 255) g.px[i] = c;
                else g.px[i] = 0xFF000000 | blend(c >> 16, d >> 16, a) << 16 | blend(c >> 8, d >> 8, a) << 8 | blend(c, d, a);
            }
    }

    private static int blend(int s, int d, int a) {
        return ((s & 255) * a + (d & 255) * (255 - a)) / 255;
    }

    public static int faded(int c) {
        return fade >= 1 ? c : (int) ((c >>> 24) * fade) << 24 | c & 0xFFFFFF;
    }

    public static void fill(GuiGraphics g, int x, int y, int w, int h, int color) {
        quad(g, null, 0, x, y, w, h, 0, 0, 1, 1, color);
    }

    public static int[] circle(int d) {
        double r = d / 2.0;
        int[] out = new int[(d + 1) / 2];
        for (int i = 0; i < out.length; i++) {
            double dy = i + 0.5 - r, s = r * r - dy * dy;
            out[i] = s < 0 ? (int) r : Math.max(0, (int) Math.ceil(r - Math.sqrt(s) - 0.5));
        }
        return out;
    }

    public static void disc(GuiGraphics g, int x, int y, int d, int color) {
        rect(g, x, y, d, d, d / 2, color);
    }

    public static int[] corner(int r) {
        return r < CORNER.length ? CORNER[Math.max(0, r)] : circle(2 * r);
    }

    public static void rect(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        int[] p = corner(r);
        int n = Math.min(p.length, h / 2);
        for (int i = 0; i < n; i++) {
            fill(g, x + p[i], y + i, w - 2 * p[i], 1, color);
            fill(g, x + p[i], y + h - 1 - i, w - 2 * p[i], 1, color);
        }
        fill(g, x, y + n, w, h - 2 * n, color);
    }

    public static void rect(GuiGraphics g, int x, int y, int w, int h, int r, int color, int corners) {
        int[] p = corner(r);
        for (int i = 0; i < h; i++) {
            int k = Math.min(i, h - 1 - i), c = k < p.length ? p[k] : 0;
            boolean top = i < h / 2;
            int l = (corners & (top ? TL : BL)) != 0 ? c : 0, q = (corners & (top ? TR : BR)) != 0 ? c : 0;
            fill(g, x + l, y + i, w - l - q, 1, color);
        }
    }

    public static void shadow(GuiGraphics g, int x, int y, int w, int h, int r, int strength) {
        rect(g, x - 1, y + 2, w + 2, h, r, strength / 2 << 24);
    }

    public static void blit(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int u, int v, int uw, int vh, int tw, int th) {
        int[] im = image(t);
        int[] s = SIZE.get(t.name());
        if (s[0] != tw || s[1] != th) throw new RuntimeException("размер " + t);
        quad(g, im, tw, x, y, w, h, u, v, uw, vh, 0xFFFFFFFF);
    }

    public static void sprite(GuiGraphics g, Sprite s, int x, int y) {
        glyph(g, s, x, y, 0xFFFFFFFF, 1);
    }

    public static void glyph(GuiGraphics g, Sprite s, int x, int y, int color) {
        glyph(g, s, x, y, color, 1);
    }

    public static void glyph(GuiGraphics g, Sprite s, int x, int y, int color, int k) {
        stretch(g, s, x, y, s.w() * k, s.h() * k, color);
    }

    public static void stretch(GuiGraphics g, Sprite s, float x, float y, float w, float h, int color) {
        ResourceLocation t = s.tex() != null ? s.tex() : tex("atlas");
        int[] im = image(t);
        quad(g, im, SIZE.get(t.name())[0], x, y, w, h, s.u(), s.v(), s.w(), s.h(), color);
    }

    // ------------------------------------------------------------------ текст
    public static int width(String s, boolean bold) {
        font();
        int w = 0;
        for (char c : s.toCharArray()) {
            Integer a = ADV.get(c);
            if (a == null) throw new RuntimeException("нет буквы " + c + " в «" + s + "»");
            w += a + (bold ? 1 : 0);
        }
        return w;
    }

    public static String fit(String s, int max, boolean bold) {
        if (width(s, bold) <= max) return s;
        CUT.add(lang + " «" + s + "» шире " + max);
        int n = s.length();
        while (n > 0 && width(s.substring(0, n).stripTrailing() + "…", bold) > max) n--;
        return n == 0 ? "" : s.substring(0, n).stripTrailing() + "…";
    }

    public static int text(GuiGraphics g, String s, int x, int y, int color, boolean bold, int max) {
        s = fit(s, max, bold);
        g.texts++;
        float x0 = g.pose().x + x * g.pose().sx, y0 = g.pose().y + y * g.pose().sy;
        if (!s.isEmpty() && (color >>> 24) > 4 && (x0 < 0 || x0 + width(s, bold) > g.w || y0 < 0 || y0 + 8 > g.h)) OUTSIDE.add(lang + " «" + s + "» " + (int) x0 + "," + (int) y0 + " в " + g.w + "x" + g.h);
        if (off) return width(s, bold);
        int cx = x;
        for (char c : s.toCharArray()) {
            String[] r = GLYPH.get(c);
            if (r != null) for (int yy = 0; yy < r.length; yy++) for (int xx = 0; xx < r[yy].length(); xx++) if (r[yy].charAt(xx) == 'X') {
                fill(g, cx + xx, y + yy - 2, 1, 1, color);
                if (bold) fill(g, cx + xx + 1, y + yy - 2, 1, 1, color);
            }
            cx += ADV.get(c) + (bold ? 1 : 0);
        }
        return cx - x;
    }

    public static int text(GuiGraphics g, String s, int x, int y, int color) {
        return text(g, s, x, y, color, false, 9999);
    }

    public static void textCentered(GuiGraphics g, String s, int cx, int y, int color, boolean bold, int max) {
        s = fit(s, max, bold);
        text(g, s, cx - width(s, bold) / 2, y, color, bold, 9999);
    }

    public static void textRight(GuiGraphics g, String s, int rx, int y, int color, boolean bold, int max) {
        s = fit(s, max, bold);
        text(g, s, rx - width(s, bold), y, color, bold, 9999);
    }

    public static boolean in(int rx, int ry, int rw, int rh, int x, int y) {
        return x >= rx && y >= ry && x < rx + rw && y < ry + rh;
    }

    static {
        if (OsAtlas.SIZE <= 0) throw new RuntimeException();
    }
}
