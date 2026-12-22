package com.retrotech.jigsaw;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Совместная сборка на сервере. Сервер сам ведёт пазл: кто какой кусок держит, что куда встало. После каждого хода всем
 * уходит полное состояние (оно меньше килобайта), а движения курсоров — пачкой десять раз в секунду. Без классов
 * Minecraft: сеть — через {@link Wire}, поэтому проверяется отдельно.
 */
public final class JigRooms {
    public static final int MAX_ROOMS = 24, MAX_PLAYERS = 8;
    /** Пустая комната ждёт хозяев столько тиков. */
    private static final int KEEP = 20 * 60 * 5;

    /** Игрок глазами остальных: hold — кусочек, который он держит (или -1). */
    public record Who(UUID id, String name, int put, int hold) {}

    public record Info(int id, String pic, String title, String host, int size, int placed, int players, boolean mine) {}

    public record State(int room, String pic, String title, int size, long seed, String board, long ms, int ack, List<Who> who) {}

    /** Курсор: x, y — в пикселях картинки; piece — что держит, ox, oy — сдвиг его группы. */
    public record Move(UUID id, int x, int y, int piece, int ox, int oy) {}

    public interface Wire {
        void rooms(UUID to, List<Info> list);

        void state(UUID to, State s);

        void moves(UUID to, int room, List<Move> l);

        /** Комнаты больше нет или в неё не попасть. */
        void gone(UUID to);
    }

    private static final class Seat {
        final UUID id;
        final String name;
        int put, hold = -1, seq, cx = -999, cy = -999;
        boolean moved;

        Seat(UUID id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final class Room {
        int id, idle;
        String pic, title, host;
        JigBoard b;
        long ms;
        final Map<UUID, Seat> seats = new LinkedHashMap<>();
        /** Кто сколько поставил — помнится, даже если вышел и вернулся. */
        final Map<UUID, Integer> put = new LinkedHashMap<>();
    }

    private final Wire wire;
    private final Map<Integer, Room> rooms = new LinkedHashMap<>();
    private final Map<UUID, Room> in = new LinkedHashMap<>();
    private int next = 1, tick;

    public JigRooms(Wire wire) {
        this.wire = wire;
    }

    // ------------------------------------------------------------------ список, вход и выход
    public void list(UUID who) {
        List<Info> l = new ArrayList<>();
        for (Room r : rooms.values()) if (!r.b.finished()) l.add(new Info(r.id, r.pic, r.title, r.host, r.b.size, r.b.placed(), r.seats.size(), r.put.containsKey(who)));
        wire.rooms(who, l);
    }

    public int create(UUID who, String name, String pic, String title, int size, long seed, String board, long ms) {
        leave(who);
        if (rooms.size() >= MAX_ROOMS) {
            Room old = null;                                               // выталкиваем самую давно пустую
            for (Room r : rooms.values()) if (r.seats.isEmpty() && (old == null || r.idle > old.idle)) old = r;
            if (old == null) {
                wire.gone(who);
                return -1;
            }
            rooms.remove(old.id);
        }
        Room r = new Room();
        r.id = next++;
        r.pic = pic;
        r.title = title;
        r.host = name;
        r.b = new JigBoard(size, seed);
        r.b.load(board);
        r.ms = Math.max(0, ms);
        rooms.put(r.id, r);
        enter(r, who, name);
        return r.id;
    }

    public void join(UUID who, String name, int id) {
        Room r = rooms.get(id);
        if (r == null || r.seats.size() >= MAX_PLAYERS && !r.seats.containsKey(who)) {
            wire.gone(who);
            return;
        }
        if (in.get(who) != r) leave(who);
        enter(r, who, name);
    }

    private void enter(Room r, UUID who, String name) {
        Seat s = new Seat(who, name);
        s.put = r.put.getOrDefault(who, 0);
        r.put.putIfAbsent(who, 0);
        r.seats.put(who, s);
        in.put(who, r);
        r.idle = 0;
        all(r);
    }

    public void leave(UUID who) {
        Room r = in.remove(who);
        if (r == null) return;
        Seat s = r.seats.remove(who);
        if (s != null && s.hold >= 0 && !r.b.done(s.hold)) r.b.drop(r.b.group(s.hold));
        if (r.b.finished() && r.seats.isEmpty()) rooms.remove(r.id);
        all(r);
    }

    public int count() {
        return rooms.size();
    }

    // ------------------------------------------------------------------ ходы
    private Seat seat(UUID who, int seq) {
        Room r = in.get(who);
        Seat s = r == null ? null : r.seats.get(who);
        if (s == null) {
            wire.gone(who);
            return null;
        }
        s.seq = seq;
        return s;
    }

    /** Держит ли эту группу кто-то ещё. */
    private static boolean busy(Room r, int g, Seat me) {
        for (Seat s : r.seats.values()) if (s != me && s.hold >= 0 && r.b.group(s.hold) == g) return true;
        return false;
    }

    public void lift(UUID who, int seq, int p, int x, int y) {
        Seat s = seat(who, seq);
        if (s == null) return;
        Room r = in.get(who);
        if (p < 0 || p >= r.b.n || r.b.done(p) || r.b.loose(p) && busy(r, r.b.group(p), s)) {
            s.hold = -1;
            wire.state(who, state(r, s));
            return;
        }
        r.b.lift(p, x, y);
        r.b.move(r.b.group(p), x, y);
        s.hold = p;
        s.moved = true;
        all(r);
    }

    public void move(UUID who, int cx, int cy, int x, int y) {
        Room r = in.get(who);
        Seat s = r == null ? null : r.seats.get(who);
        if (s == null) return;
        s.cx = clamp(cx);
        s.cy = clamp(cy);
        s.moved = true;
        if (s.hold >= 0 && r.b.loose(s.hold)) r.b.move(r.b.group(s.hold), x, y);
    }

    private static int clamp(int v) {
        return Math.max(-999, Math.min(999, v));
    }

    public void drop(UUID who, int seq, int x, int y) {
        Seat s = seat(who, seq);
        if (s == null) return;
        Room r = in.get(who);
        int p = s.hold;
        s.hold = -1;
        if (p >= 0 && r.b.loose(p)) {
            int was = r.b.placed(), g = r.b.group(p);
            r.b.move(g, x, y);
            // к куску, который сейчас держит другой, не прищёлкиваем: он уехал бы из рук
            int to = r.b.partner(g);
            if (r.b.near(g) || to < 0 || !busy(r, to, s)) r.b.drop(g);
            s.put += r.b.placed() - was;
            r.put.put(who, s.put);
        }
        all(r);
    }

    public void tray(UUID who, int seq, int p) {
        Seat s = seat(who, seq);
        if (s == null) return;
        Room r = in.get(who);
        s.hold = -1;
        if (p >= 0 && p < r.b.n && r.b.loose(p) && !busy(r, r.b.group(p), s)) r.b.toTray(r.b.group(p));
        all(r);
    }

    // ------------------------------------------------------------------ рассылка
    private static State state(Room r, Seat to) {
        List<Who> w = new ArrayList<>();
        for (Seat s : r.seats.values()) w.add(new Who(s.id, s.name, s.put, s.hold));
        return new State(r.id, r.pic, r.title, r.b.size, r.b.seed, r.b.save(), r.ms, to.seq, w);
    }

    private void all(Room r) {
        for (Seat s : r.seats.values()) wire.state(s.id, state(r, s));
    }

    /** Раз в тик сервера. */
    public void tick() {
        tick++;
        for (Iterator<Room> it = rooms.values().iterator(); it.hasNext(); ) {
            Room r = it.next();
            if (r.seats.isEmpty()) {
                if (++r.idle > KEEP) it.remove();
                continue;
            }
            if (!r.b.finished()) r.ms += 50;
            if (tick % 2 != 0) continue;
            List<Move> l = null;
            for (Seat s : r.seats.values()) if (s.moved) {
                s.moved = false;
                boolean h = s.hold >= 0 && r.b.loose(s.hold);
                int g = h ? r.b.group(s.hold) : 0;
                if (l == null) l = new ArrayList<>();
                l.add(new Move(s.id, s.cx, s.cy, h ? s.hold : -1, h ? r.b.x(g) : 0, h ? r.b.y(g) : 0));
            }
            if (l != null && r.seats.size() > 1) for (Seat s : r.seats.values()) wire.moves(s.id, r.id, l);
        }
    }
}
