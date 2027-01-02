package com.soundgarden.client;

import com.soundgarden.block.DeskBlockEntity;

/** Ритм, который играет сам, пока держишь кнопку: рисунок — под звук усилителя, темп — из песни, из барабанного круга или свой. */
final class Groove {
    /** Темп без песни, ударов в минуту: общий у гитары и барабанов. */
    static int tempo = 120;
    /** По два такта на каждый звук усилителя (порядок Tone): D и U — удары вниз и вверх, x — глухо. */
    private static final String[] GUITAR = {
        "D---D-U---U-D-U-D---D-U---U-D-DU", "D---D-D-D---D-DUD---D-D-D-DUD-DU", "D---D-DUD-U-D-DUD---D-DUD-DUDUDU", "D-xxD-xxx-D-D-xxD-xxD-xxx-D-DUDU",
        "D-D-D-D-D-D-D-D-", "D--D--D-D--D--U-D--D--D-DUDUDU-U", "D-xxD-xxD-xxD-xxDxxDxxDxxDxxDxDx"},
        MUTED = {"x---x---x---x---", "x-x-x-x-x-x-x-x-", "x-x-x-x-x-x-x-xx", "x-x-x-x-x-x-x-xx", "x-x-x-x-x-x-x-x-", "x--x--x-x--x--x-", "x-xxx-xxx-xxx-xx"},
        /** Бас — по своему характеру (порядок BassTone). R — основной тон, 3-8 — ступени аккорда, p — поддеть октаву, m — глухо. */
        BASS = {"R--mR-m8--R-m-7-R--mR-m8-m5-7-8-", "R-mp-mR-m-p-R-7pR-mp-mR-m7p-R57p", "R-----R-5---6-5-R--R--5-6-5-3-4-", "R-R-R-R-R-R-R-R-R-R-R-R-5-5-8-7-", "R-------5---8---R-----5-6---5---", "R-RRR-RRR-RRR-RRR-RRR-RRR-RRR-85", "R-----8---5-----R-----8---7---5-"},
        BASS_MUTED = {"R-mmR-m8-mR-m5m7", "RmpmRmpmRmpmRmpm", "m-R-m-R-m-5-m-R-", "RmRmRmRmRmRm5m5m", "R--m--R-m-5-m---", "R-mmR-mmR-mmR-mm", "R-m-8-m-5-m-7-m-"},
        /** Клавиши по своим звукам. C — бас и аккорд, t — только аккорд, x — коротко; в переборе b — бас, 1-4 — ноты аккорда. */
        KEYS = {"C---t-t-C-t---t-", "C--t--t---t-C---", "C-----t-C---t---", "C-------C-----t-"},
        KEYS_ONE = {"b-1-2-3-4-3-2-1-", "b--1--2-3--2--1-", "x-x-x-x-x-x-x-x-", "b1234321b1234321"};

    static final int OPEN = 0, MUTE = 1;
    private static int what = -1;
    private static long next, since;

    static boolean on() { return what >= 0; }

    /** Шестнадцатая, мс. */
    static double step(DeskBlockEntity a) {
        double q = Show.step(a);
        return q > 0 ? q : 15000.0 / tempo;
    }

    /** Место в такте в шестнадцатых: по песне, по барабанному кругу или по своим часам от нажатия. */
    static double place(DeskBlockEntity a, long now, long zero) {
        double q = Show.place(a);
        return !Double.isNaN(q) ? q : (now - (Loop.on ? Loop.zero : zero)) / step(a);
    }

    /** Кнопку нажали (первый удар уже прозвучал) или сменили на другую. */
    static void hold(int kind, long now, DeskBlockEntity a) {
        if (what < 0) {
            since = now;
            next = (long) Math.floor(place(a, now, since) + 0.6) + 1;
        }
        what = kind;
    }

    static void stop() { what = -1; }

    /** Какой удар пора сыграть сейчас; '-' — никакого. У баса tone — его характер, начиная с нуля. */
    static char due(int inst, int tone, long now, DeskBlockEntity a) {
        if (what < 0) return '-';
        double at = place(a, now, since);
        long n = (long) Math.floor(at);
        if (n < next - 40 || n > next + 3) next = n + 1;                     // песню перемотали или игра подвисла
        char c = '-';
        for (; next <= n; next++) {
            if (now - since < 170) continue;                                // короткий щелчок — это один удар, а не ритм
            String[] t = inst == com.soundgarden.music.Hit.KEYS ? what == MUTE ? KEYS_ONE : KEYS : inst == com.soundgarden.music.Hit.BASS ? what == MUTE ? BASS_MUTED : BASS : what == MUTE ? MUTED : GUITAR;
            String p = t[Math.floorMod(tone, t.length)];
            c = p.charAt((int) Math.floorMod(next, p.length()));
        }
        return c;
    }

    private Groove() {}
}
