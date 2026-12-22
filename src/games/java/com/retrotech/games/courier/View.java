package com.retrotech.games.courier;

import static com.retrotech.games.engine.Motion.*;

import com.retrotech.games.courier.Rules.Kind;
import com.retrotech.games.courier.Rules.Thing;
import com.retrotech.games.courier.Rules.World;
import com.retrotech.games.engine.*;

/** Заезд в объёме: кусок за куском едет дорога, на ней препятствия, рыбки, заказчики и котик. Котик всегда в z = 0, дорога уходит в −z. */
final class View {
    static final int SEG = 16;
    static final String[] COATS = {"ginger", "grey", "cream", "tuxedo"};
    private static final String[] MAPS = {"city", "neon", "space", "sea"}, KINDS = {"low", "high", "block", "long", "car", "side", "ramp"};
    /** По картам: цвет тумана, оттенок котиков и мелочей, высота тротуара. */
    private static final int[] MIST = {0xFFF0D2DC, 0xFF9A3C98, 0xFF2C2078, 0xFF5CC4DA}, TINT = {0xFFFFFFFF, 0xFFD8C8F8, 0xFFE4E0FF, 0xFFDCF2FA};
    private static final float[] KERB = {0.14F, 0.15F, 0.0F, 0.05F}, MISTY = {0.80F, 0.62F, 0.50F, 0.86F};
    /** Где стоит заказчик и где начинается небо. */
    static final float SIDE = 4.3F, SKY = 118;

    private final Model md;
    private final Parts parts;
    private final int[] sky, pad;
    private final int[][] seg = new int[4][], thing = new int[4][];
    private final int[] mirror;
    private final int road, fish, bubble, parcel, zone, beam, shadow, shadowLong, portal, swirl, chaser, brush, stand, rockets, flame, tanks, helmet;
    /** По шкурам: самокат, ноги, тело, голова, руки, хвост; у заказчиков — тело, голова, руки, ноги. */
    private final int[][] cat = new int[4][], guest = new int[4][];
    private final Mat root = new Mat(), body = new Mat(), t = new Mat(), rider = new Mat();
    private final float[] q = new float[12];
    final Air air = new Air();
    final Fx fx = new Fx();
    private float time, squash, tilt, hop, ambient, bendTo, bendT, shake, headY, wave, spin, puffs, hunt = 1, huntTo = 1, lag;
    float flash, kick;
    private int salt;
    /** Посылка летит от котика к заказчику. */
    private float toss = -1, tossX, tossZ;
    private int tossSide;

    View(Model md) {
        this.md = md;
        parts = new Parts(md, 700);
        sky = md.all("sky_", MAPS);
        for (int m = 0; m < 4; m++) {
            seg[m] = md.all(MAPS[m] + "_seg", "0", "1", "2", "3");
            thing[m] = md.all(MAPS[m] + "_", KINDS);
            cat[m] = md.all(COATS[m] + "_", "scooter", "leg_l", "leg_r", "body", "head", "arm_l", "arm_r", "tail");
            guest[m] = md.all(COATS[m] + "_c", "body", "head", "arm_l", "arm_r", "leg_l", "leg_r");
        }
        mirror = md.all("neon_mir", "0", "1", "2", "3");
        pad = md.all("space_pad", "0", "1", "2");
        road = md.id("neon_road");
        fish = md.id("fish");
        bubble = md.id("bubble");
        parcel = md.id("parcel");
        zone = md.id("zone");
        beam = md.id("beam");
        shadow = md.id("shadow");
        shadowLong = md.id("shadow_long");
        portal = md.id("portal");
        swirl = md.id("swirl");
        chaser = md.id("chaser");
        brush = md.id("brush");
        stand = md.id("stand");
        rockets = md.id("rockets");
        flame = md.id("flame");
        tanks = md.id("tanks");
        helmet = md.id("helmet");
    }

    void reset() {
        fx.clear();
        salt = fx.rnd.nextInt(4);
        squash = tilt = hop = shake = flash = kick = wave = 0;
        toss = -1;
        bendTo = bendT = 0;
        air.bendX = 0;
    }

    // ------------------------------------------------------------------ события
    void jumped(Rules r, boolean extra) {
        squash = -1;
        if (r.world == World.SEA) fx.burst(Fx.PUFF, 6, r.x, r.y + 0.3F, 0.3F, 0.3F, 0.8F, 0.3F, 0.5F, -1, 0xFFE8FCFF, 0xFFC8F4FF);
        else if (extra) fx.burst(Fx.PUFF, 6, r.x, r.y, 0.4F, 0.3F, 1.2F, -1.2F, 0.4F, 0, 0xFFFFC84A, 0xFFFF9A3C, 0xFFFFFFFF);
        else dust(r, 4);
    }

    void landed(Rules r, float speed) {
        squash = Math.min(1.3F, speed / 9);
        dust(r, speed > 6 ? 6 : 3);
    }

    private void dust(Rules r, int n) {
        int w = r.world.ordinal(), a = w == 0 ? 0xFFF2E8F6 : w == 1 ? 0xFF8CE8F8 : w == 2 ? 0xFFC8D0FF : 0xFFFFF0C8;
        for (int i = 0; i < n; i++) fx.add(Fx.PUFF, r.x + (fx.rnd.nextFloat() - 0.5F) * 0.9F, r.y + 0.08F, 0.35F + fx.rnd.nextFloat() * 0.3F, (fx.rnd.nextFloat() - 0.5F) * 2.2F, 0.5F, r.speed * 0.35F, 0.4F, a, 0);
    }

    void took(Rules r, Rules.Fish f) {
        float y = r.y + 0.9F;
        fx.burst(Fx.PLUS, f.worth > 1 ? 10 : 4, r.x, y, -0.4F, 0.3F, 1.6F, 1.4F, 0.35F, 3, 0xFFFFE27A, 0xFFFFF6C8, 0xFFFFFFFF);
    }

    void bonus(Rules r) {
        fx.burst(Fx.SPARK, 14, r.x, r.y + 0.9F, -0.3F, 0.5F, 2.4F, 1.8F, 0.6F, 2, 0xFF9FE3FF, 0xFFFFFFFF, 0xFFFFE27A);
    }

    void crash(Rules r, Thing th, Rules.Hit how) {
        shake = how == Rules.Hit.HEART ? 1 : 0.6F;
        float z = -0.5F;
        fx.burst(Fx.STAR, 12, r.x, r.y + 0.9F, z, 0.4F, 3.0F, 2.6F, 0.8F, 5, 0xFFFFE27A, 0xFFFFFFFF, 0xFFFF9CC0);
        fx.burst(Fx.PUFF, 8, r.x, r.y + 0.5F, z, 0.5F, 2.2F, 0.8F, 0.5F, 0, 0xFFFFFFFF, 0xFFE9E0F2);
        if (how == Rules.Hit.SHIELD) fx.burst(Fx.SPARK, 16, r.x, r.y + 0.8F, 0, 1.0F, 2.8F, 1.4F, 0.6F, 1, 0xFF9FE3FF, 0xFFFFFFFF);
        if (th != null && th.kind == Kind.BLOCK) fx.burst(Fx.CRUMB, 16, r.x, r.y + 0.8F, z, 0.6F, 3.2F, 3.2F, 0.9F, 9, 0xFFD69A5C, 0xFFB87A44, 0xFFF2C890);
    }

    void bumped() {
        shake = 0.45F;
    }

    void served(Rules r, Rules.Client c) {
        toss = 0;
        tossX = r.x;
        tossZ = (float) (r.way - c.d);
        tossSide = c.lane == 0 ? -1 : 1;
        wave = 1;
    }

    void happy(Rules.Client c, double way) {
        float x = side(c), z = (float) (way - c.d);
        fx.burst(Fx.HEART, 9, x, 1.8F, z, 0.5F, 1.2F, 2.0F, 1.0F, 1.6F, 0xFFFF6E94, 0xFFFFA8C0, 0xFFFFD0DC);
        fx.burst(Fx.PLUS, 10, x, 1.3F, z, 0.5F, 2.0F, 2.0F, 0.6F, 3, 0xFFFFE27A, 0xFFFFFFFF);
    }

    void through(World to) {
        flash = 1;
        kick = 1;
    }

    static float side(Rules.Client c) {
        return c.lane == 0 ? -SIDE : SIDE;
    }

    // ------------------------------------------------------------------ ход времени
    void update(float dt, Rules r, boolean play) {
        time += dt;
        fx.update(dt);
        squash = squash > 0 ? Math.max(0, squash - dt * 5) : Math.min(0, squash + dt * 4);
        shake = down(shake, dt * 2.4F);
        flash = down(flash, dt * 1.7F);
        kick = down(kick, dt * 1.2F);
        wave = down(wave, dt * 1.4F);
        tilt = chase(tilt, r.ground ? 0 : Math.max(-0.35F, Math.min(0.35F, r.vy * 0.03F)), 10, dt);
        spin += dt * 7;
        if (Math.abs(r.x) > 1) huntTo = r.x > 0 ? -1 : 1;       // пылесос жмётся к другой обочине, чтобы не закрывать дорогу
        hunt = chase(hunt, huntTo, 3, dt);
        lag = chase(lag, r.x, 4, dt);
        headY = chase(headY, r.roll * 0.4F, 8, dt);
        if (toss >= 0) {
            toss += dt / 0.42F;
            tossZ += r.speed * dt;
            if (toss > 1) toss = -1;
        }
        bendT -= dt;                                            // дорога плавно виляет и холмится
        if (bendT <= 0) {
            bendT = 3 + fx.rnd.nextFloat() * 4;
            bendTo = (fx.rnd.nextFloat() - 0.5F) * 0.0036F;
        }
        float swing = Math.min(1, r.speed / 12);
        air.bendX += (bendTo * swing - air.bendX) * Math.min(1, dt * 0.7F);
        ambience(dt, r);
        if (!play) return;
        puffs -= dt * r.speed;
        if (puffs <= 0 && r.ground && r.speed > 6) {
            puffs = r.slide > 0 ? 1.0F : 3.2F;
            if (r.slide > 0) fx.add(Fx.SPARK, r.x + (fx.rnd.nextFloat() - 0.5F) * 0.4F, r.y + 0.08F, 0.6F, (fx.rnd.nextFloat() - 0.5F) * 2, 1.4F, r.speed * 0.4F, 0.3F, 0xFFFFE27A, 6);
            else dust(r, 1);
        }
        if (r.turbo > 0) for (int s = -1; s <= 1; s += 2)
            fx.add(Fx.PUFF, r.x + s * 0.3F, r.y + 0.25F, 0.9F, (fx.rnd.nextFloat() - 0.5F) * 0.8F, -0.3F, r.speed * 0.45F, 0.35F, fx.rnd.nextBoolean() ? 0xFFFFC84A : 0xFFFF9A5A, 0);
        if (r.magnet > 0 && fx.rnd.nextFloat() < dt * 14) {
            double a = fx.rnd.nextFloat() * 6.28;
            fx.add(Fx.DOT, r.x + (float) Math.cos(a) * 1.5F, r.y + 0.9F + (float) Math.sin(a) * 0.9F, -0.4F, -(float) Math.cos(a) * 3.2F, -(float) Math.sin(a) * 2.0F, 0, 0.42F, 0xFFFF7A90, 0);
        }
    }

    /** Воздух каждой карты: лепестки, звёздная пыль, пузырьки. Дождь рисует интерфейс. */
    private void ambience(float dt, Rules r) {
        ambient -= dt;
        if (ambient > 0 || r.world == World.NEON) return;
        float s = fx.rnd.nextFloat(), x = (s - 0.5F) * 13, z = -12 - fx.rnd.nextFloat() * 16;
        switch (r.world) {
            case CITY -> {
                ambient = 0.16F;
                fx.add(Fx.CONFETTI, x, 3.6F + fx.rnd.nextFloat() * 2, z, 0.6F, -0.5F, r.speed * 1.5F, 2.0F, fx.rnd.nextBoolean() ? 0xFFFFB8D0 : 0xFFFFE0EA, 0.2F);
            }
            case SPACE -> {
                ambient = 0.10F;
                fx.add(Fx.PLUS, x * 1.3F, -1 + fx.rnd.nextFloat() * 6, z - 10, 0, 0, r.speed * 1.2F, 2.2F, fx.rnd.nextBoolean() ? 0xFFFFFFFF : 0xFFBFD8FF, 0);
            }
            default -> {
                ambient = 0.13F;
                fx.add(Fx.DOT, x, fx.rnd.nextFloat() * 2, z, 0.2F, 0.9F, r.speed, 2.2F, 0xC8E8FCFF, -0.2F);
            }
        }
    }

    /** Дрожь камеры после удара. */
    float shakeX() {
        return shake * 0.16F * sin(time * 71);
    }

    float shakeY() {
        return shake * 0.12F * sin(time * 57 + 1);
    }

    // ------------------------------------------------------------------ сборка кадра
    /** Номер картинки куска дороги: порядок будто случайный, но для одного места всегда тот же и без повторов подряд. */
    private int variant(int i) {
        return Math.floorMod(i + mixed(Math.floorDiv(i, 4)) % 3 * (i & 1) * 2 + salt, 4);
    }

    private static int mixed(int h) {
        h = (h ^ h >>> 16) * 0x45D9F3B;
        h = (h ^ h >>> 16) * 0x45D9F3B;
        return (h ^ h >>> 16) & 0x7FFFFFFF;
    }

    /** back — сколько кусков дороги рисовать за спиной (когда камера смотрит назад); coat — шкура котика. */
    void draw(Stage st, Cam cam, Rules r, int coat, int back, boolean guide) {
        int w = r.world.ordinal(), tint = TINT[w];
        air.color = MIST[w];
        air.max = MISTY[w];
        air.near = w == 2 ? 34 : 22;
        air.far = 92;
        air.bendY = w == 2 ? 0.0009F : 0.0014F;
        cam.air = air;
        parts.clear();
        for (int i = 0; i < r.things.size(); i++) place(r, r.things.get(i), cam);
        for (int i = 0; i < r.fish.size(); i++) {
            Rules.Fish f = r.fish.get(i);
            float z = (float) (r.way - f.d);
            if (z > (f.worth > 1 ? 1 : 2.4F) || z < -80) continue;
            Mat m = parts.put(fish).move(f.x, f.y + 0.06F * sin(time * 4 + (float) f.d), z).rotY(spin * 0.5F + (float) f.d * 0.3F);
            if (f.worth > 1) m.scale(1.7F);
        }
        for (int i = 0; i < r.clients.size(); i++) client(r, r.clients.get(i));
        for (int i = 0; i < r.portals.size(); i++) {
            Rules.Portal p = r.portals.get(i);
            float z = (float) (r.way - p.d);
            if (z > 6 || z < -92) continue;
            parts.put(portal, 0xFFE8D0FF).move(0, 2.6F, z).rotZ(time);
            if (!p.passed) parts.put(swirl).move(0, 2.6F, z).rotZ(-time * 1.6F);
        }
        if (r.mode == Rules.Mode.CHASE) chaser(r);
        if (toss >= 0) {
            float k = ease(toss), x = tossX + (tossSide * SIDE - tossX) * k, z = tossZ * k;
            parts.put(parcel, tint).move(x, r.y * (1 - k) + 1.1F + 1.5F * (float) Math.sin(k * Math.PI), z).rotY(toss * 9).rotX(toss * 6);
        }
        boolean seen = r.ouch <= 0 || r.falling || r.over() || time * 8 % 1 < 0.7F;
        if (seen) rider(r, coat, tint);
        for (int i = 0; i < r.bubbles.size(); i++) {
            Rules.Bubble b = r.bubbles.get(i);
            float z = (float) (r.way - b.d);
            if (z < 3 && z > -88) parts.put(bubble).move(b.x, b.y + 0.10F * sin(time * 3 + i), z).scale(1.25F);
        }
        if (r.shield) parts.put(bubble, 0x74A8E4FF).move(r.x, r.y + 0.80F, 0).rotY(time).scale(2.15F + 0.05F * sin(time * 4), 2.1F, 2.15F);

        st.begin(cam);
        float off = Math.max(-0.14F, Math.min(0.14F, -cam.yaw)) - air.bendX * 26;
        st.air(0, false);
        st.part(sky[w], t.at(cam.x, cam.y - SKY * (air.bendY * 62), cam.z).rotY(cam.yaw + off).move(0, 0, -SKY).scale(SKY).m, 0xFFFFFFFF, false);
        st.air(1, true);
        int i0 = (int) Math.floor((r.way - 8) / SEG) - back, i1 = i0 + 7 + back;
        for (int i = i1; i >= i0; i--) segment(st, r, i, false);
        if (w == 2 || r.portals.size() > 0) pads(st, r, back, false);
        parts.draw(st, false);
        for (int i = i1; i >= i0; i--) segment(st, r, i, true);
        if (w == 2 || r.portals.size() > 0) pads(st, r, back, true);
        shadows(st, r);
        parts.draw(st, true);
        signs(st, cam, r, guide);
        streaks(st, r);
        fx.draw3(st, cam);
        st.end();
    }

    private void segment(Stage st, Rules r, int i, boolean blend) {
        double d = (double) i * SEG;
        World at = r.worldAt(d + SEG / 2.0);
        int m = at.ordinal(), v = variant(i);
        t.at(0, 0, (float) (r.way - d));
        if (at == World.NEON) {
            if (blend) st.part(road, t.m, 0xFFFFFFFF, true);
            else if (r.way - d > -60) st.part(mirror[v], t.m, 0xFFFFFFFF, false);
        }
        st.part(seg[m][v], t.m, 0xFFFFFFFF, blend);
    }

    /** Космос: плиты дорожек; там, где дырка, плиты нет. Огонь под плитой — только вблизи. */
    private void pads(Stage st, Rules r, int back, boolean blend) {
        int c0 = (int) Math.floor((r.way - 8) / Rules.PAD) - back * 4, n = blend ? 9 : 25 + back * 4;
        for (int c = c0 + n; c >= c0; c--) {
            double d = c * (double) Rules.PAD;
            if (r.worldAt(d + 2) != World.SPACE) continue;
            for (int l = 0; l < 3; l++) {
                if (hole(r, d, l)) continue;
                t.at(Rules.laneX(l), 0.05F * sin(time * 1.3F + c * 1.7F + l * 2.2F) - 0.05F, (float) (r.way - d));
                st.part(pad[((l + c) % 3 + 3) % 3], t.m, 0xFFFFFFFF, blend);
            }
        }
    }

    private static boolean hole(Rules r, double d, int l) {
        for (int i = 0; i < r.things.size(); i++) {
            Thing q = r.things.get(i);
            if (q.kind == Kind.GAP && q.lane == l && Math.abs(q.d - d) < 0.5) return true;
        }
        return false;
    }

    private void place(Rules r, Thing th, Cam cam) {
        if (th.kind == Kind.GAP) return;
        float z = (float) (r.way - th.d);
        float past = th.kind == Kind.LONG ? 4 + Rules.LONG : th.kind == Kind.RAMP ? 4 + Rules.RAMP : th.kind == Kind.HIGH ? 1.5F : 2.6F;
        if (z < -90 || z > past && !th.hit || th.hit && th.fly > 1.1F) return;       // проехали — чтобы не мелькало перед камерой
        int k = switch (th.kind) {
            case RAMP -> 6;
            default -> th.kind.ordinal();
        };
        int w = th.world.ordinal();
        Mat m = parts.put(thing[w][k]);
        if (th.hit) {                                           // отлетает кувырком
            float f = th.fly;
            m.move(th.x + th.fx * 7.5F * f, 0.6F + 8.0F * f - 9.0F * f * f, z - 13 * f - 0.4F).rotZ(-th.fx * f * 7).rotX(f * 5).scale(1 - 0.45F * f).move(0, -0.6F, 0.4F);
            return;
        }
        float bob = 0;
        switch (th.kind) {
            case CAR -> bob = w == 0 ? 0.02F * Math.abs(sin(time * 13)) : w == 1 ? 0.10F + 0.05F * sin(time * 5) : 0.08F * sin(time * 4 + (float) th.meet);
            case SIDE -> bob = w == 3 ? 0.05F * Math.abs(sin(time * 12)) : 0;
            default -> {}
        }
        m.move(th.x, bob, z);
        if (th.kind == Kind.SIDE) {
            float vx = cos((float) (th.d - r.way) * 0.17F + th.phase);
            if (w == 2) m.move(0, 0.6F, -0.6F).rotZ(-th.x * 1.7F).move(0, -0.6F, 0.6F);
            else if (w == 3) m.move(0, 0, -0.6F).rotZ(0.08F * sin(time * 12)).move(0, 0, 0.6F);
            else m.move(0, 0, -0.6F).rotY(-0.5F * vx).move(0, 0, 0.6F);
        } else if (th.kind == Kind.CAR && w == 3) m.move(0, 0.95F, -0.95F).rotZ(0.12F * sin(time * 3)).move(0, -0.95F, 0.95F);
    }

    private void shadows(Stage st, Rules r) {
        for (int i = 0; i < r.things.size(); i++) {
            Thing q = r.things.get(i);
            float z = (float) (r.way - q.d);
            if (q.hit || z < -70 || z > 12 || q.kind == Kind.GAP || q.kind == Kind.RAMP) continue;
            if (q.kind == Kind.LONG) {
                st.part(shadowLong, t.at(q.x, 0.018F, z).m, 0xFFFFFFFF, true);
                continue;
            }
            float a = q.kind == Kind.LOW || q.kind == Kind.HIGH ? 1.15F : q.kind == Kind.SIDE ? 0.72F : 1.15F, b = q.kind == Kind.CAR ? 1.6F : q.kind == Kind.BLOCK ? 0.9F : q.kind == Kind.SIDE ? 0.7F : 0.35F;
            st.part(shadow, t.at(q.x, 0.018F, z - Rules.depth(q.kind) / 2).scale(a, 1, b).m, 0xD0FFFFFF, true);
        }
        float f = r.falling ? -9 : r.floor(r.way, r.x);
        if (f > -1) {
            float k = Math.max(0.35F, 1 - (r.y - f) * 0.22F);
            st.part(shadow, t.at(r.x, f + 0.03F, 0).scale(0.55F * k, 1, 0.95F * k).m, Ui.alpha(0xFFFFFFFF, k), true);
        }
        if (r.mode == Rules.Mode.CHASE && r.gap < 0.6F) st.part(shadow, t.at(chaserX(r), 0.025F, chaserZ(r) - 0.8F).scale(1.05F).m, 0xFFFFFFFF, true);
    }

    private float chaserX(Rules r) {
        return lag + hunt * 2.6F + 0.12F * sin(time * 2.1F);
    }

    private float chaserZ(Rules r) {
        return 6.6F * r.gap - (r.end == Rules.End.CAUGHT ? 0.2F : -0.5F);
    }

    private void chaser(Rules r) {
        if (r.gap > 0.62F) return;
        float z = chaserZ(r), x = chaserX(r), y = 0.04F * Math.abs(sin(time * 17));
        root.at(x, y, z - 0.8F).rotY(-hunt * 1.05F + 0.08F * sin(time * 9)).scale(0.62F).move(0, 0, 1.4F);      // мордой к котику
        parts.put(chaser).set(root);
        for (int s = -1; s <= 1; s += 2) parts.put(brush).set(root).move(s * 1.0F, 0, -0.5F).rotY(s * time * 16);
    }

    private void client(Rules r, Rules.Client c) {
        float z = (float) (r.way - c.d), x = side(c);
        if (z > 9 || z < -90) return;
        int w = c.world.ordinal(), s = c.lane == 0 ? -1 : 1, tint = TINT[w];
        float up = KERB[w], jump = c.state == 1 ? 0.45F * Math.abs(sin(c.t * 8)) * Math.max(0, 1 - c.t * 0.5F) : 0;
        if (w == 2) parts.put(stand).move(x, up + 0.05F * sin(time * 1.4F), z);
        float yaw = (float) Math.PI + s * (z < 0 ? 0.55F : 1.2F);
        root.at(x, up + jump, z).rotY(yaw).scale(1.5F);
        int[] g = guest[c.coat];
        float sway = 0.06F * sin(time * 3 + c.no);
        joint(g[4], root, root, -1, 0, 0, 0, tint);
        joint(g[5], root, root, -1, 0, 0, 0, tint);
        joint(g[0], root, body, -1, 0, 0, sway, tint);
        float glad = c.state == 1 ? 1 : 0, sad = c.state == 2 ? 1 : 0;
        joint(g[1], body, t, g[0], sad * -0.35F, 0, -sway + 0.10F * sin(time * 2.2F) * (1 - sad), tint);
        joint(g[2], body, t, g[0], 0, 0, glad > 0 ? 2.6F + 0.3F * sin(time * 16) : sad > 0 ? 0 : 2.5F + 0.45F * sin(time * 9), tint);
        joint(g[3], body, t, g[0], 0, 0, glad > 0 ? -2.6F - 0.3F * sin(time * 16) : 0, tint);
        if (c.state == 0) {
            float k = 1 + 0.05F * sin(time * 6);
            parts.put(zone, 0xFF7CF29A).move(Rules.laneX(c.lane), 0.035F, z).scale(1.12F * k, 1, 1.12F * k);
            parts.put(beam, 0xFF8CF2A4).move(Rules.laneX(c.lane), 0.03F, z).scale(1.12F * k, 0.9F, 1.12F * k);
        }
    }

    /** Деталь на суставе: от матрицы from к точке крепления (своей или относительно детали base), поворот; итог — и в out. */
    private void joint(int id, Mat from, Mat out, int base, float ax, float ay, float az, int tint) {
        Mat m = parts.put(id, tint).set(from);
        float px = md.pivot[id * 3], py = md.pivot[id * 3 + 1], pz = md.pivot[id * 3 + 2];
        if (base >= 0) {
            px -= md.pivot[base * 3];
            py -= md.pivot[base * 3 + 1];
            pz -= md.pivot[base * 3 + 2];
        }
        m.move(px, py, pz).rotY(ay).rotZ(az).rotX(ax);
        if (out != from) out.set(m);
    }

    private void rider(Rules r, int coat, int tint) {
        int[] c = cat[coat];
        World w = r.world;
        float s = Math.min(1, r.slide * 6), fly = r.turbo > 0 ? 1 : 0, sq = 1 - 0.16F * Math.max(0, squash) + 0.10F * Math.max(0, -squash);
        float bounce = r.ground ? 0.018F * Math.abs(sin((float) r.way * 1.9F)) : 0, wob = r.slow > 0.4F ? 0.10F * sin(time * 24) * r.slow : 0;
        root.at(r.x, r.y + bounce, 0).rotY(-0.24F * r.roll + (r.falling ? time * 9 : 0)).rotZ(-0.24F * r.roll + wob + fly * 0.06F * sin(time * 5)).rotX(tilt + fly * 0.10F).scale(1 + (1 - sq) * 0.6F, sq, 1);
        parts.put(c[0], tint).set(root).scale(1, 1 - 0.20F * s, 1).move(md.pivot[c[0] * 3], md.pivot[c[0] * 3 + 1], md.pivot[c[0] * 3 + 2]);
        rider.set(root).move(0, 0.30F - 0.30F * (1 - 0.42F * s) - 0.03F * s, 0).scale(1 + 0.06F * s, 1 - 0.42F * s, 1);
        joint(c[1], rider, rider, -1, 0, 0, 0, tint);
        joint(c[2], rider, rider, -1, 0.7F * Math.max(0, tilt * 2), 0, 0, tint);
        joint(c[3], rider, body, -1, -0.14F - 0.45F * s - 0.22F * fly + 0.05F * sin((float) r.way * 0.9F), 0, 0.06F * r.roll, tint);
        joint(c[4], body, t, c[3], 0.12F + 0.40F * s - 0.25F * tilt, -headY + 0.05F * sin(time * 1.7F), 0.05F * sin(time * 2.3F), tint);
        if (w == World.SPACE || w == World.SEA) parts.put(helmet).set(t).move(0, 0.275F, -0.025F);
        float up = wave > 0.3F ? 1.4F * Math.min(1, (wave - 0.3F) * 5) : 0;
        joint(c[5], body, t, c[3], -(tossSide > 0 ? up : 0), 0, 0, tint);
        joint(c[6], body, t, c[3], -(tossSide < 0 ? up : 0), 0, 0, tint);
        joint(c[7], body, t, c[3], 0.10F * sin(time * 5), 0.35F + 0.30F * sin(time * 3.1F), 0, tint);
        if (w == World.SPACE || fly > 0) {
            parts.put(rockets, tint).set(root);
            boolean lit = fly > 0 || w == World.SPACE;
            float k = fly > 0 ? 1.5F : r.ground ? 0.55F + r.speed / 60 : r.vy > 2 ? 1.25F : 0.6F;
            if (lit) for (int q = -1; q <= 1; q += 2) parts.put(flame).set(root).move(q * 0.30F, 0.22F, 0.66F).scale(1, 1, k * (0.85F + 0.25F * sin(time * 40 + q)));
        }
        if (w == World.SEA) parts.put(tanks, tint).set(root);
    }

    // ------------------------------------------------------------------ картинки в мире
    /** Картинка лицом к камере в точке мира; k — пикселей картинки на экранный пиксель вдали она уменьшается сама. */
    private void board(Stage st, Cam cam, Spr s, float x, float y, float z, float size, int color) {
        float h = size, w = size * s.w() / s.h(), c = (float) Math.cos(cam.yaw), e = (float) Math.sin(cam.yaw);
        for (int i = 0; i < 4; i++) {
            float a = i == 0 || i == 3 ? -w / 2 : w / 2, b = i < 2 ? h / 2 : -h / 2;
            q[i * 3] = x + a * c;
            q[i * 3 + 1] = y + b;
            q[i * 3 + 2] = z - a * e;
        }
        st.quad(q, s, color);
    }

    private void signs(Stage st, Cam cam, Rules r, boolean guide) {
        for (int i = 0; i < r.bubbles.size(); i++) {
            Rules.Bubble b = r.bubbles.get(i);
            float z = (float) (r.way - b.d);
            if (z < 1.5F && z > -88) board(st, cam, Art.BONUS[b.bonus.ordinal()], b.x, b.y + 0.10F * sin(time * 3 + i), z, 0.62F, 0xFFFFFFFF);
        }
        for (int i = 0; i < r.clients.size(); i++) {
            Rules.Client c = r.clients.get(i);
            float z = (float) (r.way - c.d);
            if (c.state != 0 || z > 1 || z < -88) continue;
            float hop = 0.10F * Math.abs(sin(time * 4)), far = Math.min(1, 0.55F + -z / 60);
            board(st, cam, Art.FOOD[Hud.food(c)], side(c), KERB[c.world.ordinal()] + 3.15F + hop, z, 0.95F * (1 + far * 0.5F), 0xFFFFFFFF);
            if (guide) board(st, cam, Art.ARROW, Rules.laneX(c.lane), 2.15F + hop * 2, z, 0.62F * (1 + far), 0xFFFFFFFF);
        }
        for (int i = 0; i < r.fish.size(); i++) {
            Rules.Fish f = r.fish.get(i);
            float z = (float) (r.way - f.d);
            if (f.worth > 1 && z < 0 && z > -60) {
                cam.project(f.x, f.y, z);
                float k = Math.min(48, 2.2F * cam.f / cam.sd);
                st.spark(Math.round(cam.sx - k / 2), Math.round(cam.sy - k / 2), k, k, cam.sd + 0.3F, Art.GLOW_R, 0x90FFE27A);
            }
        }
    }

    /** Полоски ветра по бокам на скорости. */
    private void streaks(Stage st, Rules r) {
        float k = Math.max(0, Math.min(1, (r.speed - 13) / 12));
        if (k <= 0) return;
        int c = Ui.alpha(0xFFFFFFFF, (r.turbo > 0 ? 0.55F : 0.30F) * k);
        for (int i = 0; i < 10; i++) {
            float p = (time * (1.1F + i % 3 * 0.25F) + i * 0.37F) % 1, z = -26 + p * 29, s = i % 2 == 0 ? -1 : 1, x = s * (2.9F + i * 7 % 5 * 0.45F), y = 0.35F + i * 3 % 7 * 0.42F, l = 1.6F + 2.4F * k;
            float h = 0.018F;
            q[0] = q[9] = x;
            q[3] = q[6] = x;
            q[1] = q[4] = y + h;
            q[7] = q[10] = y - h;
            q[2] = q[11] = z;
            q[5] = q[8] = z - l;
            st.quad(q, Ui.PIXEL, c);
        }
    }
}
