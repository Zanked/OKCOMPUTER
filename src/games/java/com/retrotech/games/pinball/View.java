package com.retrotech.games.pinball;

import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.pinball.Layout.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.pinball.Table.Ball;
import java.util.ArrayList;
import java.util.List;

/** Сцена «Мурбола»: стол целиком, огни, грибки-котики, обжора, шарики со следом. Свет уже в картинке, здесь — только движение. */
final class View {
    /** Борта, неон стенок, неон дорожки запуска — у каждого стола свои. */
    private static final int[][] PAINT = {{0xFFE86FA0, 0xFFFF7AC8, 0xFF5AE0FF}, {0xFF8A74F0, 0xFF6FE8FF, 0xFFFF9CF0}, {0xFFF08A3C, 0xFFFFC23A, 0xFFFF6A5A}};
    private static final int[] FIRE = {0xFFFF6EB4, 0xFFFFD23F, 0xFF5AE0FF};
    private static final int[] BUMPS_C = {0xFF5AE0FF, 0xFFFF6EB4, 0xFFFFD23F};
    private static final String[] PAWS = {"ginger", "grey", "tux"}, HEADS = {"open", "happy", "squint"};
    private static final int GREEN = 0xFF8CF2A4, YELLOW = 0xFFFFD23F, OFF = 0xFF3C4678;

    private static final class Tail {
        Ball ball;
        final float[] x = new float[10], y = new float[10], z = new float[10];
        int n;
        float t;
    }

    private final int[] field = new int[3], bump = new int[3], paw = new int[3], fish = new int[4], neon = new int[2];
    private final int[][] head = new int[3][], rubber = new int[2][2];
    private final int walls, trim, guides, corners, cabinet, rails, glutBase, glutOpen, glutShut, bowl, glass, bowlFish, slot, floor, chevron, ball, shade, trail, ring, lamp, dot, coil, plunger, hall;
    private final Parts solid, clear;
    private final List<Tail> tails = new ArrayList<>();
    final Fx fx = new Fx();
    private final float[] hit = new float[3], glad = new float[3], ringT = {9, 9, 9}, sling = new float[2], up = {1, 1, 1, 1};
    private float time, gulp, chew, mouth, splash = 9;
    int table;

    View(Model md) {
        for (int i = 0; i < 3; i++) {
            field[i] = md.id("field" + i);
            bump[i] = md.id("bump" + i);
            paw[i] = md.id("paw_" + PAWS[i]);
            head[i] = md.all("head" + i + "_", HEADS);
        }
        for (int i = 0; i < 4; i++) fish[i] = md.id("fish" + i);
        for (int i = 0; i < 2; i++) {
            neon[i] = md.id("neon" + i);
            for (int k = 0; k < 2; k++) rubber[i][k] = md.id("rubber" + i + "_" + k);
        }
        walls = md.id("walls");
        trim = md.id("trim");
        guides = md.id("guides");
        corners = md.id("corners");
        cabinet = md.id("cabinet");
        rails = md.id("rails");
        glutBase = md.id("glutbase");
        glutOpen = md.id("glut_open");
        glutShut = md.id("glut_shut");
        bowl = md.id("bowl");
        glass = md.id("glass");
        bowlFish = md.id("bowlfish");
        slot = md.id("slot");
        floor = md.id("floor");
        chevron = md.id("chevron");
        ball = md.id("ball");
        shade = md.id("shade");
        trail = md.id("trail");
        ring = md.id("ring");
        lamp = md.id("lamp");
        dot = md.id("lampdot");
        coil = md.id("coil");
        plunger = md.id("plunger");
        hall = md.id("hall");
        solid = new Parts(md, 160);
        clear = new Parts(md, 90);
    }

    void reset(int kind) {
        table = kind;
        tails.clear();
        fx.clear();
        java.util.Arrays.fill(hit, 0);
        java.util.Arrays.fill(glad, 0);
        java.util.Arrays.fill(ringT, 9);
        java.util.Arrays.fill(up, 1);
        gulp = chew = mouth = 0;
    }

    // ------------------------------------------------------------------ что случилось
    void bumped(int i) {
        hit[i] = 1;
        glad[i] = 1.4F;
        ringT[i] = 0;
        fx.burst(Fx.PLUS, 7, BUMPS[i][0], 1.2F, BUMPS[i][1], 0.9F, 3.4F, 2.4F, 0.45F, 7, BUMPS_C[i], 0xFFFFFFFF, 0xFFFFE27A);
    }

    void slung(int side) {
        sling[side] = 1;
    }

    void fished(int i) {
        fx.burst(Fx.STAR, 8, FISHES[i][0], 0.7F, FISHES[i][1], 0.3F, 2.6F, 3, 0.6F, 8, 0xFFFFE27A, 0xFFFFFFFF, GREEN);
    }

    void swallowed() {
        gulp = 1;
        chew = 1;
        fx.burst(Fx.HEART, 10, SPOTS[2][0], 2.4F, SPOTS[2][1] + 1.2F, 0.6F, 2.6F, 3.4F, 0.8F, 5, 0xFFFF7A9C, 0xFFFFC0D4, 0xFFFFE27A);
    }

    void splash() {
        splash = 0;
        fx.burst(Fx.PLUS, 9, SPOTS[1][0], 2, SPOTS[1][1], 0.6F, 2.2F, 3.6F, 0.6F, 9, 0xFFBFF0FF, 0xFFFFFFFF, 0xFF5AB8F2);
    }

    void party() {
        for (int i = 0; i < 5; i++) fx.burst(Fx.STAR, 12, -4 + i * 1.8F, 1, -11 + 2 * (i % 2), 0.4F, 4, 5, 1, 6, 0xFFFFE27A, 0xFFFF7AC8, 0xFF5AE0FF, 0xFFFFFFFF);
    }

    void update(float dt, Rules r) {
        time += dt;
        fx.update(dt);
        splash += dt;
        gulp = down(gulp, dt * 1.4F);
        chew = r.t.eating() ? 1 : down(chew, dt * 3);
        for (int i = 0; i < 3; i++) {
            hit[i] = down(hit[i], dt * 5);
            glad[i] = down(glad[i], dt);
            ringT[i] += dt;
        }
        for (int i = 0; i < 2; i++) sling[i] = down(sling[i], dt * 8);
        for (int i = 0; i < 4; i++) up[i] = chase(up[i], r.t.fish[i] ? 1 : 0, r.t.fish[i] ? 9 : 20, dt);
        boolean near = false;
        for (Ball b : r.t.balls) near |= b.state == Table.PLAY && b.z < -8.5F && Math.abs(b.x - CX) < 2.5F && b.z > -12;
        mouth = chase(mouth, !r.t.eating() && (near || r.hungry()) ? 1 : 0, 14, dt);
        tails.removeIf(t -> !r.t.balls.contains(t.ball));
        for (Ball b : r.t.balls) {
            Tail t = null;
            for (Tail q : tails) if (q.ball == b) t = q;
            if (t == null) {
                t = new Tail();
                t.ball = b;
                tails.add(t);
            }
            t.t += dt;
            if (b.state == Table.HELD) t.n = 0;
            else if (t.t > 0.011F) {
                t.t = 0;
                for (int i = Math.min(t.n, 9); i > 0; i--) {
                    t.x[i] = t.x[i - 1];
                    t.y[i] = t.y[i - 1];
                    t.z[i] = t.z[i - 1];
                }
                t.x[0] = b.x;
                t.y[0] = b.y;
                t.z[0] = b.z;
                t.n = Math.min(10, t.n + 1);
            }
        }
    }

    // ------------------------------------------------------------------ кадр
    private void lamp(float x, float z, float k, int color, boolean on) {
        solid.put(lamp, on ? color : Ui.mix(color, 0xFF141C48, 0.68F)).move(x, 0, z).scale(k, 1, k);
        if (on) solid.put(dot, Ui.mix(color, 0xFFFFFFFF, 0.72F)).move(x, 0, z).scale(k, 1, k);
    }

    void draw(Stage st, Cam cam, Rules r) {
        solid.clear();
        clear.clear();
        int[] c = PAINT[table];
        boolean blink = time * 4 % 1 < 0.55F, party = r.party > 0;
        solid.put(hall);
        solid.put(cabinet, r.tilted ? 0xFF6A6480 : c[0]);
        solid.put(field[table], r.tilted ? 0xFF7C7894 : 0xFFFFFFFF);
        for (int id : new int[] {walls, trim, guides, corners, rails}) solid.put(id);
        int glow = r.tilted ? 0xFF4A4668 : party ? FIRE[(int) (time * 8) % 3] : c[1];
        solid.put(neon[0], glow);
        solid.put(neon[1], r.tilted ? 0xFF4A4668 : c[2]);
        // огни
        for (int i = 0; i < LAMPS.length; i++) lamp(LAMPS[i][0], LAMPS[i][1], 1, FIRE[i % 3], !r.tilted && (party ? (int) (time * 12) % 10 == i || (int) (time * 12 + 5) % 10 == i : r.lamps[i]));
        for (int i = 0; i < 4; i++) {
            lamp(LANES[i][0], LANES[i][1], 1, YELLOW, r.lanes[i] && !r.tilted);
            lamp(FISHES[i][0], FISHES[i][1] + 0.62F, 0.78F, GREEN, !r.t.fish[i] && !r.tilted);
        }
        lamp(-5.36F, -0.55F, 1.1F, 0xFFFF6A7E, r.t.kickback && !r.tilted);
        // грибки
        for (int i = 0; i < 3; i++) {
            float x = BUMPS[i][0], z = BUMPS[i][1], h = hit[i], squash = 0.16F * h;
            solid.put(bump[i]).move(x, 0, z).scale(1 + 0.06F * h, 1, 1 + 0.06F * h);
            int look = h > 0.1F ? 2 : glad[i] > 0 ? 1 : sin(time * 0.8F + i * 2.1F) > 0.975F ? 1 : 0;
            solid.put(head[i][look]).move(x, 0.62F - 0.1F * h, z).rotZ(0.05F * sin(time * 1.3F + i * 2)).scale(1 + squash, 1 - squash, 1 + squash);
            if (ringT[i] < 0.35F) clear.put(ring, Ui.alpha(BUMPS_C[i], 1 - ringT[i] / 0.35F)).move(x, 0.66F, z).scale(1 + ringT[i] * 3.2F);
        }
        // обжора
        solid.put(glutBase).move(SPOTS[2][0], 0, SPOTS[2][1]);
        float jaw = chew > 0 ? 0.05F * sin(time * 19) * chew : 0, big = 1 + 0.10F * back(Math.min(1, gulp * 1.5F)) * gulp, nod = 0.04F * sin(time * 1.1F);
        solid.put(mouth > 0.5F ? glutOpen : glutShut).move(SPOTS[2][0], 1.75F, SPOTS[2][1]).rotZ(nod).scale(big + jaw * 0.6F, big - jaw, big);
        // рыбки
        for (int i = 0; i < 4; i++) {
            float x = FISHES[i][0], z = FISHES[i][1];
            solid.put(slot).move(x, 0, z).rotY(-FISH_A);
            if (up[i] > 0.05F) solid.put(fish[i]).move(x, -0.86F * (1 - up[i]), z).rotY(-FISH_A);
        }
        // аквариум
        float wob = splash < 0.6F ? 0.10F * sin(splash * 30) * (1 - splash / 0.6F) : 0;
        solid.put(bowl).move(SPOTS[1][0], 0, SPOTS[1][1]);
        solid.put(bowlFish).move(SPOTS[1][0], 1.05F + 0.08F * sin(time * 1.7F), SPOTS[1][1]).rotY(time * 0.8F);
        clear.put(glass).move(SPOTS[1][0], 0, SPOTS[1][1]).rotZ(wob).scale(1 + wob * 0.5F, 1 - wob * 0.5F, 1 + wob * 0.5F);
        // рогатки, лапы
        for (int i = 0; i < 2; i++) {
            solid.put(rubber[i][sling[i] > 0.3F ? 1 : 0]);
            Mat m = solid.put(paw[table], r.tilted ? 0xFF9A96AC : 0xFFFFFFFF).move(Table.pawX(i), 0, PIVOT_Z);
            float a = r.t.angle[i];
            m.rotY(i == 0 ? a : (float) Math.PI - a);
        }
        // горка: галочки бегут вверх, когда туда стоит целиться
        boolean aim = r.job == Rules.HILL || r.hungry() || r.multiball;
        clear.put(floor);
        for (int i = 0; i < 6; i++) {
            float at = 3 + i * 1.9F;
            int k = (int) at;
            float[] p = RAMP[k], q = RAMP[k + 1];
            float yaw = (float) Math.atan2(-(q[0] - p[0]), -(q[2] - p[2])), pitch = (float) Math.asin((q[1] - p[1]) / 0.2510F * 0.99F);
            boolean on = !r.tilted && (aim ? (int) (time * 9) % 6 == i || (int) (time * 9 + 1) % 6 == i : i % 2 == 0);
            clear.put(chevron, on ? 0xFFFFE27A : 0x96C8A03C).move(p[0], p[1] + 0.07F, p[2]).rotY(yaw).rotX(pitch);
        }
        // запуск
        float pull = r.t.pull, head = 0.80F + 0.75F * pull;
        solid.put(plunger).move(Table.LANE_X, 0, head);
        for (int i = 0; i < 6; i++) solid.put(coil).move(Table.LANE_X, 0, head + 0.22F + (1.60F - head + 0.35F) * i / 6);
        // куда целиться
        if (!r.tilted && !r.over) goal(r, blink);
        // шарики
        for (Tail t : tails) {
            Ball b = t.ball;
            if (b.state == Table.HELD) continue;
            float v = Math.min(1, (float) Math.hypot(b.vx, b.vz) / 16 + (b.state == Table.CLIMB ? 0.6F : 0)), top = b.x > LANE && b.z > Table.REST_Z - 0.1F ? 0.75F * pull : 0;
            for (int i = t.n - 1; i > 0; i--) clear.put(trail, Ui.alpha(i < 4 ? 0xFFFFFFFF : i < 7 ? 0xFFCFF4FF : 0xFF8CE8FF, v * (1 - i / 10F) * 0.9F)).move(t.x[i], t.y[i] + 0.30F, t.z[i]).scale(0.31F * (1 - i / 11F));
            clear.put(shade).move(b.x + 0.1F, (b.state == Table.CLIMB ? b.y : 0) + 0.036F, b.z + 0.12F + top).scale(0.41F);
            solid.put(ball).move(b.x, b.y + BALL, b.z + top);
        }
        st.begin(cam);
        solid.draw(st, false);
        clear.draw(st, false);
        solid.draw(st, true);
        clear.draw(st, true);
        fx.draw3(st, cam);
        st.end();
    }

    /** Пульсирующее кольцо вокруг цели задания. */
    private void goal(Rules r, boolean blink) {
        float k = 1 + 0.14F * sin(time * 6);
        int c = Ui.alpha(blink ? 0xFFFFE27A : 0xFFFFFFFF, 0.9F);
        if (r.hungry()) clear.put(ring, c).move(CX, 0.05F, -11.35F).scale(0.95F * k, 1, 0.62F * k);
        else if (r.party > 0) return;
        else switch (r.job) {
            case Rules.TANK -> clear.put(ring, c).move(SPOTS[1][0], 0.06F, SPOTS[1][1]).scale(1.12F * k);
            case Rules.PETS -> {
                for (float[] b : BUMPS) clear.put(ring, c).move(b[0], 0.05F, b[1]).scale(1.18F * k);
            }
            case Rules.LOOP -> clear.put(ring, c).move(-5.05F, 0.05F, -8.6F).scale(0.55F * k, 1, 0.8F * k);
            default -> {}
        }
    }
}
