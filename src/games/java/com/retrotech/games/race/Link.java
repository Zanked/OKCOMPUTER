package com.retrotech.games.race;

import static com.retrotech.games.race.Rooms.*;

import com.retrotech.games.net.Pack;
import com.retrotech.games.race.Race.Mode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Связь с сервером: список комнат, своя комната и гонка по сети. Гонка считается здесь же из кадров сервера; чтобы карт
 * слушался сразу, все карты рисуются с опережением. Свой — по уже нажатому, но ещё не вернувшемуся с сервера. Чужие едут
 * туда же вдоль дороги со своей скоростью: угадывать их руль нельзя, он дёргается каждый миг, и карты тряслись бы. Время
 * на картинке идёт ровно, как бы неровно ни приходили кадры; поправки размазываются на доли секунды.
 */
final class Link extends Session {
    record Entry(int id, String host, Mode mode, int map, int people, int free, boolean playing) {}

    /** Комната, в которой мы сидим. */
    static final class Room {
        int id, seat, host, map, level, laps;
        Mode mode;
        boolean playing;
        final int[] kinds = new int[SEATS], looks = new int[SEATS];
        final String[] names = new String[SEATS];

        boolean hosting() {
            return seat == host;
        }
    }

    private static final class Frame {
        int no, ack;
        long hash;
        boolean check;
        final byte[] keys = new byte[SEATS];
        int[] swaps;
    }

    private static final int FAR = 45;
    private final Consumer<byte[]> out;
    private final Supplier<byte[]> in;
    private final Race.Events ev;
    List<Entry> list = List.of();
    Room room;
    /** Почему оказались не в комнате (одно из значений Rooms); 0 — ничего не случилось. */
    int gone;
    /** Сервер подтвердил, что всех позвали; новая игра началась. */
    boolean called, started;
    boolean heard;
    /** Попросились выйти: пока сервер не ответил, вести о комнате уже не наши. */
    private boolean leaving;
    private final ArrayDeque<Frame> queue = new ArrayDeque<>();
    private Frame now;
    private int left, frames, seq, want = 4, calm;
    private float send, silent;
    /** Ещё не вернувшиеся нажатия: номер и что было нажато. */
    private final ArrayDeque<int[]> mineSent = new ArrayDeque<>();
    /** Перемотка: кадры игры с начала. */
    private Pack tape;
    private int tapeLeft, tapeAll;
    /** Картинка с опережением: свой карт на шаг ahead и на следующий, остальные — сразу на месте; сдвиги-поправки. */
    private final Kart[] ahead = new Kart[SEATS], after = new Kart[SEATS];
    private final float[] ex = new float[SEATS], ey = new float[SEATS], ez = new float[SEATS], eh = new float[SEATS], lx = new float[SEATS], ly = new float[SEATS], lz = new float[SEATS], lh = new float[SEATS];
    private final byte[] keys = new byte[FAR + 4];
    private float more;
    /** Шаг, который сейчас на картинке: идёт по часам игрока и лишь понемногу подтягивается к серверу. */
    private double seen;
    /** Сглаженная скорость чужих вдоль дороги; линия, по которой ехали; поправка высоты. */
    private final float[] pace = new float[SEATS], rise = new float[SEATS];
    private final int[] road = new int[SEATS];
    private final Pose at = new Pose();
    private boolean shown, asked;
    private Race last;
    int desyncs;

    Link(Consumer<byte[]> out, Supplier<byte[]> in, Race.Events ev) {
        this.out = out;
        this.in = in;
        this.ev = ev;
        for (int i = 0; i < SEATS; i++) {
            ahead[i] = new Kart(i);
            after[i] = new Kart(i);
        }
    }

    // ------------------------------------------------------------------ просьбы серверу
    void watch(int look) {
        gone = 0;
        out.accept(new Pack(C_LIST).i32(look).done());
    }

    void quiet() {
        out.accept(new Pack(C_QUIET).done());
    }

    void create(Mode mode, int map, int level, int laps, int look) {
        gone = 0;
        out.accept(new Pack(C_CREATE).u8(mode.ordinal()).u8(map).u8(level).u8(laps).i32(look).done());
    }

    void join(int id, int look) {
        gone = 0;
        out.accept(new Pack(C_JOIN).i32(id).i32(look).done());
    }

    void leave() {
        out.accept(new Pack(C_LEAVE).done());
        leaving = true;
        room = null;
        match = null;
    }

    void setup(Mode mode, int map, int level, int laps) {
        out.accept(new Pack(C_SETUP).u8(mode.ordinal()).u8(map).u8(level).u8(laps).done());
    }

    void seat(int s, int kind) {
        out.accept(new Pack(C_SEAT).u8(s).u8(kind).done());
    }

    void move(int s) {
        out.accept(new Pack(C_MOVE).u8(s).done());
    }

    void start() {
        out.accept(new Pack(C_START).done());
    }

    void invite() {
        out.accept(new Pack(C_INVITE).done());
    }

    void look(int v) {
        out.accept(new Pack(C_LOOK).i32(v).done());
    }

    // ------------------------------------------------------------------ что пришло
    /** Разобрать пришедшее; вызывать каждый кадр, даже когда игры нет. */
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
                List<Entry> l = new ArrayList<>();
                for (int n = p.u8(); n > 0; n--) l.add(new Entry(p.i32(), p.text(), mode(p), p.u8() % 6, p.u8(), p.u8(), p.u8() == 1));
                list = l;
            }
            case S_ROOM -> {
                Room r = new Room();
                r.id = p.i32();
                r.seat = p.u8() % SEATS;
                r.host = p.u8() % SEATS;
                r.mode = mode(p);
                r.map = p.u8() % 6;
                r.level = p.u8() % 3;
                r.laps = p.u8();
                r.playing = p.u8() == 1;
                for (int i = 0; i < SEATS; i++) {
                    r.kinds[i] = p.u8();
                    r.looks[i] = Look.safe(p.i32());
                    r.names[i] = p.text();
                }
                room = r;
            }
            case S_GONE -> {
                gone = p.u8();
                started = false;                                 // начало и конец в одном кадре: игры уже нет
                leaving = false;
                room = null;
                match = null;
            }
            case S_START -> begin(p);
            case S_FRAME -> {
                Frame f = new Frame();
                f.no = p.i32();
                f.ack = p.i32();
                f.check = p.u8() == 1;
                if (f.check) f.hash = p.i64();
                body(p, f);
                if (match == null || f.no != frames) return;     // кадр от прошлой игры
                frames++;
                silent = 0;
                queue.add(f);
                while (!mineSent.isEmpty() && mineSent.peek()[0] <= f.ack) mineSent.poll();
            }
            case S_CALLED -> called = true;
            default -> {}
        }
    }

    private static Mode mode(Pack p) {
        return Mode.values()[p.u8() % MODES];
    }

    private static void body(Pack p, Frame f) {
        int n = p.u8();
        System.arraycopy(p.raw(SEATS), 0, f.keys, 0, SEATS);
        f.swaps = n == 0 ? null : new int[n];
        for (int i = 0; i < n; i++) f.swaps[i] = p.u8();
    }

    private void begin(Pack p) {
        seat = p.u8() % SEATS;
        Mode mode = mode(p);
        int map = p.u8() % 6;
        byte[] kinds = p.raw(SEATS);
        int level = p.u8(), laps = p.u8();
        long seed = p.i64();
        int[] looks = new int[SEATS];
        for (int i = 0; i < SEATS; i++) looks[i] = Look.safe(p.i32());
        frames = p.i32();
        int size = p.i32();
        byte[] z = p.raw(p.i32());
        match = new Match(new Match.Setup(mode, map, kinds, looks, level, laps, seed), Race.QUIET);
        tape = new Pack(size > 0 && size < 1 << 22 ? Pack.expand(z, size) : new byte[0]);
        tapeLeft = tapeAll = frames;
        queue.clear();
        mineSent.clear();
        now = null;
        left = 0;
        shown = false;
        want = 4;
        part = silent = 0;
        if (tapeLeft == 0) match.listen(ev);
        if (!asked) started = true;
        asked = false;
    }

    // ------------------------------------------------------------------ игра
    /** Догоняем идущую игру: 0..1, 1 — догнали. */
    float loaded() {
        return tapeLeft <= 0 ? 1 : 1 - (float) tapeLeft / tapeAll;
    }

    @Override
    boolean online() {
        return true;
    }

    @Override
    boolean mine(int s) {
        return s == seat;
    }

    /** Сколько секунд от сервера ничего нет. */
    float silent() {
        return silent;
    }

    @Override
    void advance(float dt) {
        if (match == null || tapeLeft <= 0 && match.over()) return;
        silent += dt;
        if (tapeLeft > 0) {
            rewind();
            return;
        }
        send += dt;
        while (send >= 0.05F) {
            send -= 0.05F;
            int k = input(seat);
            out.accept(new Pack(C_INPUT).i32(++seq).u8(k).done());
            mineSent.add(new int[] {seq, k});
            if (mineSent.size() > 20) mineSent.poll();
        }
        int back = queue.size() * STEPS + left;
        float rate = back > want + 30 ? 3 : back > want + 4 ? 1.12F : back < want - 1 ? 0.92F : 1;
        part += dt * Race.HZ * rate;
        while (part >= 1) {
            if (left == 0 && !pull()) {                          // кадр опоздал: подождать и впредь держать запас побольше
                part = 0.999F;
                want = Math.min(18, want + 2);
                calm = 0;
                break;
            }
            match.step(now.keys, left == STEPS);
            left--;
            part--;
            if (++calm > 900 && want > 4) {
                want--;
                calm = 600;
            }
        }
        foresee(dt);
    }

    private void rewind() {
        long t0 = System.nanoTime();
        Frame f = new Frame();
        while (tapeLeft > 0 && System.nanoTime() - t0 < 9_000_000L) {
            body(tape, f);
            apply(f);
            for (int i = 0; i < STEPS; i++) match.step(f.keys, i == 0);
            tapeLeft--;
        }
        if (tapeLeft == 0) match.listen(ev);
    }

    private void apply(Frame f) {
        if (f.swaps != null) for (int s : f.swaps) if ((s >> 4) < SEATS) match.swap(s >> 4, s & 15);
    }

    private boolean pull() {
        Frame f = queue.poll();
        if (f == null) return false;
        if (f.check && f.hash != match.hash() && !asked) {       // разошлись с сервером: попросить игру заново
            desyncs++;
            asked = true;
            out.accept(new Pack(C_RESYNC).done());
        }
        apply(f);
        now = f;
        left = STEPS;
        return true;
    }

    /** Показать всё с опережением: свой карт прокатить по нажатиям, которые ещё в пути, остальных — вдоль дороги. */
    private void foresee(float dt) {
        Race r = match.race;
        if (match.phase != Match.Phase.RACE || r.tick < 1 || r.over) {
            shown = false;
            return;
        }
        if (last != r) {
            last = r;
            shown = false;
        }
        int n = 0;
        for (int i = 0; i < left && n < FAR; i++) keys[n++] = now.keys[seat];
        for (Frame f : queue) for (int i = 0; i < STEPS && n < FAR; i++) keys[n++] = f.keys[seat];
        for (int[] m : mineSent) for (int i = 0; i < STEPS && n < FAR; i++) keys[n++] = (byte) m[1];
        double real = r.tick + Math.min(FAR, n + send * Race.HZ), before = seen;
        if (!shown || Math.abs(real - seen - dt * Race.HZ) > 24) seen = before = real;
        else {
            float pull = 0.15F * dt * Race.HZ;
            seen += dt * Race.HZ;
            seen += Math.max(-pull, Math.min(pull, (real - seen) * (1 - Math.exp(-dt * 2.5))));
        }
        float go = (float) Math.max(0, Math.min(FAR, seen - r.tick)), step = (float) (seen - before);
        int lead = (int) go;
        more = go - lead;
        while (n <= lead) keys[n++] = (byte) held(seat);
        float k = (float) Math.exp(-dt * 9);
        for (int s = 0; s < SEATS; s++) {
            Kart c = r.karts[s], b = after[s];
            if (c.out) {
                b.copy(c);
                continue;
            }
            boolean me = s == seat && r.bots[s] == null && !c.done;
            float vx, vy, vz, vh;                                // куда карт едет за один шаг
            boolean trust = true;
            if (me) {
                Kart a = ahead[s];
                a.copy(c);
                for (int i = 0; i < lead; i++) r.drive(a, keys[i] & Race.HELD, false);
                b.copy(a);
                b.remember();
                r.drive(b, keys[lead] & Race.HELD, false);
                blend(b, more, at);
                vx = b.x - b.x0;
                vy = b.y - b.y0;
                vz = b.z - b.z0;
                vh = Trig.turn(b.h0, b.h);
                road[s] = -1;
            } else {
                trust = along(r.course, c, b, s, (float) (seen - r.tick + 1 - part) / Race.HZ, dt);
                vx = vy = vz = vh = 0;
            }
            if (!shown) ex[s] = ey[s] = ez[s] = eh[s] = 0;
            else if (me || !trust) {                             // насколько картинка прыгнула бы — столько и размазать
                float jx = lx[s] + vx * step - at.x, jy = ly[s] + vy * step - at.y, jz = lz[s] + vz * step - at.z, jh = Trig.turn(at.h, lh[s] + vh * step);
                if (Math.abs(jx) + Math.abs(jy) + Math.abs(jz) > (me ? 6 : 14)) ex[s] = ey[s] = ez[s] = eh[s] = 0;
                else {
                    ex[s] += jx;
                    ey[s] += jy;
                    ez[s] += jz;
                    if (Math.abs(jh) < 1.6F) eh[s] += jh;
                }
            }
            lx[s] = at.x;
            ly[s] = at.y;
            lz[s] = at.z;
            lh[s] = at.h;
            ex[s] *= k;
            ey[s] *= k;
            ez[s] *= k;
            eh[s] *= k;
        }
        shown = true;
    }

    /**
     * Чужой карт на time секунд впереди того, что известно: сдвинуть его вдоль дороги, не трогая отступ и руль. Место — в at,
     * остальное — в b. false — он сменил дорогу или упал: место могло прыгнуть.
     */
    private boolean along(Course course, Kart c, Kart b, int s, float time, float dt) {
        blend(c, part, at);
        b.copy(c);
        Course.Way w = course.ways[c.way];
        float t = w.find(at.x, at.z, c.t, 3), lat = w.lat(at.x, at.z, t), yaw = w.yaw(t);
        boolean free = c.hurt == Kart.FALL;                      // пузырь несёт его сам, не по дороге
        float v = free ? 0 : Math.max(0, c.v * Trig.cos(Trig.turn(yaw, c.m)));
        int id = free ? -2 : c.way;
        boolean same = shown && road[s] == id;
        pace[s] = same ? pace[s] + (v - pace[s]) * (1 - (float) Math.exp(-dt * 6)) : v;
        road[s] = id;
        float d = pace[s] * Math.max(0, time);
        if (d < 0.01F) {
            rise[s] = 0;
        } else {
            float t1 = t + d / w.ds, y0 = w.mix(w.y, t) + w.mix(w.bank, t) * lat, up = c.air ? 0 : lift(course, c.way, t * w.ds, t1 * w.ds, lat) - course.ramp(c.way, t * w.ds, lat);
            float x0 = w.px(t, lat), z0 = w.pz(t, lat);
            if (!w.closed && t1 > w.n - 1.001F && c.way != 0) {  // срезка кончается раньше: дальше по главной дороге
                float end = w.n - 1.001F, rest = (t1 - end) * w.ds, px = w.px(end, lat), pz = w.pz(end, lat);
                Course.Way m = course.main;
                float q = m.find(px, pz, m.wrap(w.b / m.ds), 10);
                lat = m.lat(px, pz, q);
                t1 = m.wrap(q + rest / m.ds);
                w = m;
                b.way = 0;
            } else t1 = w.wrap(t1);
            float want = w.mix(w.y, t1) + w.mix(w.bank, t1) * lat - y0 + up;
            rise[s] = same ? rise[s] + (want - rise[s]) * (1 - (float) Math.exp(-dt * 22)) : want;
            at.x += w.px(t1, lat) - x0;
            at.z += w.pz(t1, lat) - z0;
            at.y += rise[s];
            float turn = Trig.turn(yaw, w.yaw(t1));
            at.h += turn;
            b.m += turn;
            b.t = t1;
            b.lat = lat;
        }
        b.x = at.x + ex[s];
        b.y = at.y + ey[s];
        b.z = at.z + ez[s];
        b.h = at.h + eh[s];
        b.remember();
        return same;
    }

    /** Высота трамплина в конце пути: пролетел его край — остаётся на высоте края, пока не станет известно, как летит. */
    private static float lift(Course c, int way, float s0, float s1, float lat) {
        for (Course.Ramp r : c.ramps) if (r.way() == way && s0 < r.s() + r.len() && s1 >= r.s() + r.len() && Math.abs(lat - r.lat()) < r.w() / 2 + 0.15F) return r.h();
        return c.ramp(way, s1, lat);
    }

    @Override
    Kart kart(int s) {
        return shown ? after[s] : super.kart(s);
    }

    @Override
    void pose(int s, Pose o) {
        if (!shown || match.race.karts[s].out) {
            super.pose(s, o);
            return;
        }
        o.x = lx[s] + ex[s];
        o.y = ly[s] + ey[s];
        o.z = lz[s] + ez[s];
        o.h = lh[s] + eh[s];
    }

    /** Шаг, который сейчас на картинке: на него же смотрят лапы, поезда и ворота. */
    @Override
    float now() {
        return shown ? (float) seen : super.now();
    }
}
