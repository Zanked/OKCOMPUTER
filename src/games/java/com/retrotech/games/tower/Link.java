package com.retrotech.games.tower;

import static com.retrotech.games.tower.Rooms.*;

import com.retrotech.games.net.Pack;
import com.retrotech.games.tower.Match.Mode;
import com.retrotech.games.tower.Tower.Cat;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Связь с сервером: список комнат, своя комната, чужие башни. Свою башню игрок считает сам и рассказывает о ней. */
final class Link {
    record Entry(int id, String host, Mode mode, int people, boolean playing) {}

    static final class Room {
        int id, seat, host;
        Mode mode;
        boolean playing;
        final String[] names = new String[SEATS];
        final boolean[] here = new boolean[SEATS];

        boolean hosting() {
            return seat == host;
        }

        int people() {
            int n = 0;
            for (boolean b : here) if (b) n++;
            return n;
        }
    }

    private final Consumer<byte[]> out;
    private final Supplier<byte[]> in;
    private final Match.Events ev;
    List<Entry> list = List.of();
    Room room;
    Match match;
    int seat, gone;
    boolean called, started, heard;
    private boolean leaving, told;

    Link(Consumer<byte[]> out, Supplier<byte[]> in, Match.Events ev) {
        this.out = out;
        this.in = in;
        this.ev = ev;
    }

    // ------------------------------------------------------------------ просьбы серверу
    private void ask(int what) {
        out.accept(new Pack(what).done());
    }

    void watch() {
        gone = 0;
        ask(C_LIST);
    }

    void quiet() {
        ask(C_QUIET);
    }

    void create(Mode m) {
        gone = 0;
        out.accept(new Pack(C_CREATE).u8(m.ordinal()).done());
    }

    void join(int id) {
        gone = 0;
        out.accept(new Pack(C_JOIN).i32(id).done());
    }

    void leave() {
        ask(C_LEAVE);
        leaving = true;
        room = null;
        match = null;
    }

    void setup(Mode m) {
        out.accept(new Pack(C_SETUP).u8(m.ordinal()).done());
    }

    void kick(int s) {
        out.accept(new Pack(C_KICK).u8(s).done());
    }

    void start() {
        ask(C_START);
    }

    void invite() {
        ask(C_INVITE);
    }

    // ------------------------------------------------------------------ своя башня: рассказать остальным
    private static int fix(float v) {
        return Math.round(v * 4096);
    }

    private Pack tale(int kind) {
        return new Pack(C_EVENT).u8(kind).i32(match.metres(seat));
    }

    void placed(Cat c, boolean exact) {
        out.accept(tale(PLACE).u8(c.kind).u8(c.coat).u8((c.side > 0 ? 1 : 0) | (exact ? 2 : 0)).i32(fix(c.x)).done());
    }

    void cut(int left, int dir) {
        out.accept(tale(CUT).i32(left).u8(dir > 0 ? 1 : 0).done());
    }

    void missed(Cat c, int dir) {
        out.accept(tale(MISS).u8(c.kind).u8(c.coat).u8(dir > 0 ? 1 : 0).done());
    }

    void gust(int to) {
        out.accept(tale(GUST).u8(to).done());
    }

    /** Закончил ли я сам: цель, время или сердечки. */
    void step() {
        if (match == null || told || match.phase != Match.Phase.PLAY) return;
        Tower t = match.towers[seat];
        boolean goal = match.mode == Mode.RACE && t.metres() >= Match.GOAL, end = match.mode == Mode.MINUTE && match.clock <= 0 || match.mode == Mode.CLIMB && t.stopped;
        if (!goal && !end) return;
        told = true;
        t.stopped = true;
        out.accept(new Pack(C_DONE).i32(match.metres(seat)).u8(goal ? 1 : 0).done());
    }

    /** Я закончил и жду остальных. */
    boolean waiting() {
        return told && match != null && match.phase == Match.Phase.PLAY;
    }

    // ------------------------------------------------------------------ что пришло
    void poll() {
        for (byte[] m; (m = in.get()) != null; ) {
            heard = true;
            try {
                take(new Pack(m));
            } catch (Pack.Broken e) {
                // испорченное сообщение — пропустить
            }
        }
    }

    private void take(Pack p) {
        int type = p.u8();
        if (leaving && type != S_GONE && type != S_LIST) return;
        switch (type) {
            case S_LIST -> {
                List<Entry> l = new java.util.ArrayList<>();
                for (int n = p.u8(); n > 0; n--) l.add(new Entry(p.i32(), p.text(), mode(p), p.u8(), p.u8() == 1));
                list = l;
            }
            case S_ROOM -> {
                Room r = new Room();
                r.id = p.i32();
                r.seat = p.u8() % SEATS;
                r.host = p.u8() % SEATS;
                r.mode = mode(p);
                r.playing = p.u8() == 1;
                for (int i = 0; i < SEATS; i++) {
                    r.names[i] = p.text();
                    r.here[i] = p.u8() == 1;
                }
                room = r;
                if (match != null && match.phase != Match.Phase.OVER) for (int i = 0; i < SEATS; i++) if (match.kinds[i] == Match.FAR && !r.here[i]) match.leave(i);
            }
            case S_GONE -> {
                gone = p.u8();
                started = false;                                 // начало и конец в одном кадре: игры уже нет
                leaving = false;
                room = null;
                match = null;
            }
            case S_START -> {
                int me = p.u8() % SEATS;
                Mode m = mode(p);
                int who = p.u8();
                long seed = p.i64();                             // сперва дочитать письмо целиком: испорченное не должно ничего сдвинуть
                byte[] kinds = new byte[SEATS];
                for (int i = 0; i < SEATS; i++) kinds[i] = i == me ? Match.HERE : (who >> i & 1) == 1 ? Match.FAR : Match.NONE;
                seat = me;
                match = new Match(m, kinds, 0, seed, ev);
                started = true;
                told = false;
            }
            case S_EVENT -> event(p);
            case S_CALLED -> called = true;
            case S_OVER -> {
                int first = p.u8();
                int[] m = new int[SEATS];
                for (int i = 0; i < SEATS; i++) m[i] = p.i32();
                if (match != null) match.finish(first < SEATS ? first : -1, m);
            }
            default -> {}
        }
    }

    private static Mode mode(Pack p) {
        return Mode.values()[p.u8() % MODES];
    }

    private void event(Pack p) {
        int s = p.u8() % SEATS, kind = p.u8();
        if (match == null || match.kinds[s] != Match.FAR || match.phase == Match.Phase.OVER) return;
        if (match.phase == Match.Phase.READY) match.ready = Math.min(match.ready, 0.01F);
        Tower t = match.towers[s];
        switch (kind) {
            case PLACE -> {
                int k = p.u8() % Tower.KINDS, coat = p.u8() % Tower.COATS, bits = p.u8();
                float x = p.i32() / 4096F;
                if (Math.abs(x) < 300) t.copyPlace(k, coat, (bits & 1) == 1 ? 1 : -1, x, (bits & 2) != 0);
            }
            case CUT -> t.copyCut(p.i32(), p.u8() == 1 ? 1 : -1);
            case MISS -> t.copyMiss(p.u8() % Tower.KINDS, p.u8() % Tower.COATS, p.u8() == 1 ? 1 : -1);
            case GUST -> {
                int to = p.u8() % SEATS;
                if (match.towers[to] == null) return;
                match.towers[to].blow(Match.GUST);
                ev.gust(s, to);
            }
            default -> {}
        }
    }
}
