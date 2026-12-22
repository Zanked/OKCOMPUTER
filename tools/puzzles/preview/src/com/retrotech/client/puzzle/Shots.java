package com.retrotech.client.puzzle;

import com.retrotech.client.Profile;
import com.retrotech.client.os.OsDraw;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;
import net.minecraft.client.gui.GuiGraphics;

/** Снимки всех экранов: java Shots <репозиторий> <куда> [ru|en]. */
public final class Shots {
    static String out;
    static int mx = -99, my = -99;

    static void lights(GuiGraphics g) {
        int[] c = {0xFFFF5F57, 0xFFFEBC2E, 0xFF28C840};
        for (int i = 0; i < 3; i++) OsDraw.rect(g, 8 + i * 11, 7, 7, 7, 3, c[i]);
    }

    static GuiGraphics frame(PuzzleWindow a) {
        GuiGraphics g = new GuiGraphics(a.width(), a.height());
        a.render(g, mx, my, 0);
        lights(g);
        return g;
    }

    static void save(GuiGraphics g, String name, int k) throws Exception {
        BufferedImage b = new BufferedImage(g.w * k, g.h * k, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < g.h * k; y++) for (int x = 0; x < g.w * k; x++) b.setRGB(x, y, g.px[y / k * g.w + x / k]);
        ImageIO.write(b, "png", new File(out, name + ".png"));
    }

    static void shot(PuzzleWindow a, String name) throws Exception {
        frame(a);
        GuiGraphics g = frame(a);
        save(g, name, 2);
        System.out.printf("%s: квадов %d, надписей %d%n", name, g.quads, g.texts);
    }

    static void nap(double s) throws Exception {
        Thread.sleep((long) (s * 1000));
    }

    static void clean() throws Exception {
        Files.createDirectories(Profile.dir);
        Files.deleteIfExists(Profile.dir.resolve("puzzles.txt"));
        PuzzleStore.reload();
    }

    static void theme(int m, int s) {
        PuzzleStore.put("mines.theme", m);
        PuzzleStore.put("sudoku.theme", s);
    }

    /** Немного поиграть подсказками. */
    static void dig(MineTable t, int part) {
        t.dig(t.f.h / 2 * t.f.w + t.f.w / 2);
        while (!t.f.over() && t.f.opened < (t.f.n - t.f.mines) * part / 100) {
            MineLogic.Hint h = t.f.hint();
            t.dig(h.cell());
            for (int c = 0; c < t.f.n; c++) if (t.f.mine(c) && t.f.state(c) == 0 && (c * 7) % 5 < 3) for (int k = 0; k < 9; k++) {
                int d = t.f.next(c, k);
                if (d >= 0 && t.f.state(d) == 1) {
                    t.f.flag(c);
                    break;
                }
            }
        }
    }

    static void pocket(Pocket p, String name) throws Exception {
        for (int i = 0; i < 2; i++) {
            GuiGraphics g = new GuiGraphics(124, 160);
            p.render(g, mx, my);
            if (i == 1) {
                int c = p.lightStatus() ? 0xFF2A2A30 : 0xFFFFFFFF;
                OsDraw.text(g, "12:40", 5, 3, c, true, 60);
                OsDraw.fill(g, 104, 4, 12, 6, c);
                save(g, name, 3);
            }
        }
    }

    static void tap(Pocket p, int x, int y) {
        p.press(x, y);
        p.release(x, y);
    }

    static void phone() throws Exception {
        PocketMines m = new PocketMines();
        PocketSudoku s = new PocketSudoku();
        PuzzleStore.put("sudoku.cats", 0);
        for (int i = 0; i < 5; i++) {
            theme(i, i);
            m.toMenu();
            nap(0.25);
            pocket(m, "p_menu_m" + i);
            s.toMenu();
            nap(0.25);
            pocket(s, "p_menu_s" + i);
        }
        for (int i = 0; i < 5; i++) {
            theme(i, i);
            m.go(i == 1 ? 1 : i == 3 ? 2 : 0, true);
            if (i == 4) {
                nap(0.3);
                pocket(m, "p_mines_start");
            }
            dig(MineTable.get(), 45);
            nap(1);
            pocket(m, "p_mines" + i);
            MineTable.get().askHint();
            nap(0.3);
            pocket(m, "p_mines_hint" + i);
        }
        MineTable t = MineTable.get();
        for (int c = 0; c < t.f.n; c++) if (t.f.mine(c) && t.f.state(c) == 0) {
            t.dig(c);
            break;
        }
        nap(1.7);
        pocket(m, "p_mines_lost");
        m.go(0, true);
        dig(MineTable.get(), 100);
        nap(2.1);
        pocket(m, "p_mines_won");
        for (int i = 0; i < 5; i++) {
            theme(i, i);
            PuzzleStore.put("sudoku.cats", i == 2 ? 1 : 0);
            s.go(i, true);
            while (SudokuTable.get().g == null) SudokuTable.get().tick();
            SudokuTable q = SudokuTable.get();
            for (int k = 0; k < 14; k++) q.g.accept(q.g.hint());
            q.g.fillNotes();
            q.g.ms = 754_000;
            q.g.mistakes = i;
            nap(0.6);
            pocket(s, "p_sudoku" + i);
            q.askHint();
            nap(0.3);
            pocket(s, "p_sudoku_hint" + i);
        }
        SudokuTable q = SudokuTable.get();
        while (!q.g.won) {
            q.askHint();
            q.askHint();
        }
        nap(2.2);
        pocket(s, "p_sudoku_won");
    }

    public static void main(String[] a) throws Exception {
        OsDraw.root = a[0];
        out = a[1];
        if (a.length > 2) OsDraw.lang = a[2];
        new File(out).mkdirs();
        clean();
        PuzzleStore.put("mines.easy.best", 41_000);
        PuzzleStore.put("mines.easy.won", 12);
        PuzzleStore.put("sudoku.easy.best", 312_000);
        PuzzleStore.put("sudoku.medium.best", 731_000);
        PuzzleStore.put("sudoku.easy.won", 7);
        for (int d = 0; d < 4; d++) PuzzleStore.put("sudoku.day." + (PuzzleStore.today() - d), 402_000 + d);
        MinesApp m = new MinesApp();
        SudokuApp s = new SudokuApp();
        MineTable.get().play(1, true);
        dig(MineTable.get(), 30);
        MineTable.get().f.ms = 95_000;
        MineTable.get().close();
        // меню во всех темах
        for (int i = 0; i < 5; i++) {
            theme(i, i);
            m.opened();
            nap(0.25);
            shot(m, "menu_m" + i);
            s.opened();
            shot(s, "menu_s" + i);
        }
        // игра
        int[][] plan = {{0, 0}, {1, 1}, {2, 2}, {3, 0}, {4, 1}};
        for (int[] p : plan) {
            theme(p[0], p[0]);
            m.go(p[1], true);
            dig(MineTable.get(), 45);
            MineTable.get().f.ms = 83_000 + p[0] * 7000;
            nap(1);
            shot(m, "mines" + p[0]);
        }
        theme(0, 0);
        m.go(0, true);
        dig(MineTable.get(), 40);
        nap(0.8);
        MineTable.get().askHint();
        nap(0.4);
        shot(m, "mines_hint");
        m.go(1, true);
        dig(MineTable.get(), 40);
        MineTable.get().askHint();
        nap(0.6);
        shot(m, "mines_hint2");
        MineTable t = MineTable.get();
        for (int c = 0; c < t.f.n; c++) if (t.f.mine(c) && t.f.state(c) == 0) {
            t.dig(c);
            break;
        }
        nap(0.75);
        shot(m, "mines_boom");
        nap(1.6);
        shot(m, "mines_lost");
        theme(2, 2);
        m.go(0, true);
        dig(t = MineTable.get(), 100);
        nap(1.1);
        shot(m, "mines_won");
        nap(1.4);
        shot(m, "mines_result");
        // судоку
        for (int i = 0; i < 5; i++) {
            theme(i, i);
            PuzzleStore.put("sudoku.cats", i == 1 ? 1 : 0);
            s.go(i, true);
            while (SudokuTable.get().g == null) SudokuTable.get().tick();
            SudokuTable q = SudokuTable.get();
            for (int k = 0; k < 12; k++) q.g.accept(q.g.hint());
            q.g.fillNotes();
            if (i == 3) q.g.undo();
            for (int c = 0; c < 81; c++) if (q.g.value(c) == 0 && i == 2) {
                q.select(c);
                q.press(q.g.hint().digit() % 9 + 1, false);
                break;
            }
            if (i == 4) q.pencil = true;
            q.g.ms = 254_000;
            nap(0.6);
            shot(s, "sudoku" + i);
            if (i == 2) q.erase();
            q.askHint();
            nap(0.3);
            shot(s, "sudoku" + i + "_hint");
        }
        SudokuTable q = SudokuTable.get();
        theme(2, 2);
        while (!q.g.won) {
            q.askHint();
            q.askHint();
        }
        nap(0.9);
        shot(s, "sudoku_wave");
        nap(1.4);
        shot(s, "sudoku_result");
        // развёрнутые окна
        m.setSize(480, 305);
        s.setSize(480, 305);
        theme(3, 0);
        m.go(2, true);
        dig(MineTable.get(), 35);
        nap(1);
        shot(m, "mines_max");
        s.go(3, true);
        while (SudokuTable.get().g == null) SudokuTable.get().tick();
        nap(0.7);
        shot(s, "sudoku_max");
        phone();
        System.out.println("обрезано: " + OsDraw.CUT + "\nнет перевода: " + OsDraw.MISSING);
    }
}
