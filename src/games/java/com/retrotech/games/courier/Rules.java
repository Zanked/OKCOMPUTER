package com.retrotech.games.courier;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Правила заезда: три дорожки, котик на самокате, препятствия, рыбки, бонусы, заказчики и порталы. Рисовать не умеет —
 * обо всём важном сообщает в {@link Events}. Дорога строится впереди так, чтобы всегда было где проехать.
 */
final class Rules {
    enum World { CITY, NEON, SPACE, SEA }

    enum Mode { ORDERS, ENDLESS, CHASE, FISHING }

    enum Kind { LOW, HIGH, BLOCK, LONG, CAR, SIDE, RAMP, GAP }

    enum Bonus { MAGNET, SHIELD, TURBO, DOUBLE, CLOCK, HEART }

    enum State { RUN, DONE, LOST }

    enum End { NONE, HEARTS, TIME, CAUGHT, FINISH, HUNGRY }

    interface Events {
        void jump(boolean extra);

        void land(float speed);

        void slide();

        void lane(int dir);

        void fish(Fish f);

        void bonus(Bonus b);

        /** Врезались: сердечко пропало, задело щит или турбо просто снесло препятствие. */
        void crash(Thing t, Hit how);

        void bump();

        void fell();

        void back();

        void near();

        void served(Client c, int coins, int seconds);

        void missed(Client c);

        void portal(World to);

        void turboEnd();

        void up(int mult);

        void over(End why);
    }

    enum Hit { HEART, SHIELD, SMASH }

    /** Что стоит или едет по дороге; d — передний край, считая от старта. */
    static final class Thing {
        Kind kind;
        World world;
        int lane;
        double d;
        /** Встречная машина: где мы с ней встретимся. */
        double meet;
        float len, x, phase, amp;
        /** Больше не мешает: снесли, перескочили в неё и так далее; fly — сколько секунд летит кувырком. */
        boolean hit, passed;
        float fly, fx;
    }

    static final class Fish {
        double d;
        float x, y;
        int worth;
        boolean pulled;
    }

    static final class Bubble {
        Bonus bonus;
        double d;
        float x, y;
    }

    /** Заказчик у дороги: проехать через круг на его стороне. */
    static final class Client {
        double d;
        int lane, coat, no;
        World world;
        /** 0 — ждёт, 1 — получил, 2 — проехали мимо. */
        int state;
        float t;
    }

    static final class Portal {
        double d;
        World to;
        boolean passed;
    }

    static final float LANE = 2.2F, TOP = 1.9F, RAMP = 3.2F, LONG = 7.2F, TALL = 1.55F, LOW = 0.78F, PAD = 4;
    static final float SLIDE = 0.62F, SEE = 104, MAX_MULT = 5;
    /** По картам: тяжесть, прыжок, прыжок в воздухе (0 — нельзя) и сколько он тратит воздуха. */
    private static final float[] GRAVITY = {34, 34, 18, 13.5F}, JUMP = {10.4F, 10.4F, 8.4F, 7.0F}, EXTRA = {0, 0, 7.4F, 5.6F}, COST = {0, 0, 0.5F, 0.34F}, AIRTIME = {0.61F, 0.61F, 0.93F, 1.03F};

    final Mode mode;
    final int level;
    final Perks perks;
    private final Random rnd;
    private final Events ev;
    final List<Thing> things = new ArrayList<>();
    final List<Fish> fish = new ArrayList<>();
    final List<Bubble> bubbles = new ArrayList<>();
    final List<Client> clients = new ArrayList<>();
    final List<Portal> portals = new ArrayList<>();
    /** Карта, по которой едем сейчас, и на которой строим дорогу впереди. */
    World world;
    private World ahead;
    State state = State.RUN;
    End end = End.NONE;

    // котик
    double way;
    int lane = 1;
    /** ouch — сколько ещё мигать после удара. */
    float x, y, vy, speed, slide, safe, ouch, slow, turbo, magnet, twice, air = 1, roll;
    boolean ground = true, shield, falling;
    private float fallT, wantJump, wantSlide;
    private int fromLane = 1;
    // счёт
    /** Чем кончилось у каждого заказчика по порядку: 1 — получил, 2 — проехали мимо. */
    final int[] result = new int[8];
    int hearts, maxHearts = 3, mult = 1, combo, points, catches, served, missed, hits, total;
    float time, timeMax, gap = 1, near;
    private double paid;
    // стройка
    private double next = 34, clientAt, portalAt, bubbleAt = 90, roofAt = 170;
    private int safeLane = 1, made;
    /** Показ на заставке: порталы часто, сердечки не кончаются. */
    private boolean demo;
    private final double[] busy = new double[3];

    /** Прокачка и умения котика. */
    record Perks(float magnet, float turbo, float twice, boolean shield, boolean heart, boolean generous) {
        static final Perks NONE = new Perks(7, 3.4F, 9, false, false, false);
    }

    Rules(Mode mode, World start, int level, Perks perks, Random rnd, Events ev) {
        this.mode = mode;
        this.level = level;
        this.perks = perks;
        this.rnd = rnd;
        this.ev = ev;
        world = ahead = start;
        if (perks.heart) maxHearts = 4;
        hearts = mode == Mode.CHASE || mode == Mode.FISHING ? 0 : maxHearts;
        shield = perks.shield;
        speed = pace(0);
        total = mode == Mode.ORDERS ? Math.min(8, 3 + (level + 1) / 2) : 0;
        clientAt = mode == Mode.ORDERS ? 110 : mode == Mode.FISHING ? 1e9 : 210;
        portalAt = mode == Mode.ENDLESS ? 560 : 1e9;
        if (mode == Mode.ORDERS) time = Math.max(24, 33 - level);
        if (mode == Mode.FISHING) {
            time = 60;
            next = 20;
        }
        timeMax = time;
        build();
    }

    /** Бесконечная прогулка по всем картам для заставки. */
    static Rules demo(World start, Random rnd, Events ev) {
        Rules r = new Rules(Mode.ENDLESS, start, 1, Perks.NONE, rnd, ev);
        r.demo = true;
        r.portalAt = 190;
        return r;
    }

    // ------------------------------------------------------------------ скорость и сложность
    /** Обычная скорость на таком расстоянии от старта. */
    float pace(double d) {
        float k = (float) d;
        return switch (mode) {
            case ORDERS -> Math.min(20.5F, 12 + 0.65F * (level - 1) + k / 900);
            case ENDLESS -> 12 + 11 * (1 - (float) Math.exp(-k / 2600));
            case CHASE -> 14 + 8.5F * (1 - (float) Math.exp(-k / 2200));
            case FISHING -> 13 + 6 * Math.min(1, k / 1300);
        };
    }

    /** Насколько трудно, 0..1. */
    float hard(double d) {
        float k = (float) d;
        return Math.min(1, switch (mode) {
            case ORDERS -> 0.06F + 0.10F * (level - 1) + k / 6000;
            case ENDLESS -> k / 2800;
            case CHASE -> 0.18F + k / 3000;
            case FISHING -> 0.10F + k / 3600;
        });
    }

    static float laneX(int l) {
        return (l - 1) * LANE;
    }

    static float airtime(World w) {
        return AIRTIME[w.ordinal()];
    }

    boolean over() {
        return state != State.RUN;
    }

    // ------------------------------------------------------------------ управление
    void steer(int dir) {
        if (over() || falling) return;
        int to = lane + dir;
        if (to < 0 || to > 2) return;
        fromLane = lane;
        lane = to;
        ev.lane(dir);
    }

    void jump() {
        if (!over()) wantJump = 0.16F;
    }

    void slide() {
        if (!over()) wantSlide = 0.2F;
    }

    private void controls(float dt) {
        int w = world.ordinal();
        wantJump -= dt;
        wantSlide -= dt;
        if (turbo > 0 || falling) return;
        if (wantJump > 0) {
            if (ground) {
                wantJump = 0;
                ground = false;
                slide = 0;
                vy = JUMP[w];
                ev.jump(false);
            } else if (EXTRA[w] > 0 && air >= COST[w] && vy < JUMP[w] * 0.55F && y < 3.0F) {
                wantJump = 0;
                air -= COST[w];
                vy = EXTRA[w];
                ev.jump(true);
            }
        }
        if (wantSlide > 0) {
            if (ground) {
                wantSlide = 0;
                if (slide <= 0.2F) ev.slide();
                slide = SLIDE;
            } else vy = Math.min(vy, -15);                      // в воздухе — камнем вниз, пригнётся уже на земле
        }
    }

    // ------------------------------------------------------------------ шаг
    void update(float dt) {
        if (over()) {
            coast(dt);
            return;
        }
        controls(dt);
        slow = Math.max(0, slow - dt * 0.9F);
        float want = pace(way) * (1 - 0.55F * slow) * (turbo > 0 ? 1.65F : 1);
        speed += (want - speed) * Math.min(1, dt * (turbo > 0 ? 5 : 3));
        way += speed * dt;
        move(dt);
        safe = Math.max(0, safe - dt);
        ouch = Math.max(0, ouch - dt);
        magnet = Math.max(0, magnet - dt);
        twice = Math.max(0, twice - dt);
        near = Math.max(0, near - dt);
        if (turbo > 0) {
            turbo -= dt;
            if (turbo <= 0) {
                turbo = 0;
                safe = Math.max(safe, 1.3F);
                vy = 0;
                ev.turboEnd();
            }
        }
        if (ground) air = Math.min(1, air + dt * 0.8F);
        else air = Math.min(1, air + dt * 0.12F);
        drive(dt);
        collide(dt);
        pick(dt);
        meet(dt);
        clocks(dt);
        if (way - paid >= 1) {
            int m = (int) (way - paid);
            paid += m;
            points += m;
        }
        build();
        sweep();
    }

    /** Заезд окончен: котик докатывается. */
    private void coast(float dt) {
        float to = state == State.DONE ? 5 : 0;
        speed += (to - speed) * Math.min(1, dt * 1.6F);
        way += speed * dt;
        safe = 1;
        turbo = 0;
        move(dt);
        drive(dt);
        for (Client c : clients) if (c.state > 0) c.t += dt;
        for (Thing t : things) if (t.hit) t.fly += dt;
        build();
        sweep();
    }

    private void move(float dt) {
        float to = laneX(lane), dx = to - x, step = (LANE / 0.17F) * dt;
        roll += ((Math.abs(dx) < 0.05F ? 0 : Math.signum(dx)) - roll) * Math.min(1, dt * 14);
        x = Math.abs(dx) <= step ? to : x + Math.signum(dx) * step;
        slide = Math.max(0, slide - dt);
        if (falling) {
            fallT += dt;
            vy -= 26 * dt;
            y += vy * dt;
            if (fallT > 0.75F) {                                // тарелка возвращает на дорогу
                falling = false;
                y = 2.6F;
                vy = -2;
                safe = ouch = 2.2F;
                ground = false;
                ev.back();
            }
            return;
        }
        if (turbo > 0) {
            y += (2.7F - y) * Math.min(1, dt * 7);
            vy = 0;
            ground = false;
            slide = 0;
            return;
        }
        float f = floor(way, x);
        if (ground) {
            if (f > y - 0.12F || f > -1 && y - f < 0.35F) y = f;     // едем по земле, по скату вверх и вниз
            else {                                              // дорога кончилась: край крыши или дырка
                ground = false;
                vy = 0;
            }
            return;
        }
        vy -= GRAVITY[world.ordinal()] * dt;
        y += vy * dt;
        if (y <= f && vy <= 0) {
            float s = -vy;
            y = f;
            vy = 0;
            ground = true;
            ev.land(s);
        } else if (y < -0.9F) fall();
    }

    private void fall() {
        if (safe > 0) {
            y = 0;
            vy = 0;
            ground = true;
            return;
        }
        if (shield) {
            shield = false;
            safe = 1.2F;
            y = 0;
            vy = JUMP[world.ordinal()] * 0.9F;
            ev.crash(null, Hit.SHIELD);
            return;
        }
        falling = true;
        vy = Math.max(vy, -5);
        fallT = 0;
        slide = 0;
        ev.fell();
        hurt(null);
    }

    /** Высота, на которой стоит котик: дорога, крыша, скат; далеко внизу, если под ним дырка. */
    float floor(double at, float px) {
        float f = 0;
        for (int i = 0; i < things.size(); i++) {
            Thing t = things.get(i);
            if (t.d > at + 1 || t.d + t.len < at - 0.3 || Math.abs(px - t.x) > 1.2F) continue;
            if (t.kind == Kind.LONG && y >= TOP - 0.45F && at >= t.d - 0.3) f = Math.max(f, TOP);
            else if (t.kind == Kind.RAMP && at >= t.d && y >= ramp(t, at) - 0.6F) f = Math.max(f, ramp(t, at));
            else if (t.kind == Kind.GAP && safe <= 0 && f <= 0 && at > t.d + 0.3 && at < t.d + t.len - 0.3 && Math.abs(px - t.x) < 0.95F) f = -9;
        }
        return f;
    }

    private static float ramp(Thing t, double at) {
        return TOP * (float) Math.max(0, Math.min(1, (at - t.d) / RAMP));
    }

    private void drive(float dt) {
        for (int i = 0; i < things.size(); i++) {
            Thing t = things.get(i);
            if (t.kind == Kind.CAR && !t.hit) t.d = t.meet + (t.meet - way) * 0.34;
            if (t.kind == Kind.SIDE && !t.hit) t.x = sideX(t, t.d - way);
        }
    }

    /** Где поперёк дороги будет ползун, когда до него останется rest. */
    static float sideX(Thing t, double rest) {
        return t.fx + t.amp * (float) Math.sin(rest * 0.17 + t.phase);
    }

    static float depth(Kind k) {
        return switch (k) {
            case LOW, HIGH -> 0.2F;
            case BLOCK -> 1.0F;
            case SIDE -> 0.9F;
            case CAR -> 2.4F;
            case LONG -> LONG;
            default -> 0;
        };
    }

    /** Низ и верх препятствия. */
    static float bottom(Kind k) {
        return k == Kind.HIGH ? 1.06F : 0;
    }

    static float top(Kind k) {
        return switch (k) {
            case LOW -> 0.70F;
            case HIGH -> 2.5F;
            case BLOCK -> 1.7F;
            case SIDE -> 0.52F;
            case CAR -> 1.3F;
            default -> TOP;
        };
    }

    float tall() {
        return slide > 0 ? LOW : TALL;
    }

    private void collide(float dt) {
        boolean inside = false;
        for (int i = 0; i < things.size(); i++) {
            Thing t = things.get(i);
            if (t.hit) {
                t.fly += dt;
                continue;
            }
            if (t.kind == Kind.GAP || t.kind == Kind.RAMP && !(way > t.d + 0.8 && way < t.d + RAMP && Math.abs(x - t.x) < 1.15F && y < ramp(t, way) - 0.6F)) continue;
            float dx = Math.abs(x - t.x);
            if (!t.passed && way > t.d + 0.2) {
                t.passed = true;
                if (t.kind != Kind.SIDE && t.kind != Kind.LOW && t.kind != Kind.RAMP && dx >= 1.12F && dx < 1.95F && Math.abs(laneX(lane) - x) > 0.05F && turbo <= 0 && y < 1) dodge();
            }
            if (way + 0.32 < t.d || way - 0.32 > t.d + Math.max(depth(t.kind), t.kind == Kind.RAMP ? RAMP : 0) || dx > (t.kind == Kind.SIDE ? 0.80F : 1.12F)) continue;
            if (t.kind != Kind.RAMP && (y >= top(t.kind) - (t.kind == Kind.LONG ? 0.5F : 0.02F) || y + tall() <= bottom(t.kind))) continue;
            inside = true;
            if (turbo > 0) {
                if (y < top(t.kind)) smash(t, Hit.SMASH);
                continue;
            }
            if (safe > 0 || falling) continue;
            boolean along = (t.kind == Kind.LONG || t.kind == Kind.RAMP || t.kind == Kind.CAR) && way > t.d + 0.8 && lane != fromLane && Math.abs(x - laneX(lane)) > 0.02F;
            if (along) {                                        // притёрлись боком — отбросило обратно
                int b = lane;
                lane = fromLane;
                fromLane = b;
                slow = Math.max(slow, 0.35F);
                safe = 0.25F;
                if (mode == Mode.CHASE) gap -= 0.10F;
                ev.bump();
                return;
            }
            if (shield) {
                shield = false;
                safe = 1.2F;
                smash(t, Hit.SHIELD);
                return;
            }
            smash(t, Hit.HEART);
            hurt(t);
            return;
        }
        if (inside && safe > 0) safe = Math.max(safe, 0.12F);
    }

    private void dodge() {
        near = 0.6F;
        points += 10 * mult();
        step(8);
        ev.near();
    }

    private void smash(Thing t, Hit how) {
        if (t.kind == Kind.LONG) {                              // фургон не снести — подбросило на крышу
            if (how != Hit.SMASH) {
                y = TOP;
                ground = false;
                vy = 7;
            }
        } else {
            t.hit = true;
            t.fly = 1e-3F;
            t.fx = t.x - x == 0 ? (rnd.nextBoolean() ? 1 : -1) : Math.signum(t.x - x);
        }
        ev.crash(t, how);
    }

    private void hurt(Thing t) {
        hits++;
        mult = 1;
        combo = 0;
        slow = 1;
        safe = Math.max(safe, 1.7F);
        ouch = safe;
        slide = 0;
        switch (mode) {
            case CHASE -> gap -= 0.34F;
            case FISHING -> time = Math.max(0, time - 3);
            default -> {
                if (!demo) hearts--;
                if (hearts <= 0) lose(End.HEARTS);
            }
        }
    }

    void lose(End why) {
        if (over()) return;
        state = State.LOST;
        end = why;
        ev.over(why);
    }

    /** Множитель со всеми бонусами. */
    int mult() {
        return twice > 0 ? mult * 2 : mult;
    }

    /** Серия без ошибок: каждые 25 очков серии — множитель на один больше. */
    private void step(int n) {
        combo += n;
        while (combo >= 25 && mult < MAX_MULT) {
            combo -= 25;
            mult++;
            ev.up(mult);
        }
    }

    // ------------------------------------------------------------------ рыбки, пузыри, заказчики
    private void pick(float dt) {
        float cy = y + (slide > 0 ? 0.5F : 0.85F);
        for (int i = fish.size() - 1; i >= 0; i--) {
            Fish f = fish.get(i);
            double dz = f.d - way;
            if (magnet > 0 && dz < 15 && dz > -1 && Math.abs(f.x - x) < 5.2F || f.pulled) {
                f.pulled = true;
                float k = Math.min(1, dt * 9);
                f.x += (x - f.x) * k;
                f.y += (cy - f.y) * k;
                f.d -= Math.min(Math.max(0, dz), 14 * dt);
            }
            if (Math.abs(f.d - way) < 0.75 && Math.abs(f.x - x) < 0.95F && Math.abs(f.y - cy) < 1.05F) {
                fish.remove(i);
                catches += f.worth * (twice > 0 ? 2 : 1);
                points += 5 * f.worth * mult();
                if (mode == Mode.CHASE) gap = Math.min(1, gap + 0.004F * f.worth);
                step(1);
                ev.fish(f);
            }
        }
        for (int i = bubbles.size() - 1; i >= 0; i--) {
            Bubble b = bubbles.get(i);
            if (Math.abs(b.d - way) < 0.9 && Math.abs(b.x - x) < 1.0F && Math.abs(b.y - cy) < 1.25F) {
                bubbles.remove(i);
                take(b.bonus);
            }
        }
    }

    private void take(Bonus b) {
        switch (b) {
            case MAGNET -> magnet = perks.magnet;
            case SHIELD -> shield = true;
            case TURBO -> {
                turbo = perks.turbo;
                slide = 0;
                if (mode == Mode.CHASE) gap = Math.min(1, gap + 0.20F);
                ribbon();
            }
            case DOUBLE -> twice = perks.twice;
            case CLOCK -> addTime(8);
            case HEART -> hearts = Math.min(maxHearts, hearts + 1);
        }
        ev.bonus(b);
    }

    private void addTime(int s) {
        time += s;
        timeMax = Math.max(timeMax, time);
    }

    /** Турбо летит над дорогой — там и рыбки. */
    private void ribbon() {
        double d = way + 9;
        float len = pace(way) * 1.65F * (perks.turbo - 0.4F);
        for (int i = 0; d < way + len; i++, d += 1.5) fish(d, (float) Math.sin(i * 0.16) * LANE, 3.3F, 1);
    }

    private void meet(float dt) {
        for (int i = 0; i < clients.size(); i++) {
            Client c = clients.get(i);
            if (c.state > 0) {
                c.t += dt;
                continue;
            }
            if (way < c.d - 0.9) continue;
            if (way <= c.d + 0.9 && Math.abs(x - laneX(c.lane)) < 1.25F) {
                c.state = 1;
                served++;
                int coins = 40 * mult(), bonus = perks.generous ? 10 : 5, sec = mode == Mode.ORDERS ? Math.max(9, 14 - level / 2) : 0;
                points += coins;
                catches += bonus;
                if (sec > 0) addTime(sec);
                if (mode == Mode.CHASE) gap = Math.min(1, gap + 0.15F);
                if (mult < MAX_MULT) {
                    mult++;
                    ev.up(mult);
                }
                ev.served(c, coins, sec);
                last(c);
            } else if (way > c.d + 0.9) {
                c.state = 2;
                missed++;
                ev.missed(c);
                last(c);
            }
        }
        for (Portal p : portals) if (!p.passed && way >= p.d) {
            p.passed = true;
            world = p.to;
            air = 1;
            safe = Math.max(safe, 0.6F);
            ev.portal(p.to);
        }
    }

    private void last(Client c) {
        if (c.no <= result.length) result[c.no - 1] = c.state;
        if (mode != Mode.ORDERS || served + missed < total) return;
        if (served * 2 < total) {                               // большая часть котиков осталась голодной
            lose(End.HUNGRY);
            return;
        }
        state = State.DONE;
        end = End.FINISH;
        ev.over(End.FINISH);
    }

    private void clocks(float dt) {
        if (mode == Mode.ORDERS || mode == Mode.FISHING) {
            time -= dt;
            if (time <= 0) {
                time = 0;
                if (mode == Mode.FISHING) {
                    state = State.DONE;
                    end = End.FINISH;
                    ev.over(End.FINISH);
                } else lose(End.TIME);
            }
        }
        if (mode == Mode.CHASE) {
            gap -= dt * (0.014F + 0.010F * hard(way)) * (turbo > 0 ? 0 : 1);
            if (gap <= 0) {
                gap = 0;
                lose(End.CAUGHT);
            }
        }
    }

    private void sweep() {
        double back = way - 9;
        things.removeIf(t -> t.d + Math.max(t.len, 3) < back);
        fish.removeIf(f -> f.d < back + 3);
        bubbles.removeIf(b -> b.d < back + 3);
        clients.removeIf(c -> c.d < back);
        portals.removeIf(p -> p.d < back - 20);
    }

    // ------------------------------------------------------------------ стройка дороги впереди
    /** Карта на таком расстоянии: за порталом уже следующая. */
    World worldAt(double d) {
        World w = world;
        for (Portal p : portals) if (!p.passed && d >= p.d) w = p.to;
        return w;
    }

    private void build() {
        while (next < way + SEE) section();
    }

    private Thing thing(Kind k, int l, double d) {
        Thing t = new Thing();
        t.kind = k;
        t.world = ahead;
        t.lane = l;
        t.d = t.meet = d;
        t.x = t.fx = laneX(l);
        t.len = k == Kind.RAMP ? RAMP : depth(k);
        things.add(t);
        return t;
    }

    private void fish(double d, float fx, float fy, int worth) {
        Fish f = new Fish();
        f.d = d;
        f.x = fx;
        f.y = fy;
        f.worth = worth;
        fish.add(f);
    }

    /** Время между рядами препятствий: успеть приземлиться и подумать. */
    private double pause(float h) {
        return pace(next) * (AIRTIME[ahead.ordinal()] + 0.60F - 0.26F * h);
    }

    private void section() {
        float h = hard(next);
        if (state == State.DONE || state == State.LOST || mode == Mode.ORDERS && made >= total) {      // финиш: дорога свободна
            next += 20;
            return;
        }
        if (next >= portalAt) {
            Portal p = new Portal();
            p.d = Math.ceil((next + 10) / 16) * 16;            // портал — на стыке кусков дороги
            p.to = World.values()[(ahead.ordinal() + 1) % 4];
            portals.add(p);
            line(next - 4, safeLane, 6, 1);
            ahead = p.to;
            portalAt = p.d + (demo ? 170 : 620 + 40 * rnd.nextInt(4));
            next = p.d + 24;
            return;
        }
        if (next >= clientAt) {
            client();
            return;
        }
        if (next >= roofAt && h > 0.03F) {
            roofAt = next + 190 + rnd.nextInt(120);
            roofs(h);
            return;
        }
        if (next >= bubbleAt) bubble();
        row(h);
    }

    private void client() {
        Client c = new Client();
        c.lane = safeLane == 0 ? 0 : safeLane == 2 ? 2 : rnd.nextInt(2) * 2;
        if (rnd.nextInt(3) == 0) c.lane = 2 - c.lane;
        double spot = c.lane == 0 ? 5.1 : 3.0;                  // свободное место у тротуара: между деревом и фонарём
        c.d = Math.ceil((next + 11 - spot) / 8) * 8 + spot;
        c.world = ahead;
        c.coat = rnd.nextInt(4);
        c.no = ++made;
        clients.add(c);
        for (int i = 0; i < 6; i++) fish(c.d - 12 + i * 1.6, laneX(c.lane) * Math.min(1, i / 2F) + laneX(safeLane) * Math.max(0, 1 - i / 2F), 0.75F, 1);
        safeLane = c.lane;
        next = c.d + pause(hard(next)) * 0.9;
        clientAt = next + (mode == Mode.ORDERS ? 96 + rnd.nextInt(24) : 230 + rnd.nextInt(90));
    }

    private void bubble() {
        bubbleAt = next + 105 + rnd.nextInt(60) + (mode == Mode.CHASE ? -20 : 0);
        Bubble b = new Bubble();
        int k = rnd.nextInt(100);
        b.bonus = k < 24 ? Bonus.MAGNET : k < 46 ? Bonus.SHIELD : k < 68 ? Bonus.TURBO : k < 84 ? Bonus.DOUBLE
                : mode == Mode.ORDERS || mode == Mode.FISHING ? Bonus.CLOCK : mode == Mode.ENDLESS && hearts < maxHearts ? Bonus.HEART : Bonus.TURBO;
        if (mode == Mode.ORDERS && hearts < maxHearts && k >= 74 && k < 84) b.bonus = Bonus.HEART;
        b.d = next - pause(hard(next)) * 0.45;
        b.x = laneX(safeLane);
        b.y = 0.95F;
        bubbles.add(b);
    }

    /** Линия рыбок по дорожке. */
    private void line(double d, int l, int n, int worth) {
        for (int i = 0; i < n; i++) fish(d + i * 1.5, laneX(l), 0.75F, worth);
    }

    /** Дуга рыбок над барьером: по ней видно, где прыгать. */
    private void arc(double d, int l) {
        float r = pace(d) * AIRTIME[ahead.ordinal()] * 0.5F, top = ahead == World.SPACE ? 1.85F : 1.55F;
        for (int i = -2; i <= 2; i++) {
            float t = i / 2.6F;
            fish(d + t * r, laneX(l), 0.80F + top * (1 - t * t), 1);
        }
    }

    /** Обычный ряд: одна дорожка точно проходима (может, с прыжком или подкатом), остальные — как повезёт. */
    private void row(float h) {
        double d = next;
        int s = Math.max(0, Math.min(2, safeLane + (rnd.nextInt(100) < 58 ? rnd.nextBoolean() ? 1 : -1 : 0)));
        if (s == 1 && busy[0] < d && busy[2] < d && rnd.nextInt(3) == 0) s = safeLane;
        for (int i = 0; i < 3 && busy[s] > d; i++) s = Math.max(0, Math.min(2, safeLane + i - 1));
        if (busy[s] > d) s = safeLane;
        int act = rnd.nextInt(100);
        boolean rush = mode == Mode.FISHING;
        Kind own = busy[s] > d ? null : act < 34 + 16 * h ? ahead == World.SPACE && rnd.nextInt(3) > 0 ? Kind.GAP : Kind.LOW : act < 52 + 22 * h ? Kind.HIGH : null;
        put(own, s, d, h);
        int filled = 0;
        for (int l = 0; l < 3; l++) {
            if (l == s || busy[l] > d || rnd.nextFloat() > 0.42F + 0.5F * h) continue;
            int k = rnd.nextInt(100);
            Kind q = k < 34 ? Kind.BLOCK : k < 52 ? Kind.LOW : k < 66 ? Kind.HIGH : k < 82 ? Kind.CAR : ahead == World.SPACE ? Kind.GAP : Kind.BLOCK;
            if (h < 0.05F && q == Kind.CAR) q = Kind.BLOCK;
            put(q, l, d, h);
            filled++;
        }
        if (filled == 0 && own == null && h > 0.02F) {              // ряд вышел пустым: пусть кто-нибудь ползает поперёк
            Thing t = thing(Kind.SIDE, 1, d);
            t.amp = LANE;
            t.fx = 0;
            t.phase = rnd.nextFloat() * 6.28F;
            t.x = sideX(t, d - way);
        }
        double gap = pause(h);
        if (own == Kind.LOW || own == Kind.GAP) arc(own == Kind.GAP ? d + 2 : d, s);
        else if (own == Kind.HIGH) line(d - 1.5, s, 3, 1);
        else if (rnd.nextInt(100) < (rush ? 90 : 55)) line(d - 2, s, 4, 1);
        if (rush) {
            int n = (int) ((gap - 3) / 1.5);                    // рыбный дождь: полосы от ряда до ряда, одна дорожка отдыхает
            int rest = rnd.nextInt(3);
            for (int l = 0; l < 3; l++) if (l != rest && busy[l] < d) line(d + 2.4, l, n, 1);
            if (rnd.nextInt(3) == 0) fish(d + gap * 0.5, laneX(rnd.nextInt(3)), 2.1F, 5);
        } else if (rnd.nextInt(100) < 40) line(d + gap * 0.4, s, 3, rnd.nextInt(14) == 0 ? 5 : 1);
        safeLane = s;
        next = d + gap;
    }

    private void put(Kind k, int l, double d, float h) {
        if (k == null) return;
        if (k == Kind.GAP) {                                    // дырка — на месте целой плиты
            double c = Math.floor(d / PAD) * PAD;
            Thing t = thing(k, l, c);
            t.len = PAD;
            return;
        }
        thing(k, l, d);
        if (k == Kind.CAR) busy[l] = Math.max(busy[l], d + 26);  // за машиной её дорожка свободна: она оттуда едет
    }

    /** Езда по крышам: на одной дорожке скат и фургоны с рыбкой, на двух других — обычные препятствия. */
    private void roofs(float h) {
        int r = busy[0] > next ? 2 : busy[2] > next ? 0 : rnd.nextInt(2) * 2, n = 2 + (h > 0.3F ? 1 : 0), a = 1, b = 2 - r;
        if (busy[r] > next) {
            row(h);
            return;
        }
        double d = next + 2, step = pause(h);
        thing(Kind.RAMP, r, d);
        for (int i = 0; i < 4; i++) fish(d - 5 + i * 1.6, laneX(r), 0.75F, 1);
        d += RAMP;
        for (int i = 0; i < n; i++) {
            thing(Kind.LONG, r, d);
            for (int k = 0; k < 4; k++) fish(d + 1 + k * 1.7, laneX(r), TOP + 0.75F, i == n - 1 && k == 3 ? 5 : 1);
            d += LONG;
            if (i < n - 1) d += Math.max(2.4, Math.min(4.6, pace(next) * 0.24));
        }
        double to = d;
        for (double q = next + step * 0.8; q < to - 2; q += step) {   // внизу одна из двух дорожек — с прыжком или подкатом, вторая как повезёт
            int free = rnd.nextBoolean() ? a : b, other = free == a ? b : a;
            put(rnd.nextInt(3) == 0 ? null : rnd.nextBoolean() ? Kind.LOW : Kind.HIGH, free, q, h);
            if (rnd.nextFloat() < 0.4F + 0.4F * h) put(Kind.BLOCK, other, q, h);
        }
        safeLane = 1;
        next = to + step * 0.9;
    }
}
