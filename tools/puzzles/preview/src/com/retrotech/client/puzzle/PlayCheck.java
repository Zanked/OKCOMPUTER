package com.retrotech.client.puzzle;

import com.retrotech.client.os.OsDraw;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import net.minecraft.client.gui.GuiGraphics;

/** Проверка «2048», «Сладкого ряда» и «Котынки»: правила, записи, тексты, нажатия наугад, скорость. */
public final class PlayCheck {
    static final Random R = new Random(17);

    static void must(boolean ok, String s) {
        if (!ok) throw new RuntimeException(s);
    }

    static void rules() {
        for (int i = 0; i < 4000; i++) {                             // 2048: сумма плиток растёт только новой плиткой
            TileBoard b = new TileBoard(4 + i % 2, i);
            for (int k = 0; k < 400; k++) {
                long was = sum(b);
                String s = b.save();
                TileBoard c = TileBoard.load(s, b.n);
                must(c != null && c.save().equals(s), "запись 2048");
                int d = R.nextInt(4);
                boolean ok = b.move(d);
                must(ok == c.move(d) && b.save().equals(c.save()), "ход после записи");
                if (ok) must(sum(b) - was == (b.born < 0 ? 0 : 1L << b.cells[b.born]), "сумма");
                if (ok && R.nextInt(20) == 0 && b.canUndo()) {
                    b.undo();
                    must(sum(b) == was, "отмена");
                }
                if (b.stuck()) break;
            }
        }
        int[] won = new int[2];
        for (int i = 0; i < 3000; i++) {                             // косынка: карты не теряются, отмена возвращает всё
            CardTable t = new CardTable(i, i % 2 == 0 ? 1 : 3);
            for (int k = 0; k < 300 && !t.won(); k++) {
                int[] h = R.nextInt(3) > 0 ? t.hint() : new int[] {1 + R.nextInt(12), 2 + R.nextInt(11), 1 + R.nextInt(4)};
                if (h == null) break;
                if (h[2] == 0) t.deal();
                else t.move(h[0], h[1], h[2]);
                must(t.sane(), "карты");
            }
            CardTable q = CardTable.load(t.save());
            must(q != null && q.save().equals(t.save()), "запись косынки");
            if (t.won()) won[i % 2]++;
            while (t.undo() != null) must(t.sane(), "отмена карт");
            CardTable z = new CardTable(i, t.draw);
            for (int s = 0; s < 13; s++) must(java.util.Arrays.equals(java.util.Arrays.copyOf(t.cards[s], t.size[s]), java.util.Arrays.copyOf(z.cards[s], z.size[s])) && t.hidden[s] == z.hidden[s], "отмена до начала");
            must(t.score == 0, "очки после отмены " + t.score);
        }
        for (int d : new int[] {1, 3}) for (int s : DealList.of(d)) {
            boolean ok = false;
            for (int i = 0; i < 20000 && !ok; i++) ok = Deals.attempt(new CardTable(s, d), i == 0 ? 0 : 0.5F + i % 60 * 0.06F);
            must(ok, "расклад " + s + "/" + d + " не сошёлся");
        }
        for (int l = 0; l < SweetLevels.count(); l++) for (int i = 0; i < 20; i++) {
            SweetBoard b = new SweetBoard(SweetLevels.get(l), i * 77L);
            for (int k = 0; k < 40; k++) {
                b.moves = 50;
                int[] m = b.best(false);
                if (m == null) {
                    b.shuffle();
                    if (b.best(false) == null) break;
                    continue;
                }
                SweetBoard c = new SweetBoard(SweetLevels.get(l), 1);
                must(c.load(b.save()) && c.save().equals(b.save()), "запись ряда");
                b.swap(m[0], m[1]);
                LevelMaker.settle(b);
                if (R.nextInt(6) == 0) {
                    b.boost(R.nextInt(3), R.nextInt(64));
                    b.fall();
                    LevelMaker.settle(b);
                }
                if (R.nextInt(8) == 0) {
                    b.parade();
                    b.fall();
                    LevelMaker.settle(b);
                }
            }
        }
        System.out.println("правила: всё сходится; косынка одними подсказками сошлась " + won[0] + " и " + won[1] + " раз из 1500");
    }

    static long sum(TileBoard b) {
        long s = 0;
        for (byte c : b.cells) if (c > 0) s += 1L << c;
        return s;
    }

    static void frame(Play p, boolean small) {
        GuiGraphics g = new GuiGraphics(small ? 124 : PlayShots.w, small ? 160 : PlayShots.h);
        p.render(g, g.w, g.h, PlayShots.mx, PlayShots.my, small);
        must(g.pose().depth() == 0, "поза");
    }

    public static void main(String[] a) throws Exception {
        OsDraw.root = a[0];
        OsDraw.off = true;
        rules();
        Tiles t = Tiles.get();
        Sweets s = Sweets.get();
        Cards c = Cards.get();
        Play[] all = {t, s, c};
        TreeSet<String> outside = new TreeSet<>();
        int[] keys = {32, 68, 70, 72, 90, 257, 259, 262, 263, 264, 265, 65, 83, 87, 300};
        long until = System.nanoTime() + Long.parseLong(a.length > 1 ? a[1] : "40") * 1_000_000_000L;
        int n = 0, tw = 0, sw = 0, cw = 0;
        Shots.clean();
        PuzzleStore.put("sweets.stars", "3".repeat(45));
        while (System.nanoTime() < until) {
            boolean small = R.nextInt(2) == 0;
            Play p = all[R.nextInt(3)];
            OsDraw.lang = R.nextBoolean() ? "ru" : "en";
            PlayShots.w = 424 + R.nextInt(57);
            PlayShots.h = 256 + R.nextInt(50);
            p.show();
            if (R.nextInt(3) == 0) for (int k = 0; k < 3; k++) PuzzleStore.put("sweets.b" + k, 5);
            if (p.menu && R.nextInt(3) > 0) {
                if (p == t) t.play(R.nextInt(3), R.nextBoolean());
                else if (p == s) s.play(R.nextInt(8) == 0 ? -1 : R.nextInt(60), R.nextBoolean());
                else c.play(R.nextInt(3), R.nextBoolean());
            }
            int steps = 100 + R.nextInt(300);
            for (int i = 0; i < steps; i++) {
                int W = small ? 124 : PlayShots.w, H = small ? 160 : PlayShots.h;
                PlayShots.mx = R.nextInt(W);
                PlayShots.my = R.nextInt(H);
                int k = R.nextInt(20);
                if (k < 8) {
                    p.press(PlayShots.mx, PlayShots.my);
                    int m = R.nextInt(4);
                    for (int q = 0; q < m; q++) {
                        PlayShots.mx = Math.max(0, Math.min(W - 1, PlayShots.mx + R.nextInt(121) - 60));
                        PlayShots.my = Math.max(0, Math.min(H - 1, PlayShots.my + R.nextInt(121) - 60));
                        p.move(PlayShots.mx, PlayShots.my);
                        if (R.nextBoolean()) frame(p, small);
                    }
                    p.release(PlayShots.mx, PlayShots.my);
                } else if (k < 12) p.key(keys[R.nextInt(keys.length)], 0);
                else if (k == 12) p.right(PlayShots.mx, PlayShots.my);
                else if (k == 13 && R.nextInt(8) == 0) p.scrolled(R.nextInt(3) - 1);
                else if (k == 14 && R.nextInt(40) == 0) p.back();
                // помочь доиграть до конца
                if (!p.menu && R.nextInt(3) == 0) {
                    if (p == t && t.b != null && !t.b.stuck()) t.shift(Math.max(0, t.b.advise()));
                    if (p == s && s.b != null && s.phase == Sweets.Phase.IDLE) {
                        int[] q = s.b.best(true);
                        if (q != null) s.swap(q[0], q[1]);
                    }
                    if (p == c && c.b != null && !c.b.won()) {
                        int[] q = c.b.hint();
                        if (q != null && q[2] == 0) c.deal();
                        else if (q != null) {
                            int x = q[0], y = q[1], z = q[2];
                            if (c.b.can(x, y, z) && R.nextInt(3) == 0) c.askHint();
                            if (R.nextInt(3) > 0 && c.b.move(x, y, z) != null && c.b.won()) c.back();
                            c.finish();
                        }
                    }
                }
                MineTable.ahead += R.nextInt(4) == 0 ? 0.3F : 0.02F;
                OsDraw.OUTSIDE.clear();
                frame(p, small);
                if (!p.menu && p == t && t.b != null && t.b.top() >= 9) tw++;
                if (p == s && s.phase == Sweets.Phase.DONE) sw++;
                if (p == c && c.b != null && c.b.won()) cw++;
                if (c.b != null) must(c.b.sane(), "карты в игре");
                n++;
            }
            if (R.nextInt(3) == 0) p.hide();
            if (R.nextInt(6) == 0) PuzzleStore.saveAll();
            if (R.nextInt(30) == 0) PuzzleStore.reload();
        }
        System.out.printf("наугад: %d кадров без падений (512+ — %d, конец уровня — %d, победы в косынке — %d)%n", n, tw, sw, cw);
        texts(all, outside);
        System.out.println("обрезано: " + OsDraw.CUT);
        System.out.println("за краем: " + outside);
        System.out.println("нет перевода: " + OsDraw.MISSING);
        TreeSet<String> dry = new TreeSet<>();
        for (String k : java.nio.file.Files.readAllLines(java.nio.file.Path.of(a[0], "src/main/resources/assets/retrotech/lang/ru_ru.json"))) {
            var q = java.util.regex.Pattern.compile("\"(os\\.retrotech\\.(?:tiles|sweets|cards)\\.[^\"]+)\"").matcher(k);
            if (q.find() && !OsDraw.USED.containsKey(q.group(1))) dry.add(q.group(1));
        }
        System.out.println("не показаны: " + dry);
        OsDraw.lang = "ru";
        PlayShots.w = 480;
        PlayShots.h = 305;
        PlayShots.mx = PlayShots.my = -99;
        t.play(0, true);
        PlayShots.bot(t, 200, false);
        s.play(20, true);
        c.play(0, true);
        for (Play p : all) for (boolean small : new boolean[] {false, true}) {
            PlayShots.ahead(p, small, 1.5F);
            long t0 = 0;
            for (int i = 0; i < 6000; i++) {
                if (i == 3000) t0 = System.nanoTime();
                frame(p, small);
            }
            System.out.printf("%s%s: %.3f мс на кадр%n", p.id, small ? " (телефон)" : "", (System.nanoTime() - t0) / 3e9);
        }
    }

    /** Самые длинные реплики и итоги на обоих языках. */
    static void texts(Play[] all, TreeSet<String> outside) {
        Tiles t = (Tiles) all[0];
        Sweets s = (Sweets) all[1];
        Cards c = (Cards) all[2];
        List<String> say = new ArrayList<>();
        for (String k : OsDraw.USED.keySet()) if (k.contains(".say.") || k.contains(".tip.") || k.contains("tiles.try")) say.add(k);
        for (String lang : new String[] {"ru", "en"}) for (int[] z : new int[][] {{424, 256}, {436, 262}, {480, 305}, {124, 160}}) {
            boolean small = z[0] == 124;
            OsDraw.lang = lang;
            if (!small) {
                PlayShots.w = z[0];
                PlayShots.h = z[1];
            }
            PlayShots.mx = PlayShots.my = -99;
            for (Play p : all) {
                p.toMenu();
                p.show();
                still(p, small, outside);
            }
            t.play(2, true);
            t.b.cells[0] = t.b.cells[1] = 8;
            t.shift(0);
            still(t, small, outside);
            for (int m = 0; m < 3; m++) for (int q = 0; q < 300; q++) {            // места нет
                t.play(m, true);
                for (int i = 0; i < t.b.cells.length; i++) t.b.cells[i] = (byte) (3 + (i / t.b.n * 3 + i % t.b.n) % 5);
                t.b.cells[0] = 0;
                if (q > 200) t.b.undos = 0;
                t.shift(0);
                if (!t.b.stuck()) continue;
                PlayShots.ahead(t, small, 1.4F);
                still(t, small, outside);
                if (q < 200) q = 200;
                else break;
            }
            t.play(0, true);
            t.b.score = 999_996;
            t.b.cells[0] = t.b.cells[1] = 10;
            t.shift(0);
            still(t, small, outside);
            t.cardHidden = true;
            for (String k : say) {
                if (k.startsWith("os.retrotech.tiles")) {
                    t.speak(OsDraw.tr(k));
                    still(t, small, outside);
                }
            }
            for (int i = 1; i <= 12; i++) {
                t.speak(OsDraw.tr("os.retrotech.tiles.new", OsDraw.tr("os.retrotech.tiles.cat." + i)));
                still(t, small, outside);
            }
            for (int l : new int[] {-1, 0, 7, 20, 59}) {
                s.play(l, true);
                still(s, small, outside);
                for (String k : say) if (k.startsWith("os.retrotech.sweets")) {
                    s.speak(OsDraw.tr(k));
                    still(s, small, outside);
                }
                s.b.moves = 1;
                for (int k = 0; k < 2; k++) {
                    int[] m = s.b.best(false);
                    if (k == 1) for (int i = 0; i < s.b.goalLeft.length; i++) s.b.goalLeft[i] = 0;
                    s.swap(m[0], m[1]);
                    for (int i = 0; i < 900 && s.phase != Sweets.Phase.DONE; i++) PlayShots.ahead(s, small, 0.05F);
                    still(s, small, outside);
                    if (k == 0 && !s.b.won()) s.second();
                    for (int i = 0; i < 100 && s.phase != Sweets.Phase.IDLE; i++) PlayShots.ahead(s, small, 0.05F);
                    if (s.phase != Sweets.Phase.IDLE) break;
                }
            }
            for (int m = 0; m < 3; m++) {
                c.play(m, true);
                PlayShots.ahead(c, small, 1.2F);
                c.b.ms = 35_999_000;
                c.b.score = 745;
                c.b.moves = 999;
                still(c, small, outside);
                for (String k : say) if (k.startsWith("os.retrotech.cards")) {
                    c.speak(OsDraw.tr(k));
                    still(c, small, outside);
                }
            }
            for (int i = 0; i < 400; i++) {
                CardTable k = new CardTable(DealList.of(1)[i], 1);
                if (!Deals.attempt(k, 0)) continue;
                c.play(0, true);
                c.b = new CardTable(k.seed, 1);
                PlayShots.ahead(c, small, 1.2F);
                for (CardTable.Move v : k.history()) {
                    if (c.b.open()) break;
                    if (v.from() == 0 || v.to() == 0) c.b.deal();
                    else c.b.move(v.from(), v.to(), v.count());
                }
                still(c, small, outside);
                c.b.ms = 35_999_000;
                c.finish();
                for (int q = 0; q < 200 && !c.b.won(); q++) PlayShots.ahead(c, small, 0.05F);
                PlayShots.ahead(c, small, 6);
                still(c, small, outside);
                break;
            }
        }
    }

    static void still(Play p, boolean small, TreeSet<String> outside) {
        frame(p, small);
        MineTable.ahead += 0.7F;
        frame(p, small);
        OsDraw.OUTSIDE.clear();
        frame(p, small);
        outside.addAll(OsDraw.OUTSIDE);
    }
}
