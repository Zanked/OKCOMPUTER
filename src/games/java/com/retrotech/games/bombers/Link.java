package com.retrotech.games.bombers;

import static com.retrotech.games.bombers.Rooms.*;

import com.retrotech.games.bombers.Arena.Cat;
import com.retrotech.games.bombers.Arena.Mode;
import com.retrotech.games.bombers.Arena.Stage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Связь с сервером: список комнат, своя комната и матч по сети. Матч считается здесь же из кадров сервера; чтобы котик
 * слушался сразу, собственное движение рисуется с опережением — по уже нажатому, но ещё не вернувшемуся с сервера.
 */
final class Link extends Session {
    record Entry(int id, String host, Mode mode, Stage stage, int people, int free, boolean playing) {}

    /** Комната, в которой мы сидим. */
    static final class Room {
        int id, seat, host, level, wins;
        Mode mode;
        Stage stage;
        boolean playing;
        final int[] kinds = new int[Arena.SEATS], looks = new int[Arena.SEATS];
        final String[] names = new String[Arena.SEATS];

        boolean hosting() {
            return seat == host;
        }
    }

    private static final class Frame {
        int no, ack;
        long hash;
        boolean check;
        final byte[] keys = new byte[Arena.SEATS];
        int[] swaps;
    }

    private final Consumer<byte[]> out;
    private final Supplier<byte[]> in;
    private final Arena.Events ev;
    List<Entry> list = List.of();
    Room room;
    /** Почему оказались не в комнате (одно из значений Rooms); 0 — ничего не случилось. */
    int gone;
    /** Сервер подтвердил, что всех позвали; новый матч начался. */
    boolean called, started;
    boolean heard;
    /** Попросились выйти: пока сервер не ответил, вести о комнате уже не наши. */
    private boolean leaving;
    private final ArrayDeque<Frame> queue = new ArrayDeque<>();
    private Frame now;
    private int left, frames, seq, want = 4, calm;
    private float send, silent;
    /** Свой котик с опережением: где показан и насколько ещё сглаживается поправка. */
    private float ax, ay, ex, ey;
    private boolean shown, asked;
    /** Ещё не вернувшиеся нажатия: номер и направление. */
    private final ArrayDeque<int[]> mineSent = new ArrayDeque<>();
    /** Перемотка: кадры матча с начала. */
    private Pack tape;
    private int tapeLeft, tapeAll;
    private final byte[] dirs = new byte[72];
    private final Cat ahead = new Cat(), after = new Cat();
    int desyncs;

    Link(Consumer<byte[]> out, Supplier<byte[]> in, Arena.Events ev) {
        this.out = out;
        this.in = in;
        this.ev = ev;
    }

    // ------------------------------------------------------------------ просьбы серверу
    void watch(int look) {
        gone = 0;
        out.accept(new Pack(C_LIST).u8(look).done());
    }

    void quiet() {
        out.accept(new Pack(C_QUIET).done());
    }

    void create(Mode mode, Stage stage, int level, int wins, int look) {
        gone = 0;
        out.accept(new Pack(C_CREATE).u8(mode.ordinal()).u8(stage.ordinal()).u8(level).u8(wins).u8(look).done());
    }

    void join(int id, int look) {
        gone = 0;
        out.accept(new Pack(C_JOIN).i32(id).u8(look).done());
    }

    void leave() {
        out.accept(new Pack(C_LEAVE).done());
        leaving = true;
        room = null;
        match = null;
    }

    void setup(Mode mode, Stage stage, int level, int wins) {
        out.accept(new Pack(C_SETUP).u8(mode.ordinal()).u8(stage.ordinal()).u8(level).u8(wins).done());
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
        out.accept(new Pack(C_LOOK).u8(v).done());
    }

    // ------------------------------------------------------------------ что пришло
    /** Разобрать пришедшее; вызывать каждый кадр, даже когда матча нет. */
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
                for (int n = p.u8(); n > 0; n--) l.add(new Entry(p.i32(), p.text(), mode(p), stage(p), p.u8(), p.u8(), p.u8() == 1));
                list = l;
            }
            case S_ROOM -> {
                Room r = new Room();
                r.id = p.i32();
                r.seat = p.u8();
                r.host = p.u8();
                r.mode = mode(p);
                r.stage = stage(p);
                r.level = p.u8();
                r.wins = p.u8();
                r.playing = p.u8() == 1;
                for (int i = 0; i < Arena.SEATS; i++) {
                    r.kinds[i] = p.u8();
                    r.looks[i] = p.u8();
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
                swaps(p, f);
                if (match == null || f.no != frames) return;     // кадр от прошлого матча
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
        return Mode.values()[p.u8() % Mode.values().length];
    }

    private static Stage stage(Pack p) {
        return Stage.values()[p.u8() % Stage.values().length];
    }

    private static void swaps(Pack p, Frame f) {
        int n = p.u8();
        System.arraycopy(p.raw(Arena.SEATS), 0, f.keys, 0, Arena.SEATS);
        f.swaps = n == 0 ? null : new int[n];
        for (int i = 0; i < n; i++) f.swaps[i] = p.u8();
    }

    private void begin(Pack p) {
        seat = p.u8() % Arena.SEATS;
        Match.Setup s = new Match.Setup(mode(p), stage(p), p.raw(Arena.SEATS), p.u8(), p.u8(), p.i64());
        frames = p.i32();
        int size = p.i32();
        byte[] z = p.raw(p.i32());
        match = new Match(s, Silent.ALL);
        tape = new Pack(size > 0 && size < 1 << 21 ? Pack.expand(z, size) : new byte[0]);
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

    // ------------------------------------------------------------------ матч
    /** Догоняем идущий матч: 0..1, 1 — догнали. */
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
        if (match == null || tapeLeft <= 0 && match.phase == Match.Phase.OVER) return;
        silent += dt;
        if (tapeLeft > 0) {
            rewind();
            return;
        }
        send += dt;
        while (send >= 0.05F) {
            send -= 0.05F;
            int k = heading(seat);
            out.accept(new Pack(C_INPUT).i32(++seq).u8(k | buttons[seat]).done());
            buttons[seat] = 0;
            mineSent.add(new int[] {seq, k});
            if (mineSent.size() > 20) mineSent.poll();
        }
        int back = queue.size() * STEPS + left;
        float rate = back > want + 30 ? 3 : back > want + 4 ? 1.12F : back < want - 1 ? 0.92F : 1;
        part += dt * Arena.HZ * rate;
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
            swaps(tape, f);
            apply(f);
            for (int i = 0; i < STEPS; i++) match.step(f.keys, i == 0);
            tapeLeft--;
        }
        if (tapeLeft == 0) match.listen(ev);
    }

    private void apply(Frame f) {
        if (f.swaps != null) for (int s : f.swaps) match.swap(s >> 4 & 3, s & 15);
    }

    private boolean pull() {
        Frame f = queue.poll();
        if (f == null) return false;
        if (f.check && f.hash != match.hash() && !asked) {       // разошлись с сервером: попросить матч заново
            desyncs++;
            asked = true;
            out.accept(new Pack(C_RESYNC).done());
        }
        apply(f);
        now = f;
        left = STEPS;
        return true;
    }

    /** Свой котик: к тому, что уже посчитано, добавить кадры из очереди и нажатия, которые ещё в пути. */
    private void foresee(float dt) {
        Cat c = match.arena.cats[seat];
        boolean can = match.phase == Match.Phase.PLAY && c.here && c.alive && !c.ghost && c.respawn == 0 && c.stun == 0 && match.arena.bots[seat] == null;
        if (!can) {
            shown = false;
            return;
        }
        int n = 0;
        for (int i = 0; i < left && n < 70; i++) dirs[n++] = (byte) (now.keys[seat] & 7);
        for (Frame f : queue) for (int i = 0; i < STEPS && n < 70; i++) dirs[n++] = (byte) (f.keys[seat] & 7);
        for (int[] m : mineSent) for (int i = 0; i < STEPS && n < 70; i++) dirs[n++] = (byte) m[1];
        float more = send * Arena.HZ;
        for (int i = 0; i < (int) more && n < 70; i++) dirs[n++] = (byte) dir[seat];
        more -= (int) more;
        match.arena.foresee(c, ahead, dirs, n);
        dirs[0] = (byte) dir[seat];
        match.arena.foresee(ahead, after, dirs, 1);
        float x = ahead.x + (after.x - ahead.x) * more, y = ahead.y + (after.y - ahead.y) * more;
        if (shown) {                                             // поправку сервера размазать на доли секунды
            float jx = ax - x, jy = ay - y, free = c.speed() * Arena.HZ * dt * 1.7F + 0.02F, d = Math.abs(jx) + Math.abs(jy);
            if (d > 1.6F) ex = ey = 0;
            else if (d > free) {
                ex += jx * (1 - free / d);
                ey += jy * (1 - free / d);
            }
        } else ex = ey = 0;
        shown = true;
        ax = x;
        ay = y;
        float k = (float) Math.exp(-dt * 11);
        ex *= k;
        ey *= k;
    }

    private boolean own(Cat c) {
        return shown && c.seat == seat;
    }

    @Override
    float x(Cat c) {
        return own(c) ? ax + ex : super.x(c);
    }

    @Override
    float y(Cat c) {
        return own(c) ? ay + ey : super.y(c);
    }

    @Override
    int facing(Cat c) {
        return own(c) ? ahead.dir : c.dir;
    }

    @Override
    boolean moving(Cat c) {
        return own(c) ? after.moving : c.moving;
    }
}
