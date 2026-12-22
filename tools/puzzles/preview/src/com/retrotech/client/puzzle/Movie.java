package com.retrotech.client.puzzle;

import com.retrotech.client.os.OsDraw;
import java.io.BufferedOutputStream;
import java.io.OutputStream;
import net.minecraft.client.gui.GuiGraphics;

/** Ролик обеих игр (без звука): кадры 960x640 rgb24 идут в stdout, 30 в секунду. Собирает tools/puzzles/preview/movie.sh. */
public final class Movie {
    static final int W = 480, H = 320, K = 2, FPS = 30;
    static final OutputStream OUT = new BufferedOutputStream(System.out, 1 << 20);
    static float clock = MineTable.now() + 1;
    static float cx = 240, cy = 200, tx = 240, ty = 200, speed = 0.22F;
    static PuzzleWindow win;
    static Pocket left, right;
    static int bg;
    static final byte[] ROW = new byte[W * K * H * K * 3];

    /** Стрелка мыши. */
    static final String[] ARROW = {"X", "XX", "XoX", "XooX", "XoooX", "XooooX", "XoooooX", "XooooooX", "XoooooXXX", "XooXoX", "XoX XoX", "XX  XoX", "X    XX"};

    static void frame() throws Exception {
        clock += 1F / FPS;
        MineTable.ahead += clock - MineTable.now();
        cx += (tx - cx) * speed;
        cy += (ty - cy) * speed;
        GuiGraphics g = new GuiGraphics(W, H);
        for (int y = 0; y < H; y++) OsDraw.fill(g, 0, y, W, 1, com.retrotech.client.os.Theme.mix(0xFF2B1D4E, 0xFF6A4FA0, y / (float) H));
        if (win != null) {
            int ox = (W - win.width()) / 2, oy = (H - win.height()) / 2;
            GuiGraphics q = new GuiGraphics(win.width(), win.height());
            win.render(q, Math.round(cx) - ox, Math.round(cy) - oy, 0);
            Shots.lights(q);
            OsDraw.rect(g, ox - 1, oy + 3, q.w + 2, q.h + 2, 5, 0x50000000);
            for (int y = 0; y < q.h; y++) for (int x = 0; x < q.w; x++) if (!corner(x, y, q.w, q.h)) g.px[(oy + y) * W + ox + x] = q.px[y * q.w + x];
        }
        if (left == null) for (int y = 0; y < ARROW.length; y++) for (int x = 0; x < ARROW[y].length(); x++) {
            char c = ARROW[y].charAt(x);
            if (c != ' ') OsDraw.fill(g, Math.round(cx) + x, Math.round(cy) + y, 1, 1, c == 'X' ? 0xFF101018 : 0xFFFFFFFF);
        }
        for (int y = 0; y < H * K; y++) for (int x = 0; x < W * K; x++) {
            int p = g.px[y / K * W + x / K], i = (y * W * K + x) * 3;
            ROW[i] = (byte) (p >> 16);
            ROW[i + 1] = (byte) (p >> 8);
            ROW[i + 2] = (byte) p;
        }
        if (left != null) {
            phone(left, 64);
            phone(right, 524);
        }
        OUT.write(ROW);
    }

    static boolean corner(int x, int y, int w, int h) {
        int a = Math.min(x, w - 1 - x), b = Math.min(y, h - 1 - y);
        return a + b < 3;
    }

    /** Телефон втрое крупнее пикселя ОС: корпус и экран 372x480 прямо в готовый кадр. */
    static void phone(Pocket p, int ox) {
        GuiGraphics q = new GuiGraphics(144, 206);
        OsDraw.rect(q, 0, 0, 144, 206, 12, 0xFFE88FB0);
        OsDraw.rect(q, 2, 2, 140, 201, 10, 0xFFFFC9DB);
        OsDraw.rect(q, 7, 9, 130, 166, 5, 0xFF2A2030);
        OsDraw.rect(q, 63, 182, 18, 13, 6, 0xFFFF8FB1);
        OsDraw.glyph(q, com.retrotech.client.os.gen.PuzzleAtlas.G_HEART, 69, 186, 0xFFFFFFFF);
        GuiGraphics g = new GuiGraphics(124, 160);
        p.render(g, -99, -99);
        int c = p.lightStatus() ? 0xFF2A2A30 : 0xFFFFFFFF;
        OsDraw.text(g, "12:40", 5, 3, c, true, 60);
        OsDraw.rect(g, 104, 4, 13, 6, 1, c);
        for (int y = 0; y < 160; y++) System.arraycopy(g.px, y * 124, q.px, (12 + y) * 144 + 10, 124);
        int oy = (H * K - 206 * 3) / 2;
        for (int y = 0; y < 206 * 3; y++) for (int x = 0; x < 144 * 3; x++) {
            int v = q.px[y / 3 * 144 + x / 3], i = ((oy + y) * W * K + ox - 24 + x) * 3;
            if (v >>> 24 == 0 || ox - 24 + x < 0 || ox - 24 + x >= W * K) continue;
            ROW[i] = (byte) (v >> 16);
            ROW[i + 1] = (byte) (v >> 8);
            ROW[i + 2] = (byte) v;
        }
    }

    static void play(double s) throws Exception {
        for (int i = 0; i < s * FPS; i++) frame();
    }

    /** Довести курсор до точки окна и щёлкнуть. */
    static void click(int x, int y, int button) throws Exception {
        int ox = (W - win.width()) / 2, oy = (H - win.height()) / 2;
        tx = ox + x;
        ty = oy + y;
        for (int i = 0; i < 40 && Math.abs(tx - cx) + Math.abs(ty - cy) > 1.5F; i++) frame();
        if (button == 1) win.rightClick(x, y);
        else {
            win.click(x, y);
            frame();
            frame();
            win.release();
        }
        frame();
    }

    static int at(MinesApp m, String f) throws Exception {
        var q = MinesApp.class.getDeclaredField(f);
        q.setAccessible(true);
        return q.getInt(m);
    }

    static void cell(MinesApp m, int c, int button) throws Exception {
        int s = at(m, "cell"), w = MineTable.get().f.w;
        click(at(m, "fx") + c % w * s + s / 2, at(m, "fy") + c / w * s + s / 2, button);
    }

    static void moves(MinesApp m, int n, boolean flags) throws Exception {
        MineTable t = MineTable.get();
        for (int i = 0; i < n && !t.f.over(); i++) {
            if (flags && i % 3 == 2) for (int c = 0; c < t.f.n; c++) {
                boolean seen = false;
                for (int k = 0; k < 9; k++) seen |= t.f.next(c, k) >= 0 && t.f.state(t.f.next(c, k)) == MineField.OPEN;
                if (t.f.mine(c) && t.f.state(c) == 0 && seen) {
                    cell(m, c, 1);
                    break;
                }
            }
            cell(m, t.f.hint().cell(), 0);
        }
    }

    public static void main(String[] a) throws Exception {
        OsDraw.root = a[0];
        Shots.clean();
        PuzzleStore.put("mines.easy.best", 41_000);
        PuzzleStore.put("mines.easy.won", 12);
        PuzzleStore.put("sudoku.easy.best", 312_000);
        for (int d = 1; d < 5; d++) PuzzleStore.put("sudoku.day." + (PuzzleStore.today() - d), 402_000 + d);
        MinesApp m = new MinesApp();
        SudokuApp s = new SudokuApp();
        // сапёр: меню и темы
        win = m;
        m.opened();
        play(1.6);
        for (int i : new int[] {1, 2, 3, 0}) {
            click(181 + 10 + i * 26 + 8, 47 + 7 + 120 + 3 + 15 + 3 + 8, 0);
            play(0.55);
        }
        speed = 0.4F;
        click(280, 66, 0);
        play(0.5);
        cell(m, 40, 0);
        play(0.9);
        moves(m, 4, true);
        click(404 - 42 + 8, 12, 0);
        play(2.6);
        moves(m, 60, true);
        MineTable.get().f.ms = 38_000;
        play(4.2);
        // ночной город: большая волна и взрыв
        Shots.theme(3, 2);
        m.go(1, true);
        play(0.4);
        MineTable t = MineTable.get();
        for (int i = 0; i < 40; i++) {
            t.play(1, true);
            t.dig(136);
            if (t.f.opened > 90) break;
        }
        t.f.ms = 64_000;
        play(1.6);
        moves(m, 6, true);
        for (int c = 40; c < t.f.n; c++) if (t.f.mine(c) && t.f.state(c) == 0) {
            cell(m, c, 0);
            break;
        }
        play(3.2);
        m.closed();
        // судоку
        win = s;
        s.opened();
        play(1.4);
        speed = 0.3F;
        click(280, 36 + 7 + 26 + 10, 0);
        while (SudokuTable.get().g == null) SudokuTable.get().tick();
        SudokuTable q = SudokuTable.get();
        play(1.3);
        for (int i = 0; i < 7; i++) {
            SudokuLogic.Hint h = q.g.hint();
            q.select(h.cell());
            play(0.12);
            q.press(h.digit(), false);
            play(0.2);
        }
        q.fillNotes();
        play(1.0);
        for (int i = 0; i < 2; i++) {
            q.askHint();
            play(1.9);
            q.askHint();
            play(0.5);
        }
        PuzzleStore.put("sudoku.cats", 1);
        play(2.0);
        PuzzleStore.put("sudoku.cats", 0);
        while (!q.g.won) {
            SudokuLogic.Hint h = q.g.hint();
            q.select(h.cell());
            q.press(h.digit(), false);
            frame();
            frame();
        }
        q.g.ms = 421_000;
        play(4.4);
        s.closed();
        // телефон
        win = null;
        left = new PocketMines();
        right = new PocketSudoku();
        Shots.theme(0, 2);
        left.toMenu();
        right.toMenu();
        play(1.8);
        left.go(0, true);
        right.go(0, true);
        while (SudokuTable.get().g == null) SudokuTable.get().tick();
        play(1.0);
        Shots.tap(left, 62, 84);
        play(0.8);
        for (int i = 0; i < 16; i++) {
            MineTable z = MineTable.get();
            if (!z.f.over()) z.dig(z.f.hint().cell());
            SudokuLogic.Hint h = SudokuTable.get().g.hint();
            SudokuTable.get().select(h.cell());
            SudokuTable.get().press(h.digit(), false);
            play(0.3);
        }
        play(2.6);
        OUT.flush();
    }
}
