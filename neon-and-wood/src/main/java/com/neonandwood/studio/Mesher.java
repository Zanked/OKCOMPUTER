package com.neonandwood.studio;

import java.util.ArrayList;
import java.util.List;

/**
 * Холст → грани. Одинаковые соседние пиксели сливаются в прямоугольники, задней стороны нет (она у стены),
 * боковые грани есть только там, где толщина меняется. Сетка режется по блокам: каждый блок рисует свой кусок,
 * поэтому вывеска запекается в чанк как обычные блоки и правильно отсекается за краем экрана.
 */
public final class Mesher {
    public enum Side { FRONT, UP, DOWN, LEFT, RIGHT }

    /**
     * Прямоугольник в пикселях внутри блока bx, by. FRONT: x0..x1, y0..y1 на глубине z1.
     * UP/DOWN: y0 == y1, LEFT/RIGHT: x0 == x1, глубина от z0 до z1.
     * Цвет FRONT — surface.rgb, у боковых — surface.side.
     */
    public record Quad(int bx, int by, Side side, int x0, int y0, int x1, int y1, int z0, int z1, Canvas.Surface surface) {}

    public static List<Quad> mesh(Canvas c) {
        List<Quad> out = new ArrayList<>();
        final int p = Canvas.PX;
        for (int by = 0; by < c.h / p; by++) for (int bx = 0; bx < c.w / p; bx++) {
            front(c, bx, by, out);
            for (Side s : new Side[] {Side.UP, Side.DOWN, Side.LEFT, Side.RIGHT}) sides(c, bx, by, s, out);
        }
        return out;
    }

    private static void front(Canvas c, int bx, int by, List<Quad> out) {
        final int p = Canvas.PX;
        boolean[] done = new boolean[p * p];
        for (int y = 0; y < p; y++) for (int x = 0; x < p; x++) {
            int o = (by * p + y) * c.w + bx * p + x;
            if (done[y * p + x] || c.z[o] == 0) continue;
            int x1 = x + 1;
            while (x1 < p && !done[y * p + x1] && same(c, o, o + x1 - x)) x1++;
            int y1 = y + 1;
            grow:
            for (; y1 < p; y1++) for (int i = x; i < x1; i++) if (done[y1 * p + i] || !same(c, o, o + (y1 - y) * c.w + i - x)) break grow;
            for (int j = y; j < y1; j++) for (int i = x; i < x1; i++) done[j * p + i] = true;
            out.add(new Quad(bx, by, Side.FRONT, x, y, x1, y1, 0, c.z[o], c.surfaces.get(c.surf[o])));
        }
    }

    private static boolean same(Canvas c, int a, int b) {
        return c.z[a] == c.z[b] && c.surf[a] == c.surf[b];
    }

    private static void sides(Canvas c, int bx, int by, Side s, List<Quad> out) {
        final int p = Canvas.PX;
        int dx = s == Side.LEFT ? -1 : s == Side.RIGHT ? 1 : 0, dy = s == Side.UP ? -1 : s == Side.DOWN ? 1 : 0;
        boolean alongX = dy != 0;
        for (int line = 0; line < p; line++) {
            int start = -1, from = 0, to = 0;
            Canvas.Surface cur = null;
            for (int i = 0; i <= p; i++) {
                int z = 0, n = 0;
                Canvas.Surface u = null;
                if (i < p) {
                    int x = bx * p + (alongX ? i : line), y = by * p + (alongX ? line : i);
                    z = c.z(x, y);
                    n = c.z(x + dx, y + dy);
                    if (z > n) u = c.at(x, y);
                }
                if (u != null && start >= 0 && sameSide(u, cur) && z == to && n == from) continue;
                if (start >= 0) {
                    int e = line + (s == Side.DOWN || s == Side.RIGHT ? 1 : 0);
                    out.add(alongX ? new Quad(bx, by, s, start, e, i, e, from, to, cur) : new Quad(bx, by, s, e, start, e, i, from, to, cur));
                    start = -1;
                }
                if (u != null) {
                    start = i;
                    cur = u;
                    from = n;
                    to = z;
                }
            }
        }
    }

    /** Боковины сливаются по материалу и цвету буквы, а не по каждому тону её лица. */
    private static boolean sameSide(Canvas.Surface a, Canvas.Surface b) {
        return a.sprite() == b.sprite() && a.side() == b.side() && a.glow() == b.glow() && a.icon() == b.icon()
                && a.iconX() == b.iconX() && a.iconY() == b.iconY() && a.scale() == b.scale();
    }

    private Mesher() {}
}
