package com.retrotech.games.race;

import com.retrotech.games.net.Pack;
import com.retrotech.games.race.Race.Mode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Комнаты «Кото-ралли» на сервере. Двадцать раз в секунду сервер собирает руль и педали всех игроков комнаты и рассылает
 * их одним кадром; саму гонку каждый считает у себя из этих кадров, и у всех выходит одно и то же. Сервер считает её тоже:
 * знает, когда она кончилась, и раз в три секунды присылает контрольное число — если у кого-то вдруг разошлось, ему
 * высылают всю игру с начала, и он нагоняет. Так же входят посреди кубка: карт отдаёт бот. О Minecraft здесь ничего нет.
 */
public final class Rooms {
    /** Как доставить сообщение игроку и позвать всех в чат. */
    public interface Wire {
        void send(UUID to, byte[] msg);

        void invite(UUID from, int mode);
    }

    static final int C_LIST = 1, C_QUIET = 2, C_CREATE = 3, C_JOIN = 4, C_LEAVE = 5, C_SETUP = 6, C_SEAT = 7, C_START = 8, C_INPUT = 9, C_RESYNC = 10, C_INVITE = 11, C_LOOK = 12, C_MOVE = 13;
    static final int S_LIST = 1, S_ROOM = 2, S_GONE = 3, S_START = 4, S_FRAME = 5, S_CALLED = 6;
    /** Почему вышли из комнаты. */
    static final int LEFT = 1, KICKED = 2, FULL = 3, NONE = 4, CROWD = 5;
    /** Кадр — три шага правил; контрольное число — каждые 60 кадров; длиннее часа игры не помним. */
    static final int STEPS = 3, CHECK = 60, LONGEST = 20 * 3600, MAX_ROOMS = 16, INVITE_EVERY = 20 * 45, SEATS = Race.SEATS, MODES = 5;

    private static final class Member {
        final UUID id;
        String name;
        int look, seat = -1, budget = 90, ack, held, quiet, invited = -INVITE_EVERY;
        boolean watching, away;
        Room room;
        final ArrayDeque<int[]> queue = new ArrayDeque<>();

        Member(UUID id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final class Room {
        int id, level = 1, laps = 3, map, frames, len;
        Mode mode = Mode.RACE;
        Member host;
        final Member[] seat = new Member[SEATS];
        final byte[] kinds = {2, 2, 2, 2, 2, 2};
        Match match;
        /** Вся игра с начала: по кадрам — нажатия мест и кто на ком сменился. */
        byte[] log;
        final List<int[]> swaps = new ArrayList<>();

        int people() {
            int n = 0;
            for (Member m : seat) if (m != null) n++;
            return n;
        }
    }

    private final Wire wire;
    private final Map<UUID, Member> members = new HashMap<>();
    private final List<Room> rooms = new ArrayList<>();
    private final java.util.Random rnd;
    private int ids = 1, tick;
    private boolean changed;

    public Rooms(Wire wire, long seed) {
        this.wire = wire;
        rnd = new java.util.Random(seed);
    }

    // ------------------------------------------------------------------ сообщения игроков
    /** Нужно ли для этого сообщения сидеть за компьютером с этой игрой: вход, создание комнаты, приглашение. */
    public static boolean needsComputer(byte[] msg) {
        return msg.length > 0 && (msg[0] == C_CREATE || msg[0] == C_JOIN || msg[0] == C_INVITE);
    }

    public void receive(UUID who, String name, byte[] msg) {
        if (msg.length == 0 || msg.length > 64) return;
        Member m = members.get(who);
        if (m == null) {
            if (msg[0] == C_LEAVE) wire.send(who, new Pack(S_GONE).u8(LEFT).done());
            if (msg[0] != C_LIST && msg[0] != C_CREATE && msg[0] != C_JOIN) return;
            members.put(who, m = new Member(who, name));
        }
        m.name = name;
        if (--m.budget < 0 && msg[0] != C_LEAVE) return;                              // слишком часто — просто не слушаем
        try {
            Pack p = new Pack(msg);
            switch (p.u8()) {
                case C_LIST -> {
                    m.look = Look.safe(p.i32());
                    m.watching = true;
                    wire.send(m.id, list());
                }
                case C_QUIET -> {
                    m.watching = false;
                    if (m.room == null) members.remove(who);
                }
                case C_CREATE -> create(m, p);
                case C_JOIN -> join(m, p.i32(), Look.safe(p.i32()));
                case C_LEAVE -> {
                    if (m.room != null) out(m, LEFT);
                    else wire.send(m.id, new Pack(S_GONE).u8(LEFT).done());
                }
                case C_SETUP -> setup(m, p);
                case C_SEAT -> seat(m, p.u8(), p.u8());
                case C_MOVE -> move(m, p.u8());
                case C_START -> start(m);
                case C_INPUT -> input(m, p.i32(), p.u8());
                case C_RESYNC -> {
                    m.budget -= 10;
                    if (m.room != null && m.room.match != null && m.room.log != null) wire.send(m.id, whole(m.room, m.seat));
                }
                case C_INVITE -> invite(m);
                case C_LOOK -> {
                    m.look = Look.safe(p.i32());
                    if (m.room != null) tell(m.room);
                }
                default -> {}
            }
        } catch (Pack.Broken e) {
            // испорченное сообщение — пропустить
        }
    }

    /** Игрок вышел с сервера. */
    public void gone(UUID who) {
        Member m = members.remove(who);
        if (m != null && m.room != null) out(m, 0);
    }

    private void create(Member m, Pack p) {
        Course.warm();                                           // чтобы старт гонки не задержал сервер
        Room r = new Room();
        options(r, p);
        m.look = Look.safe(p.i32());
        m.budget -= 10;
        if (m.room != null) return;
        if (rooms.size() >= MAX_ROOMS) {
            wire.send(m.id, new Pack(S_GONE).u8(CROWD).done());
            return;
        }
        r.id = ids++;
        r.host = m;
        rooms.add(r);
        sit(r, m, 0);
    }

    /** Режим, трасса (или кубок), сила ботов, круги. */
    private static void options(Room r, Pack p) {
        int mode = p.u8(), map = p.u8(), level = p.u8(), laps = p.u8();
        r.mode = Mode.values()[Math.min(mode, MODES - 1)];
        r.map = map % (r.mode == Mode.CUP ? Match.CUPS.length : Course.IDS.length);
        r.level = Math.min(2, level);
        r.laps = Math.max(1, Math.min(5, laps));
    }

    /** Кто на чём в этой комнате; у ботов и пустых мест −1. */
    private static int[] looks(Room r) {
        int[] l = new int[SEATS];
        for (int i = 0; i < SEATS; i++) l[i] = r.seat[i] == null ? -1 : r.seat[i].look;
        return Look.apart(l);
    }

    private void join(Member m, int id, int look) {
        m.look = look;
        m.budget -= 10;
        if (m.room != null) return;
        Room r = null;
        for (Room q : rooms) if (q.id == id) r = q;
        if (r == null) {
            wire.send(m.id, new Pack(S_GONE).u8(NONE).done());
            return;
        }
        int free = -1;
        for (int i = 0; i < SEATS && free < 0; i++) if (r.seat[i] == null && r.kinds[i] != 0) free = i;
        if (r.match == null) for (int i = 0; i < SEATS && free < 0; i++) if (r.seat[i] == null) free = i;
        if (free < 0 || r.match != null && r.log == null) {
            wire.send(m.id, new Pack(S_GONE).u8(FULL).done());
            return;
        }
        sit(r, m, free);
    }

    private void sit(Room r, Member m, int s) {
        m.room = r;
        m.seat = s;
        m.watching = m.away = false;
        m.queue.clear();
        m.ack = m.held = m.quiet = 0;
        r.seat[s] = m;
        r.kinds[s] = 1;
        changed = true;
        tell(r);
        if (r.match != null) {                                   // игра уже идёт: выслать её с начала, а бота сменить следующим кадром
            wire.send(m.id, whole(r, s));
            r.swaps.add(new int[] {s, 1});
        }
    }

    private void out(Member m, int why) {
        Room r = m.room;
        int s = m.seat;
        m.room = null;
        m.seat = -1;
        r.seat[s] = null;
        r.kinds[s] = 2;
        changed = true;
        if (why > 0) wire.send(m.id, new Pack(S_GONE).u8(why).done());
        if (r.people() == 0) {
            rooms.remove(r);
            return;
        }
        if (r.match != null) r.swaps.add(new int[] {s, 2});
        if (r.host == m) for (int i = SEATS - 1; i >= 0; i--) if (r.seat[i] != null) r.host = r.seat[i];
        tell(r);
    }

    private void setup(Member m, Pack p) {
        Room r = m.room;
        if (r == null || r.host != m || r.match != null) return;
        options(r, p);
        changed = true;
        tell(r);
    }

    /** Хозяин решает, что на свободном месте: бот или никого; занятое место — попросить освободить. */
    private void seat(Member m, int s, int kind) {
        Room r = m.room;
        if (r == null || r.host != m || r.match != null || s >= SEATS || r.seat[s] == m) return;
        if (r.seat[s] != null) {
            out(r.seat[s], KICKED);
            return;
        }
        r.kinds[s] = (byte) (kind == 0 ? 0 : 2);
        tell(r);
    }

    private void move(Member m, int s) {
        Room r = m.room;
        if (r == null || r.match != null || s >= SEATS || r.seat[s] != null) return;
        r.kinds[m.seat] = r.kinds[s];
        r.seat[m.seat] = null;
        r.seat[s] = m;
        r.kinds[s] = 1;
        m.seat = s;
        tell(r);
    }

    private void start(Member m) {
        Room r = m.room;
        if (r == null || r.host != m || r.match != null || !ready(r.kinds)) return;
        r.match = new Match(new Match.Setup(r.mode, r.map, r.kinds.clone(), Look.cast(looks(r), rnd), r.level, r.laps, rnd.nextLong()), Race.QUIET);
        r.frames = r.len = 0;
        r.log = new byte[8192];
        r.swaps.clear();
        changed = true;
        for (int i = 0; i < SEATS; i++) {
            Member q = r.seat[i];
            if (q == null) continue;
            q.queue.clear();
            q.ack = q.held = q.quiet = 0;
            q.away = false;
            wire.send(q.id, whole(r, i));
        }
        tell(r);
    }

    /** Хватает ли соперников, чтобы начать. */
    static boolean ready(byte[] kinds) {
        int n = 0;
        for (byte k : kinds) if (k != 0) n++;
        return n > 1;
    }

    private void input(Member m, int seq, int keys) {
        if (m.room == null || m.room.match == null || seq <= m.ack || !m.queue.isEmpty() && seq <= m.queue.peekLast()[0]) return;
        m.queue.add(new int[] {seq, keys & 127});
        m.quiet = 0;
        if (m.queue.size() > 12) m.queue.poll();
    }

    private void invite(Member m) {
        if (m.room == null || tick - m.invited < INVITE_EVERY) return;
        m.invited = tick;
        wire.invite(m.id, m.room.mode.ordinal());
        wire.send(m.id, new Pack(S_CALLED).done());
    }

    // ------------------------------------------------------------------ ход времени
    /** Раз в 50 мс. */
    public void tick() {
        tick++;
        for (Member m : members.values()) m.budget = Math.min(90, m.budget + 3);
        for (Room r : rooms) if (r.match != null) frame(r);
        if (changed && tick % 10 == 0) {
            changed = false;
            byte[] l = list();
            for (Member m : members.values()) if (m.watching && m.room == null) wire.send(m.id, l);
        }
    }

    private final byte[] keys = new byte[SEATS];

    private void frame(Room r) {
        for (int i = 0; i < SEATS; i++) {
            Member m = r.seat[i];
            int k = 0;
            if (m != null) {
                int[] q = m.queue.poll();
                if (q != null) {
                    k = q[1];
                    m.ack = q[0];
                    while (m.queue.size() > 2) {                 // накопилось — нагнать: руль последний, нажатия не терять
                        q = m.queue.poll();
                        k = k & ~Race.HELD | q[1];
                        m.ack = q[0];
                    }
                    m.held = k & Race.HELD;
                    if (m.away) {
                        m.away = false;
                        r.swaps.add(new int[] {i, 1});
                    }
                } else if (++m.quiet < 20) k = m.held;
                else if (m.quiet == 300) {                       // пропал на 15 секунд — пока поедет бот
                    m.away = true;
                    r.swaps.add(new int[] {i, 2});
                }
            }
            keys[i] = (byte) k;
        }
        boolean check = r.frames % CHECK == 0;
        long hash = check ? r.match.hash() : 0;
        int n = Math.min(r.swaps.size(), 7);
        Pack body = new Pack(n).raw(keys);
        for (int i = 0; i < n; i++) {
            int[] s = r.swaps.remove(0);
            body.u8(s[0] << 4 | s[1]);
            r.match.swap(s[0], s[1]);
        }
        byte[] b = body.done();
        for (int i = 0; i < SEATS; i++) {
            if (r.seat[i] == null) continue;
            Pack p = new Pack(S_FRAME).i32(r.frames).i32(r.seat[i].ack).u8(check ? 1 : 0);
            if (check) p.i64(hash);
            wire.send(r.seat[i].id, p.raw(b).done());
        }
        if (r.log != null) {
            if (r.frames >= LONGEST) r.log = null;
            else {
                if (r.len + b.length > r.log.length) r.log = Arrays.copyOf(r.log, r.log.length * 2);
                System.arraycopy(b, 0, r.log, r.len, b.length);
                r.len += b.length;
            }
        }
        r.frames++;
        play(r.match, keys);
        if (r.match.over()) {
            r.match = null;
            r.log = null;
            changed = true;
            tell(r);
        }
    }

    /** Кадр — три шага: кнопки срабатывают на первом. */
    static void play(Match m, byte[] keys) {
        for (int i = 0; i < STEPS; i++) m.step(keys, i == 0);
    }

    // ------------------------------------------------------------------ что рассылаем
    private byte[] list() {
        Pack p = new Pack(S_LIST).u8(Math.min(255, rooms.size()));
        for (Room r : rooms) {
            int free = 0;
            for (int i = 0; i < SEATS; i++) if (r.seat[i] == null && (r.match == null || r.kinds[i] != 0)) free++;
            p.i32(r.id).text(r.host.name).u8(r.mode.ordinal()).u8(r.map).u8(r.people()).u8(free).u8(r.match != null ? 1 : 0);
        }
        return p.done();
    }

    private void tell(Room r) {
        int[] look = looks(r);
        for (int i = 0; i < SEATS; i++) {
            if (r.seat[i] == null) continue;
            Pack p = new Pack(S_ROOM).i32(r.id).u8(i).u8(r.host.seat).u8(r.mode.ordinal()).u8(r.map).u8(r.level).u8(r.laps).u8(r.match != null ? 1 : 0);
            for (int k = 0; k < SEATS; k++) {
                Member q = r.seat[k];
                p.u8(r.kinds[k]).i32(q == null ? 0 : look[k]).text(q == null ? "" : q.name);
            }
            wire.send(r.seat[i].id, p.done());
        }
    }

    /** Игра целиком: настройки и все кадры, какие уже были. */
    private byte[] whole(Room r, int seat) {
        Match.Setup s = r.match.set;
        byte[] z = Pack.squeeze(r.log, r.len);
        Pack p = new Pack(S_START).u8(seat).u8(s.mode().ordinal()).u8(s.map()).raw(s.kinds()).u8(s.level()).u8(s.laps()).i64(s.seed());
        for (int l : s.looks()) p.i32(l);
        return p.i32(r.frames).i32(r.len).i32(z.length).raw(z).done();
    }

    // ------------------------------------------------------------------ для проверок
    int size() {
        return rooms.size();
    }

    Match match(int id) {
        for (Room r : rooms) if (r.id == id) return r.match;
        return null;
    }
}
