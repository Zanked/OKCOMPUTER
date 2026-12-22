package com.retrotech.games.race;

import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.race.Race.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.race.Course.Hazard;
import com.retrotech.games.race.Course.Spot;
import com.retrotech.games.race.Course.Way;
import com.retrotech.games.race.Session.Pose;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Сцена гонки: трасса, карты с котиками, препятствия, предметы, дым, искры и пламя; ещё гараж и пьедестал. */
final class View {
    static final int[] PAINT = {0xFFFF5068, 0xFF4AACFF, 0xFFFF8AC4, 0xFF9866F8, 0xFF4AD07E, 0xFFFFC23A, 0xFFF6F8FF, 0xFF5A5478, 0xFF5CE8CC, 0xFFFF9A48, 0xFFB8E04A, 0xFFFF7AF0};
    /** Искры заноса по ступеням. */
    static final int[] SPARKS = {0xFFFFF6D8, 0xFF6FE0FF, 0xFFFFB03A, 0xFFE88AFF};
    private static final float PIPE_X = 0.345F, PIPE_Y = 0.505F, PIPE_Z = 0.94F, SEA = -0.55F, LAVA = -4.3F;

    /** Что видно на карте и вокруг него; правила об этом не знают. */
    private static final class Body {
        float wheel, steer, pitch, roll, slide, squash = 1, bounce, twist, blink, glad, sad, flame, carton, vac, tail, smoke, spark, loops, flip, dust;
        int flameKind = 1;
        /** После беды карт мигает, пока его нельзя задеть. */
        boolean trail, dazed;
        float lx, lz, rx, rz, ty;
    }

    private static final class Puff {
        float x, y, z, vx, vy, vz, t, life, size;
        int color;
    }

    /** Кольцо «мяу», вспышка взрыва. */
    private static final class Ring {
        float x, y, z, t;
        int seat;
    }

    private final Model md;
    private final Host host;
    private final int[] kp, kt, wheel, body, armL, armR, tail, ears, hears, hat, scarf, boxq, flame, spray;
    private final int[][] head;
    private final int rudder, helmP, helmT, fish, yarn, mouse, milk, vac, carton, wave, dot, beam, target, dizzy, puff, shadow, spot, bubble, loops, lamp, swirl, pointer, light, cup, bomb, bombHot, stage, podium, curtain, garage, turntable;
    private final int[] fuse;
    private final Parts far, main, clear;
    private final Parts spirits;
    private final Body[] cars = new Body[SEATS];
    private final Pose pose = new Pose();
    private final Mat base = new Mat();
    private final List<Puff> puffs = new ArrayList<>();
    private final List<Ring> rings = new ArrayList<>();
    final Fx fx = new Fx();
    /** Следы шин: по четырёхугольнику на шаг, старые исчезают первыми. */
    private static final int TRAILS = 260;
    private final float[][] trail = new float[TRAILS][12];
    private final float[] trailT = new float[TRAILS];
    private int trails;
    private float time, flash;
    private Scenery world;
    private final Scenery[] kept = new Scenery[2];
    private CompletableFuture<Scenery> loading;
    private int wanted = -1;
    /** Каким светом залито всё сейчас. */
    private float lr = 1, lg = 1, lb = 1, la = 1;
    /** Скрыть своего призрака и чужие карты в заезде на время. */
    Ghost ghost;

    View(Model md, Host host) {
        this.md = md;
        this.host = host;
        kp = row("k", Kart.BODIES.length, "_p");
        kt = row("k", Kart.BODIES.length, "_t");
        wheel = row("w", Look.WHEELS, "");
        body = row("c", Look.COATS, "_body");
        armL = row("c", Look.COATS, "_arm_l");
        armR = row("c", Look.COATS, "_arm_r");
        tail = row("c", Look.COATS, "_tail");
        ears = row("c", Look.COATS, "_ears");
        hears = row("c", Look.COATS, "_hears");
        head = new int[4][];
        for (int i = 0; i < 4; i++) head[i] = row("c", Look.COATS, "_head" + i);
        hat = new int[Look.HATS];
        for (int i = 2; i < hat.length; i++) hat[i] = md.id("hat" + i);
        scarf = row("scarf", 2, "");
        boxq = row("boxq", 4, "");
        flame = row("flame", 3, "");
        spray = row("spray", 3, "");
        fuse = row("fuse", 2, "");
        rudder = md.id("rudder");
        helmP = md.id("helm_p");
        helmT = md.id("helm_t");
        fish = md.id("fish");
        yarn = md.id("yarn");
        mouse = md.id("mouse");
        milk = md.id("milk");
        vac = md.id("vac");
        carton = md.id("carton");
        wave = md.id("wave");
        dot = md.id("dot");
        target = md.id("target");
        beam = md.id("beam");
        dizzy = md.id("dizzy");
        puff = md.id("puff");
        shadow = md.id("shadow");
        spot = md.id("spot");
        bubble = md.id("bubble");
        loops = md.id("loops");
        lamp = md.id("lamp");
        swirl = md.id("swirl");
        pointer = md.id("pointer");
        light = md.id("light");
        cup = md.id("cup");
        bomb = md.id("bomb");
        bombHot = md.id("bomb_hot");
        stage = md.id("stage");
        podium = md.id("podium");
        curtain = md.id("curtain");
        garage = md.id("garage");
        turntable = md.id("turntable");
        far = new Parts(md, 160);
        main = new Parts(md, 640);
        clear = new Parts(md, 160);
        spirits = new Parts(md, 160);
        for (int i = 0; i < SEATS; i++) cars[i] = new Body();
    }

    private int[] row(String a, int n, String b) {
        int[] o = new int[n];
        for (int i = 0; i < n; i++) o[i] = md.id(a + i + b);
        return o;
    }

    // ------------------------------------------------------------------ местность
    private final int[] stamp = new int[2];
    private int clock;

    private Scenery find(int course) {
        for (int i = 0; i < kept.length; i++) if (kept[i] != null && kept[i].course == course) {
            stamp[i] = ++clock;
            return kept[i];
        }
        return null;
    }

    /** Эта трасса скоро понадобится: если её нет в памяти, она читается в стороне от кадра. */
    void want(int course) {
        wanted = course;
        load();
    }

    private void load() {
        if (loading != null && loading.isDone()) {
            Scenery s = loading.getNow(null);
            loading = null;
            int i = kept[0] == null ? 0 : kept[1] == null ? 1 : kept[0] == world ? 1 : kept[1] == world ? 0 : stamp[0] < stamp[1] ? 0 : 1;
            kept[i] = s;
            stamp[i] = ++clock;
        }
        if (loading != null || wanted < 0 || !host.real()) return;
        int c = wanted;
        for (Scenery s : kept) if (s != null && s.course == c) return;
        host.prepare("race/" + Course.IDS[c]);
        loading = CompletableFuture.supplyAsync(() -> Scenery.load(host, c));
    }

    /** Прочитана ли трасса; если да — теперь показываем её. */
    boolean ready(int course) {
        Scenery s = find(course);
        if (s == null) {
            want(course);
            s = find(course);
        } else load();
        if (s == null || !host.prepared(s.sheet)) return false;
        world = s;
        return true;
    }

    Scenery world() {
        return world;
    }

    void reset() {
        fx.clear();
        puffs.clear();
        rings.clear();
        java.util.Arrays.fill(trailT, 0);
        for (int i = 0; i < SEATS; i++) cars[i] = new Body();
        flash = 0;
    }

    // ------------------------------------------------------------------ события
    private static float r(java.util.Random q, float a) {
        return (q.nextFloat() * 2 - 1) * a;
    }

    private void smoke(float x, float y, float z, float vx, float vy, float vz, float size, float life, int color) {
        if (puffs.size() >= 56) puffs.remove(0);
        Puff p = new Puff();
        p.x = x;
        p.y = y;
        p.z = z;
        p.vx = vx;
        p.vy = vy;
        p.vz = vz;
        p.size = size;
        p.life = life;
        p.color = color;
        puffs.add(p);
    }

    /** Точка на карте: вбок, вверх, назад. */
    private void on(Kart k, float side, float up, float back) {
        float s = sin(k.h), c = cos(k.h);
        px = k.x + c * side + s * back;
        py = k.y + up;
        pz = k.z - s * side + c * back;
    }

    private float px, py, pz;

    void hop(Kart k) {
        cars[k.seat].bounce = 0.5F;
    }

    void land(Kart k, float force) {
        Body b = cars[k.seat];
        b.bounce = -Math.min(1.4F, force * 0.10F);
        if (force < 5) return;
        for (int i = 0; i < 6; i++) {
            float a = i * 1.047F;
            smoke(k.x + cos(a) * 0.6F, k.y + 0.15F, k.z + sin(a) * 0.6F, cos(a) * 2.2F, 0.7F, sin(a) * 2.2F, 0.42F, 0.5F, dust(k));
        }
    }

    void trick(Kart k) {
        cars[k.seat].twist = 1;
        cars[k.seat].glad = 1;
        fx.burst(Fx.STAR, 7, k.x, k.y + 0.7F, k.z, 0.5F, 2.6F, 1.8F, 0.6F, 2, 0xFFFFE27A, 0xFFFFFFFF, 0xFFFF9CE0);
    }

    void spark(Kart k, int level) {
        for (int s = -1; s <= 1; s += 2) {
            on(k, s * 0.55F, 0.15F, 0.62F);
            fx.burst(Fx.PLUS, 5, px, py, pz, 0.1F, 2.4F, 2, 0.4F, 7, SPARKS[level], 0xFFFFFFFF);
        }
    }

    void boost(Kart k, int why) {
        Body b = cars[k.seat];
        b.flameKind = why == 1 ? 0 : why == 3 || why == 0 ? 2 : 1;
        b.flame = 1.6F;
        b.glad = Math.max(b.glad, 0.8F);
        b.bounce = 0.35F;
        on(k, 0, 0.3F, 1);
        for (int i = 0; i < 4; i++) smoke(px, py, pz, r(fx.rnd, 1.4F), 0.8F, r(fx.rnd, 1.4F), 0.4F, 0.45F, 0xFFF4F0FF);
    }

    void bump(Kart a, Kart b, float force) {
        float x = (a.x + b.x) / 2, y = (a.y + b.y) / 2 + 0.4F, z = (a.z + b.z) / 2;
        fx.burst(Fx.SPARK, 3 + (int) Math.min(5, force), x, y, z, 0.15F, 2.6F, 1.6F, 0.35F, 6, 0xFFFFF0B0, 0xFFFFFFFF);
        cars[a.seat].bounce = cars[b.seat].bounce = 0.25F;
    }

    void wall(Kart k, float force) {
        Way w = Course.get(world == null ? 0 : world.course).ways[k.way];
        float s = k.lat > 0 ? 0.6F : -0.6F, x = k.x + w.mix(w.rx, k.t) * s, z = k.z + w.mix(w.rz, k.t) * s;
        fx.burst(Fx.PLUS, force > 5 ? 9 : 2, x, k.y + 0.3F, z, 0.1F, force > 5 ? 3.2F : 1.8F, 1.6F, 0.4F, 8, 0xFFFFD23F, 0xFFFFF6D8, 0xFFFF9A3C);
        if (force > 5) cars[k.seat].bounce = 0.6F;
    }

    void hurt(Kart k, int type, boolean blocked) {
        Body b = cars[k.seat];
        if (blocked) {
            for (int i = 0; i < 12; i++) fx.add(Fx.CONFETTI, k.x + r(fx.rnd, 0.8F), k.y + 0.5F + r(fx.rnd, 0.4F), k.z + r(fx.rnd, 0.8F), r(fx.rnd, 4), 3 + r(fx.rnd, 1.5F), r(fx.rnd, 4), 0.9F, i % 2 == 0 ? 0xFFD9A568 : 0xFFB98652, 9);
            return;
        }
        b.sad = 1.6F;
        b.glad = 0;
        b.dazed = true;
        if (type == Kart.FALL) return;
        for (int i = 0; i < 7; i++) {
            float a = i * 0.9F;
            smoke(k.x, k.y + 0.4F, k.z, cos(a) * 2.4F, 1.2F, sin(a) * 2.4F, 0.5F, 0.55F, 0xFFFFFFFF);
        }
        fx.burst(Fx.STAR, 6, k.x, k.y + 0.9F, k.z, 0.4F, 2.4F, 2.2F, 0.7F, 5, 0xFFFFE27A, 0xFFFFFFFF);
    }

    /** Клубок попал: карт опутан нитками. */
    void tangled(Kart k) {
        cars[k.seat].loops = 1.3F;
    }

    void box(Course c, int i) {
        Spot b = c.boxes[i];
        Way w = c.ways[b.way()];
        float t = b.s() / w.ds;
        fx.burst(Fx.CONFETTI, 12, w.px(t, b.lat()), w.mix(w.y, t) + 0.9F, w.pz(t, b.lat()), 0.3F, 3.4F, 2.4F, 0.7F, 7, 0xFFFF6F91, 0xFFFFD23F, 0xFF7CE08C, 0xFF6FB6F2);
    }

    void took(Kart k) {
        fx.burst(Fx.PLUS, 5, k.x, k.y + 0.7F, k.z, 0.3F, 1.6F, 1.8F, 0.4F, 4, 0xFFFFE27A, 0xFFFFFFFF);
    }

    void lost(Kart k, int n) {
        for (int i = 0; i < n; i++) fx.add(Fx.PLUS, k.x, k.y + 0.8F, k.z, r(fx.rnd, 3.4F), 4, r(fx.rnd, 3.4F), 0.7F, 0xFFFFD23F, 11);
    }

    void meow(Kart k) {
        Ring q = new Ring();
        q.x = k.x;
        q.y = k.y;
        q.z = k.z;
        q.seat = k.seat;
        rings.add(q);
    }

    void splash(float x, float y, float z) {
        fx.burst(Fx.DOT, 12, x, y + 0.15F, z, 0.3F, 2.8F, 3, 0.6F, 10, 0xFFFFFFFF, 0xFFE4F0FF);
    }

    void boom(Kart k) {
        flash = 1;
        for (int i = 0; i < 16; i++) {
            float a = i * 0.393F, v = 2.5F + 2.4F * fx.rnd.nextFloat();
            smoke(k.x, k.y + 0.6F, k.z, cos(a) * v, 1.5F + 2 * fx.rnd.nextFloat(), sin(a) * v, 0.95F, 0.8F, i % 3 == 0 ? 0xFFFFC23A : i % 3 == 1 ? 0xFFFF8A4A : 0xFFFFF0D8);
        }
        fx.burst(Fx.STAR, 18, k.x, k.y + 0.8F, k.z, 0.5F, 6, 5, 0.9F, 9, 0xFFFFE27A, 0xFFFF6F91, 0xFFFFFFFF);
    }

    void gone(Race.Shot s) {
        int c = s.kind == Item.MOUSE ? 0xFFC9D2E8 : View.PAINT[0];
        fx.burst(Fx.CRUMB, 9, s.x, s.y + 0.4F, s.z, 0.2F, 2.6F, 2.2F, 0.5F, 8, c, 0xFFFFFFFF, 0xFFFF8AC4);
    }

    void back(Kart k) {
        cars[k.seat] = new Body();
    }

    void horn(Kart k) {
        cars[k.seat].bounce = 0.4F;
        fx.add(Fx.NOTE, k.x, k.y + 1.7F, k.z, 0, 1.1F, 0, 0.9F, 0xFFFFE27A, 0);
    }

    void finish(Kart k) {
        cars[k.seat].glad = 9;
    }

    void slam(Course c, Hazard h, boolean hit, float lat) {
        if (!hit) return;
        Way w = c.ways[h.way];
        float t = h.s / w.ds, x = w.px(t, lat), y = w.mix(w.y, t), z = w.pz(t, lat);
        int a = h.kind == 5 ? 0xFFFF9A3C : h.kind == 7 ? 0xFFD8C8E8 : 0xFFFFF6EC;
        for (int i = 0; i < 9; i++) {
            float q = i * 0.7F;
            smoke(x + cos(q) * h.r, y + 0.2F, z + sin(q) * h.r, cos(q) * 3, 0.9F, sin(q) * 3, 0.6F, 0.6F, a);
        }
        if (h.kind != 2) fx.burst(Fx.DOT, 14, x, y + 0.4F, z, 0.4F, 3.2F, 5, 0.8F, 11, 0xFFFFC23A, 0xFFFF7A2E, 0xFFFFF0B0);
    }

    private int dust(Kart k) {
        int s = k.surf(), c = world == null ? 0 : world.course;
        return switch (s) {
            case Course.SAND -> 0xFFF6DDA0;
            case Course.ICE -> 0xFFE4F6FF;
            case Course.WOOD -> 0xFFD8B898;
            default -> c == 2 ? 0xFFF6FAFF : c == 4 ? 0xFFB8A0B8 : c == 1 ? 0xFFFBE8D0 : 0xFFF2F0FA;
        };
    }

    // ------------------------------------------------------------------ ход времени
    /** Гараж и пьедестал: заезда нет, но всё шевелится. */
    void idle(float dt) {
        time += dt;
        fx.update(dt);
    }

    void update(float dt, Session s) {
        time += dt;
        flash = down(flash, dt * 2.4F);
        fx.update(dt);
        for (int i = puffs.size() - 1; i >= 0; i--) {
            Puff p = puffs.get(i);
            p.t += dt;
            if (p.t >= p.life) {
                puffs.remove(i);
                continue;
            }
            float k = (float) Math.exp(-3.2 * dt);
            p.vx *= k;
            p.vz *= k;
            p.vy *= k;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
        }
        for (int i = rings.size() - 1; i >= 0; i--) if ((rings.get(i).t += dt) > 0.7F) rings.remove(i);
        for (int i = 0; i < TRAILS; i++) if (trailT[i] > 0) trailT[i] -= dt;
        if (s == null || s.match == null) return;
        beat += dt * HZ;                                                         // частицы рождаются 60 раз в секунду при любой частоте кадров
        int n = Math.min(4, (int) beat);
        beat -= (int) beat;
        pulse |= n > 0;
        Race r = s.match.race;
        for (int i = 0; i < SEATS; i++) {
            Kart k = s.kart(i);
            if (!k.here || k.out) continue;
            if (k.safe == 0 && k.hurt == 0) cars[i].dazed = false;
            car(cars[i], k, r, dt);
            for (int j = 0; j < n; j++) effects(cars[i], k, r.course, r.course.ways[k.way]);
        }
    }

    private float beat;
    /** Пора ли в этом кадре пускать новые искры. */
    private boolean pulse;

    private void car(Body b, Kart k, Race r, float dt) {
        Course c = r.course;
        Way w = c.ways[k.way];
        b.wheel += k.v * dt;
        if (k.hurt == Kart.SPIN || k.off > 0) b.wheel += 14 * dt;
        b.steer = chase(b.steer, k.steer, 12, dt);
        b.slide = chase(b.slide, k.drift * 0.24F, 7, dt);
        float pitch, roll = 0;
        if (k.air) pitch = Math.max(-0.45F, Math.min(0.45F, k.vy * 0.055F));
        else {
            float st = 0.8F / w.ds, y1 = c.ground(k.way, w.closed ? w.wrap(k.t + st) : k.t + st, k.lat), y0 = c.ground(k.way, w.closed ? w.wrap(k.t - st) : Math.max(0, k.t - st), k.lat);
            if (y1 < -100) y1 = k.y;
            if (y0 < -100) y0 = k.y;
            float a = (float) Math.atan2(y1 - y0, 1.6F), rel = Trig.turn(w.yaw(k.t), k.h);
            pitch = Math.max(-0.5F, Math.min(0.5F, a * cos(rel)));
            roll = (float) Math.atan(w.mix(w.bank, k.t)) * cos(rel) - Math.max(-0.3F, Math.min(0.3F, a * sin(rel)));
        }
        roll += -k.steer * Math.min(1, k.v / 14) * (k.drift != 0 ? 0.10F : 0.05F);
        b.pitch = chase(b.pitch, pitch, k.air ? 5 : 16, dt);
        b.roll = chase(b.roll, roll, 10, dt);
        float want = k.hurt == Kart.SQUASH ? 0.24F : k.flat > 0 ? 0.60F : 1;
        b.squash = chase(b.squash, want, want < b.squash ? 26 : 9, dt);
        b.bounce = chase(b.bounce, 0, 7, dt);
        b.glad = down(b.glad, dt);
        b.sad = down(b.sad, dt);
        b.twist = down(b.twist, dt * 1.9F);
        b.loops = down(b.loops, dt);
        b.blink = b.blink <= 0 ? 2 + fx.rnd.nextFloat() * 3 : b.blink - dt;
        b.flip = k.hurt == Kart.FLIP ? b.flip + dt : 0;
        b.flame = k.boost > 0 ? chase(b.flame, 1, 9, dt) : down(b.flame, dt * 5);
        b.carton = chase(b.carton, k.shield > 0 ? 1 : 0, k.shield > 0 ? 9 : 16, dt);
        b.vac = chase(b.vac, k.vac > 0 ? 1 : 0, 9, dt);
        b.tail += dt * (2.2F + k.v * 0.16F);
    }

    private void effects(Body b, Kart k, Course c, Way w) {
        boolean ground = !k.air && k.hurt != Kart.FALL && !k.tube && k.vac == 0;
        if (k.drift != 0 && ground) {
            b.smoke += 1;
            for (int s = -1; s <= 1; s += 2) {
                on(k, s * 0.56F, 0.10F, 0.66F);
                float vx = sin(k.m) * 1.4F, vz = cos(k.m) * 1.4F;
                if (b.smoke % 7 == (s > 0 ? 0 : 3)) smoke(px, py + 0.06F, pz, vx + r(fx.rnd, 0.6F), 0.7F, vz + r(fx.rnd, 0.6F), 0.36F + 0.06F * k.spark, 0.52F, dust(k));
                if (k.spark > 0 && fx.rnd.nextFloat() < 0.55F) fx.add(fx.rnd.nextInt(3) == 0 ? Fx.PLUS : Fx.DOT, px, py, pz, vx * 1.6F + r(fx.rnd, 1.6F), 1.2F + fx.rnd.nextFloat() * 2.2F, vz * 1.6F + r(fx.rnd, 1.6F), 0.34F, fx.rnd.nextInt(4) == 0 ? 0xFFFFFFFF : SPARKS[k.spark], 8);
            }
        }
        boolean soft = Math.abs(k.lat) > w.hw[w.at(Math.round(k.t))] + 0.4F || k.surf() == Course.SAND;
        if (ground && k.v > 5 && k.drift == 0 && (soft || k.surf() == Course.ICE && Math.abs(k.steer) > 0.6F)) {
            b.dust += 1;
            if (b.dust % 8 == 0) {
                on(k, b.dust % 16 == 0 ? 0.5F : -0.5F, 0.10F, 0.7F);
                smoke(px, py, pz, r(fx.rnd, 0.6F), 0.8F, r(fx.rnd, 0.6F), 0.34F, 0.45F, dust(k));
            }
        }
        if (k.off > 0 && ground) {
            on(k, fx.rnd.nextBoolean() ? 0.5F : -0.5F, 0.1F, 0.7F);
            if (fx.rnd.nextInt(3) == 0) smoke(px, py, pz, r(fx.rnd, 1), 0.7F, r(fx.rnd, 1), 0.4F, 0.6F, 0xFFE8E4F0);
        }
        // следы шин
        boolean mark = ground && (k.drift != 0 || k.hurt == Kart.SPIN || k.off > 0) && k.surf() != Course.ICE;
        on(k, -0.53F, 0, 0.48F);
        float lx = px, lz = pz;
        on(k, 0.53F, 0, 0.48F);
        float d = Math.abs(lx - b.lx) + Math.abs(lz - b.lz);
        if (!mark) b.trail = false;
        else if (!b.trail || d > 0.55F) {
            if (b.trail && d < 3) {
                mark(b.lx, b.lz, lx, lz, b.ty, k.y);
                mark(b.rx, b.rz, px, pz, b.ty, k.y);
            }
            b.trail = true;
            b.lx = lx;
            b.lz = lz;
            b.rx = px;
            b.rz = pz;
            b.ty = k.y;
        }
    }

    private void mark(float x0, float z0, float x1, float z1, float y0, float y1) {
        float dx = x1 - x0, dz = z1 - z0, l = (float) Math.sqrt(dx * dx + dz * dz), nx = -dz / l * 0.11F, nz = dx / l * 0.11F;
        float[] q = trail[trails];
        trailT[trails] = 5;
        trails = (trails + 1) % TRAILS;
        q[0] = x0 + nx;
        q[1] = q[10] = y0 + 0.025F;
        q[2] = z0 + nz;
        q[3] = x1 + nx;
        q[4] = q[7] = y1 + 0.025F;
        q[5] = z1 + nz;
        q[6] = x1 - nx;
        q[8] = z1 - nz;
        q[9] = x0 - nx;
        q[11] = z0 - nz;
    }

    // ------------------------------------------------------------------ рисование
    private int lit(int c) {
        int r = Math.min(255, Math.round((c >> 16 & 255) * lr)), g = Math.min(255, Math.round((c >> 8 & 255) * lg)), b = Math.min(255, Math.round((c & 255) * lb));
        return Math.round((c >>> 24) * la) << 24 | r << 16 | g << 8 | b;
    }

    private void light(Scenery w) {
        lr = w == null ? 1 : w.r;
        lg = w == null ? 1 : w.g;
        lb = w == null ? 1 : w.b;
    }

    /** Карт с водителем; матрица base — где он стоит. */
    private void kart(Parts a, int look, Body b, float wheels, boolean near, int face, float cheer) {
        int bd = Look.body(look), paint = lit(PAINT[Look.paint(look)]), white = lit(0xFFFFFFFF), ws = wheel[Look.wheels(look)], ct = Look.coat(look), ht = Look.hat(look);
        a.put(kp[bd], paint).set(base);
        a.put(kt[bd], white).set(base);
        for (int i = 0; i < 4; i++) {
            boolean front = i < 2;
            float s = i % 2 == 0 ? -1 : 1;
            Mat m = a.put(ws, white).set(base);
            if (front) m.move(s * 0.49F, 0.19F, -0.60F).rotY(-b.steer * 0.42F).rotX(-wheels / 0.19F).scale(0.18F, 0.19F, 0.19F);
            else m.move(s * 0.53F, 0.25F, 0.48F).rotX(-wheels / 0.25F).scale(0.24F, 0.25F, 0.25F);
        }
        a.put(body[ct], white).set(base);
        float yaw = -b.steer * 0.42F, nod = b.pitch * -0.35F + (cheer > 0 ? -0.10F : 0), tilt = b.steer * 0.10F + b.slide * 0.35F;
        int hd = head[face][ct];
        a.home(a.put(hd, white).set(base), hd).rotY(yaw).rotX(nod).rotZ(-tilt);
        if (ht == 0) {
            a.home(a.put(helmP, paint).set(base), helmP).rotY(yaw).rotX(nod).rotZ(-tilt);
            a.home(a.put(helmT, white).set(base), helmT).rotY(yaw).rotX(nod).rotZ(-tilt);
            if (near) a.home(a.put(hears[ct], white).set(base), hears[ct]).rotY(yaw).rotX(nod).rotZ(-tilt);
        } else {
            a.home(a.put(ears[ct], white).set(base), ears[ct]).rotY(yaw).rotX(nod).rotZ(-tilt);
            if (ht > 1) a.home(a.put(hat[ht], white).set(base), hat[ht]).rotY(yaw).rotX(nod).rotZ(-tilt);
        }
        if (!near) return;
        float up = cheer * 1.7F, wag = cheer * 0.35F * sin(time * 14);
        a.home(a.put(armL[ct], white).set(base), armL[ct]).rotX(up + b.steer * 0.26F).rotZ(wag);
        a.home(a.put(armR[ct], white).set(base), armR[ct]).rotX(up - b.steer * 0.26F).rotZ(wag);
        a.home(a.put(tail[ct], white).set(base), tail[ct]).rotY(0.35F * sin(b.tail)).rotX(0.12F * sin(b.tail * 0.7F));
        a.put(rudder, white).set(base).move(0, 0.47F, -0.29F).rotX(0.9F).rotY(-b.steer * 1.4F);
        a.put(scarf[(int) (time * 9) % 2], lit(PAINT[(Look.paint(look) + 5) % 12])).set(base);
    }

    /** Поставить base туда, где карт на картинке. */
    private void place(Kart k, Body b, Pose p) {
        base.at(p.x, p.y + b.vac * 0.42F, p.z).rotY(p.h - b.slide).rotX(b.pitch).rotZ(b.roll);
        if (k.hurt == Kart.SPIN) base.rotY(ease(1 - k.hurtT / (float) SPIN_T) * 12.566F);
        else if (k.hurt == Kart.FLIP) {
            float u = Math.min(1, b.flip / 0.62F);
            base.move(0, 0.45F, 0).rotX(u * 6.283F).move(0, -0.45F, 0);
        } else if (b.twist > 0) {
            float u = 6.283F * ease(1 - b.twist);
            switch (k.tricks % 3) {
                case 0 -> base.rotY(u);
                case 1 -> base.move(0, 0.4F, 0).rotZ(u).move(0, -0.4F, 0);
                default -> base.move(0, 0.4F, 0).rotX(u).move(0, -0.4F, 0);
            }
        }
        float q = b.squash, h = b.bounce;
        base.move(0, Math.max(0, h) * 0.10F, 0).scale(1 + (1 - q) * 0.30F - h * 0.05F, q * (1 + h * 0.12F), 1 + (1 - q) * 0.30F - h * 0.05F);
        if (k.hurt == Kart.FALL && k.hurtT > BACK_T - 26) base.rotX(-(BACK_T - k.hurtT) * 0.05F).rotZ((BACK_T - k.hurtT) * 0.03F);
    }

    private static float dist(Cam c, float x, float z) {
        float a = x - c.x, b = z - c.z;
        return (float) Math.sqrt(a * a + b * b);
    }

    /** Весь кадр гонки. first — начинаем кадр; иначе вторая половина экрана. */
    void draw(Stage st, Cam cam, Session s, int[] looks, boolean first) {
        Race r = s.match.race;
        Course c = r.course;
        cam.air = world.air;
        cam.deep = 1.5F;
        light(world);
        st.land(world.model, world.sheet);
        if (first) st.begin(cam);
        else st.again(cam);
        far.clear();
        main.clear();
        clear.clear();
        spirits.clear();
        float now = s.now();
        sea(cam);
        hazards(c, r, cam, now);
        gates(c, r, cam);
        things(c, r, cam, s.part);
        for (int i = 0; i < SEATS; i++) racer(s, i, looks[i], cam, r);
        if (ghost != null && r.tick > 0) spirit(ghost, now, cam, s);
        lights(c, r, cam, now);
        pulse = false;
        for (Puff p : puffs) {
            float u = p.t / p.life, k = p.size * (0.45F + 0.9F * u) * Math.min(1, (1 - u) * 2.4F);
            if (cam.sees(p.x, p.y, p.z, k) && dist(cam, p.x, p.z) > 1.4F) main.put(puff, lit(p.color)).move(p.x, p.y + k * 0.4F, p.z).scale(k);
        }
        for (Ring q : rings) {
            float u = q.t / 0.7F, k = MEOW_R * ease(u);
            clear.put(wave, Ui.alpha(0xFFFFFFFF, 1.4F * (1 - u))).move(q.x, q.y + 0.1F, q.z).rotY(time * 2).scale(k, 1.6F, k);
        }
        world.solid(st, cam);
        far.draw(st, false);
        main.draw(st, false);
        world.clear(st);
        far.draw(st, true);
        main.draw(st, true);
        clear.draw(st, false);
        clear.draw(st, true);
        spirits.faint(st, 0.50F);
        for (int i = 0; i < TRAILS; i++) {
            float[] q = trail[i];
            if (trailT[i] > 0 && cam.sees(q[0], q[1], q[2], 1) && dist(cam, q[0], q[2]) < 34) st.quad(q, Ui.PIXEL, Ui.alpha(0xFF2A2038, 0.42F * Math.min(1, trailT[i] * 0.7F)));
        }
        fx.draw3(st, cam);
    }

    private void sea(Cam cam) {
        if (world.has("sea")) far.put(world.id("sea")).move((float) Math.floor(cam.x / 12) * 12 + time * 0.5F % 12, SEA + 0.05F * sin(time * 1.3F), (float) Math.floor(cam.z / 12) * 12 + time * 0.3F % 12);
        if (world.has("lava")) far.put(world.id("lava")).move((float) Math.floor(cam.x / 10) * 10 + time * 0.25F % 10, LAVA + 0.06F * sin(time), (float) Math.floor(cam.z / 10) * 10 + time * 0.18F % 10);
    }

    private void blob(float x, float y, float z, float size, float a) {
        main.put(spot, Ui.alpha(0xFFFFFFFF, a)).move(x, y + 0.03F, z).scale(size, 1, size);
    }

    /** Лапы, снежки, поезда, гейзеры… */
    private void hazards(Course c, Race r, Cam cam, float now) {
        int tick = (int) Math.floor(now);
        float f = now - tick;
        for (Hazard h : c.hazards) {
            Way w = c.ways[h.way];
            float t = h.s / w.ds, yaw = w.yaw(t), clock = h.clock(tick) + f;
            switch (h.kind) {
                case 0 -> {                                              // краб
                    float l = h.lat(now), x = w.px(t, l), z = w.pz(t, l), y = c.ground(h.way, t, l) + 0.05F * Math.abs(sin(time * 14));
                    if (y < -100 || !cam.sees(x, y, z, 1.5F)) continue;
                    blob(x, y, z, 1.7F, 0.9F);
                    far.put(world.id("crab")).move(x, y, z).rotY(yaw + Trig.PI).rotZ(0.10F * sin(time * 14));
                }
                case 1 -> {                                              // волна
                    float wave = h.wave(now);
                    if (wave <= 0.01F) continue;
                    for (float s = h.s + 1; s < h.s1; s += 2) {
                        float q = s / w.ds, hw = w.hw[w.at(Math.round(q))], in = Math.min(1, Math.min(s - h.s, h.s1 - s) / 5), edge = hw + 1.3F - wave * h.amp * (0.80F + 0.20F * sin(s * 0.9F + time)) * in, end = hw + 6;
                        float x = w.px(q, end), z = w.pz(q, end), y = w.mix(w.y, q) + 0.035F;
                        if (cam.sees(x, y, z, 9)) far.put(world.id("surf"), 0xF0FFFFFF).move(x, y, z).rotY(w.yaw(q)).scale(end - edge, 1, 2.06F);
                    }
                }
                case 2 -> paw(c, h, w, t, clock, tick, cam);
                case 3 -> {                                              // снежный ком
                    if (!h.here(tick)) continue;
                    float s = h.s(now), q = w.wrap(s / w.ds), l = h.lat(now), x = w.px(q, l), z = w.pz(q, l), y = c.ground(h.way, q, l);
                    if (y < -100) y = w.mix(w.y, q);
                    if (!cam.sees(x, y + 1, z, 2)) continue;
                    float dir = h.s1 > h.s ? 1 : -1;
                    blob(x, y, z, 2.4F * h.r, 1);
                    far.put(world.id("snowball")).move(x, y + h.r, z).rotY(w.yaw(q)).rotX(-dir * s / h.r).scale(h.r / 1.05F);
                    if (pulse && fx.rnd.nextInt(5) == 0) smoke(x, y + 0.2F, z, r(fx.rnd, 1), 0.6F, r(fx.rnd, 1), 0.5F, 0.5F, 0xFFFFFFFF);
                }
                case 4 -> {                                              // поезд
                    float l = h.lat(now), y = w.mix(w.y, t);
                    if (l < h.amp + 20) for (int i = 0; i < 3; i++) {
                        float a = l - 4.2F - i * 8.4F, x = w.px(t, a), z = w.pz(t, a);
                        if (cam.sees(x, y + 1.6F, z, 5)) far.put(world.id("train")).move(x, y, z).rotY(yaw - Trig.PI / 2);
                    }
                    boolean warn = clock < 170 || clock > h.period - 70;
                    for (int i = 0; i < 4; i++) {
                        float q = t + (i < 2 ? -2.6F : 2.6F) / w.ds, a = (i % 2 == 0 ? -1 : 1) * (w.wr[w.at(Math.round(q))] + 0.35F), x = w.px(q, a), z = w.pz(q, a);
                        if (!cam.sees(x, y + 1, z, 2)) continue;
                        far.put(world.id("barrier"), warn && ((int) (time * 5) + i) % 2 == 0 ? 0xFFFFFFFF : 0xFF8A80B0).move(x, y, z).rotY(yaw + (i < 2 ? Trig.PI : 0));
                    }
                }
                case 5 -> {                                              // гейзер
                    if (!h.here(tick)) continue;
                    float l = h.lat(tick), x = w.px(t, l), z = w.pz(t, l), y = c.ground(h.way, t, l), up = clock - Hazard.WARN;
                    if (!cam.sees(x, y + 1.5F, z, 4)) continue;
                    float k = h.r / 1.15F * Math.min(1, clock / 14) * Math.min(1, (Hazard.WARN + Hazard.HIT + Hazard.REST - clock) / 10);
                    far.put(world.id("vent")).move(x, y, z).scale(k * (1 + 0.05F * sin(time * 20)), 1, k * (1 + 0.05F * sin(time * 20)));
                    if (up > 0) far.put(world.id("geyser")).move(x, y, z).rotY(time * 5).scale(h.r, Math.min(1, up / 5) * Math.min(1, (Hazard.HIT + Hazard.REST - up) / 12) * (1 + 0.06F * sin(time * 30)), h.r);
                    else if (pulse && fx.rnd.nextInt(4) == 0) fx.add(Fx.DOT, x + r(fx.rnd, 0.6F), y + 0.1F, z + r(fx.rnd, 0.6F), 0, 1.5F + 2 * clock / Hazard.WARN, 0, 0.5F, 0xFFFF9A3C, 3);
                }
                case 6 -> {                                              // вагонетка
                    float l = h.lat(now), x = w.px(t, l), z = w.pz(t, l), y = w.mix(w.y, t) + 0.02F * sin(time * 30);
                    if (l > h.amp || !cam.sees(x, y + 0.8F, z, 2)) continue;
                    blob(x, y, z, 2.2F, 0.9F);
                    far.put(world.id("cart")).move(x, y, z).rotY(yaw - Trig.PI / 2);
                }
                case 7 -> meteor(c, h, w, t, clock, tick, cam);
                default -> {}
            }
        }
    }

    /** Лапа бабушки: тень растёт, лапа падает, лежит и уходит вверх. */
    private void paw(Course c, Hazard h, Way w, float t, float clock, int tick, Cam cam) {
        int end = Hazard.WARN + Hazard.HIT + Hazard.REST;
        boolean soon = clock > h.period - 50;
        float l = h.lat(soon ? tick + 60 : tick), x = w.px(t, l), z = w.pz(t, l), y = w.mix(w.y, t), up;
        if (soon) up = 9 + 14 * (h.period - clock) / 50;
        else if (clock < Hazard.WARN - 9) up = 5.6F + 3.4F * (1 - ease(clock / 40)) + 0.18F * sin(time * 9);
        else if (clock < Hazard.WARN) up = 5.6F * (1 - sq((clock - Hazard.WARN + 9) / 9));
        else if (clock < end) up = 0;
        else if (clock < end + 50) up = 24 * sq((clock - end) / 50);
        else return;
        if (cam.sees(x, y, z, 2)) blob(x, y, z, 3.6F * Math.max(0.25F, 1 - up * 0.07F), Math.min(1, 1.25F - up * 0.06F));
        if (clock < Hazard.WARN) aim(x, y, z, h.r * 1.15F, clock);
        if (cam.sees(x, y + up + 6, z, 9)) far.put(world.id("paw")).move(x, y + up, z).rotY((float) Math.atan2(80 - x, -34 - z)).rotX(up > 0.1F ? -0.10F : 0);
    }

    /** Метка: сюда сейчас прилетит; сжимается и мигает всё чаще. */
    private void aim(float x, float y, float z, float r, float clock) {
        float k = clock / Hazard.WARN, q = 1.45F - 0.45F * ease(k);
        if (k > 0.45F && (int) (time * (k > 0.8F ? 18 : 9)) % 2 == 0) return;
        main.put(target).move(x, y + 0.03F, z).rotY(k * 2).scale(r * q * Math.min(1, clock / 8), 1, r * q * Math.min(1, clock / 8));
    }

    private static float sq(float a) {
        return a * a;
    }

    private void meteor(Course c, Hazard h, Way w, float t, float clock, int tick, Cam cam) {
        if (!h.here(tick)) return;
        float l = h.lat(tick), x = w.px(t, l), z = w.pz(t, l), y = c.ground(h.way, t, l), left = Hazard.WARN - clock;
        if (y < -100) y = w.mix(w.y, t);
        if (!cam.sees(x, y + 2, z, 26)) return;
        float up = Math.max(0, left) / 34 * 22, sink = Math.max(0, clock - Hazard.WARN - Hazard.HIT - Hazard.REST + 14) / 14;
        if (left > 0) aim(x, y, z, h.r * 1.15F, clock);
        if (left > 0 && left < 34) far.put(world.id("meteor_tail")).move(x + up * 0.42F, y + 0.35F + up, z + up * 0.22F).rotZ(-0.36F).rotY(time * 6).scale(h.r * 1.1F, h.r * (1 + 0.1F * sin(time * 40)), h.r * 1.1F);
        if (left < 34) far.put(world.id("meteor")).move(x + up * 0.42F, y + 0.35F + up - sink * 1.6F, z + up * 0.22F).rotZ(left > 0 ? -0.36F : 0).rotY(left > 0 ? time * 6 : 1).scale(h.r * (left > 0 ? 1 : 0.95F), left > 0 ? h.r : h.r * 0.7F, h.r * (left > 0 ? 1 : 0.95F));
    }

    /** Кротовая нора и ворота рынка. */
    private void gates(Course c, Race r, Cam cam) {
        for (int i = 1; i < c.ways.length; i++) {
            Way w = c.ways[i];
            if (!w.tube && !w.gate) continue;
            boolean open = Course.open(w, r.tick);
            int clock = Math.floorMod(r.tick, Course.TUBE_EVERY);
            if (w.tube) {
                portal(w, 7, open, cam);
                portal(w, w.n - 4, open, cam);
                continue;
            }
            float t = 5.5F / w.ds, x = w.px(t, 0), z = w.pz(t, 0), y = w.mix(w.y, t), k = open ? Math.min(1, clock / 24F) * Math.min(1, (Course.TUBE_OPEN - clock) / 24F + 0.02F) : 0;
            if (!cam.sees(x, y + 1.5F, z, 4)) continue;
            far.put(world.id("shutter")).move(x, y + 2.75F * k, z).rotY(w.yaw(t)).scale(1, 1 - 0.86F * k, 1);
            far.put(world.id("garlgate"), open || (int) (time * 3) % 2 == 0 ? 0xFFFFFFFF : 0xFF7A70A0).move(x, y, z).rotY(w.yaw(t));
        }
    }

    private void portal(Way w, float t, boolean open, Cam cam) {
        float x = w.px(t, 0), z = w.pz(t, 0), y = w.mix(w.y, t);
        if (!cam.sees(x, y + 1.4F, z, 3)) return;
        float k = open ? 1 + 0.05F * sin(time * 5) : 0.62F, near = dist(cam, x, z);
        int id = world.id(open ? "portal" : "portal_off");       // камера догоняет карт: круг перед ней тает, чтобы не заслонял
        (near > 7 ? far.put(id) : spirits.put(id, Ui.alpha(0xFFFFFFFF, Math.max(0, (near - 2.5F) / 4.5F)))).move(x, y + 1.4F, z).rotY(w.yaw(t)).rotZ(open ? time * 2.4F : 0).scale(k, k, 1).move(0, -1.4F, 0);
        if (open && pulse && fx.rnd.nextInt(3) == 0) fx.add(Fx.PLUS, x + r(fx.rnd, 2), y + 1.4F + r(fx.rnd, 1.8F), z + r(fx.rnd, 1), 0, 0.8F, 0, 0.6F, fx.rnd.nextBoolean() ? 0xFFFF9CE0 : 0xFFC8A0FF, 0);
    }

    /** Коробки, рыбки, лужи, клубки и мышки. */
    private void things(Course c, Race r, Cam cam, float part) {
        if (r.mode != Mode.TRIAL) for (int i = 0; i < c.boxes.length; i++) {
            if (r.boxWait[i] > 12) continue;
            Spot b = c.boxes[i];
            Way w = c.ways[b.way()];
            float t = b.s() / w.ds, x = w.px(t, b.lat()), z = w.pz(t, b.lat()), y = w.mix(w.y, t) + w.mix(w.bank, t) * b.lat();
            if (!cam.sees(x, y + 0.7F, z, 1)) continue;
            float k = 1 - r.boxWait[i] / 12F, a = time * 1.7F + i;
            if (dist(cam, x, z) < 40) blob(x, y, z, 1.2F * k, 0.8F);
            main.put(boxq[i % 4]).move(x, y + 0.74F + 0.09F * sin(time * 2.6F + i), z).rotY(a).rotX(0.22F).scale(k);
        }
        for (int i = 0; i < c.fish.length; i++) {
            if (r.fishWait[i] > 10) continue;
            Spot f = c.fish[i];
            Way w = c.ways[f.way()];
            float t = f.s() / w.ds, x = w.px(t, f.lat()), z = w.pz(t, f.lat()), y = c.ground(f.way(), w.closed ? w.wrap(t) : t, f.lat());
            if (y < -100) y = w.mix(w.y, t) + 1.1F;                                     // над пропастью рыбки висят по дуге прыжка
            if (!cam.sees(x, y + 0.5F, z, 0.6F)) continue;
            main.put(fish).move(x, y + 0.52F + 0.06F * sin(time * 3 + i), z).rotY(time * 2.8F + i * 0.4F).scale(0.82F * (1 - r.fishWait[i] / 10F));
        }
        for (Puddle p : r.puddles) {
            if (!cam.sees(p.x, p.y + 0.4F, p.z, 1.2F)) continue;
            if (!p.fish) {
                float k = Math.min(1, p.age / 9F) * Math.min(1, (p.life - p.age) / 30F);
                main.put(milk, lit(0xFFFFFFFF)).move(p.x, p.y + 0.01F, p.z).rotY(p.t).scale(k * 1.05F, 1, k * 1.05F);
            } else if (p.life - p.age > 100 || (int) (time * 12) % 2 == 0) {
                float a = Math.min(1, p.age / 26F), hop = p.owner < 0 ? sin(a * Trig.PI) * 1.4F : 0;
                main.put(fish).move(p.x, p.y + 0.52F + hop + 0.06F * sin(time * 3 + p.t), p.z).rotY(time * 2.8F + p.t).scale(0.82F);
            }
        }
        for (Shot s : r.shots) {
            float x = s.x0 + (s.x - s.x0) * part, y = s.y0 + (s.y - s.y0) * part, z = s.z0 + (s.z - s.z0) * part;
            if (!cam.sees(x, y + 0.4F, z, 1)) continue;
            blob(x, y, z, 1, 0.9F);
            if (s.kind == Item.MOUSE) {
                float dx = s.x - s.x0, dz = s.z - s.z0;
                main.put(mouse, lit(0xFFFFFFFF)).move(x, y + 0.05F * Math.abs(sin(time * 26)), z).rotY((float) Math.atan2(-dx, -dz)).scale(1.15F);
            } else main.put(yarn, lit(0xFFFF7AB8)).move(x, y + 0.46F, z).rotY((float) Math.atan2(-s.vx, -s.vz)).rotX(-s.age * 0.55F).scale(1.08F);
        }
    }

    private void racer(Session s, int seat, int look, Cam cam, Race r) {
        Kart k = s.kart(seat);
        Body b = cars[seat];
        if (!k.here || k.out && !(k.hurt == Kart.FALL)) return;
        s.pose(seat, pose);
        float d = dist(cam, pose.x, pose.z);
        if (!cam.sees(pose.x, pose.y + 0.8F, pose.z, 2.2F)) return;
        boolean near = d < 24, up = k.hurt == Kart.FALL && k.hurtT <= BACK_T - 26;
        place(k, b, pose);
        if (b.dazed && k.safe > 0 && k.hurt == 0 && (int) (time * 12) % 2 == 0) {
            kart(spirits, look, b, b.wheel, near, 2, 0);
            return;
        }
        boolean hurt = k.hurt != 0 || b.sad > 0 || k.flat > 0;
        int face = hurt ? 2 : b.glad > 0 || k.boost > 0 ? 3 : b.blink < 0.13F ? 1 : 0;
        kart(main, look, b, b.wheel, near, face, k.done ? 1 : 0);
        // тень
        if (k.hurt != Kart.FALL || up) {
            Way w = r.course.ways[k.way];
            float g = r.course.ground(k.way, k.t, k.lat);
            if (g > -100) {
                float hi = Math.max(0, pose.y - g), q = Math.max(0.35F, 1 - hi * 0.12F);
                main.put(shadow, Ui.alpha(0xFFFFFFFF, q)).move(pose.x, g + 0.025F, pose.z).rotY(pose.h - b.slide).rotX(hi < 0.2F ? b.pitch : 0).rotZ(hi < 0.2F ? b.roll : 0).scale(q);
            }
        }
        if (b.flame > 0.05F && near) for (int i = -1; i <= 1; i += 2) {
            float f = b.flame * (0.86F + 0.26F * sin(time * 47 + i * 2)) * 1.15F;
            main.put(flame[b.flameKind]).set(base).move(i * PIPE_X, PIPE_Y, PIPE_Z).rotY(i * 0.36F).rotX(-0.30F).scale(1.1F, 1.1F, f);
        }
        if (b.vac > 0.05F) {
            float q = b.vac;
            main.put(vac, lit(0xFFFFFFFF)).move(pose.x, pose.y - 0.12F + 0.03F * sin(time * 31), pose.z).rotY(pose.h).scale(q);
        }
        if (b.carton > 0.05F && (k.shield > 180 || k.shield == 0 || (int) (time * 8) % 2 == 0)) main.put(carton, lit(0xFFFFFFFF)).set(base).scale(b.carton);
        if (k.drift != 0 && k.spark > 0 && !k.air && near) for (int i = -1; i <= 1; i += 2) {
            int q = (int) (time * 30) + i;
            float f = 0.85F + 0.16F * k.spark + 0.2F * sin(time * 61 + i);
            main.put(spray[Math.floorMod(q, 3)], SPARKS[k.spark]).set(base).move(i * 0.60F, 0.06F, 0.66F).rotY(i * 0.35F + k.drift * 0.3F).scale(q % 2 == 0 ? f : -f, f, f * 1.15F);
            main.put(spray[Math.floorMod(q * 2 + 1, 3)], 0xFFFFFFFF).set(base).move(i * 0.60F, 0.05F, 0.66F).rotY(i * 0.2F + k.drift * 0.3F).scale(0.55F * f);
        }
        if (b.loops > 0) main.put(loops, 0xFFFF7AB8).set(base).rotY(time * 3).scale(1.1F);
        if ((k.hurt == Kart.SPIN || k.hurt == Kart.FLIP || k.hurt == Kart.SQUASH || b.sad > 0.4F) && near && !up) main.put(dizzy).move(pose.x, pose.y + 1.05F + 0.75F * b.squash, pose.z).rotY(time * 5);
        if (up) clear.put(bubble).move(pose.x, pose.y + 0.05F, pose.z).rotY(cam.yaw).scale(1.02F + 0.03F * sin(time * 6), 1.02F - 0.03F * sin(time * 6), 1.02F);
        if (k.tube && s.mine(seat)) clear.put(swirl).move(pose.x, pose.y - 0.2F, pose.z).rotY(pose.h).move(0, 1, 0).rotZ(time * 9).move(0, -1, 0);
        if (k.laser > 0) {                                                       // лазерная указка дразнит котика
            float a = k.laser * 0.085F, ox = 2.1F * sin(a), oz = -2.3F + 0.8F * cos(a * 1.7F), g = r.course.ground(k.way, k.t, k.lat);
            float cx = pose.x + cos(pose.h) * ox + sin(pose.h) * oz, cz = pose.z - sin(pose.h) * ox + cos(pose.h) * oz;
            main.put(dot).move(cx, (g > -100 ? g : pose.y) + 0.05F, cz).scale(1.25F + 0.1F * sin(time * 25));
            main.put(beam).move(cx, (g > -100 ? g : pose.y) + 0.05F, cz);
        }
        if (r.mode == Mode.BOMB && r.holder == seat && !r.over) {
            float left = r.fuse / 60F, beat = left < 3 ? 14 : left < 7 ? 8 : 4, q = 1 + (left < 3 ? 0.14F : 0.07F) * sin(time * beat);
            boolean hot = left < 7 && (int) (time * (left < 3 ? 10 : 5)) % 2 == 0;
            float y = pose.y + 1.30F + (Look.hat(look) > 1 ? 0.24F : 0) + 0.04F * sin(time * 3);
            main.put(hot ? bombHot : bomb).move(pose.x, y, pose.z).rotY(cam.yaw + 0.4F * sin(time * 2)).scale(0.74F * q);
            main.put(fuse[(int) (time * 14) % 2]).move(pose.x, y + 0.69F * q, pose.z).scale(0.85F);
        }
        if (r.mode == Mode.TRIAL || d < 7 || r.tick < 0) return;
        if (s.mine(seat) && d > 7) main.put(pointer, PAINT[Look.paint(look)]).move(pose.x, pose.y + 2.1F + 0.08F * sin(time * 5), pose.z).rotY(time * 2);
    }

    /** Светофор на шариках: спускается к решётке, зажигает лампы и улетает. */
    private void lights(Course c, Race r, Cam cam, float now) {
        if (now > 100 || r.mode == null) return;
        Way w = c.main;
        float t = 1.6F / w.ds, y = w.mix(w.y, t) + 2.15F + 9 * ease((-now - 178) / 30F) + (now > 20 ? sq((now - 20) / 60F) * 14 : 0) + 0.06F * sin(time * 2), x = w.px(t, 0), z = w.pz(t, 0), yaw = w.yaw(t);
        if (!cam.sees(x, y, z, 3)) return;
        main.put(light, lit(0xFFFFFFFF)).move(x, y, z).rotY(yaw).rotZ(0.02F * sin(time * 1.4F));
        int on = now >= 0 ? 3 : now > -60 ? 3 : now > -120 ? 2 : now > -180 ? 1 : 0;
        for (int i = 0; i < on; i++) main.put(lamp, now >= 0 ? 0xFF6CF28A : 0xFFFF4A5E).move(x, y, z).rotY(yaw).rotZ(0.02F * sin(time * 1.4F)).move((i - 1) * 0.98F, 0, 0);
    }

    /** Призрак лучшего заезда. */
    private void spirit(Ghost g, float now, Cam cam, Session s) {
        s.pose(s.seat, pose);
        float mx = pose.x, mz = pose.z;
        if (!g.at(now, pose) || !cam.sees(pose.x, pose.y + 0.8F, pose.z, 2) || dist(cam, pose.x, pose.z) < 1.2F) return;
        la = Math.max(0.25F, Math.min(1, (float) Math.hypot(pose.x - mx, pose.z - mz) / 2 - 0.3F));                 // едет колесо в колесо — почти не видно
        base.at(pose.x, pose.y, pose.z).rotY(pose.h);
        float a = lr, b = lg, c = lb;
        lr = 0.95F;
        lg = 1.12F;
        lb = 1.30F;
        kart(spirits, g.look, blank, time * 14, false, 0, 0);
        lr = a;
        lg = b;
        lb = c;
        la = 1;
    }

    private final Body blank = new Body();

    // ------------------------------------------------------------------ гараж, комната, пьедестал
    /** Гонщик на сцене: где стоит, куда смотрит, рад ли. */
    record Actor(int look, float x, float y, float z, float yaw, float size, boolean glad, boolean faint) {}

    enum Set { GARAGE, ROOM, PODIUM }

    void show(Stage st, Cam cam, Set set, Actor[] cast) {
        lr = lg = lb = 1;
        cam.air = null;
        st.begin(cam);
        main.clear();
        spirits.clear();
        if (set == Set.PODIUM) {
            main.put(curtain).move(0, 0, -1.2F).scale(1.35F);
            main.put(stage).scale(1.12F, 1, 1.05F);
            main.put(podium);
        } else {
            main.put(garage);
            if (set == Set.GARAGE) main.put(turntable);
        }
        for (Actor a : cast) {
            if (a == null) continue;
            base.at(a.x, a.y + (a.glad ? 0.06F * Math.abs(sin(time * 7 + a.x)) : 0), a.z).rotY(a.yaw).scale(a.size);
            blank.blink = (time * 0.7F + a.x) % 3 < 0.10F ? 0 : 1;
            blank.tail = time * 3 + a.x;
            blank.steer = 0;
            int face = a.glad ? 3 : blank.blink == 0 ? 1 : 0;
            kart(a.faint ? spirits : main, a.look, blank, 0, true, face, a.glad ? 1 : 0);
            if (!a.faint) main.put(shadow, 0xFFFFFFFF).move(a.x, a.y + 0.012F, a.z).rotY(a.yaw).scale(a.size);
        }
        if (set == Set.PODIUM) for (int i = 0; i < 3; i++) if (i < cast.length && cast[i] != null) main.put(cup, new int[] {0xFFFFD23F, 0xFFD8E0F2, 0xFFE8A468}[i]).move(cast[i].x + 0.82F, cast[i].y, cast[i].z + 0.95F).rotY(time * 0.8F).scale(0.62F);
        main.draw(st, false);
        main.draw(st, true);
        spirits.faint(st, 0.35F);
        fx.draw3(st, cam);
        st.end();
    }

    /** Белая вспышка взрыва поверх кадра. */
    float flash() {
        return flash;
    }
}
