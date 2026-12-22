package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Theme;
import net.minecraft.client.gui.GuiGraphics;

/** Маленькие «снимки экрана» игр для страниц PearStore — из тех же картинок, что и сами игры. */
public final class StoreShots {
    private static final String[] FIELD = {"##1  1#", "#21  1#", "F1   12", "11    1", "  111  ", "112F1  ", "##21111"};
    private static final int[] DIGITS = {5, 0, 3, 0, 7, 1, 0, 0, 6, 8, 0, 1, 9, 2, 0, 4, 9, 0, 0, 3, 7, 0, 8, 0, 6, 2, 0, 5, 0, 1, 0, 4, 0, 9, 0, 3};

    /** Окно: пейзаж темы и поле посередине. v — номер снимка. */
    public static void window(GuiGraphics g, boolean mines, int v, int x, int y, int w, int h) {
        draw(g, mines, new int[] {mines ? 0 : 2, 1, 3}[v % 3], v, x, y, w, h, 12, 6);
    }

    /** Экранчик телефона 32x58. */
    public static void phone(GuiGraphics g, boolean mines, int v, int x, int y, int w, int h) {
        draw(g, mines, new int[] {mines ? 0 : 2, 1, 3}[v % 3], v, x, y, w, h, 12, 2);
    }

    private static void draw(GuiGraphics g, boolean mines, int theme, int v, int x, int y, int w, int h, int s, int pad) {
        if (w <= 0 || h <= 0) return;
        Look k = LOOK[theme];
        blit(g, SCENE[theme], x, y, w, h, 90, 150, Math.min(SCENE_W - 90, w * 2), Math.min(SCENE_H - 150, h * 2), SCENE_W, SCENE_H);
        int cols = Math.min(mines ? 7 : 6, (w - pad) / s), rows = Math.min(mines ? 7 : 6, (h - pad) / s);
        if (cols <= 0 || rows <= 0) return;
        int ox = x + (w - cols * s) / 2, oy = y + (h - rows * s) / 2;
        Pz.box(g, ox - 1, oy - 1, cols * s + 2, rows * s + 2, k.frameLo());
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < cols; c++) {
                int px = ox + c * s, py = oy + r * s;
                if (mines) {
                    char q = FIELD[(r + v * 2) % 7].charAt((c + v) % 7);
                    boolean shut = q == '#' || q == 'F';
                    sprite(g, (shut ? CLOSED : OPEN)[theme][0][r + c & 1], px, py);
                    if (q == 'F') sprite(g, FLAG[0], px + 2, py + 1);
                    else if (q >= '1') glyph(g, NUM_S[q - '0'], px + 4, py + 3, k.num()[q - '1']);
                } else {
                    int d = DIGITS[(r * 6 + c + v * 7) % DIGITS.length];
                    Pz.box(g, px, py, s - (c % 3 == 2 ? 2 : 1), s - (r % 3 == 2 ? 2 : 1), (r / 3 + c / 3 & 1) == 0 ? k.panel() : Theme.mix(k.panel(), k.panel2(), 0.6F));
                    if (d == 0) continue;
                    if (v == 1) sprite(g, TILE[d - 1], px, py);
                    else glyph(g, NUM_S[d], px + 3, py + 2, (r * c + d) % 3 == 0 ? k.accent() : k.ink());
                }
            }
    }

    private static final int[][] BOARD = {{10, 9, 8, 6}, {4, 7, 7, 5}, {3, 2, 1, 1}, {2, 1, 0, 0}};
    private static final int[] ROWS = {1, 3, 2, 5, 4, 1, 6, 2, 3, 3, 4, 1, 2, 6, 5, 4, 2, 1, 4, 5, 3, 1, 6, 2};

    /** «2048», «Сладкий ряд», «Котынка» (0–2): окно. */
    public static void play(GuiGraphics g, int game, int v, int x, int y, int w, int h) {
        play(g, game, v, x, y, w, h, false);
    }

    public static void pocket(GuiGraphics g, int game, int v, int x, int y, int w, int h) {
        play(g, game, v, x, y, w, h, true);
    }

    private static void play(GuiGraphics g, int game, int v, int x, int y, int w, int h, boolean small) {
        if (w <= 0 || h <= 0) return;
        var tex = game == 0 ? com.retrotech.client.os.gen.CasualAtlas.SPACE : game == 1 ? com.retrotech.client.os.gen.CasualAtlas.SHOP : com.retrotech.client.os.gen.CasualAtlas.FELT[v % 4];
        blit(g, tex, x, y, w, h, 60, game == 1 ? 120 : 150, Math.min(400, w * 2), Math.min(150, h * 2), SCENE_W, SCENE_H);
        if (game == 0) {
            int c = small ? 21 : 26, n = small ? 1 : Math.min(3, (h - 4) / 27), m = Math.min(small ? 1 : 4, (w - 4) / (c + 1));
            var set = com.retrotech.client.os.gen.CasualAtlas.CATS[small ? 4 : 3];
            int rows = small ? Math.min(2, (h - 4) / 24) : n, bw = m * (c + 1) + 1, bh = rows * (c + 1) + 2, ox = x + (w - bw) / 2, oy = y + (h - bh) / 2;
            Play.box(g, ox - 1, oy - 1, bw + 2, bh + 2, 0xFF6A4CC0);
            Play.box(g, ox, oy, bw, bh, 0xFF33226C);
            for (int r = 0; r < rows; r++) for (int k = 0; k < m; k++) {
                int q = BOARD[(r + v) % 4][(k + v) % 4];
                if (q > 0) Play.pic(g, set[q - 1], ox + 1 + k * (c + 1), oy + 1 + r * (c + 1));
            }
        } else if (game == 1) {
            int c = 15, m = Math.min(7, (w - 2) / c), n = Math.min(5, (h - 2) / c), ox = x + (w - m * c) / 2, oy = y + (h - n * c) / 2;
            Play.box(g, ox - 1, oy - 1, m * c + 2, n * c + 2, 0xFFA8627A);
            for (int r = 0; r < n; r++) for (int k = 0; k < m; k++) {
                int q = ROWS[(r * 7 + k + v * 5) % ROWS.length], px = ox + k * c, py = oy + r * c;
                Play.box(g, px, py, c, c, (r + k) % 2 == 0 ? 0xFFFBE2E8 : 0xFFFFF6F0);
                Play.pic(g, (r * 7 + k + v) % 11 == 4 ? com.retrotech.client.os.gen.CasualAtlas.FISH_H[1][q - 1] : (r * 5 + k + v) % 13 == 6 ? com.retrotech.client.os.gen.CasualAtlas.CRATE[1][(k + v) % 3] : com.retrotech.client.os.gen.CasualAtlas.SWEET[1][q - 1], px, py);
            }
        } else {
            int[][] fan = {{12, 37, 23}, {51, 24, 10}, {38, 11, 49}};
            boolean big = !small && h > 62;
            int cw = big ? 43 : 16, ch = big ? 59 : 22, dx = big ? 26 : 12;
            for (int i = 0; i < 3 && !small; i++) {
                int c = fan[v % 3][i], px = x + (w - cw - 2 * dx) / 2 + i * dx, py = y + (h - ch) / 2 + (i == 1 ? -2 : 1);
                Play.pic(g, big ? com.retrotech.client.os.gen.CasualAtlas.CARD[c] : com.retrotech.client.os.gen.CasualAtlas.MINI[c], px, py);
                corner(g, c, px, py, big);
            }
            if (small) for (int i = 0; i < 4; i++) {
                int c = fan[v % 3][i % 3], px = x + w / 2 - 8, py = y + 6 + i * 8;
                Play.pic(g, i == 0 ? com.retrotech.client.os.gen.CasualAtlas.MINI_BACK[v % 5] : com.retrotech.client.os.gen.CasualAtlas.MINI[c], px, py);
                if (i > 0) corner(g, c, px, py, false);
            }
        }
    }

    private static void corner(GuiGraphics g, int c, int x, int y, boolean big) {
        int l = tr("os.retrotech.puzzle.lang").equals("ru") ? 0 : 1, ink = com.retrotech.client.os.gen.CasualAtlas.SUIT_COLOR[c / 13];
        var k = (big ? com.retrotech.client.os.gen.CasualAtlas.RANK : com.retrotech.client.os.gen.CasualAtlas.RANK_S)[l][c % 13];
        Play.pic(g, k, x + (big ? 3 : 2), y + (big ? 3 : 2), ink);
        Play.pic(g, (big ? com.retrotech.client.os.gen.CasualAtlas.SUIT : com.retrotech.client.os.gen.CasualAtlas.SUIT_S)[c / 13], x + (big ? 5 + k.w() : 9), y + (big ? 3 : 2), ink);
    }

    private StoreShots() {}
}
