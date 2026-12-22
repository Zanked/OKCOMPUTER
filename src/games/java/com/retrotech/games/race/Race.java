package com.retrotech.games.race;

import com.retrotech.games.race.Course.Hazard;
import com.retrotech.games.race.Course.Spot;
import com.retrotech.games.race.Course.Way;
import java.util.ArrayList;
import java.util.List;

/**
 * Один заезд: карты, занос и турбо, предметы, рыбки, препятствия, условия победы. Считает шагами по 1/60 секунды и только из
 * ввода и начального числа, поэтому у всех, кто играет по сети, выходит одно и то же до последнего бита. Рисовать не
 * умеет — о событиях сообщает в {@link Events}.
 */
final class Race {
    enum Mode { CUP, RACE, KNOCK, FISH, BOMB, TRIAL }

    enum Item { NONE, YARN, MOUSE, MILK, NIP, BOX, MEOW, LASER, VAC, YARN3, NIP3 }

    /** Слушатель событий; что не нужно — можно не слушать. */
    interface Events {
        default void hop(Kart k) {}

        default void land(Kart k, float force) {}

        default void trick(Kart k) {}

        /** Искры сменили цвет: ступень 1–3. */
        default void spark(Kart k, int level) {}

        /** Рывок: 0 — ускоритель на дороге, 1–3 — после заноса, 4 — валерьянка, 5 — трюк, 6 — старт, 7 — попутный ветер. */
        default void boost(Kart k, int why) {}

        default void bump(Kart a, Kart b, float force) {}

        default void wall(Kart k, float force) {}

        /** Беда {@link Kart#SPIN}…; by — чьих лап дело (−1 — ничьих); blocked — спасла коробка. */
        default void hurt(Kart k, int type, int by, boolean blocked) {}

        default void box(Kart k, int index) {}

        default void got(Kart k, Item i) {}

        default void use(Kart k, Item i) {}

        default void fish(Kart k, int index) {}

        default void lost(Kart k, int count) {}

        default void back(Kart k) {}

        default void lap(Kart k, int lap) {}

        default void finish(Kart k) {}

        default void out(Kart k) {}

        default void bounce(Shot s) {}

        default void gone(Shot s) {}

        default void splash(Puddle p) {}

        default void slam(Hazard h, boolean hit) {}

        default void horn(Kart k) {}

        default void pass(Kart from, Kart to) {}

        default void boom(Kart k) {}

        default void tube(Kart k, boolean in) {}

        default void go() {}

        default void over() {}
    }

    /** Слушатель, которому всё равно: сервер и перемотка картинок и звуков не показывают. */
    static final Events QUIET = new Events() {};

    static final int SEATS = 6, HZ = 60;
    static final float DT = 1F / HZ;
    /** Ввод одного места: первые пять битов держат, остальные — нажатия. */
    static final int LEFT = 1, RIGHT = 2, GAS = 4, BRAKE = 8, DRIFT = 16, USE = 32, HORN = 64, HELD = 31;
    static final int WAIT = 210, SPIN_T = 68, FLIP_T = 78, SQUASH_T = 46, FLAT_T = 150, SAFE_T = 100, BACK_T = 96, SHIELD_T = 20 * HZ, VAC_T = 250, LASER_T = 190, ROULETTE_T = 66;
    static final int BOX_BACK = 140, FISH_BACK = 480, FISH_TIME = 90 * HZ, FUSE = 17 * HZ, KNOCK_FIRST = 32 * HZ, KNOCK_NEXT = 16 * HZ;
    static final float TOP = 17, ACCEL = 16, TURN = 1.78F, GRAVITY = 26, R = 0.62F, MEOW_R = 6.5F;
    /** Заряд заноса для каждой ступени и сколько шагов длится рывок. */
    static final int[] CHARGE = {58, 122, 200}, KICK = {42, 78, 124};
    static final int[] POINTS = {10, 8, 6, 4, 2, 1};

    /** Клубок или мышка в пути. */
    static final class Shot {
        final Item kind;
        final int owner;
        float x, y, z, x0, y0, z0, vx, vz, t, lat;
        int way, target = -1, age, bounces;
        boolean dead;

        Shot(Item kind, int owner) {
            this.kind = kind;
            this.owner = owner;
        }
    }

    /** Лужа молока или рыбка, выпавшая на дорогу. */
    static final class Puddle {
        float x, y, z, t, lat;
        int way, age, life, owner;
        boolean fish;
    }

    final Course course;
    final Mode mode;
    final Kart[] karts = new Kart[SEATS];
    final byte[] kinds;
    final Bot[] bots = new Bot[SEATS];
    /** Человек финишировал — дальше его карт катит автопилот. */
    private final Bot[] auto = new Bot[SEATS];
    /** Сила ботов 0–2 и сколько кругов. */
    final int level, laps;
    /** Общая быстрота заезда: растёт с уровнем. */
    final float fast;
    final int[] boxWait, fishWait;
    final List<Shot> shots = new ArrayList<>();
    final List<Puddle> puddles = new ArrayList<>();
    /** Места по порядку: номера мест (seat) от первого к последнему. */
    final int[] order = new int[SEATS];
    int tick = -WAIT;
    boolean over;
    /** «Бомбочка»: у кого она и сколько осталось; «На вылет»: сколько до следующего. */
    int holder = -1, fuse, knock;
    /** Сколько уже финишировало; когда закрывать заезд. */
    int finished, closing = -1;
    private long rng;
    Events ev;

    Race(Course course, Mode mode, byte[] kinds, byte[] bodies, int level, int laps, long seed, int[] grid, Events ev) {
        this.course = course;
        this.mode = mode;
        this.kinds = kinds;
        this.level = level;
        this.laps = laps;
        this.ev = ev;
        rng = seed * 0x9E3779B97F4A7C15L + 77;
        fast = level == 0 ? 0.90F : level == 1 ? 1 : 1.08F;
        boxWait = new int[course.boxes.length];
        fishWait = new int[course.fish.length];
        for (int g = 0; g < SEATS; g++) {
            int seat = grid[g];
            Kart k = karts[seat] = new Kart(seat);
            k.here = kinds[seat] != 0;
            k.body = Math.floorMod(bodies[seat], Kart.BODIES.length);
            order[g] = seat;
            k.place = g;
            float s = -3.2F - 2.7F * g;
            Way w = course.main;
            k.t = w.wrap(s / w.ds);
            k.lat = mode == Mode.TRIAL ? 0 : g % 2 == 0 ? -1.25F : 1.25F;
            k.x = w.px(k.t, k.lat);
            k.z = w.pz(k.t, k.lat);
            k.y = course.ground(0, k.t, k.lat);
            k.h = k.m = w.yaw(k.t);
            k.prog = s;
            k.remember();
            if (!k.here) k.out = true;
            if (kinds[seat] == 2) bots[seat] = new Bot(this, k, level);
        }
        if (mode == Mode.TRIAL) for (Kart k : karts) {
            k.item = Item.NIP3;
            k.uses = 3;
        }
        rank();
        knock = KNOCK_FIRST;
        fuse = FUSE;
    }

    /** Случайное число 0..n−1, одинаковое у всех. */
    int random(int n) {
        rng = rng * 6364136223846793005L + 1442695040888963407L;
        return (int) ((rng >>> 33) % n);
    }

    /** Проверкам: подсмотреть, что нажал бы бот, не потратив случайных чисел гонки. */
    long dice() {
        return rng;
    }

    void dice(long v) {
        rng = v;
    }

    /** Гонка на время, а не на круги. */
    boolean timed() {
        return mode == Mode.FISH;
    }

    boolean laps() {
        return mode == Mode.CUP || mode == Mode.RACE || mode == Mode.TRIAL;
    }

    /** Сколько ещё едут. */
    int alive() {
        int n = 0;
        for (Kart k : karts) if (!k.out) n++;
        return n;
    }

    // ------------------------------------------------------------------ шаг
    /** Один шаг: in — ввод мест, edge — первый ли это шаг данного ввода (нажатия считаются один раз). */
    void step(byte[] in, boolean edge) {
        if (over) return;
        tick++;
        for (Kart k : karts) k.remember();
        if (tick <= 0) {
            for (Kart k : karts) {
                if (k.out) continue;
                int i = bots[k.seat] != null ? bots[k.seat].ready(tick) : in[k.seat];
                k.rev = (i & GAS) != 0 ? k.rev + 1 : 0;
                if (edge && (i & HORN) != 0) ev.horn(k);
            }
            if (tick < 0) return;
            for (Kart k : karts) if (!k.out) launch(k);
            ev.go();
            if (mode == Mode.BOMB) pickHolder();
            return;
        }
        items();
        for (Kart k : karts) {
            if (k.out) continue;
            int i;
            if (bots[k.seat] != null) i = bots[k.seat].think();
            else if (auto[k.seat] != null) i = auto[k.seat].think();
            else i = edge ? in[k.seat] : in[k.seat] & HELD;
            k.last = i;
            if (k.can()) {
                if ((i & USE) != 0) use(k, (i & BRAKE) != 0);
                if ((i & HORN) != 0) ev.horn(k);
            }
            drive(k, i, true);
            if (!k.out) touch(k);
        }
        bumps();
        shots();
        drafts();
        if (tick % 6 == 0) {
            rank();
            pace();
        }
        rules();
    }

    /** Старт: газ, нажатый вовремя, даёт рывок; нажатый слишком рано — колёса буксуют. */
    private void launch(Kart k) {
        if (k.rev >= 22 && k.rev <= 78) {
            k.v = 6;
            k.boost = k.rev >= 34 && k.rev <= 64 ? 80 : 45;
            ev.boost(k, 6);
        } else if (k.rev > 78) k.off = 34;
    }

    private void pickHolder() {
        int n = alive(), pick = random(n);
        for (Kart k : karts) if (!k.out && pick-- == 0) holder = k.seat;
        fuse = FUSE;
        ev.pass(null, karts[holder]);
    }

    // ------------------------------------------------------------------ езда
    /** Наибольшая скорость без рывка. */
    float top(Kart k) {
        float s = TOP * fast * (1 + 0.02F * k.stat().speed()) * (1 + 0.004F * Math.min(10, k.fish)) * k.pace;
        if (k.flat > 0) s *= 0.74F;
        if (k.laser > 0) s *= 0.80F;
        if (mode == Mode.BOMB && k.seat == holder) s *= 1.09F;
        return s;
    }

    /** Один шаг одного карта. real = false — прикидка наперёд: событий и подарков не будет. */
    void drive(Kart k, int in, boolean real) {
        if (k.safe > 0) k.safe--;
        if (k.flat > 0) k.flat--;
        if (k.laser > 0) k.laser--;
        if (k.shield > 0) k.shield--;
        if (k.boost > 0) k.boost--;
        if (k.off > 0) k.off--;
        if (k.hurt == Kart.FALL) {
            rescue(k, real);
            return;
        }
        if (course.ways[k.way].tube) {
            tube(k, real);
            return;
        }
        if (k.vac > 0) {
            vacuum(k, real);
            return;
        }
        boolean can = k.can(), drift = (in & DRIFT) != 0;
        if (k.hurt > 0 && --k.hurtT <= 0) {
            if (k.hurt == Kart.SQUASH) k.flat = FLAT_T;
            k.hurt = 0;
            k.safe = SAFE_T;
            k.m = k.h;
        }
        Way w = course.ways[k.way];
        int near = w.at(Math.round(k.t));
        int surf = k.ground = w.surf[near];
        boolean grass = !k.air && Math.abs(k.lat) > w.hw[near] + 0.45F && surf != Course.ICE;
        // руль
        float want = can ? ((in & RIGHT) != 0 ? 1 : 0) - ((in & LEFT) != 0 ? 1 : 0) : 0;
        if (k.laser > 0 && can) want = Math.max(-1, Math.min(1, want * 0.55F + 0.95F * Trig.sin(k.laser * 0.085F)));
        float step = want == 0 ? 0.15F : 0.12F;
        k.steer += Math.max(-step, Math.min(step, want - k.steer));
        // занос
        if (can && drift && !k.held && !k.air && k.v > 5) {
            if (k.drift == 0) {
                k.vy = 3.1F;
                k.air = true;
                k.ramped = false;
                k.airT = 0;
                if (real) ev.hop(k);
            }
        } else if (can && drift && !k.held && k.air && k.ramped && k.trick == 0 && k.airT < 16) {
            k.trick = 1;
            if (real) {
                k.tricks++;
                ev.trick(k);
            }
        }
        k.held = drift;
        if (k.drift == 0 && can && drift && !k.air && Math.abs(k.steer) > 0.3F && k.v > 8) {
            k.drift = k.steer > 0 ? 1 : -1;
            k.charge = 0;
            k.spark = 0;
        }
        if (k.drift != 0) {
            if (!can || k.v < 6 || grass && k.boost == 0 && k.v < 9) {
                k.drift = 0;
                k.spark = 0;
            } else if (!drift && !k.air) release(k, real);
            else if (!k.air) {
                k.charge += 1 + 0.65F * Math.max(0, k.steer * k.drift);
                if (k.spark < 3 && k.charge >= CHARGE[k.spark]) {
                    k.spark++;
                    if (real) ev.spark(k, k.spark);
                }
            }
        }
        // поворот
        float turn = TURN * (1 + 0.055F * k.stat().turn());
        if (can) {
            if (k.drift != 0) k.h -= k.drift * turn * (0.92F + 0.64F * k.steer * k.drift) * DT;
            else k.h -= k.steer * turn * Math.max(-1, Math.min(1, k.v / 6)) * (1 - 0.14F * Math.max(0, Math.min(1, (k.v - 14) / 8))) * (k.air ? 0.45F : 1) * DT;
        }
        float slip = Trig.turn(k.m, k.h);
        k.m += slip * (k.air ? 0.03F : surf == Course.ICE ? k.drift != 0 ? 0.05F : 0.075F : k.drift != 0 ? 0.20F : 0.34F);
        if (k.v < 0) k.m = k.h;
        // скорость
        float top = top(k) * (surf == Course.SAND ? 0.80F : 1) * (grass ? 0.55F : 1);
        if (k.hurt == Kart.SPIN || k.hurt == Kart.FLIP) k.v *= 0.965F;
        else if (k.hurt == Kart.SQUASH) k.v = 0;
        else if (k.air && !k.ramped || !k.air) {
            if (k.boost > 0) {
                k.v += Math.max(-0.4F, Math.min(46 * DT, top(k) * 1.31F - k.v));
            } else if ((in & BRAKE) != 0 && (in & GAS) == 0 || (in & BRAKE) != 0 && k.v > 0.5F && (in & USE) == 0 && !usingBack(k, in)) {
                k.v = k.v > 0.3F ? Math.max(0, k.v - 27 * DT) : Math.max(-4.6F, k.v - 9 * DT);
            } else if ((in & GAS) != 0 && k.off == 0) {
                if (k.v < top) k.v += Math.min(top - k.v, ACCEL * (1 + 0.10F * k.stat().accel()) * (1.10F - 0.92F * Math.max(0, k.v) / top) * DT);
                else k.v -= (k.v - top) * (grass ? 0.07F : 0.035F);
            } else k.v -= Math.signum(k.v) * Math.min(Math.abs(k.v), 7 * DT);
            if (!k.air) k.v -= k.v * 0.010F * Math.min(1, Math.abs(slip)) * (surf == Course.ICE ? 0.3F : 1);
        }
        move(k, real);
    }

    /** Тормоз зажат, чтобы бросить назад: едем с газом — скорость не теряем. */
    private static boolean usingBack(Kart k, int in) {
        return (in & GAS) != 0 && k.item != Item.NONE;
    }

    private void release(Kart k, boolean real) {
        k.drift = 0;
        if (k.spark > 0) {
            k.boost = Math.max(k.boost, KICK[k.spark - 1]);
            if (real) {
                k.drifts++;
                ev.boost(k, k.spark);
            }
        }
        k.spark = 0;
        k.charge = 0;
    }

    /** Сдвинуть карт, найти его на трассе, упереться в стены, упасть или приземлиться. */
    private void move(Kart k, boolean real) {
        float nx = k.x - Trig.sin(k.m) * k.v * DT + k.px * DT, nz = k.z - Trig.cos(k.m) * k.v * DT + k.pz * DT;
        k.px *= 0.90F;
        k.pz *= 0.90F;
        float was = course.along(k.way, k.t);
        boolean inside = locate(k, nx, nz);
        Way w = course.ways[k.way];
        k.x = nx;
        k.z = nz;
        if (!inside) {
            int i = w.at(Math.round(k.t));
            boolean right = k.lat > 0;
            float lim = w.limit(k.t, right) - 0.45F, over = Math.abs(k.lat) - lim;
            if (!w.free(i, k.lat)) {
                float s = right ? -over : over;
                k.lat += s;
                k.x += w.mix(w.rx, k.t) * s;
                k.z += w.mix(w.rz, k.t) * s;
                wall(k, w, right ? 1 : -1, real);
            }
        }
        float now = course.along(k.way, k.t), d = now - was;
        if (d > course.len / 2) d -= course.len;
        else if (d < -course.len / 2) d += course.len;
        k.prog += d;
        fall(k, real);
    }

    /** На какой линии и где на ней точка; false — за стеной. */
    private boolean locate(Kart k, float x, float z) {
        Way w = course.ways[k.way];
        k.t = w.find(x, z, k.t, 3);
        k.lat = w.lat(x, z, k.t);
        if (k.way != 0 && (k.t <= 0.02F || k.t >= w.n - 1.02F)) {
            back(k, x, z);
            w = course.main;
        }
        if (fits(w, k.t, k.lat)) return true;
        if (k.way != 0) {
            float t = k.t, lat = k.lat;
            int way = k.way;
            back(k, x, z);
            if (fits(course.main, k.t, k.lat)) return true;
            k.way = way;
            k.t = t;
            k.lat = lat;
            return false;
        }
        float s = k.t * w.ds;
        for (int i = 1; i < course.ways.length; i++) {
            Way c = course.ways[i];
            if (s < c.a - 5 || s > c.b + 5 || !Course.open(c, tick)) continue;
            if (c.tube && s > (c.a + c.b) / 2) continue;           // в нору заезжают только с одной стороны
            float t = c.find(x, z), lat = c.lat(x, z, t);
            if (t <= 0.05F || t >= c.n - 1.05F || Math.abs(lat) > c.limit(t, lat > 0) - 0.2F) continue;
            k.way = i;
            k.t = t;
            k.lat = lat;
            return true;
        }
        return false;
    }

    private void back(Kart k, float x, float z) {
        float t = course.main.wrap(course.along(k.way, k.t) / course.main.ds);
        k.way = 0;
        k.t = course.main.find(x, z, t, 26);
        k.lat = course.main.lat(x, z, k.t);
    }

    private static boolean fits(Way w, float t, float lat) {
        return Math.abs(lat) <= w.limit(t, lat > 0) - 0.45F;
    }

    private void wall(Kart k, Way w, int side, boolean real) {
        float dir = w.yaw(k.t), a = Trig.turn(dir, k.m);
        if (Math.abs(a) > Trig.PI / 2) {
            dir += Trig.PI;
            a = Trig.turn(dir, k.m);
            side = -side;
        }
        float into = -a * side;                                    // больше нуля — едем в стену
        if (into <= 0 || k.v < 0) {
            if (k.v < 0) k.v *= 0.5F;
            return;
        }
        if (into > 0.80F && k.v > 5) {
            float rx = w.mix(w.rx, k.t), rz = w.mix(w.rz, k.t), in = k.lat > 0 ? -5 : 5;
            if (real) ev.wall(k, k.v);
            k.v *= 0.42F;
            k.px += rx * in;
            k.pz += rz * in;
            k.m = dir + a * 0.25F;
            k.h = k.m;
            k.drift = 0;
            k.spark = 0;
        } else {
            if (real && into > 0.12F) ev.wall(k, into * 4);
            k.v *= 1 - Math.min(0.05F, into * 0.06F);
            k.m = dir + a * 0.12F;
            k.h += Trig.turn(k.h, k.m) * (k.drift != 0 ? 0.05F : 0.18F);
        }
    }

    /** Высота: едем по земле, взлетаем с трамплина, приземляемся, падаем в пустоту. */
    private void fall(Kart k, boolean real) {
        float g = course.ground(k.way, k.t, k.lat), pull = GRAVITY * course.gravity;
        if (k.air) {
            k.vy -= pull * DT;
            k.y += k.vy * DT;
            k.airT++;
            if (g > Course.HOLE && k.y <= g && k.y > g - 1.3F) {
                float hard = -k.vy;
                k.y = g;
                k.air = false;
                k.vy = 0;
                if (k.airT > 12 && real) ev.land(k, hard);
                if (k.trick > 0) {
                    k.trick = 0;
                    if (k.hurt == 0) {
                        k.boost = Math.max(k.boost, 50);
                        if (real) ev.boost(k, 5);
                    }
                }
                k.ramped = false;
            } else {
                Way w = course.ways[k.way];
                if (k.y < w.mix(w.y, k.t) - 4.5F) drop(k, real);
            }
            return;
        }
        if (g <= Course.HOLE) {
            k.air = true;
            k.ramped = true;
            k.airT = 0;
            return;
        }
        float ny = k.y + (k.vy - pull * DT) * DT;
        if (ny > g + 0.08F && k.vy > 1.6F) {
            k.air = true;
            k.ramped = true;
            k.airT = 0;
            k.y = ny;
            k.vy -= pull * DT;
            return;
        }
        float up = (g - k.y) / DT;
        k.vy = Math.max(-9, Math.min(9, up));
        k.y = g;
    }

    /** Свалился: пузырь отнесёт на дорогу чуть позади. */
    private void drop(Kart k, boolean real) {
        if (k.hurt == Kart.FALL) return;
        k.hurt = Kart.FALL;
        k.hurtT = BACK_T;
        k.drift = k.spark = k.trick = k.boost = 0;
        k.vac = 0;
        k.v = k.steer = k.px = k.pz = 0;
        Way w = course.main;
        float t = w.wrap(course.along(k.way, k.t) / w.ds);
        if (k.way != 0) t = course.ways[k.way].a / w.ds;
        for (int i = 0; i < 90; i++) {                             // назад, пока впереди не хватит места на разгон
            t = w.wrap(t - 1);
            boolean clear = true;
            for (int j = -3; j < 17 && clear; j++) clear = !w.gap[w.at((int) t + j)];
            if (clear) break;
        }
        float s = t * w.ds, d = s - course.along(k.way, k.t);
        if (d > course.len / 2) d -= course.len;
        else if (d < -course.len / 2) d += course.len;
        k.prog += d;
        k.way = 0;
        k.t = t;
        k.lat = 0;
        k.backX = w.px(t, 0);
        k.backZ = w.pz(t, 0);
        k.backY = course.ground(0, t, 0);
        k.backH = w.yaw(t);
        if (real) {
            lose(k, 3);
            ev.hurt(k, Kart.FALL, -1, false);
        }
    }

    private void rescue(Kart k, boolean real) {
        k.hurtT--;
        if (k.hurtT > BACK_T - 26) {                               // ещё падает
            k.vy -= GRAVITY * course.gravity * DT;
            k.y += k.vy * DT;
            return;
        }
        if (k.hurtT == BACK_T - 26) {
            k.x = k.x0 = k.backX;
            k.z = k.z0 = k.backZ;
            k.y = k.y0 = k.backY + 5;
            k.h = k.h0 = k.m = k.backH;
            k.vy = 0;
            if (real) ev.back(k);
        }
        float u = Math.max(0, k.hurtT) / (float) (BACK_T - 26);
        k.y = k.backY + 5 * u * u;
        if (k.hurtT <= 0) {
            k.hurt = 0;
            k.safe = SAFE_T;
            k.air = false;
            k.y = k.backY;
        }
    }

    /** Внутри кротовой норы карт несёт сам. */
    private void tube(Kart k, boolean real) {
        Way w = course.ways[k.way];
        float was = course.along(k.way, k.t);
        if (!k.tube) {
            k.tube = true;
            if (real) ev.tube(k, true);
        }
        k.v = 33;
        k.t += k.v * DT / w.ds;
        k.lat *= 0.93F;
        k.drift = k.spark = 0;
        k.air = false;
        k.hurt = 0;
        k.safe = Math.max(k.safe, 40);
        boolean end = k.t >= w.n - 1.5F;
        k.x = w.px(k.t, k.lat);
        k.z = w.pz(k.t, k.lat);
        k.h = k.m = w.yaw(k.t);
        k.y = w.mix(w.y, k.t);
        float now = course.along(k.way, k.t);
        if (end) {
            back(k, k.x, k.z);
            now = course.along(0, k.t);
            k.v = 24;
            k.boost = 40;
            k.tube = false;
            if (real) ev.tube(k, false);
        }
        k.prog += now - was;
    }

    /** Пылесос везёт сам, быстро и по лучшей линии. */
    private void vacuum(Kart k, boolean real) {
        if (k.hurt != 0) k.hurt = 0;
        Way w = course.ways[k.way];
        float was = course.along(k.way, k.t);
        k.v = 27;
        k.t += k.v * DT / w.ds;
        if (w.closed) k.t = w.wrap(k.t);
        else if (k.t >= w.n - 1.5F) {
            k.t = w.n - 1.5F;
            back(k, w.px(k.t, 0), w.pz(k.t, 0));
            w = course.main;
        }
        k.lat += Math.max(-0.10F, Math.min(0.10F, w.mix(w.line, k.t) - k.lat));
        k.x = w.px(k.t, k.lat);
        k.z = w.pz(k.t, k.lat);
        k.h = k.m = w.yaw(k.t);
        k.drift = k.spark = k.flat = k.laser = 0;
        float g = course.ground(k.way, k.t, k.lat);
        k.y += ((g > Course.HOLE ? g : w.mix(w.y, k.t)) + 0.25F - k.y) * 0.3F;
        k.air = false;
        k.vy = 0;
        float now = course.along(k.way, k.t), d = now - was;
        if (d < -course.len / 2) d += course.len;
        k.prog += d;
        k.safe = 60;
        if (--k.vac <= 0) {
            if (g <= Course.HOLE) k.vac = 1;                       // над пропастью не бросаем
            else {
                k.air = true;
                k.ramped = false;
                k.airT = 0;
                k.v = 20;
            }
        }
        if (real) for (Kart o : karts) {
            if (o == k || o.out || o.vac > 0 || Math.abs(o.y - k.y) > 1.5F) continue;
            float dx = o.x - k.x, dz = o.z - k.z;
            if (dx * dx + dz * dz < 2.2F) hurt(o, Kart.FLIP, k.seat);
        }
    }

    // ------------------------------------------------------------------ беды
    /** Обидеть карт; false — ему всё равно. */
    boolean hurt(Kart k, int type, int by) {
        if (k.out || k.done || k.safe > 0 || k.hurt != 0 || k.vac > 0 || k.tube) return false;
        if (k.shield > 0) {
            k.shield = 0;
            k.safe = 50;
            ev.hurt(k, type, by, true);
            return false;
        }
        k.hurt = type;
        k.hurtT = type == Kart.SPIN ? SPIN_T : type == Kart.FLIP ? FLIP_T : SQUASH_T;
        k.drift = k.spark = k.boost = k.trick = 0;
        k.laser = 0;
        k.hits++;
        if (type == Kart.FLIP) {
            k.vy = 7.5F;
            k.air = true;
            k.ramped = false;
            k.airT = 0;
        }
        if (by >= 0 && by != k.seat && mode == Mode.BOMB && by == holder) pass(karts[by], k);
        ev.hurt(k, type, by, false);
        lose(k, mode == Mode.FISH ? 5 : 3);
        return true;
    }

    /** Рыбки рассыпаются; в «Рыбном дожде» их можно подобрать. */
    private void lose(Kart k, int n) {
        n = Math.min(n, k.fish);
        if (n <= 0) return;
        k.fish -= n;
        ev.lost(k, n);
        if (mode == Mode.FISH) for (int i = 0; i < n; i++) scatter(k.way, k.t + random(9) - 2, k.lat + (random(41) - 20) / 10F, 12 * HZ);
    }

    private void scatter(int way, float t, float lat, int life) {
        Way w = course.ways[way];
        t = w.closed ? w.wrap(t) : Math.max(1, Math.min(w.n - 2, t));
        float max = w.hw[w.at(Math.round(t))] - 0.4F;
        lat = Math.max(-max, Math.min(max, lat));
        if (course.ground(way, t, lat) <= Course.HOLE || puddles.size() > 70) return;
        Puddle p = put(way, t, lat);
        p.fish = true;
        p.life = life;
        p.owner = -1;
    }

    private Puddle put(int way, float t, float lat) {
        Way w = course.ways[way];
        Puddle p = new Puddle();
        p.way = way;
        p.t = t;
        p.lat = lat;
        p.x = w.px(t, lat);
        p.z = w.pz(t, lat);
        p.y = course.ground(way, t, lat);
        puddles.add(p);
        return p;
    }

    // ------------------------------------------------------------------ что лежит и ходит по дороге
    private void items() {
        for (int i = 0; i < boxWait.length; i++) if (boxWait[i] > 0) boxWait[i]--;
        for (int i = 0; i < fishWait.length; i++) if (fishWait[i] > 0) fishWait[i]--;
        for (int i = puddles.size() - 1; i >= 0; i--) if (++puddles.get(i).age > puddles.get(i).life) puddles.remove(i);
        if (mode == Mode.FISH && tick % 100 == 0) {                // рыбный дождь
            float t = random(course.main.n), lat = (random(41) - 20) / 10F;
            for (int i = 0; i < 5; i++) scatter(0, t + i * 1.8F, lat, 20 * HZ);
        }
        for (Hazard h : course.hazards) if (h.type == Hazard.SLAM) {
            int c = h.clock(tick);
            if (c == 0) ev.slam(h, false);
            else if (c == Hazard.WARN) ev.slam(h, true);
        }
    }

    private static boolean near(float s, float at, float reach, float len) {
        float d = Math.abs(s - at);
        return d < reach || d > len - reach;
    }

    /** Всё, чего карт касается на дороге. */
    private void touch(Kart k) {
        if (k.hurt == Kart.FALL || k.tube) return;
        Way w = course.ways[k.way];
        float s = k.t * w.ds;
        boolean low = k.y < w.mix(w.y, k.t) + 1.6F;
        if (!k.air && k.can()) for (Spot p : course.pads) {
            if (p.way() != k.way || k.boost > 30 || Math.abs(k.lat - p.lat()) > 1.0F || s < p.s() - 0.3F || s > p.s() + 2.1F) continue;
            k.boost = Math.max(k.boost, 52);
            ev.boost(k, 0);
        }
        if (low && k.hurt == 0) {
            if (!k.done && mode != Mode.TRIAL) for (int i = 0; i < boxWait.length; i++) {
                Spot b = course.boxes[i];
                if (boxWait[i] > 0 || b.way() != k.way || Math.abs(k.lat - b.lat()) > 0.85F || !near(s, b.s(), 0.9F, w.len)) continue;
                boxWait[i] = BOX_BACK;
                ev.box(k, i);
                if (k.item == Item.NONE && k.roulette == 0) k.roulette = ROULETTE_T;
            }
            for (int i = 0; i < fishWait.length; i++) {
                Spot f = course.fish[i];
                if (fishWait[i] > 0 || f.way() != k.way || Math.abs(k.lat - f.lat()) > 0.85F || !near(s, f.s(), 0.85F, w.len)) continue;
                fishWait[i] = mode == Mode.FISH ? 420 : FISH_BACK;
                k.fish++;
                ev.fish(k, i);
            }
            for (int i = puddles.size() - 1; i >= 0; i--) {
                Puddle p = puddles.get(i);
                float dx = p.x - k.x, dz = p.z - k.z;
                if (Math.abs(p.y - k.y) > 1.3F) continue;
                if (p.fish) {
                    if (dx * dx + dz * dz > 0.95F || p.age < 25) continue;
                    puddles.remove(i);
                    k.fish++;
                    ev.fish(k, -1);
                } else if (dx * dx + dz * dz < 0.90F && !k.air && (p.owner != k.seat || p.age > 45)) {
                    if (k.vac == 0 && k.safe == 0) {
                        puddles.remove(i);
                        ev.splash(p);
                        hurt(k, Kart.SPIN, p.owner);
                    }
                }
            }
        }
        if (k.roulette > 0 && --k.roulette == 0) {
            deal(k);
            ev.got(k, k.item);
        }
        for (Hazard h : course.hazards) meet(k, h, w, s);
    }

    private void meet(Kart k, Hazard h, Way w, float s) {
        if (h.way != k.way || !h.here(tick)) return;
        float high = k.y - w.mix(w.y, k.t);
        switch (h.type) {
            case Hazard.CROSS -> {
                float l = h.lat(tick), tail = h.v > 0 ? h.len : 0;
                if (high < 1.6F && near(s, h.s, h.r + 0.45F, w.len) && k.lat < l + h.r + 0.4F && k.lat > l - tail - h.r - 0.4F) hurt(k, h.v > 0 ? Kart.FLIP : Kart.SPIN, -1);
            }
            case Hazard.SLAM -> {
                int c = h.clock(tick);
                if (c < Hazard.WARN || !near(s, h.s, h.r + 0.35F, w.len) || Math.abs(k.lat - h.lat(tick)) > h.r + 0.3F) return;
                if (c < Hazard.WARN + Hazard.HIT) {
                    if (high < 2) hurt(k, course.index == 4 ? Kart.FLIP : Kart.SQUASH, -1);
                } else if (high < 1.4F && k.vac == 0 && k.hurt == 0) {          // лапа ещё лежит — в неё упираются
                    float d = s - h.s;
                    k.v = Math.min(k.v, 4);
                    k.px += Trig.sin(w.yaw(k.t)) * (d < 0 ? 0.9F : -0.9F);
                    k.pz += Trig.cos(w.yaw(k.t)) * (d < 0 ? 0.9F : -0.9F);
                }
            }
            case Hazard.ROLL -> {
                if (high < 2 && near(s, h.s(tick), h.r + 0.35F, w.len) && Math.abs(k.lat - h.lat(tick)) < h.r + 0.35F) hurt(k, Kart.FLIP, -1);
            }
            default -> {
                float edge = w.hw[w.at(Math.round(k.t))] + 1.3F - h.wave(tick) * h.amp;
                if (s > h.s && s < h.s1 && k.lat > edge && high < 0.5F && k.vac == 0) {
                    if (k.boost == 0) k.v *= 0.975F;
                    k.px -= w.mix(w.rx, k.t) * 0.35F;
                    k.pz -= w.mix(w.rz, k.t) * 0.35F;
                }
            }
        }
    }

    /** Карты толкаются: тяжёлый отпихивает лёгкого. */
    private void bumps() {
        for (int i = 0; i < SEATS; i++) {
            Kart a = karts[i];
            if (a.out || a.hurt == Kart.FALL || a.tube || a.vac > 0) continue;
            for (int j = i + 1; j < SEATS; j++) {
                Kart b = karts[j];
                if (b.out || b.hurt == Kart.FALL || b.tube || b.vac > 0 || mode == Mode.TRIAL || Math.abs(a.y - b.y) > 1.2F) continue;
                float dx = b.x - a.x, dz = b.z - a.z, d2 = dx * dx + dz * dz;
                if (d2 >= 4 * R * R) continue;
                float d = (float) Math.sqrt(d2);
                if (d < 1e-3F) {
                    dx = 0.01F * (i + 1);
                    dz = 0;
                    d = dx;
                }
                float nx = dx / d, nz = dz / d, ma = a.weight() * (a.boost > 0 ? 1.4F : 1), mb = b.weight() * (b.boost > 0 ? 1.4F : 1), sum = ma + mb;
                float vax = -Trig.sin(a.m) * a.v + a.px, vaz = -Trig.cos(a.m) * a.v + a.pz, vbx = -Trig.sin(b.m) * b.v + b.px, vbz = -Trig.cos(b.m) * b.v + b.pz;
                float rel = (vax - vbx) * nx + (vaz - vbz) * nz, in = 2 * R - d;
                push(a, -nx, -nz, in * 6 + Math.max(0, rel) * 0.75F, mb / sum);
                push(b, nx, nz, in * 6 + Math.max(0, rel) * 0.75F, ma / sum);
                if (rel > 1.2F) ev.bump(a, b, rel);
                if (mode == Mode.BOMB && (holder == a.seat || holder == b.seat)) pass(karts[holder], holder == a.seat ? b : a);
            }
        }
    }

    private static void push(Kart k, float nx, float nz, float f, float share) {
        k.px = Math.max(-9, Math.min(9, k.px + nx * f * share * 1.6F));
        k.pz = Math.max(-9, Math.min(9, k.pz + nz * f * share * 1.6F));
    }

    private int passed = -99;

    private void pass(Kart from, Kart to) {
        if (tick - passed < 50 || to.out || to.safe > 0 && to.hurt == 0 && tick - passed < 90) return;
        passed = tick;
        holder = to.seat;
        from.boost = Math.max(from.boost, 40);
        ev.pass(from, to);
    }

    /** Попутный ветер: проехал чуть-чуть прямо за соперником — рывок. */
    private void drafts() {
        for (Kart a : karts) {
            if (a.out || !a.can() || a.v < 12 || a.air || a.tube || a.vac > 0) {
                a.draft = Math.max(0, a.draft - 2);
                continue;
            }
            boolean on = false;
            float fx = -Trig.sin(a.m), fz = -Trig.cos(a.m);
            for (Kart b : karts) {
                if (b == a || b.out || b.v < 9 || mode == Mode.TRIAL) continue;
                float dx = b.x - a.x, dz = b.z - a.z, along = dx * fx + dz * fz;
                if (along > 1.2F && along < 7 && Math.abs(dx * fz - dz * fx) < 0.85F && Math.abs(b.y - a.y) < 1.5F) on = true;
            }
            a.draft = on ? a.draft + 1 : Math.max(0, a.draft - 2);
            if (a.draft >= 80) {
                a.draft = 0;
                a.boost = Math.max(a.boost, 46);
                ev.boost(a, 7);
            }
        }
    }

    // ------------------------------------------------------------------ предметы
    /** Сколько жребиев у предмета на каждом месте: лидеру — защита, отставшим — сила. Порядок — как в {@link Item}. */
    private static final int[][] ODDS = {
            {0, 26, 0, 34, 14, 26, 0, 0, 0, 0, 0}, {0, 26, 10, 20, 16, 14, 8, 4, 0, 2, 0}, {0, 20, 16, 12, 16, 10, 10, 8, 0, 6, 4},
            {0, 14, 16, 8, 14, 6, 12, 10, 3, 9, 10}, {0, 8, 14, 4, 12, 4, 10, 12, 10, 10, 16}, {0, 4, 10, 0, 10, 2, 8, 10, 24, 10, 22}};

    private void deal(Kart k) {
        int n = alive(), p = n <= 1 ? 2 : Math.round(k.place * 5F / (n - 1));
        int[] w = ODDS[Math.max(0, Math.min(5, p))];
        int sum = 0;
        for (int i = 1; i < w.length; i++) sum += odds(i, w[i]);
        int r = random(Math.max(1, sum)), i = 1;
        while (i < w.length - 1 && (r -= odds(i, w[i])) >= 0) i++;
        k.item = Item.values()[i];
        k.uses = k.item == Item.YARN3 || k.item == Item.NIP3 ? 3 : 1;
    }

    private int odds(int item, int w) {
        Item i = Item.values()[item];
        if ((mode == Mode.BOMB || mode == Mode.FISH) && (i == Item.VAC || i == Item.LASER)) return w / 3;
        if (i == Item.VAC && tick < 15 * HZ) return 0;             // в самом начале все рядом: пылесос был бы нечестным
        return w;
    }

    private void use(Kart k, boolean back) {
        if (k.item == Item.NONE || k.roulette > 0 || k.done || k.vac > 0 || k.tube || k.out) return;
        Item i = k.item;
        if (i == Item.LASER && prey(k) == null) return;
        if (--k.uses <= 0) k.item = Item.NONE;
        ev.use(k, i);
        switch (i) {
            case YARN, YARN3 -> yarn(k, back);
            case MOUSE -> mouse(k);
            case MILK -> milk(k);
            case NIP, NIP3 -> {
                k.boost = Math.max(k.boost, 88);
                ev.boost(k, 4);
            }
            case BOX -> k.shield = SHIELD_T;
            case MEOW -> meow(k);
            case LASER -> {
                Kart o = prey(k);
                if (o.shield > 0) {
                    o.shield = 0;
                    o.safe = 40;
                    ev.hurt(o, Kart.SPIN, k.seat, true);
                } else o.laser = LASER_T;
            }
            case VAC -> {
                k.vac = VAC_T;
                k.hurt = 0;
                k.air = false;
            }
            default -> {}
        }
    }

    /** Кому светить лазером: лидеру, а если это мы сами — тому, кто сразу за нами. */
    Kart prey(Kart k) {
        for (int s : order) {
            Kart o = karts[s];
            if (o != k && !o.out && !o.done && o.vac == 0) return o;
        }
        return null;
    }

    private Shot shot(Kart k, Item kind) {
        Shot s = new Shot(kind, k.seat);
        s.x = s.x0 = k.x;
        s.y = s.y0 = k.y;
        s.z = s.z0 = k.z;
        s.way = k.way;
        s.t = k.t;
        s.lat = k.lat;
        shots.add(s);
        return s;
    }

    private void yarn(Kart k, boolean back) {
        Shot s = shot(k, Item.YARN);
        float a = back ? k.h + Trig.PI : k.h, v = back ? 15 : Math.max(25, k.v + 9);
        s.vx = -Trig.sin(a) * v;
        s.vz = -Trig.cos(a) * v;
        s.x += s.vx * 0.045F;
        s.z += s.vz * 0.045F;
    }

    private void mouse(Kart k) {
        Shot s = shot(k, Item.MOUSE);
        for (int i = k.place - 1; i >= 0; i--) {
            Kart o = karts[order[i]];
            if (o.out || o.done) continue;
            s.target = o.seat;
            break;
        }
    }

    private void milk(Kart k) {
        Way w = course.ways[k.way];
        float t = w.closed ? w.wrap(k.t - 1.6F / w.ds) : Math.max(0.5F, k.t - 1.6F / w.ds);
        if (course.ground(k.way, t, k.lat) <= Course.HOLE) return;
        int n = 0;
        for (Puddle p : puddles) if (!p.fish) n++;
        if (n >= 10) for (int i = 0; i < puddles.size(); i++) if (!puddles.get(i).fish) {
            puddles.remove(i);
            break;
        }
        Puddle p = put(k.way, t, k.lat);
        p.life = 40 * HZ;
        p.owner = k.seat;
    }

    /** «Мяу» на всю трассу: рядом всех закручивает, клубки и лужи сдувает. */
    private void meow(Kart k) {
        for (Kart o : karts) {
            if (o == k || o.out || Math.abs(o.y - k.y) > 3) continue;
            float dx = o.x - k.x, dz = o.z - k.z;
            if (dx * dx + dz * dz < MEOW_R * MEOW_R) hurt(o, Kart.SPIN, k.seat);
        }
        for (Shot s : shots) if (s.owner != k.seat && dist(s.x - k.x, s.z - k.z) < MEOW_R) kill(s);
        for (int i = puddles.size() - 1; i >= 0; i--) {
            Puddle p = puddles.get(i);
            if (!p.fish && dist(p.x - k.x, p.z - k.z) < MEOW_R) puddles.remove(i);
        }
    }

    private static float dist(float a, float b) {
        return (float) Math.sqrt(a * a + b * b);
    }

    private void kill(Shot s) {
        if (s.dead) return;
        s.dead = true;
        ev.gone(s);
    }

    private void shots() {
        for (int i = shots.size() - 1; i >= 0; i--) {
            Shot s = shots.get(i);
            s.x0 = s.x;
            s.y0 = s.y;
            s.z0 = s.z;
            s.age++;
            if (!s.dead) {
                if (s.kind == Item.MOUSE) run(s);
                else roll(s);
            }
            if (!s.dead) for (Kart k : karts) {
                if (k.out || k.done || k.seat == s.owner && s.age < 40 || Math.abs(k.y - s.y) > 1.5F || k.hurt == Kart.FALL || k.tube) continue;
                float dx = k.x - s.x, dz = k.z - s.z;
                if (dx * dx + dz * dz > 1.05F) continue;
                hurt(k, Kart.SPIN, s.owner);
                kill(s);
                break;
            }
            if (s.dead) shots.remove(i);
        }
    }

    /** Клубок катится и отскакивает от стен. */
    private void roll(Shot s) {
        s.x += s.vx * DT;
        s.z += s.vz * DT;
        Way w = course.ways[s.way];
        s.t = w.find(s.x, s.z, s.t, 3);
        s.lat = w.lat(s.x, s.z, s.t);
        if (s.way != 0 && (s.t <= 0.02F || s.t >= w.n - 1.02F)) {
            s.t = course.main.find(s.x, s.z, course.main.wrap(course.along(s.way, s.t) / course.main.ds), 26);
            s.way = 0;
            w = course.main;
            s.lat = w.lat(s.x, s.z, s.t);
        }
        float lim = w.limit(s.t, s.lat > 0) - 0.3F;
        if (Math.abs(s.lat) > lim && !w.free(w.at(Math.round(s.t)), s.lat)) {
            float side = s.lat > 0 ? 1 : -1, nx = w.mix(w.rx, s.t) * side, nz = w.mix(w.rz, s.t) * side, in = s.vx * nx + s.vz * nz, over = Math.abs(s.lat) - lim;
            s.x -= nx * over;
            s.z -= nz * over;
            s.lat = side * lim;
            if (in > 0) {
                s.vx -= 2 * in * nx;
                s.vz -= 2 * in * nz;
                if (++s.bounces > 6) kill(s);
                else ev.bounce(s);
            }
        }
        float g = course.ground(s.way, s.t, s.lat);
        if (g <= Course.HOLE || s.age > 6 * HZ) kill(s);
        else s.y += (g - s.y) * 0.5F;
    }

    /** Мышка бежит по дороге за тем, кто впереди. */
    private void run(Shot s) {
        Way w = course.ways[s.way];
        Kart o = s.target >= 0 ? karts[s.target] : null;
        if (o != null && (o.out || o.done)) o = null;
        float v = 24.5F * fast;
        if (o != null) {
            float gap = o.t * course.ways[o.way].ds - s.t * w.ds;
            if (o.way != s.way) gap = course.along(o.way, o.t) - course.along(s.way, s.t);
            if (gap < -course.len / 2) gap += course.len;
            if (gap > course.len / 2) gap -= course.len;
            if (gap < 16) {                                          // совсем рядом — напрямик
                float dx = o.x - s.x, dz = o.z - s.z, d = dist(dx, dz);
                if (o.way != s.way && Math.abs(gap) < 3 && d < 12) {
                    s.way = o.way;
                    s.t = o.t;
                    w = course.ways[s.way];
                }
                float want = o.lat - s.lat;
                s.lat += Math.max(-0.14F, Math.min(0.14F, want));
                if (gap < -3) o = null;
            } else s.lat += Math.max(-0.08F, Math.min(0.08F, w.mix(w.line, s.t) - s.lat));
        } else s.lat += Math.max(-0.08F, Math.min(0.08F, w.mix(w.line, s.t) - s.lat));
        s.t += v * DT / w.ds;
        if (w.closed) s.t = w.wrap(s.t);
        else if (s.t >= w.n - 1.5F) {
            s.t = course.main.wrap(w.b / course.main.ds);
            s.way = 0;
            w = course.main;
        }
        s.x = w.px(s.t, s.lat);
        s.z = w.pz(s.t, s.lat);
        float g = course.ground(s.way, s.t, s.lat);
        s.y += ((g > Course.HOLE ? g : w.mix(w.y, s.t)) - s.y) * 0.5F;
        if (s.age > 9 * HZ || s.target >= 0 && o == null && s.age > 60) kill(s);
    }

    // ------------------------------------------------------------------ места и правила
    /** Кто впереди: финишировавшие по порядку, потом кто дальше уехал (или у кого больше рыбок). */
    private boolean ahead(Kart a, Kart b) {
        if (a.out != b.out) return b.out;
        if (a.out) return a.finish != b.finish ? a.finish > b.finish : a.seat < b.seat;
        if (mode == Mode.FISH) return a.fish != b.fish ? a.fish > b.fish : a.prog != b.prog ? a.prog > b.prog : a.seat < b.seat;
        if (a.done != b.done) return a.done;
        if (a.done) return a.finish != b.finish ? a.finish < b.finish : a.prog != b.prog ? a.prog > b.prog : a.seat < b.seat;
        return a.prog != b.prog ? a.prog > b.prog : a.seat < b.seat;
    }

    private void rank() {
        for (int i = 1; i < SEATS; i++) {
            int s = order[i], j = i - 1;
            while (j >= 0 && ahead(karts[s], karts[order[j]])) {
                order[j + 1] = order[j];
                j--;
            }
            order[j + 1] = s;
        }
        for (int i = 0; i < SEATS; i++) karts[order[i]].place = i;
    }

    /**
     * Боты держатся вокруг лучшего человека, чтобы всегда было кого догонять и от кого уходить: первому боту положено быть
     * чуть впереди, последнему — чуть позади. Котята поддаются заметно, гонщики — почти нет.
     */
    private static final float[][] GOAL = {{0, -8, -18, -28, -40}, {18, 6, -6, -16, -28}, {8, 0, -8, -16, -24}};
    private static final float[] EASE = {0.36F, 0.28F, 0.10F}, PUSH = {0.03F, 0.03F, 0.01F};

    private void pace() {
        float man = Float.NEGATIVE_INFINITY;
        for (Kart k : karts) if (!k.out && !k.done && bots[k.seat] == null) man = Math.max(man, k.prog);
        boolean near = man > Float.NEGATIVE_INFINITY && (laps() || mode == Mode.KNOCK);
        int n = 0;
        for (int s : order) {
            Kart k = karts[s];
            if (bots[s] == null || k.out) continue;
            float want = bots[s].speed();
            if (near) {
                float d = k.prog - man - GOAL[level][Math.min(4, n++)];
                want *= d > 0 ? 1 - Math.min(EASE[level], d * EASE[level] * 0.045F) : 1 + Math.min(PUSH[level], -d * 0.0012F);
            }
            k.pace += (want - k.pace) * 0.1F;
        }
    }

    private void rules() {
        for (Kart k : karts) {
            if (k.out || k.done) continue;
            int lap = (int) Math.floor(k.prog / course.len), was = k.finish;
            if (laps() && lap >= laps) {
                k.done = true;
                k.finish = tick;
                if (bots[k.seat] == null) auto[k.seat] = new Bot(this, k, 1);
                finished++;
                rank();
                ev.finish(k);
            } else if (lap > was && lap > 0) {
                k.finish = lap;                                      // пока едет, здесь — сколько кругов уже объявлено
                ev.lap(k, lap + 1);
            }
            float along = Trig.turn(course.ways[k.way].yaw(k.t), k.m);
            k.wrong = Math.abs(along) > 1.9F && k.v > 3 && k.can() ? k.wrong + 1 : 0;
        }
        switch (mode) {
            case KNOCK -> {
                if (--knock <= 0 && alive() > 1) {
                    knock = KNOCK_NEXT;
                    rank();
                    Kart k = karts[order[alive() - 1]];
                    out(k);
                }
                if (alive() <= 1 && closing < 0) closing = 90;
            }
            case BOMB -> {
                if (holder >= 0 && --fuse <= 0) {
                    Kart k = karts[holder];
                    ev.boom(k);
                    out(k);
                    holder = -1;
                    fuse = 3 * HZ;
                } else if (holder < 0 && alive() > 1 && --fuse <= 0) pickHolder();
                if (alive() <= 1 && closing < 0) closing = 90;
            }
            case FISH -> {
                if (tick >= FISH_TIME && closing < 0) {
                    rank();
                    for (Kart k : karts) k.done = !k.out;
                    closing = 60;
                }
            }
            default -> {
                boolean people = false, racing = false;
                for (Kart k : karts) if (!k.out && !k.done) {
                    racing = true;
                    if (bots[k.seat] == null) people = true;
                }
                if (closing < 0 && finished > 0 && (!racing || !people)) closing = racing ? 200 : 100;
                if (closing < 0 && finished > 0 && people && tick - firstDone() > 45 * HZ) closing = 1;
            }
        }
        if (closing > 0 && --closing == 0) {
            rank();
            over = true;
            ev.over();
        }
    }

    private int firstDone() {
        int t = Integer.MAX_VALUE;
        for (Kart k : karts) if (k.done) t = Math.min(t, k.finish);
        return t;
    }

    private void out(Kart k) {
        k.out = true;
        k.finish = tick;
        ev.out(k);
        rank();
    }

    /** Контрольное число: у всех игроков должно совпасть. */
    long hash() {
        long h = tick * 31L + rng;
        for (Kart k : karts) {
            h = h * 1000003 + Float.floatToIntBits(k.x);
            h = h * 1000003 + Float.floatToIntBits(k.z);
            h = h * 1000003 + Float.floatToIntBits(k.y);
            h = h * 1000003 + Float.floatToIntBits(k.h);
            h = h * 1000003 + Float.floatToIntBits(k.v);
            h = h * 1000003 + k.fish * 64 + k.item.ordinal() * 8 + k.hurt;
        }
        return h * 1000003 + shots.size() * 100 + puddles.size();
    }
}
