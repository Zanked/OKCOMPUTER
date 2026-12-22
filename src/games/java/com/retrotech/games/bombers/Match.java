package com.retrotech.games.bombers;

import com.retrotech.games.bombers.Arena.*;

/**
 * Матч целиком: отсчёт, раунды, победы, волны «Нашествия». Тоже считается одинаково у всех: на входе только настройки и
 * ввод мест шаг за шагом.
 */
final class Match {
    /** Настройки матча; kinds: 0 — пусто, 1 — человек, 2 — бот; wins — до скольких побед. */
    record Setup(Mode mode, Stage stage, byte[] kinds, int level, int wins, long seed) {}

    enum Phase { READY, PLAY, END, OVER }

    static final int READY = 170, END = 230;
    final Setup set;
    private Arena.Events ev;
    final byte[] kinds;
    final int[] won = new int[Arena.SEATS], kills = new int[Arena.SEATS], total = new int[Arena.SEATS];
    Arena arena;
    Phase phase = Phase.READY;
    int t, round, champion = -1;
    long steps;

    Match(Setup set, Arena.Events ev) {
        this.set = set;
        this.ev = ev;
        kinds = set.kinds.clone();
        next(null);
    }

    /** Кому рассказывать о событиях. */
    void listen(Arena.Events e) {
        ev = arena.ev = e;
    }

    private void next(Cat[] carry) {
        round++;
        phase = Phase.READY;
        t = READY;
        boolean raid = set.mode == Mode.RAID;
        Stage s = raid ? Stage.values()[(set.stage.ordinal() + (round - 1) / 2) % 5] : set.stage;
        arena = new Arena(s, set.mode, kinds, set.level, set.seed * 31 + round * 7919L, round, raid ? carry : null, ev);
    }

    /** Один шаг: in — ввод мест, edge — первый ли это шаг данного ввода. */
    void step(byte[] in, boolean edge) {
        steps++;
        switch (phase) {
            case READY -> {
                if (--t <= 0) phase = Phase.PLAY;
            }
            case PLAY -> {
                arena.step(in, edge);
                if (arena.over) score();
            }
            case END -> {
                if (--t > 0) return;
                if (champion >= 0 || done()) phase = Phase.OVER;
                else next(arena.cats);
            }
            default -> {}
        }
    }

    private boolean ended;

    private boolean done() {
        return ended;
    }

    private void score() {
        phase = Phase.END;
        t = END;
        for (Cat c : arena.cats) {
            if (set.mode != Mode.RAID) kills[c.seat] += c.kills;
            else kills[c.seat] = c.kills;
            total[c.seat] += arena.score(c);
        }
        if (set.mode == Mode.RAID) {
            if (arena.winner < 0) ended = true;                  // волна не отбита — конец
            return;
        }
        if (arena.winner < 0) {
            if (set.mode == Mode.FISH || set.mode == Mode.PAINT) ended = round >= set.wins * 2;
            return;
        }
        int team = arena.cats[arena.winner].team;
        for (Cat c : arena.cats) if (c.here && c.team == team && ++won[c.seat] >= set.wins) champion = Math.max(champion, c.seat);
        if (champion >= 0 && set.mode != Mode.TEAMS) champion = arena.winner;
    }

    /** Человек вышел — его место занимает бот; пришёл — забирает место у бота. */
    void swap(int seat, int kind) {
        if (kinds[seat] == 0 || kind < 1 || kind > 2 || kinds[seat] == kind) return;
        kinds[seat] = (byte) kind;
        arena.bots[seat] = kind == 2 ? new Bot(arena, arena.cats[seat], 1) : null;
    }

    /** Очки места за матч — для рекорда и рыбок. */
    int points(int seat) {
        return won[seat] * 100 + kills[seat] * 25 + (set.mode == Mode.FISH ? total[seat] * 5 : set.mode == Mode.PAINT ? total[seat] * 2 : set.mode == Mode.RAID ? (round - 1) * 60 : 0);
    }

    long hash() {
        return arena.hash() * 31 + round * 1000L + t + phase.ordinal();
    }
}
