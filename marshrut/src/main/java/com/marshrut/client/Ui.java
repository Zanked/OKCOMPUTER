package com.marshrut.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/** Общие кусочки интерфейса: скруглённые плашки, текст, который всегда влезает, значок автобуса. */
final class Ui {
    static final int BG = 0xFFFAF6EC, INK = 0xFF3A3448, SUB = 0xFF8C8496, LINE = 0xFFDDD5C6, KEY = 0xFFEFE9DB, KEY_HV = 0xFFE4DCC9, WHITE = 0xFFFFFDF7,
            GOOD = 0xFF4E9A5E, BAD = 0xFFD2493F, AMBER = 0xFFF6B23C, BLUE = 0xFF5EA0D6, TEAL = 0xFF3E9C98, DARK = 0xFF423E4C;

    private static final String[] BUS = {
            ".####################.",
            "#cccccccccccccccccccc#",
            "#cwwwcwwwcwwwcwwwcwww#",
            "#cwwwcwwwcwwwcwwwcwww#",
            "#cccccccccccccccccccc#",
            "#bbbbbbbbbbbbbbbbbbby#",
            "#bbbbbbbbbbbbbbbbbbbb#",
            "#bb###bbbbbbbbb###bbb#",
            ".##kkk#########kkk###.",
            "...kkk.........kkk...."};
    static final int BUS_W = 22, BUS_H = 10;
    private static final String[] TAXI = {
            "......####............",
            "....##########........",
            "...#wwww#wwwww#.......",
            "..#wwwww#wwwwww#......",
            "##################....",
            "#bbbbbbb#bbbbbbbbb###.",
            "#dfdfdfdfdfdfdfdfbbby#",
            "#bb###bbbbbbbb###bbbb#",
            ".##kkk########kkk####.",
            "...kkk........kkk....."};

    private static final String[] TRAIN = {
            ".#################....",
            "#ccccccccccccccccc##..",
            "#cwwwcddcwwwcddcwwww#.",
            "#cwwwcddcwwwcddcwwwww#",
            "#cccccddcccccddccccc##",
            "#bbbbbddbbbbbddbbbbby#",
            "#bbbbbddbbbbbddbbbbbb#",
            "######################",
            ".#kk#kk#.....#kk#kk##.",
            "dddddddddddddddddddddd"};

    static void train(GuiGraphics g, int x, int y, int color, float a) { sprite(g, TRAIN, x, y, color, a); }

    /** Машинка в тон: у такси своя, у автобуса и поезда свои. */
    static void car(GuiGraphics g, int x, int y, int color, float a) { sprite(g, RideCam.metro ? TRAIN : RideCam.number == 0 ? TAXI : BUS, x, y, color, a); }

    /** Полоска шашечек. */
    static void checks(GuiGraphics g, int x, int y, int w, int cell, float a) {
        for (int r = 0; r < 2; r++) for (int i = 0; i * cell < w; i++) g.fill(x + i * cell, y + r * cell, x + Math.min(w, i * cell + cell), y + r * cell + cell, alpha((i + r) % 2 == 0 ? 0xFFFFFAEC : DARK, a));
    }

    static Font font() { return Minecraft.getInstance().font; }

    static String tr(String key, Object... args) { return Component.translatable(key, args).getString(); }

    static int shade(int c, float f) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return c & 0xFF000000 | (int) (r * (1 - f)) << 16 | (int) (g * (1 - f)) << 8 | (int) (b * (1 - f));
    }

    static int mix(int a, int b, float t) {
        int r = (int) ((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t), g = (int) ((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t), l = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | g << 8 | l;
    }

    static int alpha(int c, float a) { return (int) ((c >>> 24) * Math.max(0, Math.min(1, a))) << 24 | c & 0xFFFFFF; }

    /** Плашка с чуть скруглёнными углами. */
    static void rr(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, c);
            return;
        }
        g.fill(x, y + r, x + w, y + h - r, c);
        for (int i = 0; i < r; i++) {
            double d = r - i - 0.5;
            int in = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - d * d)));
            g.fill(x + in, y + i, x + w - in, y + i + 1, c);
            g.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, c);
        }
    }

    static void bus(GuiGraphics g, int x, int y, int color, float a) { sprite(g, BUS, x, y, color, a); }

    private static void sprite(GuiGraphics g, String[] m, int x, int y, int color, float a) {
        for (int r = 0; r < m.length; r++) for (int i = 0, n; i < m[r].length(); i += n) {
            char ch = m[r].charAt(i);
            n = 1;
            while (i + n < m[r].length() && m[r].charAt(i + n) == ch) n++;
            int c = switch (ch) { case '#' -> DARK; case 'c' -> 0xFFFBF1DA; case 'w' -> 0xFF7E9AB4; case 'b' -> 0xFF000000 | color; case 'y' -> 0xFFFFE28A; case 'k' -> 0xFF26242E; case 'd' -> DARK; case 'f' -> 0xFFFFFAEC; default -> 0; };
            if (c != 0) g.fill(x + i, y + r, x + i + n, y + r + 1, alpha(c, a));
        }
    }

    /** Кружок с номером маршрута. */
    static int chip(GuiGraphics g, int x, int y, int number, int color) {
        if (number == 0) {                                                   // такси: шашечки вместо номера
            rr(g, x, y, 18, 12, 3, 0xFF000000 | color);
            checks(g, x + 3, y + 3, 12, 3, 1);
            return 18;
        }
        String s = String.valueOf(number);
        int w = Math.max(14, font().width(s) + 7);
        rr(g, x, y, w, 12, 3, 0xFF000000 | color);
        g.drawString(font(), s, x + (w - font().width(s) + 1) / 2, y + 2, INK, false);
        return w;
    }

    static String fit(String s, int maxW) {
        Font f = font();
        if (f.width(s) <= maxW) return s;
        int n = s.length();
        while (n > 0 && f.width(s.substring(0, n) + "...") > maxW) n--;
        return s.substring(0, n).stripTrailing() + "...";
    }

    /** Строка, которая точно влезает: длинная обрезается многоточием. align: 0 — слева, 1 — по центру, 2 — справа. */
    static void txt(GuiGraphics g, String s, int x, int y, int color, int align, int maxW) {
        if (s == null || s.isEmpty() || maxW <= 0) return;
        s = fit(s, maxW);
        int w = font().width(s);
        g.drawString(font(), s, align == 0 ? x : align == 1 ? x - w / 2 : x - w, y, color, false);
    }

    /** Чуть уменьшает длинную строку, чтобы она вошла целиком (не мельче 0.6), дальше — многоточие. */
    static void squeeze(GuiGraphics g, String s, int x, int y, int color, int align, int maxW) {
        int w = font().width(s);
        float k = Math.min(1F, maxW / (float) Math.max(1, w));
        if (k >= 1) {
            txt(g, s, x, y, color, align, maxW);
            return;
        }
        k = Math.max(0.6F, k);
        s = fit(s, (int) (maxW / k));
        float real = font().width(s) * k, dx = align == 0 ? 0 : align == 1 ? -real / 2 : -real;
        g.pose().pushPose();
        g.pose().translate(x + dx, y + (1 - k) * 4, 0);
        g.pose().scale(k, k, 1);
        g.drawString(font(), s, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Перенос по словам, не больше max строк; возвращает, сколько строк вышло. */
    static int wrap(GuiGraphics g, String s, int x, int y, int maxW, int color, int align, int max) {
        List<FormattedCharSequence> l = font().split(FormattedText.of(s), maxW);
        int n = Math.min(l.size(), max);
        for (int i = 0; i < n; i++) {
            int w = font().width(l.get(i)), dx = align == 0 ? x : x - w / 2;
            g.drawString(font(), l.get(i), dx, y + i * 10, color, false);
            if (i == n - 1 && l.size() > max) g.drawString(font(), "...", dx + w, y + i * 10, color, false);
        }
        return n;
    }

    /** Время поездки: «45 с» или «2 мин». */
    static String time(int sec) { return sec < 90 ? tr("gui.marshrut.sec", sec) : tr("gui.marshrut.min", Math.round(sec / 60F)); }

    private Ui() {}
}
