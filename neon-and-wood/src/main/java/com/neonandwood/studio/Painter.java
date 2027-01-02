package com.neonandwood.studio;

import com.neonandwood.studio.Canvas.Surface;
import com.neonandwood.studio.Design.*;

/** Рисует дизайн на холст: мягкий свет сверху-слева, кант темнее в тон, тень под буквами. */
public final class Painter {
    public static final int[] RAINBOW = {0xE8505B, 0xF2924A, 0xF4CB52, 0x7FBF5F, 0x4FB3B0, 0x5A8FD8, 0x9A72C8};
    public static final int GOLD = 0xE9B44C;

    public static Canvas paint(Design d) {
        return paint(d, true);
    }

    public static Canvas paint(Design d, boolean lit) {
        Canvas c = new Canvas(d.w(), d.h(), lit);
        for (Layer l : d.layers()) {
            switch (l) {
                case Board b -> board(c, b);
                case Text t -> text(c, t);
                case Icon i -> icon(c, i);
                case Pixels p -> pixels(c, p);
            }
        }
        return c;
    }

    // ------------------------------------------------------------------ подложка
    static boolean inside(Shape s, double x, double y, double w, double h) {      // x, y — центр пикселя внутри прямоугольника
        if (x < 0 || y < 0 || x > w || y > h) return false;
        double ex = Math.min(x, w - x), ey = Math.min(y, h - y);
        return switch (s) {
            case RECT -> true;
            case ROUND -> corner(ex, ey, Math.min(5, Math.min(w, h) / 3));
            case OVAL -> {
                double r = Math.min(w, h) / 2;
                yield corner(ex, ey, r);
            }
            case PLAQUE -> {                                                       // вогнутые уголки, как у старых табличек
                double r = Math.min(6, Math.min(w, h) / 4);
                yield ex * ex + ey * ey >= r * r;
            }
            case ARCH -> {                                                         // прямой низ, верх дугой
                double t = (x - w / 2) / (w / 2), rise = Math.min(h * 0.45, 20);
                yield y >= rise * t * t;
            }
            case RIBBON -> {                                                       // лента с вырезами по бокам
                double cut = Math.min(8, h / 2);
                yield ex >= cut - Math.abs(y - h / 2) * cut / (h / 2) * 1.0 || ex >= cut;
            }
        };
    }

    private static boolean corner(double ex, double ey, double r) {
        if (ex >= r || ey >= r) return true;
        double a = r - ex, b = r - ey;
        return a * a + b * b <= r * r;
    }

    private static void board(Canvas c, Board b) {
        Mask m = new Mask(c.w, c.h);
        for (int y = 0; y < b.bh(); y++) for (int x = 0; x < b.bw(); x++)
            if (inside(b.shape(), x + 0.5, y + 0.5, b.bw(), b.bh())) m.set(b.x() + x, b.y() + y);
        int base = c.under(m), z = base + 2;
        int frame = switch (b.edge()) {
            case NONE -> 0;
            case THIN -> 1;
            case WIDE, GOLD -> 3;
            case BULBS -> 5;
        };
        Mask in = m.shrink(frame), deep1 = in.shrink(1), deep2 = in.shrink(3);
        for (int y = 0; y < c.h; y++) for (int x = 0; x < c.w; x++) {
            if (!in.get(x, y)) continue;
            int t = 0;
            if (frame == 0) t = rim(m, x, y);
            else if (!in.get(x, y - 1) || !in.get(x - 1, y)) t = -3;               // тень от рамки
            else if (!deep1.get(x, y)) t = -2;                                     // потемневшие края, середина светлее
            else if (!deep2.get(x, y)) t = -1;
            c.put(x, y, Surface.toned(b.sprite(), b.color(), t), z);
        }
        if (frame == 0) return;
        Mask ring = m.minus(in);
        int col = b.edge() == Edge.GOLD ? GOLD : b.edgeColor();
        Sprite sp = b.edge() == Edge.GOLD ? Sprite.GOLD : b.edge() == Edge.BULBS ? Sprite.METAL : b.sprite() == Sprite.WOOD ? Sprite.WOOD : Sprite.PAINT;
        for (int y = 0; y < c.h; y++) for (int x = 0; x < c.w; x++)
            if (ring.get(x, y)) c.put(x, y, Surface.toned(sp, col, rim(ring, x, y)), z + (frame > 1 ? 2 : 0));
        if (b.edge() == Edge.BULBS) bulbs(c, m, z + 2);
    }

    /** Ряд лампочек по середине рамки, через равные промежутки по всей длине. */
    private static void bulbs(Canvas c, Mask m, int z) {
        Mask line = m.shrink(2).minus(m.shrink(3));                                // контур в один пиксель — середина рамки
        java.util.List<int[]> path = trace(line);
        int n = path.size();
        if (n < 8) return;
        int count = Math.max(4, Math.round(n / 7F));
        int[] m0 = {line.w, line.h, 0, 0};                                         // границы контура: у правого и нижнего края квадратик не уезжает наружу
        for (int[] q : path) {
            m0[0] = Math.min(m0[0], q[0]);
            m0[1] = Math.min(m0[1], q[1]);
            m0[2] = Math.max(m0[2], q[0]);
            m0[3] = Math.max(m0[3], q[1]);
        }
        for (int i = 0; i < count; i++) {
            int[] p = path.get((int) ((long) i * n / count));
            int x = Math.max(m0[0], Math.min(m0[2] - 1, p[0])), y = Math.max(m0[1], Math.min(m0[3] - 1, p[1]));   // квадратик 2x2: два тона, шесть граней
            for (int dy = 0; dy <= 1; dy++) for (int dx = 0; dx <= 1; dx++)
                c.put(x + dx, y + dy, c.light(dy == 0 ? 0xFFFBE4 : 0xFFD070, 0xFFC860), z + 1);
        }
    }

    /** Обход контура по соседним пикселям. */
    private static java.util.List<int[]> trace(Mask line) {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        int sx = -1, sy = -1;
        for (int i = 0; i < line.a.length && sx < 0; i++) if (line.a[i]) {
            sx = i % line.w;
            sy = i / line.w;
        }
        if (sx < 0) return out;
        boolean[] seen = new boolean[line.a.length];
        int x = sx, y = sy;
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
        while (true) {
            seen[y * line.w + x] = true;
            out.add(new int[] {x, y});
            boolean moved = false;
            for (int[] d : dirs) {
                int nx = x + d[0], ny = y + d[1];
                if (line.get(nx, ny) && !seen[ny * line.w + nx]) {
                    x = nx;
                    y = ny;
                    moved = true;
                    break;
                }
            }
            if (!moved) return out;
        }
    }

    /** Свет на кромке: сверху и слева светлее, снизу и справа темнее. */
    private static int rim(Mask m, int x, int y) {
        if (!m.get(x, y + 1)) return -2;
        if (!m.get(x, y - 1)) return 1;
        if (!m.get(x + 1, y)) return -1;
        return !m.get(x - 1, y) ? 1 : 0;
    }

    // ------------------------------------------------------------------ надпись
    private static void text(Canvas c, Text t) {
        if (t.text().isBlank()) return;
        int maxW = t.maxW() > 0 ? Math.min(t.maxW(), c.w - 4) : c.w - 4, maxH = c.h - 4;
        Mask m = SignFonts.draw(c, t.font(), t.text(), t.x(), t.y(), t.size(), t.spacing(), t.arc(), t.vertical(), maxW, maxH);
        if (m.count() == 0) return;
        Mask all = t.outline() >= 0 ? m.grow(t.size() >= 26 ? 2 : 1) : m;
        int base = c.under(all);
        int rise = t.look() == Look.PAINT ? 0 : t.look() == Look.NEON ? 2 : t.size() >= 18 ? 3 : 2;
        if (base == 0 && rise == 0) rise = 1;                                      // краска прямо на стене: тонкий слой
        shadow(c, all, t.look() == Look.NEON ? 0 : rise == 0 ? 0 : 1);
        if (t.look() == Look.NEON && c.lit) halo(c, m, t);
        if (t.outline() >= 0) {
            Mask o = all.minus(m);
            for (int y = 0; y < c.h; y++) for (int x = 0; x < c.w; x++)
                if (o.get(x, y)) c.put(x, y, Surface.toned(Sprite.PAINT, t.outline(), rim(all, x, y)), base + Math.max(rise - 1, base == 0 ? 1 : 0));
        }
        Mask core = t.look() == Look.NEON ? m.shrink(2) : m;
        int[] top = new int[1], bot = new int[1];
        span(m, top, bot);
        int[] hue = t.rainbow() ? letters(c, t, m, maxW, maxH) : null;
        for (int y = 0; y < c.h; y++) for (int x = 0; x < c.w; x++) {
            if (!m.get(x, y)) continue;
            int col = hue == null ? t.color() : RAINBOW[Math.floorMod(hue[y * c.w + x], RAINBOW.length)];
            double v = (y - top[0]) / (double) Math.max(1, bot[0] - top[0]);
            Surface s = switch (t.look()) {
                case PAINT -> Surface.toned(Sprite.PAINT, col, m.get(x, y + 1) ? 0 : -1);
                case RAISED -> Surface.toned(Sprite.PAINT, col, bevel(m, x, y, v));
                case GOLD -> Surface.toned(Sprite.GOLD, GOLD, bevel(m, x, y, v));
                case LIT -> c.light(edge(m, x, y) ? Canvas.mul(col, 0.92) : Canvas.mix(col, 0xFFFFFF, 0.55), col);
                case NEON -> c.light(edge(m, x, y) ? col : core.get(x, y) ? Canvas.mix(col, 0xFFFFFF, 0.82) : Canvas.mix(col, 0xFFFFFF, 0.45), col);
            };
            c.put(x, y, s, base + rise);
        }
    }

    /** Объём буквы: светлая верхняя кромка, тёмная нижняя, тело чуть темнеет книзу (три широкие полосы, а не шум). */
    private static int bevel(Mask m, int x, int y, double v) {
        if (!m.get(x, y - 1)) return 2;
        if (!m.get(x, y + 1)) return -2;
        if (!m.get(x - 1, y)) return 1;
        if (!m.get(x + 1, y)) return -1;
        return v < 0.38 ? 1 : v > 0.76 ? -1 : 0;
    }

    private static boolean edge(Mask m, int x, int y) {
        return !(m.get(x - 1, y) && m.get(x + 1, y) && m.get(x, y - 1) && m.get(x, y + 1));
    }

    private static void span(Mask m, int[] top, int[] bot) {
        top[0] = m.h;
        for (int i = 0; i < m.a.length; i++) if (m.a[i]) {
            top[0] = Math.min(top[0], i / m.w);
            bot[0] = Math.max(bot[0], i / m.w);
        }
    }

    /** Номер буквы для каждого пикселя надписи. */
    private static int[] letters(Canvas c, Text t, Mask m, int maxW, int maxH) {
        int[] out = new int[c.w * c.h];
        java.util.Arrays.fill(out, 0);
        SignFonts.Face f = SignFonts.face(t.font());
        double cap = t.size(), need = SignFonts.width(f, t.text(), cap, t.spacing());
        if (!t.vertical() && need > maxW) cap = Math.max(6, cap * maxW / need);
        int n = 0;
        double x = t.x() - SignFonts.width(f, t.text(), cap, t.spacing()) / 2;
        int len = t.text().length();
        if (t.vertical()) {
            double tot = len * cap + (len - 1) * (2 + t.spacing());
            if (tot > maxH) cap = Math.max(6, (maxH - (len - 1) * (2 + t.spacing())) / len);
        }
        for (int i = 0; i < len; i++) {
            char ch = t.text().charAt(i);
            SignFonts.Glyph g = f.glyphs().get(ch);
            if (g == null) continue;
            double adv = g.advance() * cap / f.cap() + t.spacing();
            if (ch != ' ') {
                for (int y = 0; y < c.h; y++) for (int px = 0; px < c.w; px++) {
                    boolean mine = t.vertical()
                            ? Math.abs(y + 0.5 - (t.y() - ((len - 1) / 2.0 - i) * (cap + 2 + t.spacing()))) <= (cap + 2 + t.spacing()) / 2
                            : px + 0.5 >= x - t.spacing() / 2.0 && px + 0.5 < x + adv;
                    if (mine) out[y * c.w + px] = n;
                }
                n++;
            }
            x += adv;
        }
        return out;
    }

    /** Тень на том, что лежит под слоем (на голой стене тени нет: там её рисует сама толщина). */
    private static void shadow(Canvas c, Mask m, int r) {
        for (int s = 1; s <= r; s++) for (int y = c.h - 1; y >= 0; y--) for (int x = c.w - 1; x >= 0; x--) {
            if (m.get(x, y) || !m.get(x - s, y - s) && !m.get(x, y - s)) continue;
            Surface u = c.at(x, y);
            if (u == null || u.glow() || u.sprite() == Sprite.ICONS) continue;
            c.put(x, y, new Surface(u.sprite(), Canvas.tone(u.rgb(), -2), u.side(), false, 0, 0, 0, 1), c.z(x, y));
        }
    }

    /** Отсвет неона на подложке: два широких кольца. */
    private static void halo(Canvas c, Mask m, Text t) {
        Mask a = m.grow(1), b = m.grow(3);
        for (int y = 0; y < c.h; y++) for (int x = 0; x < c.w; x++) {
            if (m.get(x, y) || !b.get(x, y)) continue;
            Surface u = c.at(x, y);
            if (u == null || u.glow() || u.sprite() == Sprite.ICONS) continue;
            c.put(x, y, new Surface(u.sprite(), Canvas.mix(u.rgb(), t.color(), a.get(x, y) ? 0.42 : 0.2), true), c.z(x, y));
        }
    }

    // ------------------------------------------------------------------ значок и свой рисунок
    private static void icon(Canvas c, Icon i) {
        int id = SignIcons.names().indexOf(i.icon()), sz = 32 * i.scale(), x0 = i.x() - sz / 2, y0 = i.y() - sz / 2;
        Mask m = new Mask(c.w, c.h);
        for (int y = 0; y < sz; y++) for (int x = 0; x < sz; x++)
            if (SignIcons.solid(id, x / i.scale(), y / i.scale())) m.set(x0 + x, y0 + y);
        int z = c.under(m) + 2;
        shadow(c, m, 1);
        Surface s = new Surface(Sprite.ICONS, 0xFFFFFF, 0xFFFFFF, false, id, x0, y0, i.scale());
        for (int y = 0; y < c.h; y++) for (int x = 0; x < c.w; x++) if (m.get(x, y)) c.put(x, y, s, z);
    }

    private static void pixels(Canvas c, Pixels p) {
        Mask m = new Mask(c.w, c.h);
        for (int y = 0; y < p.ph(); y++) for (int x = 0; x < p.pw(); x++) if (p.data()[y * p.pw() + x] != 0) m.set(p.x() + x, p.y() + y);
        int z = c.under(m) + p.raise();
        for (int y = 0; y < p.ph(); y++) for (int x = 0; x < p.pw(); x++) {
            int v = p.data()[y * p.pw() + x];
            if (v != 0) c.put(p.x() + x, p.y() + y, p.glow() ? c.light(p.palette()[v - 1], p.palette()[v - 1]) : new Surface(Sprite.PAINT, p.palette()[v - 1], false), z);
        }
    }

    private Painter() {}
}
