package com.retrotech.client.jigsaw;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** Основа «Пазлов»: кнопки, касания, прокрутка и значки — одни и те же в окне на компьютере и на телефоне ({@link #small}). */
abstract class Kit {
    static final int WHITE = 0xFFFFFFFF;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    int w, h, mx = -99, my = -99;
    boolean small;
    float t, dt;
    /** Касания считаются только в этих пределах по высоте (список, уехавший под шапку, не нажимается). */
    int clipTop, clipEnd;
    private float last = -1;
    private final List<Hit> hits = new ArrayList<>();
    boolean down;
    int downX, downY;
    private boolean swiped;
    private String tip;
    private int tipX, tipY;
    private static final long T0 = System.nanoTime();
    /** Прокрутка страницы. */
    float scroll, target;
    int scrollMax;

    static float now() {
        return (System.nanoTime() - T0) / 1e9F;
    }

    static String tr(String ru, String en) {
        return JigArt.ru() ? ru : en;
    }

    // ------------------------------------------------------------------ кадр
    final void begin(int w, int h, int mx, int my, boolean small) {
        this.w = w;
        this.h = h;
        this.mx = mx;
        this.my = my;
        this.small = small;
        t = now();
        dt = last < 0 ? 0 : Math.max(0, Math.min(0.1F, t - last));
        last = t;
        hits.clear();
        tip = null;
        clipTop = 0;
        clipEnd = h;
        target = Math.max(0, Math.min(scrollMax, target));
        scroll += (target - scroll) * Math.min(1, dt * 16);
        if (Math.abs(target - scroll) < 0.4F) scroll = target;
    }

    final void end(GuiGraphics g) {
        if (tip == null || small) return;
        int tw = width(tip, false) + 10, x = Math.max(2, Math.min(w - tw - 2, tipX - tw / 2)), y = tipY - 17;
        if (y < 2) y = tipY + 20;
        rect(g, x, y, tw, 14, 3, 0xF0282830);
        text(g, tip, x + 5, y + 4, WHITE);
    }

    final void tooltip(String s, int x, int y) {
        tip = s;
        tipX = x;
        tipY = y;
    }

    // ------------------------------------------------------------------ касания
    final void hit(int x, int y, int w, int h, Runnable run) {
        int y0 = Math.max(y, clipTop), y1 = Math.min(y + h, clipEnd);
        if (y1 > y0) hits.add(new Hit(x, y0, w, y1 - y0, run));
    }

    final boolean over(int x, int y, int w, int h) {
        return my >= clipTop && my < clipEnd && in(x, y, w, h, mx, my);
    }

    final boolean pressed(int x, int y, int w, int h) {
        return down && !swiped && in(x, y, w, h, downX, downY) && over(x, y, w, h);
    }

    private Hit at(int x, int y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit b = hits.get(i);
            if (in(b.x, b.y, b.w, b.h, x, y)) return b;
        }
        return null;
    }

    /** true — под мышью что-то есть (окно тогда не тащим). */
    final boolean tapDown(int x, int y) {
        down = true;
        swiped = false;
        downX = mx = x;
        downY = my = y;
        return at(x, y) != null;
    }

    /** На телефоне страницу листают пальцем. */
    final void tapMove(int x, int y) {
        if (small && down) {
            if (Math.abs(y - downY) > 6) swiped = true;
            if (swiped) target = Math.max(0, Math.min(scrollMax, target - (y - my)));
        }
        mx = x;
        my = y;
    }

    final void tapUp(int x, int y) {
        if (!down) return;
        down = false;
        if (swiped) return;
        Hit a = at(downX, downY);
        if (a != null && in(a.x - 3, a.y - 3, a.w + 6, a.h + 6, x, y)) a.run.run();
    }

    final void wheel(double d) {
        target = Math.max(0, Math.min(scrollMax, target - (float) d * (small ? 18 : 30)));
    }

    final void top() {
        scroll = target = 0;
        scrollMax = 0;
    }

    // ------------------------------------------------------------------ текст
    static List<String> wrap(String s, int max) {
        List<String> l = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        for (String q : s.split(" ")) {
            String next = b.isEmpty() ? q : b + " " + q;
            if (!b.isEmpty() && width(next, false) > max) {
                l.add(b.toString());
                b.setLength(0);
                b.append(q);
            } else {
                b.setLength(0);
                b.append(next);
            }
        }
        l.add(b.toString());
        return l;
    }

    /** Абзац по центру; возвращает нижний край. */
    static int paraC(GuiGraphics g, String s, int cx, int y, int max, int color) {
        for (String q : wrap(s, max)) {
            textCentered(g, q, cx, y, color, false, max + 6);
            y += 10;
        }
        return y;
    }

    static int para(GuiGraphics g, String s, int x, int y, int max, int color) {
        for (String q : wrap(s, max)) {
            text(g, q, x, y, color, false, max + 6);
            y += 10;
        }
        return y;
    }

    /** Жирным шрифтом игры эти буквы сливаются в пятно — такие строки пишем обычным. */
    static boolean bold(String s) {
        for (int i = 0; i < s.length(); i++) if ("шщжфюмыШЩЖФЮМЫmwMW".indexOf(s.charAt(i)) >= 0) return false;
        return true;
    }

    /** Вдвое крупнее; не помещается — обычным размером. Возвращает высоту. */
    static int title(GuiGraphics g, String s, int x, int y, int max, int color) {
        if (width(s, false) * 2 > max) {
            text(g, s, x, y + 2, color, bold(s), max);
            return 13;
        }
        for (int i = 0; i < 2; i++) {
            g.pose().pushPose();
            g.pose().translate(x + i, y, 0);
            g.pose().scale(2, 2, 1);
            text(g, s, 0, 0, color, false, 9999);
            g.pose().popPose();
        }
        return 20;
    }

    /** Заголовок: жирным, если так читается и помещается. */
    static void label(GuiGraphics g, String s, int x, int y, int max, int color) {
        text(g, s, x, y, color, bold(s) && width(s, true) <= max, max);
    }

    /** Имя чужого снимка или длинное название — обрезаем молча, это не наша надпись. */
    static String cut(String s, int max) {
        if (width(s, false) <= max) return s;
        while (!s.isEmpty() && width(s + "…", false) > max) s = s.substring(0, s.length() - 1).stripTrailing();
        return s + "…";
    }

    static String clock(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    /** «1 кусочек, 2 кусочка, 5 кусочков». */
    static String pieces(int n) {
        if (!JigArt.ru()) return n + (n == 1 ? " piece" : " pieces");
        int a = n % 10, b = n % 100;
        return n + (a == 1 && b != 11 ? " кусочек" : a >= 2 && a <= 4 && (b < 12 || b > 14) ? " кусочка" : " кусочков");
    }

    // ------------------------------------------------------------------ кусочки интерфейса
    static void pill(GuiGraphics g, int x, int y, int w, int h, int c) {
        rect(g, x, y, w, h, h / 2, c);
    }

    final void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, boolean on, Runnable run) {
        boolean soft = color == Theme.CONTROL;
        int c = !on ? Theme.CONTROL : color;
        float k = on ? Anim.hover(x, y, 911 + w, over(x, y, w, h)) : 0;
        c = Theme.mix(c, soft ? Theme.CONTROL2 : WHITE, k * (soft ? 0.7F : 0.12F));
        if (on && pressed(x, y, w, h)) c = Theme.mix(c, 0xFF000000, 0.14F);
        pill(g, x, y, w, h, c);
        textCentered(g, label, x + w / 2, y + (h - 7) / 2, !on ? Theme.TEXT3 : soft ? Theme.TEXT : WHITE, false, w - 6);
        if (on) hit(x, y, w, h, () -> {
            Snd.click();
            run.run();
        });
    }

    /** Кнопка-значок; lit — включена. */
    final void tool(GuiGraphics g, int x, int y, int w, int h, String[] icon, boolean lit, String hint, Runnable run) {
        boolean ov = over(x, y, w, h);
        float k = Anim.hover(x, y, 921, ov);
        int c = lit ? Theme.ACCENT_SOFT : Theme.mix(Theme.dark ? Theme.CONTROL : 0xFFF0F0F3, Theme.CONTROL2, k * 0.6F);
        if (pressed(x, y, w, h)) c = Theme.mix(c, 0xFF000000, 0.1F);
        rect(g, x, y, w, h, Math.min(5, h / 3), c);
        mid(g, icon, x + w / 2, y + h / 2, lit ? Theme.ACCENT : Theme.TEXT2);
        if (ov && hint != null) tooltip(hint, x + w / 2, y);
        hit(x, y, w, h, () -> {
            Snd.click();
            run.run();
        });
    }

    static void bar(GuiGraphics g, int x, int y, int w, int h, float k, int color, int back) {
        pill(g, x, y, w, h, back);
        k = Math.max(0, Math.min(1, k));
        if (k > 0) pill(g, x, y, Math.max(h, Math.round(w * k)), h, color);
    }

    // ------------------------------------------------------------------ значки по пикселям
    static final String[] EYE = {"..#####..", ".#.....#.", "#..###..#", "#..###..#", ".#.....#.", "..#####.."},
            EDGE = {"#########", "#.......#", "#.......#", "#.......#", "#.......#", "#########"},
            TIDY = {"##.##.##", "##.##.##", "........", "##.##.##", "##.##.##"},
            CLOCK = {"..###..", ".#...#.", "#..#..#", "#..##.#", ".#...#.", "..###.."},
            CAM = {"..###....", "#########", "###...###", "##.###.##", "##.###.##", "###...###", "#########"},
            FRIENDS = {".##..##.", ".##..##.", "........", "########", "########", "########"},
            PIECE = {"..##...", "..##...", "#######", "######.", "#####..", "######.", "#######"},
            TICK = {"......#", ".....##", "#...##.", "##.##..", ".###...", "..#...."},
            BACK = {"..#", ".#.", "#..", ".#.", "..#"},
            ZOOM = {".###..", "#...#.", "#...#.", "#...#.", ".###..", ".....#"},
            GEAR = {"...#...", ".#####.", ".##.##.", "##...##", ".##.##.", ".#####.", "...#..."},
            STAR = {"...#...", "..###..", "#######", ".#####.", ".##.##.", "##...##"},
            FLAME = {"...#..", "..##..", ".####.", "######", "##.###", ".#..#."};

    static void draw(GuiGraphics g, String[] m, int x, int y, int c) {
        for (int j = 0; j < m.length; j++) {
            String r = m[j];
            for (int i = 0; i < r.length(); ) {
                if (r.charAt(i) != '#') {
                    i++;
                    continue;
                }
                int e = i;
                while (e < r.length() && r.charAt(e) == '#') e++;
                fill(g, x + i, y + j, e - i, 1, c);
                i = e;
            }
        }
    }

    static void mid(GuiGraphics g, String[] m, int cx, int cy, int c) {
        draw(g, m, cx - m[0].length() / 2, cy - m.length / 2, c);
    }
}
