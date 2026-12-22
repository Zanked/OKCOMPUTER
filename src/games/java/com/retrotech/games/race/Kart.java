package com.retrotech.games.race;

/** Один карт: где он, куда едет и что с ним сейчас. Все поля — числа, поэтому карт легко скопировать и прокатить вперёд. */
final class Kart {
    /** Что случилось: закрутило, подбросило, сплющило, упал с трассы. */
    static final int SPIN = 1, FLIP = 2, SQUASH = 3, FALL = 4;

    /** Кузов: на сколько ступеней он лучше или хуже среднего. */
    record Body(String id, int speed, int accel, int turn, int weight) {}

    static final Body[] BODIES = {new Body("claw", 0, 0, 0, 0), new Body("box", -1, 2, 1, -2), new Body("slipper", -2, 1, 2, -1), new Body("bath", 1, -2, -1, 2), new Body("rocket", 2, -1, -1, 0),
            new Body("cake", 0, 1, -2, 1), new Body("fish", 1, -1, 1, -1), new Body("crown", 1, 1, 0, 1)};

    final int seat;
    int body;
    boolean here, out, done;
    float x, y, z, vy;
    /** Куда повёрнут нос, куда едет на самом деле, скорость, поворот руля (плюс — вправо), толчок вбок. */
    float h, m, v, steer, px, pz;
    /** Дорога или срезка, место на ней, отступ. */
    int way;
    float t, lat;
    /** Сколько единиц проехал с начала заезда. */
    float prog;
    boolean air, ramped;
    int airT, trick;
    /** Занос: −1 влево, 1 вправо; заряд; ступень искр. */
    int drift, spark;
    float charge;
    boolean held;
    int boost, draft, off;
    /** Беда и сколько ей ещё длиться; потом немного неуязвимости. */
    int hurt, hurtT, safe, flat, laser, shield, vac;
    /** Пузырь-спасатель несёт на дорогу. */
    float backX, backY, backZ, backH;
    int fish;
    Race.Item item = Race.Item.NONE;
    int uses, roulette;
    /** Место в гонке (0 — первый); шаг финиша; сколько держали газ до старта. */
    int place, finish, rev, wrong, last;
    /** Поправка скорости ботам: далеко убежал — чуть медленнее, отстал — чуть быстрее. */
    float pace = 1;
    int hits, tricks, drifts, ground;
    /** Где был шаг назад — чтобы рисовать плавно. */
    float x0, y0, z0, h0;
    boolean tube;

    Kart(int seat) {
        this.seat = seat;
    }

    Body stat() {
        return BODIES[body];
    }

    float weight() {
        return 1 + stat().weight * 0.16F;
    }

    /** Покрытие под колёсами на прошлом шаге. */
    int surf() {
        return ground;
    }

    boolean can() {
        return hurt == 0 && !out;
    }

    void remember() {
        x0 = x;
        y0 = y;
        z0 = z;
        h0 = h;
    }

    /** Всё, что нужно для езды, — от другого карта. */
    void copy(Kart o) {
        body = o.body;
        here = o.here;
        out = o.out;
        done = o.done;
        x = o.x;
        y = o.y;
        z = o.z;
        vy = o.vy;
        h = o.h;
        m = o.m;
        v = o.v;
        steer = o.steer;
        px = o.px;
        pz = o.pz;
        way = o.way;
        t = o.t;
        lat = o.lat;
        prog = o.prog;
        air = o.air;
        ramped = o.ramped;
        airT = o.airT;
        trick = o.trick;
        drift = o.drift;
        spark = o.spark;
        charge = o.charge;
        held = o.held;
        boost = o.boost;
        draft = o.draft;
        off = o.off;
        hurt = o.hurt;
        hurtT = o.hurtT;
        safe = o.safe;
        flat = o.flat;
        laser = o.laser;
        shield = o.shield;
        vac = o.vac;
        backX = o.backX;
        backY = o.backY;
        backZ = o.backZ;
        backH = o.backH;
        fish = o.fish;
        item = o.item;
        uses = o.uses;
        roulette = o.roulette;
        place = o.place;
        rev = o.rev;
        pace = o.pace;
        tube = o.tube;
        ground = o.ground;
        tricks = o.tricks;
        finish = o.finish;
        wrong = o.wrong;
        last = o.last;
        x0 = o.x0;
        y0 = o.y0;
        z0 = o.z0;
        h0 = o.h0;
    }
}
