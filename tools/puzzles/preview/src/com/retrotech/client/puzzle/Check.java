package com.retrotech.client.puzzle;

import com.retrotech.client.SaveIo;
import com.retrotech.client.os.OsDraw;
import java.util.Random;
import java.util.TreeSet;
import net.minecraft.client.gui.GuiGraphics;

/** Проверка обеих игр: все реплики на двух языках, все кнопки, клавиши и касания наугад, скорость кадра. */
public final class Check {
    static final Random R = new Random(11);
    static long frames;

    static GuiGraphics win(PuzzleWindow a) {
        GuiGraphics g = new GuiGraphics(a.width(), a.height());
        a.render(g, Shots.mx, Shots.my, 0);
        if (g.pose().depth() != 0) throw new RuntimeException("поза не закрыта");
        frames++;
        return g;
    }

    /** Кадр, когда всё уже доехало на место. */
    static GuiGraphics calm(Object o) {
        TreeSet<String> was = new TreeSet<>(OsDraw.OUTSIDE);
        if (o instanceof PuzzleWindow w) win(w);
        else pocket((Pocket) o);
        OsDraw.OUTSIDE.retainAll(was);                               // пока карточка выезжает, она и должна быть за краем
        MineTable.ahead += 0.6F;
        return o instanceof PuzzleWindow w ? win(w) : pocket((Pocket) o);
    }

    static GuiGraphics pocket(Pocket p) {
        GuiGraphics g = new GuiGraphics(124, 160);
        p.render(g, Shots.mx, Shots.my);
        if (g.pose().depth() != 0) throw new RuntimeException("поза не закрыта");
        frames++;
        return g;
    }

    static void solve(SudokuTable q) {
        for (int c = 0; c < 81; c++) if (q.g.value(c) == 0) {
            q.select(c);
            for (int d = 1; d <= 9 && q.g.value(c) == 0; d++) {
                q.press(d, false);
                if (q.g.wrong(c)) q.erase();
            }
        }
    }

    static void board(SudokuTable q) {
        while (q.g == null) q.tick();
    }

    public static void main(String[] a) throws Exception {
        OsDraw.root = a[0];
        OsDraw.off = true;
        MinesApp m = new MinesApp();
        SudokuApp s = new SudokuApp();
        PocketMines pm = new PocketMines();
        PocketSudoku ps = new PocketSudoku();
        TreeSet<String> dry = new TreeSet<>();
        for (String lang : new String[] {"ru", "en"}) {
            OsDraw.lang = lang;
            Shots.clean();
            for (int d = 0; d < 300; d++) PuzzleStore.put("mines.day." + (PuzzleStore.today() - d), 3_600_000 + d);
            for (String l : MineField.LEVEL_IDS) PuzzleStore.put("mines." + l + ".best", 35_999_000);
            for (String l : SudokuGame.LEVEL_IDS) PuzzleStore.put("sudoku." + l + ".best", 35_999_000);
            for (int[] size : new int[][] {{404, 262}, {398, 256}, {480, 305}}) {
                m.setSize(size[0], size[1]);
                s.setSize(size[0], size[1]);
                m.toMenu();
                s.toMenu();
                calm(m);
                calm(s);
                for (int lv = 0; lv < 4; lv++) {
                    m.go(lv, true);
                    calm(m);
                    MineTable t = MineTable.get();
                    if (lv != 3) t.dig(t.f.n / 2);
                    for (int c : new int[] {0, t.f.n / 2, t.f.n - 1}) for (int w = 0; w < 8; w++) {
                        t.hint = new MineLogic.Hint(c, w, c, c, new int[] {c}, 50);
                        t.speak(new String[] {"found", "pair", "rest", "cases", "risk", "feel", "flag", "start"}[w], 50);
                        calm(m);
                        PocketMines q = pm;
                        q.menu = false;
                        q.look(c);
                        calm(q);
                    }
                    t.hint = null;
                }
                for (int cats = 0; cats < 2; cats++) for (int lv = 0; lv < 5; lv++) {
                    PuzzleStore.put("sudoku.cats", cats);
                    s.go(lv, true);
                    calm(s);
                    SudokuTable t = SudokuTable.get();
                    board(t);
                    t.g.ms = 35_999_000;
                    t.g.mistakes = 99;
                    ps.menu = false;
                    for (int c : new int[] {0, 40, 80}) for (int w = 0; w <= 12; w++) {
                        int bits = w == 7 || w == 8 ? 0b000110010 : w == 5 || w == 6 ? 0b000110000 : 0b000100000;
                        t.hint = new SudokuLogic.Hint(c, 6, w, new int[] {c}, w == 1 ? 18 : -1, bits);
                        calm(s);
                        calm(ps);
                    }
                    t.hint = null;
                }
            }
            pm.toMenu();
            calm(pm);
            ps.toMenu();
            calm(ps);
        }
        for (String k : java.nio.file.Files.readAllLines(java.nio.file.Path.of(a[0], "src/main/resources/assets/retrotech/lang/ru_ru.json"))) {
            var q = java.util.regex.Pattern.compile("\"(os\\.retrotech\\.(?:mines|sudoku|puzzle)\\.[^\"]+)\"").matcher(k);
            if (q.find()) dry.add(q.group(1));
        }
        // наугад: окна и телефон, мышь, клавиши, смена размеров и тем
        TreeSet<String> outside = new TreeSet<>(OsDraw.OUTSIDE);
        // итоги: победа, рекорд, проигрыш — на всех уровнях
        for (String lang : new String[] {"ru", "en"}) for (int i = 0; i < 24; i++) {
            OsDraw.lang = lang;
            m.go(i % 2, true);
            MineTable t = MineTable.get();
            if (i % 5 == 0) t.askHint();
            Shots.dig(t, i % 3 == 0 ? 40 : 100);
            if (i == 6) t.askHint();
            if (!t.f.over()) for (int c = 0; c < t.f.n; c++) if (t.f.mine(c) && t.f.state(c) == 0) {
                t.dig(c);
                break;
            }
            if (i == 1) PuzzleStore.put("mines.medium.best", 9_000_000);
            t.f.ms = 7_199_000;
            s.go(i % 5, true);
            SudokuTable q = SudokuTable.get();
            board(q);
            if (i % 2 == 0) q.askHint();
            while (!q.g.won) solve(q);
            q.g.ms = 7_199_000;
            pm.menu = ps.menu = false;
            OsDraw.OUTSIDE.clear();
            MineTable.ahead += 2.5F;
            for (Object o : new Object[] {m, s, pm, ps}) {
                calm(o);
                OsDraw.OUTSIDE.clear();
                calm(o);
                outside.addAll(OsDraw.OUTSIDE);
            }
        }
        long until = System.nanoTime() + 15_000_000_000L;
        int[] keys = {32, 48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 65, 68, 69, 70, 72, 78, 82, 83, 87, 90, 257, 259, 261, 262, 263, 264, 265, 321, 325, 329, 335, 300};
        int won = 0, lost = 0, solved = 0, crashes = 0;
        OsDraw.lang = "ru";
        while (System.nanoTime() < until) {
            boolean pc = R.nextInt(2) == 0;
            int what = R.nextInt(2);
            PuzzleWindow w = what == 0 ? m : s;
            Pocket p = what == 0 ? pm : ps;
            if (R.nextInt(5) == 0) OsDraw.lang = R.nextBoolean() ? "ru" : "en";
            if (pc && R.nextInt(6) == 0) w.setSize(398 + R.nextInt(83), 256 + R.nextInt(50));
            if (pc && R.nextInt(4) == 0) w.opened();
            int steps = 60 + R.nextInt(300);
            for (int i = 0; i < steps; i++) {
                Shots.mx = R.nextInt(pc ? w.width() : 124);
                Shots.my = R.nextInt(pc ? w.height() : 160);
                int k = R.nextInt(20);
                if (pc) {
                    if (k < 9) {
                        w.click(Shots.mx, Shots.my);
                        if (R.nextInt(3) == 0) w.drag(Shots.mx + R.nextInt(9) - 4, Shots.my + R.nextInt(9) - 4);
                        if (R.nextInt(3) == 0) win(w);
                        w.release();
                    } else if (k < 12) w.rightClick(Shots.mx, Shots.my);
                    else if (k < 18) w.key(keys[R.nextInt(keys.length)], R.nextInt(4) == 0 ? R.nextInt(4) : 0);
                    else if (k == 18 && R.nextInt(10) == 0) w.back();
                    win(w);
                } else {
                    if (k < 12) {
                        p.press(Shots.mx, Shots.my);
                        if (R.nextInt(3) == 0) p.drag(Shots.mx + R.nextInt(60) - 30, Shots.my + R.nextInt(60) - 30);
                        if (R.nextInt(3) == 0) pocket(p);
                        p.release(Shots.mx, Shots.my);
                    } else if (k < 18) p.key(keys[R.nextInt(keys.length)], 0);
                    else if (k == 18) p.scroll(R.nextInt(5) - 2);
                    else if (R.nextInt(10) == 0) p.back();
                    pocket(p);
                }
                MineTable t = MineTable.get();
                // помочь случайному игроку доходить до конца
                if (t.f != null && !t.f.over() && R.nextInt(3) == 0) {
                    MineLogic.Hint h = t.f.hint();
                    if (h.why() == MineLogic.WRONG_FLAG) t.flag(h.cell());
                    else if (R.nextInt(40) != 0) {
                        if (t.f.state(h.cell()) == MineField.FLAG) t.flag(h.cell());
                        t.dig(h.cell());
                    }
                    if (t.f.over()) {
                        if (t.f.phase == MineField.Phase.WON) won++;
                        else lost++;
                    }
                }
                SudokuTable q = SudokuTable.get();
                if (q.g != null && !q.g.won && R.nextInt(3) == 0) {
                    q.askHint();
                    q.askHint();
                    if (q.g.won) solved++;
                }
            }
            if (R.nextInt(3) == 0) MineTable.ahead += R.nextFloat() * 3;
            if (R.nextInt(8) == 0) (pc ? (Runnable) w::closed : (Runnable) PuzzleStore::saveAll).run();
            if (R.nextInt(40) == 0) PuzzleStore.reload();
        }
        System.out.printf("наугад: кадров %d, побед в сапёре %d, взрывов %d, судоку решено %d, записей на диск %d — без падений%n", frames, won, lost, solved, SaveIo.writes);
        dry.removeAll(OsDraw.USED.keySet());
        System.out.println("обрезано: " + OsDraw.CUT);
        System.out.println("за краем: " + outside);
        System.out.println("нет перевода: " + OsDraw.MISSING);
        System.out.println("не показаны: " + dry);
        // скорость
        Shots.mx = Shots.my = -99;
        OsDraw.lang = "ru";
        m.setSize(480, 305);
        s.setSize(480, 305);
        m.go(2, true);
        Shots.dig(MineTable.get(), 60);
        s.go(3, true);
        board(SudokuTable.get());
        SudokuTable.get().fillNotes();
        Shots.nap(1.2);
        for (Object o : new Object[] {m, s, pm, ps}) {
            GuiGraphics g = null;
            long t0 = 0;
            for (int i = 0; i < 6000; i++) {
                if (i == 3000) t0 = System.nanoTime();
                g = o instanceof PuzzleWindow w ? win(w) : pocket((Pocket) o);
            }
            System.out.printf("%s: %.3f мс на кадр, квадов %d, надписей %d%n", o.getClass().getSimpleName(), (System.nanoTime() - t0) / 3e9, g.quads, g.texts);
        }
    }
}
