package com.retrotech.games.bombers;

import static com.retrotech.games.bombers.Arena.*;
import static com.retrotech.games.engine.Motion.*;

import com.retrotech.games.bombers.Arena.Bomb;
import com.retrotech.games.bombers.Arena.Bug;
import com.retrotech.games.bombers.Arena.Cat;
import com.retrotech.games.bombers.Arena.Item;
import com.retrotech.games.bombers.Arena.Mode;
import com.retrotech.games.bombers.Arena.Stage;
import com.retrotech.games.engine.*;

/** Поле в объёме: пять арен, котики с шапками, котобомбы, взрывы лапами, щепки, а ещё сцена с занавесом для комнаты и награждения. */
final class View {
    static final String[] COATS = {"ginger", "grey", "cream", "tuxedo"}, MAPS = {"garden", "ice", "neon", "orbit", "bakery"};
    /** Цвета мест: они же у бомб, кружков и краски. */
    static final int[] SEAT = {0xFFFF8A3C, 0xFF5AA8F2, 0xFFFF7AB0, 0xFF8C6CF0};
    static final int HATS = 12, PROPELLER = 10;
    /** Как котик стоит. */
    static final int STAND = 0, RUN = 1, HOLD = 2, STUN = 3, CHEER = 4, SAD = 5, SIT = 6, WAVE = 7;
    static final float LEAN = -0.52F;
    private static final int CHIPS = 96;
    private static final int[] FIRE = {0xFFFF9A3C, 0xFF8ADCFF, 0xFFFF6EC4, 0xFFB48CFF, 0xFFFF8AB0};
    /** Откуда летит фитиль: точки хвоста бомбы. */
    private static final float[][] TAIL = {{0.26F, 0.34F, -0.22F}, {0.44F, 0.42F, -0.26F}, {0.56F, 0.58F, -0.24F}, {0.56F, 0.78F, -0.18F}, {0.44F, 0.90F, -0.12F}};
    /** Зрители по картам: x, z, шкура, шапка. */
    private static final float[][][] CROWD = {
            {{-7.5F, -1.9F, 2, 6}, {7.6F, -2.0F, 0, 3}, {-7.2F, 0.9F, 1, 4}, {7.3F, 0.8F, 3, 0}},
            {{-7.4F, -1.8F, 0, 2}, {7.5F, -1.9F, 1, 7}, {-7.2F, 0.7F, 3, 2}, {7.3F, 0.8F, 2, 2}},
            {},
            {{-7.9F, -0.4F, 0, 0}, {7.9F, -0.3F, 2, 0}},
            {{-7.9F, -2.0F, 1, 1}, {7.9F, -1.2F, 2, 1}, {-8.0F, 0.4F, 0, 9}}};

    private final Model md;
    private final Parts parts;
    private final int[] sky, arena, block, plank, glow, bomb, dash, paint, disc, spark, item = new int[8], bug, hat = new int[HATS], aircar;
    private final int[][] crate = new int[5][], blast = new int[5][], tail = new int[4][], cat = new int[4][];
    private final int bombHot, dashW, crown, mark, tele, belt, warn, cloud, halo, scorch, shadow, fish, bubble, spin, ovenL, ovenR, stage, podium, curtain, propel, helmet;
    private final Mat root = new Mat(), body = new Mat(), head = new Mat(), t = new Mat();
    final Fx fx = new Fx();
    private float time, shake, joy, ambient;
    // котики: поворот, шаг, сплющивание, показать метку, где были
    private final float[] face = new float[SEATS], walk = new float[SEATS], squash = new float[SEATS], hello = new float[SEATS], lx = new float[SEATS], ly = new float[SEATS], glad = new float[SEATS], idle = new float[SEATS];
    private final float[] burnt = new float[N], grown = new float[N], inked = new float[N], bugYaw = new float[64];
    private final byte[] ink = new byte[N];
    /** Щепки: место, скорость, повороты, сколько жить. */
    private final float[][] chip = new float[CHIPS][9];
    private int chips;
    int hint = -1;
    float hintT;

    View(Model md) {
        this.md = md;
        parts = new Parts(md, 1100);
        sky = md.all("sky_", MAPS);
        arena = md.all("arena_", MAPS);
        block = md.all("block_", MAPS);
        plank = md.all("plank_", MAPS);
        glow = md.all("glow_", MAPS);
        for (int m = 0; m < 5; m++) {
            crate[m] = md.all("crate_" + MAPS[m], "0", "1");
            blast[m] = md.all("blast_" + MAPS[m] + "_", "c", "h", "e");
        }
        String[] four = {"0", "1", "2", "3"};
        for (int i = 0; i < 4; i++) {
            tail[i] = md.all("tail_" + i, four);
            cat[i] = md.all(COATS[i] + "_", "body", "head", "arm_l", "arm_r", "leg_l", "leg_r", "tail", "cap");
        }
        bomb = md.all("bomb_", four);
        dash = md.all("dash_", four);
        paint = md.all("paint_", four);
        disc = md.all("disc_", four);
        spark = md.all("spark_", "0", "1");
        bug = md.all("bug_", "0", "1", "2", "3", "4");
        aircar = md.all("aircar_", "0", "1", "2");
        for (int i = 0; i < 8; i++) item[i] = i == Item.FISH.ordinal() ? -1 : md.id("item_" + i);
        for (int i = 1; i < HATS; i++) hat[i] = md.id("hat_" + i);
        bombHot = md.id("bomb_hot");
        dashW = md.id("dash_w");
        crown = md.id("crown");
        mark = md.id("mark");
        tele = md.id("tele");
        belt = md.id("belt");
        warn = md.id("warn");
        cloud = md.id("cloud");
        halo = md.id("halo");
        scorch = md.id("scorch");
        shadow = md.id("shadow");
        fish = md.id("fish");
        bubble = md.id("bubble");
        spin = md.id("spin");
        ovenL = md.id("oven_l");
        ovenR = md.id("oven_r");
        stage = md.id("stage");
        podium = md.id("podium");
        curtain = md.id("curtain");
        propel = md.id("propel");
        helmet = md.id("helmet");
    }

    static float wx(float x) {
        return x - (W - 1) / 2F;
    }

    static float wz(float y) {
        return y - (H - 1) / 2F;
    }

    /** Новый раунд: всё старое убрать. */
    void reset() {
        fx.clear();
        shake = joy = 0;
        chips = 0;
        hint = -1;
        java.util.Arrays.fill(burnt, 0);
        java.util.Arrays.fill(grown, 0);
        java.util.Arrays.fill(inked, 0);
        java.util.Arrays.fill(ink, (byte) 0);
        java.util.Arrays.fill(squash, 0);
        java.util.Arrays.fill(glad, 0);
        for (int i = 0; i < SEATS; i++) {
            face[i] = (float) Math.PI;
            hello[i] = 3.6F;
            lx[i] = -99;
        }
    }

    // ------------------------------------------------------------------ события
    void placed(Bomb b) {
        if (b.cell() == hint) hint = -1;
        fx.burst(Fx.PUFF, 5, wx(b.x), 0.10F, wz(b.y), 0.35F, 1.0F, 0.5F, 0.35F, 0, 0xFFFFFFFF, 0xFFE9E0F2);
    }

    void boom(Arena a, int cell, boolean mega) {
        int m = a.stage.ordinal();
        float x = wx(cell % W), z = wz(cell / W);
        shake = Math.min(1.2F, shake + (mega ? 0.9F : 0.42F));
        joy = Math.min(1, joy + 0.35F);
        fx.burst(Fx.SPARK, mega ? 16 : 8, x, 0.7F, z, 0.4F, 4.2F, 3.2F, 0.5F, 6, 0xFFFFF3B0, FIRE[m], 0xFFFFFFFF);
        fx.burst(Fx.DOT, 8, x, 0.6F, z, 0.4F, 3.4F, 4.0F, 0.7F, 9, 0xFFFFE27A, FIRE[m]);
    }

    void crate(Arena a, int cell) {
        float x = wx(cell % W), z = wz(cell / W);
        for (int i = 0; i < 5; i++) chip(x, 0.45F, z, 2.6F);
        fx.burst(Fx.PUFF, 4, x, 0.45F, z, 0.3F, 1.2F, 0.7F, 0.5F, 0, 0xFFFFF6EA, 0xFFE8D8C8);
    }

    private void chip(float x, float y, float z, float v) {
        if (chips >= CHIPS) return;
        float[] c = chip[chips++];
        java.util.Random r = fx.rnd;
        c[0] = x + (r.nextFloat() - 0.5F) * 0.6F;
        c[1] = y + r.nextFloat() * 0.3F;
        c[2] = z + (r.nextFloat() - 0.5F) * 0.6F;
        c[3] = (r.nextFloat() - 0.5F) * 2 * v;
        c[4] = 2.6F + r.nextFloat() * 3.4F;
        c[5] = (r.nextFloat() - 0.5F) * 2 * v;
        c[6] = r.nextFloat() * 6;
        c[7] = (r.nextFloat() - 0.5F) * 22;
        c[8] = 0.9F + r.nextFloat() * 0.5F;
    }

    void took(Cat c, Item i) {
        squash[c.seat] = 1;
        glad[c.seat] = 0.5F;
        fx.burst(i == Item.FISH ? Fx.PLUS : Fx.STAR, 8, wx(c.x), 1.0F, wz(c.y), 0.4F, 1.5F, 2.0F, 0.6F, 3, 0xFFFFE27A, 0xFFFFFFFF, SEAT[c.seat]);
    }

    void hurt(Cat c, boolean dead) {
        float x = wx(c.x), z = wz(c.y);
        if (!dead) {
            fx.burst(Fx.SPARK, 14, x, 0.9F, z, 0.6F, 2.6F, 1.6F, 0.6F, 1, 0xFF9FE3FF, 0xFFFFFFFF);
            shake = Math.max(shake, 0.4F);
            return;
        }
        shake = Math.max(shake, 0.7F);
        joy = 1;
        fx.burst(Fx.STAR, 14, x, 1.0F, z, 0.4F, 3.0F, 3.4F, 0.9F, 5, 0xFFFFE27A, 0xFFFFFFFF, SEAT[c.seat]);
        fx.burst(Fx.PUFF, 9, x, 0.6F, z, 0.4F, 1.8F, 1.0F, 0.6F, 0, 0xFFFFFFFF, 0xFFE9E0F2);
        fx.burst(Fx.HEART, 3, x, 1.2F, z, 0.3F, 0.8F, 1.8F, 1.1F, 1, 0xFFFF6E94);
    }

    void bounce(Bomb b) {
        int c = b.cell();
        fx.burst(Fx.PUFF, 4, wx(c % W), 0.12F, wz(c / W), 0.3F, 0.9F, 0.4F, 0.3F, 0, 0xFFFFFFFF);
    }

    void kick(Bomb b) {
        fx.burst(Fx.STAR, 4, wx(b.x), 0.3F, wz(b.y), 0.3F, 1.2F, 1.2F, 0.35F, 3, 0xFFFFFFFF, 0xFFFFE27A);
    }

    void stun(Cat c) {
        fx.burst(Fx.STAR, 7, wx(c.x), 1.4F, wz(c.y), 0.3F, 1.4F, 1.4F, 0.6F, 2, 0xFFFFE27A, 0xFFFFFFFF);
    }

    void teleport(Cat c, int from) {
        for (int cell : new int[] {from, c.cell()}) fx.burst(Fx.SPARK, 9, wx(cell % W), 0.5F, wz(cell / W), 0.4F, 1.4F, 2.8F, 0.5F, -1, 0xFF5CE8F2, 0xFFFFFFFF, 0xFFB08CFF);
        hello[c.seat] = 1.2F;
    }

    void back(Cat c) {
        hello[c.seat] = 2;
        face[c.seat] = (float) Math.PI;
        fx.burst(Fx.PLUS, 10, wx(c.x), 0.8F, wz(c.y), 0.5F, 1.4F, 1.8F, 0.6F, 1, 0xFFFFFFFF, SEAT[c.seat]);
    }

    /** С неба упал блок или вырос ящик. */
    void fall(Arena a, int cell) {
        if (a.tile[cell] == BLOCK) {
            shake = Math.max(shake, 0.30F);
            fx.burst(Fx.PUFF, 5, wx(cell % W), 0.12F, wz(cell / W), 0.5F, 1.6F, 0.5F, 0.4F, 0, 0xFFFFFFFF, 0xFFD8CCE4);
        } else grown[cell] = 1;
    }

    void oven() {
        shake = Math.max(shake, 0.5F);
    }

    void bug(Bug b, boolean dead) {
        fx.burst(dead ? Fx.STAR : Fx.SPARK, dead ? 12 : 7, wx(b.x), 0.4F, wz(b.y), 0.3F, 2.4F, 2.4F, 0.7F, 5, 0xFFFFE27A, 0xFFFFFFFF, 0xFF9AA2B8);
        if (dead) for (int i = 0; i < 4; i++) chip(wx(b.x), 0.3F, wz(b.y), 2.4F);
        joy = 1;
    }

    // ------------------------------------------------------------------ ход времени
    void update(float dt, Session s) {
        time += dt;
        fx.update(dt);
        shake = down(shake, dt * 2.6F);
        joy = down(joy, dt * 0.7F);
        hintT = down(hintT, dt);
        if (hintT <= 0) hint = -1;
        for (int i = chips - 1; i >= 0; i--) {
            float[] c = chip[i];
            c[8] -= dt;
            if (c[8] <= 0) {
                chip[i] = chip[--chips];
                chip[chips] = c;
                continue;
            }
            c[4] -= 13 * dt;
            c[0] += c[3] * dt;
            c[1] += c[4] * dt;
            c[2] += c[5] * dt;
            c[6] += c[7] * dt;
            if (c[1] < 0.05F && c[4] < 0) {                      // отскок от пола
                c[1] = 0.05F;
                c[4] *= -0.35F;
                c[3] *= 0.5F;
                c[5] *= 0.5F;
                c[7] *= 0.4F;
            }
        }
        if (s == null || s.match == null) return;
        Arena a = s.match.arena;
        for (Cat c : a.cats) {
            int i = c.seat;
            squash[i] = down(squash[i], dt * 4);
            hello[i] = down(hello[i], dt);
            glad[i] = down(glad[i], dt);
            float x = s.x(c), y = s.y(c), to = idle[i] > 0.55F && !c.ghost ? (float) Math.PI + 0.3F * sin(time + i) : yaw(s.facing(c)), d = to - face[i];      // постоял — обернулся к нам
            while (d > Math.PI) d -= (float) (Math.PI * 2);
            while (d < -Math.PI) d += (float) (Math.PI * 2);
            face[i] += d * Math.min(1, dt * 16);
            float step = Math.abs(x - lx[i]) + Math.abs(y - ly[i]);
            if (step < 0.8F) walk[i] += step * 7.5F;
            idle[i] = s.moving(c) ? 0 : idle[i] + dt;
            if (step > 0.0008F && c.skates > 2 && !c.ghost && fx.rnd.nextFloat() < dt * 10) fx.add(Fx.PUFF, wx(x), 0.08F, wz(y), 0, 0.3F, 0, 0.3F, 0xFFFFFFFF, 0);
            lx[i] = x;
            ly[i] = y;
        }
        for (int i = 0; i < a.bugs.size(); i++) {
            Bug b = a.bugs.get(i);
            float to = b.dir == 1 ? (float) Math.PI : b.dir == 2 ? 0 : b.dir == 3 ? (float) -Math.PI / 2 : (float) Math.PI / 2, d = to - bugYaw[b.id & 63];
            while (d > Math.PI) d -= (float) (Math.PI * 2);
            while (d < -Math.PI) d += (float) (Math.PI * 2);
            bugYaw[b.id & 63] += d * Math.min(1, dt * 10);
        }
        for (int i = 0; i < N; i++) {
            if (a.flame[i] > 0) burnt[i] = 1;
            else burnt[i] = down(burnt[i], dt * 0.35F);
            grown[i] = down(grown[i], dt * 3.2F);
            inked[i] = down(inked[i], dt * 3.5F);
            if (ink[i] != a.paint[i]) {
                ink[i] = a.paint[i];
                inked[i] = 1;
            }
        }
        ambience(dt, a);
    }

    static float yaw(int dir) {
        return dir == 1 ? 0 : dir == 2 ? (float) Math.PI : dir == 3 ? (float) Math.PI / 2 : (float) -Math.PI / 2;
    }

    /** Воздух каждой карты: лепестки, снег, огоньки, мука. */
    private void ambience(float dt, Arena a) {
        ambient -= dt;
        if (ambient > 0) return;
        float x = (fx.rnd.nextFloat() - 0.5F) * 15, z = -7 + fx.rnd.nextFloat() * 11;
        switch (a.stage) {
            case GARDEN -> {
                ambient = 0.28F;
                fx.add(Fx.CONFETTI, x, 4.6F, z, 0.7F, -0.7F, 0.2F, 3.4F, fx.rnd.nextBoolean() ? 0xFFFFB8D0 : 0xFFFFE8F0, 0.3F);
            }
            case ICE -> {
                ambient = 0.055F;
                fx.add(Fx.DOT, x, 5.6F, z, 0.4F * (fx.rnd.nextFloat() - 0.3F), -1.5F, 0.1F, 3.6F, 0xF0FFFFFF, 0);
            }
            case NEON -> {
                ambient = 0.22F;
                fx.add(Fx.PLUS, x, -1 + fx.rnd.nextFloat() * 2, -5.4F - fx.rnd.nextFloat() * 3, 0, 1.2F, 0, 1.8F, fx.rnd.nextBoolean() ? 0xC05CE8F2 : 0xC0FF6EB4, 0);
            }
            case ORBIT -> {
                ambient = 0.9F;
                fx.add(Fx.SPARK, x, 3, -7.5F, 5, -2.4F, 0, 0.7F, 0xFFFFFFFF, 0);
            }
            case BAKERY -> {
                ambient = 0.55F;
                int r = fx.rnd.nextInt(5) * 2;
                fx.add(Fx.STEAM, fx.rnd.nextBoolean() ? -6.05F : 6.05F, 1.1F, wz(r), 0, 0.5F, 0, 1.5F, 0xFFFFFFFF, 0);
            }
        }
    }

    // ------------------------------------------------------------------ кадр: поле
    /** Обычный вид, как из-под потолка; k — насколько наехать на точку (x, z). */
    void aim(Cam cam, float x, float z, float k, float turn) {
        k = ease(k);
        float sx = shake * 0.10F * sin(time * 71), sy = shake * 0.10F * sin(time * 57 + 1);
        cam.zoom(46, 60);
        float d = 1 - 0.52F * k, tx = x * k * 0.9F, tz = z * k * 0.9F;
        cam.set(tx + 10.0F * d * (float) Math.sin(turn) * 0.72F + sx, 10.55F * d + sy, tz + 7.75F * d * (float) Math.cos(turn) - 0.4F * k, turn * 0.72F, -0.945F + 0.05F * k);
    }

    void draw(com.retrotech.games.engine.Stage st, Cam cam, Session s, int[] hats) {
        Arena a = s.match.arena;
        int m = a.stage.ordinal();
        parts.clear();
        decals(a, m);
        field(a, m);
        for (int i = 0; i < a.bombs.size(); i++) bomb(s, a, a.bombs.get(i));
        if (hint >= 0 && a.bombAt(hint) == null) {
            float k = Motion.back(Math.min(1, (0.45F - hintT) / 0.14F));
            Mat q = parts.put(bomb[s.seat]).move(wx(hint % W), 0, wz(hint / W)).rotX(LEAN).scale(k);
            tail(s.seat, q, 1);
        }
        for (int i = 0; i < a.bugs.size(); i++) bug(s, a.bugs.get(i));
        for (Cat c : a.cats) if (c.here) player(s, a, c, hats[c.seat]);
        crowd(a, m);
        for (int i = 0; i < chips; i++) {
            float[] c = chip[i];
            parts.put(plank[m]).move(c[0], c[1], c[2]).rotY(c[6] * 0.7F).rotX(c[6]).scale(Math.min(1, c[8] * 4) * 1.15F);
        }
        st.begin(cam);
        // небо — лист на расстоянии 40
        t.at(cam.x, cam.y, cam.z).rotY(cam.yaw).rotX(cam.pitch).move(m == Stage.ORBIT.ordinal() ? -cam.x * 0.4F : 0, 0, -40).scale(40);
        st.part(sky[m], t.m, 0xFFFFFFFF, false);
        t.id();
        st.part(arena[m], t.m, 0xFFFFFFFF, false);
        parts.draw(st, false);
        st.part(arena[m], t.id().m, 0xFFFFFFFF, true);
        parts.draw(st, true);
        fx.draw3(st, cam);
        st.end();
    }

    /** То, что лежит на полу: следы, краска, полосы опасности, тени, отсветы. */
    private void decals(Arena a, int m) {
        for (int i = 0; i < N; i++) {
            float x = wx(i % W), z = wz(i / W);
            if (a.tile[i] == PILLAR || a.tile[i] == BLOCK) continue;
            if (ink[i] > 0) parts.put(paint[ink[i] - 1]).move(x, 0.006F, z).rotY(((i * 7) & 3) * (float) Math.PI / 2).scale(1 - 0.75F * ease(inked[i]));
            else if (burnt[i] > 0 && a.flame[i] == 0) parts.put(scorch, Ui.alpha(0xFFFFFFFF, Math.min(1, burnt[i] * 1.5F))).move(x, 0.005F, z).rotY(i);
            if (a.fallT[i] > 0) {
                float k = 1 - a.fallT[i] / (float) FALL_WARN;
                if (time * 7 % 1 < 0.6F) parts.put(warn).move(x, 0.009F, z);
                parts.put(shadow).move(x, 0.011F, z).scale(0.3F + 0.35F * k);
            }
            if (a.tile[i] == CRATE) parts.put(shadow).move(x + 0.10F, 0.008F, z + 0.10F).scale(0.66F);
            if (a.flame[i] > 0) parts.put(glow[m], Ui.alpha(0xFFFFFFFF, Math.min(1, a.flame[i] / 12F))).move(x, 0.02F, z).scale(1.35F);
        }
        if (a.ovenRow >= 0 && a.ovenT > 0 && time * (a.ovenT < 40 ? 9 : 5) % 1 < 0.62F) for (int x = 0; x < W; x++) {
            int c = at(x, a.ovenRow);
            if (a.tile[c] == FLOOR) parts.put(warn).move(wx(x), 0.009F, wz(a.ovenRow));
        }
    }

    private void field(Arena a, int m) {
        for (int i = 0; i < N; i++) {
            float x = wx(i % W), z = wz(i / W);
            if (a.tile[i] == CRATE) {
                float k = grown[i] > 0 ? Motion.back(1 - grown[i]) : 1;
                parts.put(crate[m][(i * 7 + i / W * 3) >> 1 & 1]).move(x, 0, z).rotY(((i * 37) % 7 - 3) * 0.02F).scale(k);
            } else if (a.tile[i] == BLOCK) parts.put(block[m]).move(x, 0, z);
            if (a.fallT[i] > 0) {
                float k = a.fallT[i] / (float) FALL_WARN;
                parts.put(block[m]).move(x, 11 * (1 - (1 - k) * (1 - k)), z).rotY(k * 2);
            }
            if (a.item[i] > 0) item(a, i, x, z);
            if (a.belt[i] > 0) {
                float f = (time * 1.25F) % 1 - 0.5F;
                parts.put(belt).move(x + DX[a.belt[i]] * f, 0.012F, z + DY[a.belt[i]] * f).rotY(yaw(a.belt[i])).scale(Math.min(1, (0.5F - Math.abs(f)) * 6));
            }
            if (a.tele[i] >= 0) parts.put(tele, i / W == 4 ? 0xFFFFFFFF : 0xFFFFC0F0).move(x, 0.012F, z).rotY(time * 2.4F).scale(1 + 0.05F * sin(time * 5));
            if (a.flame[i] > 0) flame(a, m, i, x, z);
        }
        if (m == Stage.BAKERY.ordinal() && a.ovenRow >= 0 && a.ovenT < OVEN_WARN) {
            float k = 1 + 0.10F * sin(time * 30);
            parts.put(ovenL).move(-6.05F, 0, wz(a.ovenRow)).scale(k, 1, 1);
            parts.put(ovenR).move(6.05F, 0, wz(a.ovenRow)).scale(k, 1, 1);
        }
        if (m == Stage.NEON.ordinal()) for (int i = 0; i < 6; i++) {       // машины летят между домами
            float f = (time * (0.05F + 0.013F * i) + i * 0.37F) % 1, u = -22 + 44 * f;
            boolean side = i % 2 == 0;
            Mat q = parts.put(aircar[i % 3]);
            if (side) q.move(u * (i % 4 == 0 ? 1 : -1), -7 - i, -7.2F - i * 0.7F).rotY(i % 4 == 0 ? (float) Math.PI / 2 : (float) -Math.PI / 2);
            else q.move((i % 4 == 1 ? 8.6F : -8.8F) + i * 0.3F, -8 - i, u * 0.7F).rotY(i % 4 == 1 ? 0 : (float) Math.PI);
            q.scale(0.62F);
        }
    }

    private void item(Arena a, int i, float x, float z) {
        int k = a.item[i] - 1;
        float in = Motion.back(Math.min(1, a.itemT[i] / 16F)), bob = 0.05F * sin(time * 3.4F + i);
        parts.put(shadow).move(x, 0.010F, z).scale(0.42F * in);
        if (item[k] < 0) parts.put(fish).move(x, 0.48F + bob, z).rotX(-0.55F).rotY(0.7F * sin(time * 2.2F + i)).scale(1.55F * in);
        else parts.put(item[k]).move(x, 0.50F + bob, z).rotX(-0.80F).rotZ(0.05F * sin(time * 2.6F + i)).scale(in);
        parts.put(dashW).move(x, 0, z).rotY(time * 0.9F).scale(in);
    }

    private void flame(Arena a, int m, int i, float x, float z) {
        int age = FLAME - a.flame[i], k = a.flameK[i], d = k == 0 ? 0 : (k - 1) % 4 + 1;
        float s = age < 5 ? 0.35F + 0.75F * age / 5F : a.flame[i] < 9 ? a.flame[i] / 9F * 1.05F : 1.05F + 0.05F * sin(time * 40 + i * 2);
        float turn = d == 1 ? (float) Math.PI / 2 : d == 2 ? (float) -Math.PI / 2 : d == 3 ? (float) Math.PI : 0;
        if (k == 0) parts.put(blast[m][0]).move(x, 0, z).rotY(time * 5).scale(s);
        else parts.put(blast[m][k > 4 ? 2 : 1]).move(x, 0, z).rotY(turn).scale(k > 4 ? s : 1.06F, s, s);
    }

    // ------------------------------------------------------------------ бомбы
    private void bomb(Session s, Arena a, Bomb b) {
        int o = b.owner < 0 ? 3 : b.owner;
        float x = b.px + (b.x - b.px) * s.part, y = b.py + (b.y - b.py) * s.part, h = 0, f = b.fuse / (float) FUSE;
        boolean hot = b.state != FLY && (b.fuse < 18 ? b.fuse % 4 < 2 : b.fuse < 50 && b.fuse % 10 < 4);
        float beat = 1 + (0.05F + 0.05F * (1 - f)) * sin(time * (9 + 14 * (1 - f))), big = b.mega ? 1.28F : 1.02F;
        Mat q = parts.put(hot ? bombHot : bomb[o]);
        if (b.state == HELD) {
            Cat c = a.cats[b.holder];
            q.move(wx(s.x(c)), 0, wz(s.y(c))).rotX(LEAN).move(0, 1.72F, 0).rotZ(0.10F * sin(time * 9)).scale(big * beat);
        } else {
            if (b.state == FLY) {
                float k = Math.min(1, (b.t + s.part) / b.life), top = b.life > 15 ? 1.5F : 0.7F;
                h = 4 * top * k * (1 - k) + (b.life > 15 ? 1.4F * (1 - k) : 0);
            } else parts.put(dash[o]).move(wx(x), 0, wz(y)).rotY(-time * 1.4F).scale(big);
            float pop = b.state == Arena.SIT && b.fuse > FUSE - 9 ? Motion.back((FUSE - b.fuse) / 9F) : 1;
            parts.put(shadow).move(wx(x), 0.012F, wz(y)).scale(0.44F * big * Math.max(0.4F, 1 - h * 0.25F));
            q.move(wx(x), h, wz(y)).rotX(LEAN).rotZ(b.state == FLY ? -(b.t + s.part) * 0.22F * (b.dir == 3 ? -1 : 1) : b.state == SLIDE ? 0.12F * sin(time * 20) : 0).scale(big * beat * Math.max(0.2F, pop), big * (2 - beat) * Math.max(0.2F, pop), big * beat * Math.max(0.2F, pop));
        }
        if (b.mega) parts.put(crown).set(q).move(0, 0.70F, 0);
        tail(o, q, f);
    }

    /** Хвост-фитиль: сколько осталось — столько и нарисовано, на конце искра. */
    private void tail(int o, Mat q, float f) {
        float n = Math.max(0.12F, f) * 4;
        for (int i = 0; i < 4 && i < n; i++) parts.put(tail[o][i]).set(q);
        int i = Math.min(3, (int) n);
        float k = Math.min(1, n - i);
        float[] p = TAIL[i], e = TAIL[i + 1];
        parts.put(spark[time * 14 % 1 < 0.5F ? 0 : 1]).set(q).move(p[0] + (e[0] - p[0]) * k, p[1] + (e[1] - p[1]) * k, p[2] + (e[2] - p[2]) * k).scale(0.9F + 0.25F * sin(time * 37));
    }

    // ------------------------------------------------------------------ враги
    private void bug(Session s, Bug b) {
        float x = wx(b.px + (b.x - b.px) * s.part), z = wz(b.py + (b.y - b.py) * s.part), k = b.small ? 0.72F : 1, y = b.kind == 2 ? 0.14F + 0.08F * sin(time * 4 + b.id) : 0.02F * Math.abs(sin(time * 17 + b.id));
        if (b.safe > 0 && time * 12 % 1 < 0.4F) return;
        parts.put(shadow).move(x, 0.012F, z).scale(b.kind == 4 ? 1.05F : 0.62F * k);
        parts.put(bug[b.kind], b.safe > 0 ? 0xFFFF9A9A : 0xFFFFFFFF).move(x, y, z).rotX(-0.22F).rotY(bugYaw[b.id & 63] + 0.06F * sin(time * 9 + b.id)).scale(k * (b.kind == 2 ? 1 + 0.05F * sin(time * 6) : 1));
        if (b.kind != 2) parts.put(spin).move(x, 0.02F, z).rotY(time * 15).scale(b.kind == 4 ? 1.7F : 0.9F * k);
    }

    // ------------------------------------------------------------------ котики
    private void player(Session s, Arena a, Cat c, int hat) {
        int i = c.seat;
        if (c.respawn > 0) return;
        float x = wx(s.x(c)), z = wz(s.y(c));
        if (c.ghost) {
            float y = 1.0F + 0.08F * sin(time * 2.4F + i);
            parts.put(cloud).move(x, y - 0.20F, z).scale(0.95F);
            root.at(x, y - 0.12F, z).rotX(LEAN * 0.8F).rotY(face[i]).scale(0.74F);
            pose(i, hat, SIT, time + i, 0xFFEAF2FF);
            parts.put(halo).set(head).move(0, 0.90F, 0).rotX(0.2F);
            if (c.cool > 0) return;
            parts.put(bomb[i]).set(root).move(0, 1.70F, 0).rotY(-face[i]).scale(0.85F);
            return;
        }
        if (c.safe > 0 && a.tick > 0 && time * 11 % 1 < 0.35F) return;
        boolean held = a.holds(c) != null, end = a.over;
        boolean won = end && (a.mode == Mode.RAID ? a.winner >= 0 : a.winner >= 0 && a.cats[a.winner].team == c.team);
        int p = c.stun > 0 ? STUN : won ? CHEER : end ? SAD : held ? HOLD : s.moving(c) ? RUN : glad[i] > 0 ? CHEER : STAND;
        float sq = 0.20F * squash[i] * sin(squash[i] * 9), hop = won ? 0.35F * Math.abs(sin(time * 7 + i)) : p == RUN ? 0.05F * Math.abs(sin(walk[i])) : 0;
        parts.put(disc[i]).move(x, 0.013F, z).scale(hello[i] > 0 && s.mine(i) ? 1.1F + 0.12F * sin(time * 9) : 1);
        parts.put(shadow).move(x, 0.020F, z).scale(0.46F);
        float yaw = won ? (float) Math.PI + 0.3F * sin(time * 3) : c.stun > 0 ? (float) Math.PI + 0.5F * sin(time * 14) : face[i];
        root.at(x, hop, z).rotX(LEAN).rotY(yaw).rotZ(c.dizzy > 0 ? 0.22F * sin(time * 8) : 0).scale(1 + sq, 1 - sq, 1 + sq);
        pose(i, hat, p, p == RUN || held && s.moving(c) ? walk[i] : time + i, 0xFFFFFFFF);
        if (a.stage == Stage.ORBIT) parts.put(helmet).set(head).move(0, 5.5F * 2.05F / 32, -0.032F);
        if (c.shield) parts.put(bubble, 0x80A8E4FF).set(root).move(0, 0.80F, 0).rotY(time).scale(1.95F + 0.05F * sin(time * 4));
        if (hello[i] > 0 && s.mine(i)) parts.put(mark).move(x, 2.05F + 0.12F * sin(time * 7), z - 0.95F).rotX(-0.6F).rotY(time * 3).scale(1.3F);
        if (c.dizzy > 0) for (int k = 0; k < 3; k++) {
            float r = time * 5 + k * 2.1F;
            parts.put(spark[k & 1], 0xFF9CF27A).set(head).move(0.42F * cos(r), 0.72F, 0.42F * sin(r)).scale(0.55F);
        }
    }

    /** Котик в точке root: собрать по суставам; f — ход анимации. Матрица головы остаётся в head. */
    private void pose(int coat, int hatNo, int p, float f, int tint) {
        int[] c = cat[coat];
        float s = sin(f), leg = p == RUN || p == HOLD ? 0.85F * s : 0, bodyX = 0, bodyZ = 0, headX = 0, headY = 0, headZ = 0.03F * sin(f * 1.3F), al = 0, ar = 0, zl = 0, zr = 0;
        switch (p) {
            case RUN -> {
                al = -0.95F * s;
                ar = 0.95F * s;
                bodyX = -0.10F;
                headZ = 0.05F * s;
            }
            case HOLD -> al = ar = 2.75F + 0.08F * s;
            case STUN -> {
                zl = 0.7F;
                zr = -0.7F;
                headZ = 0.25F * sin(f * 11);
            }
            case CHEER -> {
                al = 2.7F + 0.35F * sin(f * 12);
                ar = 2.7F - 0.35F * sin(f * 12);
            }
            case SAD -> {
                headX = -0.42F;
                bodyX = -0.06F;
            }
            case SIT -> {
                al = ar = 0.7F;
                headY = 0.25F * sin(f * 1.1F);
            }
            case WAVE -> {
                zr = -2.5F - 0.40F * sin(f * 8);
                headZ = 0.08F * sin(f * 4);
                bodyZ = 0.03F * sin(f * 4);
            }
            default -> {
                headY = 0.22F * sin(f * 0.9F);
                al = 0.06F * s;
                ar = -0.06F * s;
                bodyZ = 0.02F * sin(f * 2.1F);
            }
        }
        if (p == SIT) root.move(0, -0.22F, 0);
        joint(c[4], root, root, -1, p == SIT ? 1.45F : leg, 0, 0, tint);
        joint(c[5], root, root, -1, p == SIT ? 1.45F : -leg, 0, 0, tint);
        joint(c[0], root, body, -1, bodyX, 0, bodyZ, tint);
        joint(c[1], body, head, c[0], headX, headY, headZ, tint);
        joint(c[2], body, t, c[0], al, 0, zl, tint);
        joint(c[3], body, t, c[0], ar, 0, zr, tint);
        joint(c[6], body, t, c[0], 0.12F * sin(f * 3), 0.35F * sin(f * 2.3F), 0, tint);
        if (hatNo == 0) parts.put(c[7], tint).set(head);
        else {
            parts.put(hat[hatNo], tint).set(head);
            if (hatNo == PROPELLER) parts.put(propel, tint).set(head).move(0, 14.4F * 2.05F / 32, -0.032F).rotY(time * 13);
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

    private void crowd(Arena a, int m) {
        float[][] who = CROWD[m];
        for (int i = 0; i < who.length; i++) {
            float[] w = who[i];
            float x = w[0], z = w[1], y = 0.66F, look = (float) Math.PI + (x < 0 ? 0.9F : -0.9F);
            boolean up = joy > 0.25F;
            if (m == Stage.ORBIT.ordinal()) {                    // зрители-космонавты парят рядом
                y = -0.2F + 0.25F * sin(time * 0.8F + i * 2);
                root.at(x + 0.2F * sin(time * 0.5F + i), y, z).rotX(-0.35F).rotY(look).rotZ(0.25F * sin(time * 0.6F + i * 3)).scale(0.92F);
            } else {
                parts.put(crate[m][i & 1]).move(x, 0, z).rotY(i * 0.3F).scale(1.05F, 0.75F, 1.05F);
                parts.put(shadow).move(x + 0.1F, 0.004F, z + 0.1F).scale(0.8F);
                root.at(x, y + (up ? 0.22F * Math.abs(sin(time * 8 + i * 1.7F)) : 0), z).rotX(-0.38F).rotY(look).scale(0.95F);
            }
            pose((int) w[2], (int) w[3], up ? CHEER : i % 2 == 0 ? WAVE : STAND, time * (up ? 1 : 0.7F) + i * 2.3F, 0xFFFFFFFF);
            if (m == Stage.ORBIT.ordinal()) parts.put(helmet).set(head).move(0, 5.5F * 2.05F / 32, -0.032F);
        }
    }

    // ------------------------------------------------------------------ кадр: сцена с занавесом
    /** Кто стоит на сцене: шкура, шапка, поза, место, поворот; тёмный — место свободно. */
    record Actor(int coat, int hat, int pose, float x, float y, float z, float yaw, float size, boolean dark) {}

    void stage(com.retrotech.games.engine.Stage st, Cam cam, Actor[] who, boolean prizes) {
        parts.clear();
        parts.put(curtain);
        parts.put(stage);
        if (prizes) parts.put(podium);
        for (Actor w : who) {
            if (w == null) continue;
            float hop = w.pose == CHEER ? 0.30F * Math.abs(sin(time * 7 + w.coat)) : 0;
            parts.put(shadow).move(w.x, w.y + 0.012F, w.z).scale(0.55F * w.size);
            if (!w.dark) parts.put(disc[w.coat]).move(w.x, w.y + 0.006F, w.z).scale(1.15F * w.size);
            root.at(w.x, w.y + hop, w.z).rotX(-0.10F).rotY(w.yaw).scale(w.size);
            pose(w.coat, w.hat, w.pose, time * (w.dark ? 0.6F : 1) + w.coat * 1.7F, w.dark ? 0xFF4A3C78 : 0xFFFFFFFF);
        }
        st.begin(cam);
        parts.draw(st, false);
        parts.draw(st, true);
        st.end();
    }
}
