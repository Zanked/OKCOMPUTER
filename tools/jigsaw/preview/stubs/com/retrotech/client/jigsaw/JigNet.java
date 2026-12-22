package com.retrotech.client.jigsaw;

import com.retrotech.jigsaw.JigRooms;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Сервер в том же процессе: ходы идут в настоящие комнаты {@link JigRooms} с задержкой в несколько кадров. */
final class JigNet {
    static final UUID ME = new UUID(0, 1);
    static JigRooms server;
    static final java.util.ArrayDeque<Object[]> TO = new java.util.ArrayDeque<>(), FROM = new java.util.ArrayDeque<>();
    static int frame, lag = 3;
    static JigRooms.State state;
    static long stateAt;
    static boolean lost;
    private static List<JigRooms.Info> rooms = List.of();
    private static final List<JigRooms.Move> MOVES = new ArrayList<>();
    static final List<Top> TOP = new ArrayList<>();

    record Top(String name, long ms, boolean me) {}

    static void reset() {
        server = new JigRooms(new JigRooms.Wire() {
            public void rooms(UUID t, List<JigRooms.Info> l) { if (t.equals(ME)) back(() -> rooms = l); }
            public void state(UUID t, JigRooms.State s) { if (t.equals(ME)) back(() -> { state = s; stateAt++; lost = false; }); }
            public void moves(UUID t, int r, List<JigRooms.Move> l) { if (t.equals(ME)) back(() -> { if (state != null && state.room() == r) MOVES.addAll(l); }); }
            public void gone(UUID t) { if (t.equals(ME)) back(() -> lost = true); }
        });
        TO.clear();
        FROM.clear();
        rooms = List.of();
    }

    static { reset(); }

    private static void back(Runnable r) { FROM.add(new Object[] {frame + lag, r}); }
    private static void send(Runnable r) { TO.add(new Object[] {frame + lag, r}); }

    static void step() {
        frame++;
        for (var q : List.of(TO, FROM)) while (!q.isEmpty() && (int) q.peek()[0] <= frame) ((Runnable) q.poll()[1]).run();
        server.tick();
    }

    static UUID me() { return ME; }
    static boolean online() { return true; }
    static boolean canHang() { return true; }
    static List<JigRooms.Info> rooms() { return rooms; }
    static List<JigRooms.Move> moves() { List<JigRooms.Move> l = new ArrayList<>(MOVES); MOVES.clear(); return l; }
    static void list() { send(() -> server.list(ME)); }
    static void create(String pic, String title, int size, long seed, String b, long ms) { send(() -> server.create(ME, "Zaka", pic, title, size, seed, b, ms)); }
    static void join(int id) { send(() -> server.join(ME, "Zaka", id)); }
    static void leave() { send(() -> server.leave(ME)); state = null; MOVES.clear(); }
    static void lift(int s, int p, int x, int y) { send(() -> server.lift(ME, s, p, x, y)); }
    static void move(int cx, int cy, int x, int y) { send(() -> server.move(ME, cx, cy, x, y)); }
    static void drop(int s, int x, int y) { send(() -> server.drop(ME, s, x, y)); }
    static void tray(int s, int p) { send(() -> server.tray(ME, s, p)); }
    static void askDay(long d) {}
    static void daily(long d, long ms) { TOP.removeIf(Top::me); TOP.add(new Top("Zaka", ms, true)); TOP.sort((a, b) -> Long.compare(a.ms, b.ms)); }
    static List<Top> top(long d) { return TOP; }
    static void hang(String pic, String title, int size, long seed, Consumer<Boolean> then) { then.accept(true); }
}
