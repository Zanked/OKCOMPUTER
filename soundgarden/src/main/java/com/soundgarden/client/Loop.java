package com.soundgarden.client;

import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.music.Hit;
import java.util.Arrays;

/** Барабанный круг: готовый бит, своя бочка по восьмым или всё, что записал сам. Два такта по шестнадцать шагов. */
final class Loop {
    static final int STEPS = 32;
    private static final String[][] READY = {
        {"off"},
        {"kick_rock", "0X-----X-X-------"}, {"kick_four", "0X---X---X---X---"}, {"kick_gallop", "0X-XXX-XXX-XXX-XX"}, {"kick_double", "0XXXXXXXXXXXXXXXX"},
        {"rock", "0X-----X-X-------", "1----X-------X---", "2x-x-x-x-x-x-x-x-"},
        {"hard", "0X-X-----X-X-----X-X-----X-X---X-", "1----X-------X---", "3x---x---x---x---"},
        {"punk", "0X---X-X---X-X---", "1----X-------X---", "2x-x-x-x-x-x-x-x-"},
        {"hardcore", "0X---X---X---X---", "1--X---X---X---X-", "2x-x-x-x-x-x-x-x-"},
        {"funk", "0X--X--X---X--X--", "1----X-------X---", "C-------x-x-----x", "2x-x-x-x-x-x-x-x-"},
        {"metal", "0XXXXXXXXXXXXXXXX", "1----X-------X---", "9x---x---x---x---"},
        {"slow", "0X-----X---X-----", "1--------X-------", "3x---x---x---x---"}};
    private static final int FREE = 0, COUNT = 1, REC = 2;

    static boolean on;
    static long zero;
    /** Что играет в каждом шаге: бит на барабан. */
    static final int[] steps = new int[STEPS];
    private static final long[] own = new long[Hit.DRUM_KINDS];
    private static int which, state;
    private static long next, from;
    private static boolean left;

    /** Имя для подписи: номер из READY или своё. */
    static String name() { return on || state != FREE ? which < 0 ? "own" : READY[which][0] : "off"; }
    static boolean recording() { return state == REC; }
    static int countdown(DeskBlockEntity a) { return state == COUNT ? Math.max(1, (int) Math.ceil((from - place(a)) / 4)) : 0; }
    static double place(DeskBlockEntity a) { return Groove.place(a, net.minecraft.Util.getMillis(), zero); }

    private static void start(DeskBlockEntity a) {
        if (on) return;
        on = true;
        left = false;
        if (state == FREE) {
            zero = net.minecraft.Util.getMillis();
            next = Double.isNaN(Show.place(a)) ? 0 : (long) Math.ceil(Show.place(a));
        }
    }

    static void stop() {
        on = false;
        state = FREE;
    }

    /** Колесо: следующий готовый бит; после последнего — свой, если он есть. */
    static void turn(int dir, DeskBlockEntity a) {
        boolean mine = saved().length() == STEPS * 5;
        int n = READY.length + (mine ? 1 : 0), i = Math.floorMod((!on ? 0 : which < 0 ? READY.length : which) + dir, n);
        state = FREE;
        if (i == 0) {
            stop();
            which = 0;
            return;
        }
        start(a);
        Arrays.fill(steps, 0);
        if (i == READY.length) {
            which = -1;
            String s = saved();
            try {
                for (int k = 0; k < STEPS; k++) steps[k] = Integer.parseInt(s.substring(k * 5, k * 5 + 5), 16) & (1 << Hit.DRUM_KINDS) - 1;
            } catch (NumberFormatException e) {
                Arrays.fill(steps, 0);
            }
            return;
        }
        which = i;
        for (int l = 1; l < READY[i].length; l++) {
            int kind = Character.digit(READY[i][l].charAt(0), 16);
            String p = READY[i][l].substring(1);
            for (int k = 0; k < STEPS; k++) if (p.charAt(k % p.length()) != '-') steps[k] |= 1 << kind;
        }
    }

    /** Цифра: бочка на этой восьмой — нет, один удар, два подряд. */
    static void kick(int eighth, DeskBlockEntity a) {
        if (!on) {
            Arrays.fill(steps, 0);
            start(a);
        }
        which = -1;
        int bit = 1 << Hit.KICK;
        boolean one = (steps[eighth * 2] & bit) != 0, two = (steps[eighth * 2 + 1] & bit) != 0;
        for (int b = 0; b < STEPS; b += 16) {
            steps[b + eighth * 2] = one && two ? steps[b + eighth * 2] & ~bit : steps[b + eighth * 2] | bit;
            steps[b + eighth * 2 + 1] = one && !two ? steps[b + eighth * 2 + 1] | bit : steps[b + eighth * 2 + 1] & ~bit;
        }
        save();
    }

    /** Enter: счёт палочками и два такта записи поверх того, что уже крутится; ещё раз — закончить раньше. */
    static void record(DeskBlockEntity a) {
        if (state != FREE) {
            finish();
            return;
        }
        boolean song = !Double.isNaN(Show.place(a));
        if (!on) Arrays.fill(steps, 0);
        if (!on && !song) {
            zero = net.minecraft.Util.getMillis();
            next = 0;
            from = 16;
        } else {
            double at = place(a);
            if (!on) next = (long) Math.ceil(at);
            from = (long) Math.ceil((at + 3) / 16) * 16;
        }
        state = COUNT;
        on = true;
        which = -1;
    }

    private static void finish() {
        state = FREE;
        if (Arrays.stream(steps).allMatch(s -> s == 0)) on = false;
        else save();
    }

    /** Игрок ударил сам: в запись — к ближайшему шагу. */
    static void heard(int kind, long now, DeskBlockEntity a) {
        own[kind] = now;
        double at = place(a);
        if (state == REC && at < from + STEPS - 0.4 || state == COUNT && at > from - 0.5) steps[Math.floorMod((int) Math.round(at), STEPS)] |= 1 << kind;
    }

    static void frame(long now, DeskBlockEntity a) {
        if (!on) return;
        double at = place(a);
        long n = (long) Math.floor(at);
        if (n > next + 6 || n < next - STEPS) next = n;                        // песня сменилась или игра подвисла
        double step = Groove.step(a);
        for (; next <= n; next++) {
            if (state == COUNT) {
                if (next >= from) state = REC;
                else if (Math.floorMod(next, 4) == 0 && next >= from - 16 && Double.isNaN(Show.place(a))) Jam.loop(Hit.drum(Hit.STICK, 12));
            }
            if (state == REC && next >= from + STEPS) finish();
            int s = steps[(int) Math.floorMod(next, STEPS)], before = steps[(int) Math.floorMod(next - 1, STEPS)];
            left = (s & before & 1) != 0 && !left;                         // частая бочка — двумя ногами
            for (int k = 0; k < Hit.DRUM_KINDS; k++) if ((s >> k & 1) != 0 && now - own[k] > step * 0.65) Jam.loop(Hit.drum(k == Hit.KICK && left ? Hit.KICK2 : k, k == Hit.GHOST ? 7 : k == Hit.KICK || k == Hit.SNARE ? 13 : next % 4 == 0 ? 12 : 10));
        }
    }

    private static String saved() { return DrumHints.CONFIG.isLoaded() ? DrumHints.LOOP.get() : ""; }

    private static void save() {
        if (!DrumHints.CONFIG.isLoaded()) return;
        StringBuilder b = new StringBuilder();
        for (int s : steps) b.append(String.format("%05x", s));
        DrumHints.LOOP.set(b.toString());
        DrumHints.LOOP.save();
    }

    private Loop() {}
}
