package com.retrotech.games.tower;

import com.retrotech.games.net.Pack;
import com.retrotech.games.tower.Match.Mode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Комнаты «Башни котиков» на сервере. Каждый строит свою башню у себя, а сервер пересказывает остальным, что на ней
 * случилось: лёг котик, промах, верх сполз, подул ветер. Он же решает, кто победил. О Minecraft здесь ничего нет.
 */
public final class Rooms {
    /** Как доставить сообщение игроку и позвать всех в чат. */
    public interface Wire {
        void send(UUID to, byte[] msg);

        void invite(UUID from, int mode);
    }

    static final int C_LIST = 1, C_QUIET = 2, C_CREATE = 3, C_JOIN = 4, C_LEAVE = 5, C_SETUP = 6, C_KICK = 7, C_START = 8, C_EVENT = 9, C_DONE = 10, C_INVITE = 11;
    static final int S_LIST = 1, S_ROOM = 2, S_GONE = 3, S_START = 4, S_EVENT = 5, S_CALLED = 6, S_OVER = 7;
    /** Что случилось на башне. */
    static final int PLACE = 0, CUT = 1, MISS = 2, GUST = 3;
    /** Почему вышли из комнаты. */
    static final int LEFT = 1, KICKED = 2, FULL = 3, NONE = 4, CROWD = 5;
    static final int SEATS = Match.SEATS, MODES = 3, MAX_ROOMS = 16, INVITE_EVERY = 20 * 45;
    /** Сколько ждать остальных после первого закончившего; сколько терпеть молчание; дольше этого «Минутка» не бывает (в двадцатых секунды). */
    private static final int WAIT = 20 * 5, SILENCE = 20 * 40, LONGEST = 20 * (Match.TIME + 15);

    private static final class Member {
        final UUID id;
        String name;
        int seat = -1, budget = 90, invited = -INVITE_EVERY;
        boolean watching;
        Room room;

        Member(UUID id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final class Room {
        int id, age, first;
        Mode mode = Mode.RACE;
        Member host;
        final Member[] seat = new Member[SEATS];
        boolean playing;
        /** Кто играет, кто уже закончил, сколько метров, сколько молчит. */
        final boolean[] in = new boolean[SEATS], done = new boolean[SEATS];
        final int[] metres = new int[SEATS], quiet = new int[SEATS];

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
        if (--m.budget < 0 && msg[0] != C_LEAVE && msg[0] != C_DONE) return;          // слишком часто — просто не слушаем
        try {
            Pack p = new Pack(msg);
            switch (p.u8()) {
                case C_LIST -> {
                    m.watching = true;
                    wire.send(m.id, list());
                }
                case C_QUIET -> {
                    m.watching = false;
                    if (m.room == null) members.remove(who);
                }
                case C_CREATE -> create(m, p.u8());
                case C_JOIN -> join(m, p.i32());
                case C_LEAVE -> {
                    if (m.room != null) out(m, LEFT);
                    else wire.send(m.id, new Pack(S_GONE).u8(LEFT).done());
                }
                case C_SETUP -> {
                    int mode = p.u8() % MODES;
                    if (m.room == null || m.room.host != m || m.room.playing) return;
                    m.room.mode = Mode.values()[mode];
                    changed = true;
                    tell(m.room);
                }
                case C_KICK -> {
                    int s = p.u8() % SEATS;
                    if (m.room != null && m.room.host == m && !m.room.playing && m.room.seat[s] != null && m.room.seat[s] != m) out(m.room.seat[s], KICKED);
                }
                case C_START -> start(m);
                case C_EVENT -> event(m, p);
                case C_DONE -> done(m, p.i32(), p.u8() == 1);
                case C_INVITE -> invite(m);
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

    private void create(Member m, int mode) {
        m.budget -= 10;
        if (m.room != null) return;
        if (rooms.size() >= MAX_ROOMS) {
            wire.send(m.id, new Pack(S_GONE).u8(CROWD).done());
            return;
        }
        Room r = new Room();
        r.id = ids++;
        r.mode = Mode.values()[mode % MODES];
        r.host = m;
        rooms.add(r);
        sit(r, m, 0);
    }

    private void join(Member m, int id) {
        m.budget -= 10;
        if (m.room != null) return;
        Room r = null;
        for (Room q : rooms) if (q.id == id) r = q;
        int free = -1;
        if (r != null) for (int i = SEATS - 1; i >= 0; i--) if (r.seat[i] == null && !(r.playing && r.in[i])) free = i;
        if (free < 0) {
            wire.send(m.id, new Pack(S_GONE).u8(r == null ? NONE : FULL).done());
            return;
        }
        sit(r, m, free);
    }

    private void sit(Room r, Member m, int s) {
        m.room = r;
        m.seat = s;
        m.watching = false;
        r.seat[s] = m;
        changed = true;
        tell(r);
    }

    private void out(Member m, int why) {
        Room r = m.room;
        int s = m.seat;
        m.room = null;
        m.seat = -1;
        r.seat[s] = null;
        changed = true;
        if (why > 0) wire.send(m.id, new Pack(S_GONE).u8(why).done());
        if (r.people() == 0) {
            rooms.remove(r);
            return;
        }
        if (r.host == m) for (int i = SEATS - 1; i >= 0; i--) if (r.seat[i] != null) r.host = r.seat[i];
        if (r.playing && r.in[s]) r.done[s] = true;
        tell(r);
        check(r);
    }

    private void start(Member m) {
        Room r = m.room;
        if (r == null || r.host != m || r.playing || r.people() < 2) return;
        r.playing = true;
        r.age = r.first = 0;
        long seed = rnd.nextLong();
        int who = 0;
        for (int i = 0; i < SEATS; i++) {
            r.in[i] = r.seat[i] != null;
            r.done[i] = false;
            r.metres[i] = r.quiet[i] = 0;
            if (r.in[i]) who |= 1 << i;
        }
        changed = true;
        for (int i = 0; i < SEATS; i++) if (r.in[i]) wire.send(r.seat[i].id, new Pack(S_START).u8(i).u8(r.mode.ordinal()).u8(who).i64(seed).done());
        tell(r);
    }

    private static boolean plays(Member m) {
        return m.room != null && m.room.playing && m.room.in[m.seat];
    }

    private void event(Member m, Pack p) {
        if (!plays(m)) return;
        Room r = m.room;
        int kind = p.u8();
        if (kind > GUST) return;
        r.metres[m.seat] = Math.max(0, Math.min(9999, p.i32()));
        r.quiet[m.seat] = 0;
        byte[] rest = p.raw(Math.min(12, p.left()));
        byte[] all = new Pack(S_EVENT).u8(m.seat).u8(kind).raw(rest).done();
        for (int i = 0; i < SEATS; i++) if (i != m.seat && r.in[i] && r.seat[i] != null) wire.send(r.seat[i].id, all);
    }

    /** Игрок закончил: goal — добрался до цели. */
    private void done(Member m, int metres, boolean goal) {
        if (!plays(m) || m.room.done[m.seat]) return;
        Room r = m.room;
        r.done[m.seat] = true;
        r.metres[m.seat] = Math.max(0, Math.min(9999, metres));
        if (goal && r.mode == Mode.RACE) over(r, m.seat);
        else check(r);
    }

    /** Все ли закончили. */
    private void check(Room r) {
        if (!r.playing) return;
        int left = 0, here = 0;
        for (int i = 0; i < SEATS; i++) {
            if (!r.in[i]) continue;
            if (r.seat[i] != null) here++;
            if (!r.done[i]) left++;
        }
        if (left == 0 || r.mode == Mode.RACE && here < 2) over(r, -1);
    }

    private void over(Room r, int first) {
        r.playing = false;
        changed = true;
        Pack p = new Pack(S_OVER).u8(first < 0 ? 255 : first);
        for (int i = 0; i < SEATS; i++) p.i32(r.in[i] ? r.metres[i] : -1);
        byte[] b = p.done();
        for (int i = 0; i < SEATS; i++) if (r.in[i] && r.seat[i] != null) wire.send(r.seat[i].id, b);
        Arrays.fill(r.in, false);
        tell(r);
    }

    private void invite(Member m) {
        if (m.room == null || tick - m.invited < INVITE_EVERY) return;
        m.invited = tick;
        wire.invite(m.id, m.room.mode.ordinal());
        wire.send(m.id, new Pack(S_CALLED).done());
    }

    /** Раз в 50 мс. */
    public void tick() {
        tick++;
        for (Member m : members.values()) m.budget = Math.min(90, m.budget + 2);
        for (Room r : rooms) {
            if (!r.playing) continue;
            r.age++;
            boolean some = false;
            for (int i = 0; i < SEATS; i++) {
                if (!r.in[i]) continue;
                if (!r.done[i] && ++r.quiet[i] > SILENCE + 60) r.done[i] = true;       // отошёл от компьютера — не ждать
                some |= r.done[i];
            }
            if (some && r.mode == Mode.MINUTE && ++r.first > WAIT || r.mode == Mode.MINUTE && r.age > LONGEST) over(r, -1);
            else check(r);
        }
        if (changed && tick % 10 == 0) {
            changed = false;
            byte[] l = list();
            for (Member m : members.values()) if (m.watching && m.room == null) wire.send(m.id, l);
        }
    }

    private byte[] list() {
        Pack p = new Pack(S_LIST).u8(Math.min(255, rooms.size()));
        for (Room r : rooms) p.i32(r.id).text(r.host.name).u8(r.mode.ordinal()).u8(r.people()).u8(r.playing ? 1 : 0);
        return p.done();
    }

    private void tell(Room r) {
        for (int i = 0; i < SEATS; i++) {
            if (r.seat[i] == null) continue;
            Pack p = new Pack(S_ROOM).i32(r.id).u8(i).u8(r.host.seat).u8(r.mode.ordinal()).u8(r.playing ? 1 : 0);
            for (Member q : r.seat) p.text(q == null ? "" : q.name).u8(q == null ? 0 : 1);
            wire.send(r.seat[i].id, p.done());
        }
    }

    // ------------------------------------------------------------------ для проверок
    int size() {
        return rooms.size();
    }

    boolean playing(int id) {
        for (Room r : rooms) if (r.id == id) return r.playing;
        return false;
    }
}
