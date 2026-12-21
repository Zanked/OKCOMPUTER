package com.retrotech.games.lids;

import static com.retrotech.games.lids.Shots.*;

import com.retrotech.games.engine.*;

/** Снимки редких мгновений «Под крышкой»: воришка, звоночек, темнота, итоги, справка. usage: run.sh lids.Shots2 <куда> [ru|en] */
public final class Shots2 {
    static void thief(Rules.Thief t, float max) {
        fast = true;
        for (float k = 0; k < max && g.rules().thief != t; k += DT) run(DT / 2);
        fast = false;
    }

    /** Открыть две разные крышки n раз — чтобы разозлить воришку и нарочно промахиваться. */
    static void misses(int n) {
        fast = true;
        for (int k = 0; k < n; k++) {
            Rules.Lid a = null, b = null;
            for (Rules.Lid l : g.rules().lids)
                if (!l.done && !l.open) {
                    if (a == null) a = l;
                    else if (b == null && l.dish != a.dish) b = l;
                }
            open(a.slot);
            run(0.3F);
            open(b.slot);
            run(1.2F);
        }
        fast = false;
    }

    public static void main(String[] a) throws Exception {
        out = a[1];
        new java.io.File(out).mkdirs();
        open(a[0], a.length < 3 || a[2].equals("ru"), 11);
        host.scores.add(new Host.Score("Zanked", 740, 6));
        host.scores.add(new Host.Score("WWWWWWWWWWWWWWWW", 310, 14));
        run(1);
        g.jump(3);
        until(Shell.Screen.RUN, 5);
        run(3);
        misses(3);
        mx = 300;
        my = 280;
        thief(Rules.Thief.GIGGLE, 5);
        run(0.7F);
        save("thief");
        thief(Rules.Thief.SWAP, 5);
        run(0.55F);
        save("swap");
        misses(3);
        thief(Rules.Thief.GIGGLE, 5);
        run(0.3F);
        mx = 26;
        my = 190;
        run(0.1F);
        g.click(mx, my);
        run(0.2F);
        save("scared");
        g.jump(4);
        until(Shell.Screen.RUN, 5);
        run(3);
        fast = true;
        for (int k = 0; k < 9 && g.rules().reveal <= 0; k++) {       // звоночек — среди пар
            Rules.Lid q = null;
            for (Rules.Lid l : g.rules().lids) if (!l.done && l.dish == Rules.BELL) q = l;
            open(q.slot);
            run(0.3F);
            open(mate(q).slot);
            run(0.4F);
        }
        fast = false;
        run(0.75F);
        save("bell");
        g.jump(5);
        until(Shell.Screen.RUN, 5);
        run(3.2F);
        aim(5);
        g.click(mx, my);
        run(0.8F);
        save("dark");
        thief(Rules.Thief.GIGGLE, 1);
        g.jump(2);
        until(Shell.Screen.RUN, 5);
        run(3);
        pairs(4, 0.4F);
        run(1.75F);
        save("clear");
        until(Shell.Screen.SUMMARY, 6);
        run(2.6F);
        save("summary");
        g.enter();
        until(Shell.Screen.RUN, 6);
        run(3);
        fast = true;
        g.rules().time = 6;
        run(0.02F);
        fast = false;
        run(0.7F);
        save("hurry");
        until(Shell.Screen.LOST, 20);
        run(1.3F);
        save("lost");
        until(Shell.Screen.OVER, 20);
        run(1.2F);
        save("over");
        g.escape();
        until(Shell.Screen.TITLE, 5);
        run(0.6F);
        g.click(240, 277);
        run(0.6F);
        g.click(240, 277);
        run(0.6F);
        save("help");
        g.escape();
        run(0.2F);
        g.click(126, 277);
        run(0.05F);
        g.click(126, 277);
        run(0.6F);
        save("records");
    }
}
