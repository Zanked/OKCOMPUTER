package com.retrotech.client.puzzle;

import com.retrotech.client.Profile;
import com.retrotech.client.os.OsDraw;
import java.io.File;
import net.minecraft.client.gui.GuiGraphics;

/** Снимки «2048», «Сладкого ряда» и «Котынки»: java PlayShots <репозиторий> <куда> [ru|en]. */
public final class PlayShots {
    static int w = PlayWindow.W, h = PlayWindow.H, mx = -99, my = -99;

    static GuiGraphics frame(Play p, boolean small) {
        GuiGraphics g = new GuiGraphics(small ? 124 : w, small ? 160 : h);
        p.render(g, g.w, g.h, mx, my, small);
        if (!small) Shots.lights(g);
        return g;
    }

    static void ahead(Play p, boolean small, float s) {
        for (float a = 0; a < s; a += 0.03F) {
            MineTable.ahead += 0.03F;
            frame(p, small);
        }
    }

    static void shot(Play p, boolean small, String name) throws Exception {
        GuiGraphics g = frame(p, small);
        if (small) {
            int c = new PlayPocket(p.id).lightStatus() && p.menu ? 0xFF2A2A30 : 0xFFFFFFFF;
            if (p.id.equals("sweets")) c = 0xFF2A2A30;
            OsDraw.text(g, "12:40", 5, 3, c, true, 60);
        }
        Shots.save(g, name, small ? 3 : 2);
        System.out.printf("%s: квадов %d, надписей %d%n", name, g.quads, g.texts);
    }

    static void bot(Tiles t, int moves, boolean small) {
        for (int i = 0; i < moves && !t.b.stuck(); i++) {
            int d = t.b.advise();
            if (d < 0) break;
            t.shift(d);
            MineTable.ahead += 0.3F;
            frame(t, small);
        }
    }

    public static void main(String[] a) throws Exception {
        OsDraw.root = a[0];
        Shots.out = a[1];
        if (a.length > 2) OsDraw.lang = a[2];
        new File(Shots.out).mkdirs();
        Shots.clean();
        Tiles t = Tiles.get();
        Sweets s = Sweets.get();
        Cards c = Cards.get();
        PuzzleStore.put("tiles.classic.best", 20480);
        PuzzleStore.put("tiles.cats", 7);
        PuzzleStore.put("sweets.stars", "33323232311");
        for (boolean small : new boolean[] {false, true}) {
            String q = small ? "p_" : "w_";
            for (Play p : new Play[] {t, s, c}) {
                p.toMenu();
                p.show();
                ahead(p, small, 1);
                shot(p, small, q + p.id + "_menu");
            }
            t.play(0, true);
            bot(t, 520, small);
            shot(t, small, q + "tiles_play");
            t.shift(t.b.advise());
            MineTable.ahead += 0.06F;
            shot(t, small, q + "tiles_move");
            MineTable.ahead += 0.14F;
            shot(t, small, q + "tiles_pop");
            t.play(1, true);
            bot(t, 300, small);
            shot(t, small, q + "tiles_big");
            t.b.cells[0] = 10;
            t.b.cells[1] = 10;
            t.shift(0);
            ahead(t, small, 1.4F);
            shot(t, small, q + "tiles_win");
            t.play(0, true);
            for (int i = 0; i < 16; i++) t.b.cells[i] = (byte) (3 + (i / 4 * 3 + i % 4) % 5);
            t.b.cells[0] = 0;
            t.shift(0);
            ahead(t, small, 1.5F);
            shot(t, small, q + "tiles_over");
            s.play(11, true);
            shot(s, small, q + "sweets_start0");
            ahead(s, small, 1.6F);
            shot(s, small, q + "sweets_start");
            for (int i = 0; i < 5; i++) {
                int[] m = s.b.best(true);
                s.swap(m[0], m[1]);
                ahead(s, small, 0.3F);
                shot(s, small, q + "sweets_" + i);
                for (int k = 0; k < 200 && s.phase != Sweets.Phase.IDLE; k++) ahead(s, small, 0.05F);
            }
            s.play(21, true);
            ahead(s, small, 2);
            s.b.item[27] = 2;
            s.b.power[27] = 1;
            s.b.item[28] = 3;
            s.b.power[28] = 3;
            s.swap(27, 28);
            ahead(s, small, 0.32F);
            shot(s, small, q + "sweets_boom");
            for (int k = 0; k < 200 && s.phase != Sweets.Phase.IDLE; k++) ahead(s, small, 0.05F);
            for (int i = 0; i < s.b.goalLeft.length; i++) s.b.goalLeft[i] = 0;
            int[] m = s.b.best(true);
            s.swap(m[0], m[1]);
            for (int k = 0; k < 600 && s.phase != Sweets.Phase.DONE; k++) ahead(s, small, 0.05F);
            ahead(s, small, 2);
            shot(s, small, q + "sweets_won");
            s.play(30, true);
            s.b.moves = 1;
            ahead(s, small, 2);
            m = s.b.best(false);
            s.swap(m[0], m[1]);
            for (int k = 0; k < 600 && s.phase != Sweets.Phase.DONE; k++) ahead(s, small, 0.05F);
            ahead(s, small, 1.4F);
            shot(s, small, q + "sweets_lost");
            c.play(0, true);
            ahead(c, small, 0.4F);
            shot(c, small, q + "cards_deal");
            ahead(c, small, 1.2F);
            for (int i = 0; i < 46; i++) {
                int[] hh = c.b.hint();
                if (hh == null) break;
                if (hh[2] == 0) c.deal();
                else c.b.move(hh[0], hh[1], hh[2]);
                ahead(c, small, 0.1F);
            }
            ahead(c, small, 1);
            shot(c, small, q + "cards_play");
            c.askHint();
            ahead(c, small, 0.2F);
            shot(c, small, q + "cards_hint");
            for (int i = 0; i < 3000 && !c.b.won(); i++) {
                CardTable k = new CardTable(c.b.seed, 1);
                if (Deals.attempt(k, i == 0 ? 0 : 0.5F + i * 0.01F)) {
                    c.play(0, true);
                    c.b = new CardTable(k.seed, 1);
                    ahead(c, small, 1.2F);
                    for (CardTable.Move v : k.history()) {
                        if (v.from() == 0 || v.to() == 0) c.b.deal();
                        else if (c.b.open()) break;
                        else c.b.move(v.from(), v.to(), v.count());
                    }
                    ahead(c, small, 1);
                    c.finish();
                    for (int z = 0; z < 200 && c.b != null && !c.b.won(); z++) ahead(c, small, 0.05F);
                    ahead(c, small, 2.6F);
                    shot(c, small, q + "cards_win");
                    ahead(c, small, 5);
                    shot(c, small, q + "cards_won");
                    break;
                }
            }
        }
        System.out.println("обрезано: " + OsDraw.CUT);
        System.out.println("за краем: " + OsDraw.OUTSIDE);
        System.out.println("нет перевода: " + OsDraw.MISSING);
    }
}
