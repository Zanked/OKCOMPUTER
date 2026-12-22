package com.retrotech.games.tower;

import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.tower.Tower.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.tower.Tower.Cat;
import java.util.ArrayList;
import java.util.List;

/** Сцена: башни на трубах, хватайка, городок внизу, небо от заката до космоса и котики под зонтиками. */
final class View {
    static final int OPEN = 0, HAPPY = 1, SLEEP = 2, OH = 3, SQUINT = 4;
    private static final float[] DEEP = {1.28F, 1.10F, 1.22F, 1.50F}, HEAD = {1, 0.82F, 0.98F, 1.12F};
    /** Где стоят башни соперников: сдвиг вбок и вглубь. */
    private static final float[][] PLACE = {{6.9F, -5.2F}, {-7.2F, -6.4F}, {-12.0F, -9.8F}};
    /** Небо по высоте: цвет дымки. */
    private static final int[] HAZE = {0xE890B4, 0xC67CC0, 0x7A56B0, 0x3C3488, 0x1A1848, 0x10103A};
    private static final int[] PARTY = {0xFFFFE27A, 0xFFFFFFFF, 0xFFFF9CC4, 0xFF9FE3FF};
    static final int[] SEAT = {0xFF6FA8F2, 0xFFF28AB0, 0xFF7CD88C, 0xFFFFC25A};

    /** Кто сорвался: сперва кувыркается, потом раскрывает зонтик. */
    private static final class Fall {
        int seat, kind, coat, umb, side;
        float x, y, z, vx, vy, turn, roll, t, open, sway;
    }

    /** Что вокруг хватайки одной башни: плавная высота, клешни, новый котик. */
    private static final class Crane {
        float y = -1, claw, in, tilt, cx;
        Cat seen;
    }

    /** Туловище вместе с лапами: вид, окрас, куда смотрит. */
    private final int[][][] body = new int[KINDS][COATS][2];
    private final int[][] head = new int[5][COATS], tail = new int[2][COATS];
    private final int[] sit = new int[COATS], umb = new int[4], pillow = new int[4], town = new int[3], balloon = new int[4], cloud = new int[3], night = new int[3], white = new int[3], planet = new int[3], stars = new int[3];
    private final int hub, clawL, clawR, chimney, roof, vane, ufo, sat, moon, sun, sky, dash;
    private final Parts back, main;
    private final Mat m = new Mat(), q = new Mat();
    private final List<Fall> falls = new ArrayList<>();
    private final Crane[] cranes = new Crane[Match.SEATS];
    private final Air air = new Air();
    final Fx fx = new Fx();
    private float time;

    View(Model md) {
        for (int c = 0; c < COATS; c++) {
            for (int k = 0; k < KINDS; k++) for (int d = 0; d < 2; d++) body[k][c][d] = md.id("body" + k + "_" + c + "_" + d);
            for (int k = 0; k < 5; k++) head[k][c] = md.id("head" + k + "_" + c);
            for (int k = 0; k < 2; k++) tail[k][c] = md.id("tail" + k + "_" + c);
            sit[c] = md.id("sit_" + c);
        }
        for (int i = 0; i < 4; i++) {
            umb[i] = md.id("umb" + i);
            pillow[i] = md.id("pillow" + i);
            balloon[i] = md.id("balloon" + i);
            cranes[i] = new Crane();
        }
        for (int i = 0; i < 3; i++) {
            town[i] = md.id("town" + i);
            cloud[i] = md.id("cloud" + i);
            night[i] = md.id("night" + i);
            white[i] = md.id("white" + i);
            planet[i] = md.id("planet" + i);
            stars[i] = md.id("stars" + i);
        }
        hub = md.id("hub");
        clawL = md.id("claw_l");
        clawR = md.id("claw_r");
        chimney = md.id("chimney");
        roof = md.id("roof");
        vane = md.id("vane");
        ufo = md.id("ufo");
        sat = md.id("sat");
        moon = md.id("moon");
        sun = md.id("sun");
        sky = md.id("sky");
        dash = md.id("dash");
        back = new Parts(md, 40);
        main = new Parts(md, 420);
        air.near = 22;
        air.far = 60;
        air.max = 0.62F;
    }

    void reset() {
        falls.clear();
        fx.clear();
        for (int i = 0; i < cranes.length; i++) cranes[i] = new Crane();
    }

    // ------------------------------------------------------------------ что случилось
    /** Сдвиг башни seat, если смотрит игрок self. */
    static float baseX(Match g, int seat, int self) {
        return seat == self ? 0 : PLACE[slot(g, seat, self)][0];
    }

    static float baseZ(Match g, int seat, int self) {
        return seat == self ? 0 : PLACE[slot(g, seat, self)][1];
    }

    static float baseY(int seat, int self) {
        return seat == self ? 0 : -0.5F;
    }

    /** Которая по счёту чужая башня: первая — справа рядом, вторая — слева, третья — слева подальше. */
    private static int slot(Match g, int seat, int self) {
        int n = 0;
        for (int i = (self + 1) % Match.SEATS; i != seat; i = (i + 1) % Match.SEATS) if (g.towers[i] != null) n++;
        return n;
    }

    void landed(Tower t, Cat c, boolean exact) {
        float x = c.x + t.bend(c.y), l = LEN[c.kind] / 2;
        for (int i = 0; i < 8; i++) {
            float s = i < 4 ? -1 : 1;
            fx.add(Fx.PUFF, x + s * l * 0.9F, c.y + 0.1F, 0.4F, s * (0.8F + fx.rnd.nextFloat() * 1.4F), 0.3F + fx.rnd.nextFloat() * 0.6F, 0.4F, 0.45F, 0xFFFFF3EA, 0);
        }
        if (!exact) return;
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            fx.add(i % 2 == 0 ? Fx.STAR : Fx.PLUS, x + ca * (l + 0.35F), c.y + 0.35F + sa * 0.6F, 0.6F, ca * 1.5F, sa * 1.3F + 0.5F, 0, 0.8F, PARTY[i % 4], 1.2F);
        }
    }

    void fell(int seat, Tower t, Cat c, int dir, int order) {
        if (falls.size() > 30) falls.remove(0);
        Fall f = new Fall();
        f.seat = seat;
        f.kind = c.kind;
        f.coat = c.coat;
        f.side = c.side;
        f.umb = (seat + c.coat + order) % 4;
        f.x = c.x + t.bend(c.y);
        f.y = c.y;
        f.z = 0.35F + 0.25F * (order % 3);
        f.vx = dir * (2.6F + 0.55F * order);
        f.vy = 1.2F + 0.4F * order;
        f.turn = -dir * (2.2F + 0.5F * (order % 3));
        f.open = 0.62F + 0.10F * order;
        f.sway = order * 1.3F;
        falls.add(f);
    }

    void update(float dt, Match g) {
        time += dt;
        fx.update(dt);
        for (int i = falls.size() - 1; i >= 0; i--) {
            Fall f = falls.get(i);
            boolean was = f.t < f.open;
            f.t += dt;
            if (f.t < f.open) {
                f.vy -= 17 * dt;
                f.roll += f.turn * dt;
            } else {
                if (was) for (int k = 0; k < 6; k++) fx.add(Fx.PUFF, f.x, f.y + 0.5F, f.z + 0.4F, (fx.rnd.nextFloat() - 0.5F) * 3, fx.rnd.nextFloat() * 2, 0, 0.5F, 0xFFFFFFFF, 0);
                f.vx = chase(f.vx, Math.signum(f.vx) * 0.75F, 2.5F, dt);
                f.vy = chase(f.vy, -0.85F, 5, dt);
            }
            f.x += (f.vx + (f.t < f.open ? 0 : 0.5F * sin(time * 1.7F + f.sway))) * dt;
            f.y += f.vy * dt;
            if (f.t > 11 || f.y < -9) falls.remove(i);
        }
        for (int i = 0; i < Match.SEATS; i++) {
            Tower t = g.towers[i];
            if (t == null) continue;
            Crane k = cranes[i];
            float y = t.hookY();
            if (k.y < 0) k.y = y;
            k.y = chase(k.y, y, t.held == null ? 11 : 16, dt);
            if (t.held != k.seen) {
                if (t.held != null) k.in = 1;
                k.seen = t.held;
            }
            k.in = down(k.in, dt * 5.5F);
            k.claw = chase(k.claw, t.held == null ? 1 : 0, t.held == null ? 22 : 14, dt);
            k.tilt = chase(k.tilt, Math.max(-0.16F, Math.min(0.16F, -t.hookV * 0.022F)), 9, dt);
            k.cx = chase(k.cx, t.center(), 2.5F, dt);
        }
    }

    // ------------------------------------------------------------------ камера
    /** Куда должна смотреть камера: выше и выше вслед за башней. wide — экран поделён пополам. */
    static float eyeY(float height, boolean wide) {
        return wide ? Math.max(4.6F, height - 2.4F) : Math.max(3.75F, height - 1.35F);
    }

    static float eyeZ(boolean wide) {
        return wide ? 18.8F : 14.9F;
    }

    float follow(int seat) {
        return cranes[seat].cx * 0.75F;
    }

    // ------------------------------------------------------------------ кадр
    /** Одна башня крупно (self), остальные — рядом на соседних крышах. */
    void draw(Stage st, Cam cam, Match g, int self, boolean first, boolean last) {
        float rise = Math.max(0, cam.y - 3.75F);
        air.color = 0xFF000000 | haze(rise);
        cam.air = air;
        if (first) st.begin(cam);
        else st.again(cam);
        back.clear();
        main.clear();
        heaven(cam, rise);
        st.air(0, false);
        back.draw(st, false);
        back.draw(st, true);
        ground(cam, g, self);
        float lo = cam.y - cam.vh / 2F / cam.f * (cam.z + 1.5F) - 1.6F, hi = cam.y + cam.vh / 2F / cam.f * (cam.z + 2) + 2;
        for (int i = 0; i < Match.SEATS; i++) if (g.towers[i] != null) {
            boolean me = i == self;
            float more = me ? 0 : 4.5F;
            tower(g.towers[i], i, baseX(g, i, self), baseY(i, self), baseZ(g, i, self), lo - more, hi + more, me, g.phase == Match.Phase.PLAY);
        }
        for (Fall f : falls) fall(f, baseX(g, f.seat, self), baseY(f.seat, self), baseZ(g, f.seat, self), lo - 4, hi + 4);
        st.air(1, false);
        main.draw(st, false);
        main.draw(st, true);
        st.air(0, false);
        fx.draw3(st, cam);
        if (last) st.end();
    }

    private static int haze(float rise) {
        float k = Math.min(HAZE.length - 1.001F, rise / 10.5F);
        int i = (int) k;
        return Ui.mix(0xFF000000 | HAZE[i], 0xFF000000 | HAZE[i + 1], k - i) & 0xFFFFFF;
    }

    private static int hash(int a, int b) {
        int h = a * 0x9E3779B1 ^ b * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        return (h ^ h >>> 13) & 0x7FFFFFFF;
    }

    private static float unit(int a, int b) {
        return hash(a, b) % 10007 / 10007F;
    }

    /** Небо, солнце, луна, планеты и дальние облака: они едут медленнее башни. */
    private void heaven(Cam cam, float rise) {
        float far = -52, go = Math.min(66, rise * 1.33F), y = cam.y - 16.6F - go;
        back.put(sky).move(cam.x, y, far - 2).scale(1, 0.68F, 1);
        back.put(sky).move(cam.x, y, far - 2).scale(1, -0.10F, 1);
        stars(cam, rise);
        if (rise < 30) back.put(sun).move(cam.x * 0.9F + 17.7F, cam.y - 5.8F - rise * 1.05F, far);
        float mo = cam.y + 34 - rise * 0.75F;                    // луна-котик: появляется ночью и медленно уходит вниз
        if (rise > 20 && mo > cam.y - 34) back.put(moon).move(cam.x * 0.9F - 17, mo, far + 1).scale(1.25F).rotZ(0.10F * sin(time * 0.4F));
        for (int i = 0; i < 9; i++) {                            // планеты повторяются, чем выше — тем их больше
            float p = cam.y + 96 + i * 30 - rise * 0.8F - (i > 5 ? 0 : 6);
            if (rise > 45 && p > cam.y - 36 && p < cam.y + 36) back.put(planet[i % 3]).move(cam.x * 0.9F + (i % 2 == 0 ? 1 : -1) * (13 + 9 * unit(i, 3)), p, far + 0.5F).scale(1.1F).rotZ(0.06F * sin(time * 0.3F + i));
        }
        // дальние облака стоят у горизонта и у каждой высоты свои
        float half = cam.vh / 2F / cam.f * 60 + 6;
        for (int k = 0; k < 26; k++) {
            float at = 0.8F + k * 4.4F + 2.2F * unit(k, 1), p = cam.y - 3.75F + at - rise * 1.0F - rise * 0.20F;
            if (Math.abs(p - cam.y) > half) continue;
            int[] kind = k < 8 ? cloud : k < 14 ? white : night;
            float side = (k % 2 == 0 ? -1 : 1) * (9 + 17 * unit(k, 2)), drift = (k % 3 - 1) * 0.35F * time;
            float x = side + drift, w = 36;
            x = (x + w * 1000) % (2 * w) - w;
            float alpha = k < 20 ? 1 : 1 - (k - 19) / 7F;
            back.put(kind[k % 3], Ui.alpha(0xFFFFFFFF, alpha)).move(cam.x * 0.9F + x, p, far + 6 + k % 4).scale(0.62F + 0.45F * unit(k, 5));
        }
    }

    /** Звёзды: три листа мерцают вразнобой и повторяются по высоте. */
    private void stars(Cam cam, float rise) {
        float a = Math.min(1, rise / 26 + 0.25F);
        for (int i = 0; i < 3; i++) {
            float off = (rise * 0.85F + i * 11) % 64, b = a * (0.62F + 0.38F * sin(time * (0.9F + i * 0.35F) + i * 2));
            for (int k = -1; k < 2; k++) {
                float y = cam.y - 32 + k * 64 - off + 32;
                if (y > cam.y + 34 || y + 64 < cam.y - (rise > 26 ? 34 : 2)) continue;
                if (rise < 26 && k < 0) continue;
                back.put(stars[i], Ui.alpha(0xFFFFFFFF, b)).move(cam.x * 0.95F, y, -53.5F);
            }
        }
    }

    /** Крыши, трубы и всё, что летает рядом. */
    private void ground(Cam cam, Match g, int self) {
        if (cam.y < 16) {
            main.put(roof);
            main.put(vane).move(-4.75F, -1.55F, 0).rotY(0.5F * sin(time * 0.6F));
        }
        for (int i = 0; i < 3; i++) if (cam.y < 14 + i * 8) main.put(town[i]);
        int k0 = Math.max(0, (int) ((cam.y - 14) / 5.2F)), k1 = (int) ((cam.y + 16) / 5.2F);
        for (int k = k0; k <= k1; k++) {
            float y = 5.5F + k * 5.2F + 2 * unit(k, 21), side = k % 2 == 0 ? -1 : 1, z = -15 - 9 * unit(k, 22), x = side * (6.5F + 7 * unit(k, 23));
            float bob = 0.35F * sin(time * 0.8F + k);
            if (y < 27) main.put(balloon[k % 4]).move(x * 1.15F, y + bob, z).rotY(0.5F * sin(time * 0.35F + k * 2)).scale(1.35F);
            else if (y < 50) {
                if (k % 3 == 1) saucer(k, y + bob, z);
                else main.put(balloon[k % 4]).move(x * 1.1F, y + bob, z).rotY(0.5F * sin(time * 0.35F + k * 2)).scale(1.2F);
            } else if (k % 2 == 0) saucer(k, y + bob, z);
            else main.put(sat).move(x, y + bob, z + 5).rotY(time * 0.3F + k).rotZ(0.35F + 0.2F * sin(time * 0.5F + k)).scale(0.95F);
        }
    }

    private void saucer(int k, float y, float z) {
        float w = 17, x = (time * (1.6F + unit(k, 24)) + 100 * unit(k, 25)) % (4 * w) - 2 * w;
        main.put(ufo).move(k % 4 == 0 ? x : -x, y, z).rotZ(0.10F * sin(time * 2 + k)).rotY(time * 1.2F).scale(0.95F);
    }

    /** Башня со своей трубой и хватайкой; видны только котики между lo и hi. */
    private void tower(Tower t, int seat, float bx, float by, float bz, float lo, float hi, boolean me, boolean play) {
        if (lo < 1) {
            main.put(chimney).move(bx, by, bz);
            main.put(pillow[seat]).move(bx, by, bz);
        }
        int n = t.cats.size();
        for (int i = n - 1; i >= 0; i--) {
            Cat c = t.cats.get(i);
            float y = by + c.y;
            if (y > hi) continue;
            if (y + 2 < lo) break;
            float press = i < n - 1 ? 0.10F * squash(t.cats.get(i + 1).age) : 0.20F * squash(c.age), b = t.bend(c.y), turn = i < n - LOOSE ? 0 : -t.tilt * (0.45F + 0.11F * Math.max(0, c.y - t.root()));
            int look = i == n - 1 ? c.age < 1.2F && c.exact ? HAPPY : t.over > 0.05F ? OH : mood(c, i) : t.cats.get(i + 1).age < 0.35F ? SQUINT : mood(c, i);
            m.id().move(bx + c.x + b, y, bz).rotZ(c.roll + turn).scale(1 + press * 0.7F, 1 - press, 1 + press * 0.4F);
            boolean up = hash(c.coat + i * 7, 5) % 3 == 0;
            cat(m, c.kind, c.coat, c.side, look, up, 0.10F * sin(time * 1.6F + i * 1.3F), 0.03F * sin(time * 1.1F + i));
        }
        if (t.falling != null) {
            float y = by + t.falling.y;
            m.id().move(bx + t.falling.x, y, bz).rotZ(0.04F * sin(time * 22)).scale(0.96F, 1.05F, 0.96F);
            cat(m, t.falling.kind, t.falling.coat, t.falling.side, OH, true, 0.2F * sin(time * 18), 0);
        }
        Crane k = cranes[seat];
        float hy = by + k.y;
        if (hy - 2 > hi || hy + 9 < lo || t.stopped && t.held == null) return;
        float h = t.held == null ? 1 : HIGH[t.held.kind], drop = 3.2F * k.in * k.in, y = hy + drop - h / 2, top = y + 1.62F;
        m.id().move(bx + t.hookX, top, bz).rotZ(k.tilt);
        main.put(hub).set(m).move(0, 0, 0);
        float a = 0.55F * k.claw;
        main.put(clawL).set(m).move(-0.25F, 0.06F, 0).rotZ(-a);
        main.put(clawR).set(m).move(0.25F, 0.06F, 0).rotZ(a);
        if (t.held == null) return;
        q.set(m).move(0, -1.62F, 0);
        cat(q, t.held.kind, t.held.coat, t.held.side, me && Math.abs(t.hookV) > 5.5F ? SQUINT : OH, false, 0.25F * sin(time * 5), 0.05F * sin(time * 3));
        if (!me || !play || k.in > 0.1F) return;
        float to = by + t.height() + 0.10F, from = y - 0.20F;
        for (float d = to; d < from; d += 0.24F) main.put(dash).move(bx + t.hookX, d, bz + 0.72F);
    }

    private static float squash(float age) {
        return age > 0.6F ? 0 : (float) (Math.cos(age * 20) * Math.exp(-age * 7));
    }

    private int mood(Cat c, int i) {
        int h = hash(c.coat * 31 + i, 3);
        if (sin(time * 0.9F + h % 64) > 0.985F) return SLEEP;     // моргнул
        return h % 4 == 0 ? SLEEP : h % 4 == 1 ? HAPPY : OPEN;
    }

    /** Котик-батон: туловище, голова, лапы, хвост; место и поворот — в m. */
    private void cat(Mat at, int kind, int c, int side, int look, boolean up, float wag, float nod) {
        float l = LEN[kind], h = HIGH[kind], d = DEEP[kind], k = HEAD[kind], hx = side * (l / 2 - 0.42F * k);
        main.put(body[kind][c][side > 0 ? 1 : 0]).set(at);
        main.put(head[look][c]).set(at).move(hx, h * 0.55F, d / 2 + 0.10F * k).rotZ(nod).scale(k);
        main.put(tail[up ? 1 : 0][c]).set(at).move(-side * l / 2 * 0.94F, h * 0.42F, 0.1F).scale(side, 1, 1).rotZ(wag);
    }

    private void fall(Fall f, float bx, float by, float bz, float lo, float hi) {
        float x = bx + f.x, y = by + f.y, z = bz + f.z;
        if (y < lo || y > hi) return;
        if (f.t < f.open) {
            float h = HIGH[f.kind] / 2;
            m.id().move(x, y + h, z).rotZ(f.roll).move(0, -h, 0);
            cat(m, f.kind, f.coat, f.side, OH, true, 0.3F * sin(time * 20), 0);
            return;
        }
        float s = back((f.t - f.open) / 0.3F), sway = 0.16F * sin(time * 1.7F + f.sway);
        m.id().move(x, y, z).rotZ(sway).scale(0.3F + 0.7F * s);
        main.put(sit[f.coat]).set(m).rotY(0.25F).rotZ(0.10F).scale(0.72F);
        main.put(umb[f.umb]).set(m).move(-0.02F, 0.85F, 0).rotY(time * 0.5F);
    }

    /** Котик для меню и итогов: сидит с поднятыми лапками. */
    void sitting(int coat, float x, float y, float z, float hop, float turn) {
        main.put(sit[coat]).move(x, y + hop, z).rotY(turn);
    }
}
