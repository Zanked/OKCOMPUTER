package com.retrotech.games.lids;

import static com.retrotech.games.engine.Motion.*;

import com.retrotech.games.engine.*;
import java.util.List;

/** Кафе в объёме: крышки-котики на столе, сладости, метрдотель, воришка и гирлянда. Правила не меняет — только показывает. */
final class View {
    static final int MAX = 18;
    static final float WALL = -5.3F;
    private static final String[] FACE = {"sleep", "peek", "wow", "happy", "sad", "tick"},
            DISH = {"cup", "don", "mac", "pud", "fish", "sli", "sun", "tar", "pre", "cro", "ske", "pie", "lol", "rol", "cup2", "don2", "sli2", "mac2", "gold", "cof", "bell"};
    private static final int SLEEP = 0, PEEK = 1, WOW = 2, HAPPY = 3, SAD = 4, TICKLE = 5;
    private static final int[] BULB = {0xFFFFE08A, 0xFFFF9CC0, 0xFF9FE3FF, 0xFFB6F5B0};
    private static final int BULBS = 26;
    private static final float TILT = 0.30F, SIDE = 0.24F, FALL = 0.45F, FALL_GAP = 0.036F, FALL_ALL = 1.15F, FLY = 1.15F, JOY = 0.9F;
    /** Свечи и ваза по краям стола, пока крышек мало; огоньки свечей. */
    private static final float DECO = 3.62F, DECO_Z = -0.75F;
    private static final float[] FLAME = {-0.20F, 0.98F, 0.10F, 0.22F, 0.75F, 0.16F, 0.05F, 1.24F, -0.22F};
    private static final float MA_YAW = (float) Math.PI, TH_YAW = (float) Math.PI + 0.9F;

    private final Model md;
    private final Parts parts;
    private final int stat, plate, lid, dome, earL, earR, ring, maBody, thBody, shLid, shPlate, shUp, shThief, decoL, decoR, shDeco;
    private final int[] bulbs, face, dish, maHead, maArm, thHead, thArm;
    private final Mat t = new Mat();
    final Fx fx = new Fx();
    // крышки по их номерам: насколько поднята, отодвинута в сторону, наведена мышь, дрожит, сколько секунд как найдена
    private final float[] open = new float[MAX], aside = new float[MAX], hover = new float[MAX], shake = new float[MAX], done = new float[MAX], pat = new float[MAX];
    private final boolean[] sad = new boolean[MAX];
    private int cols = 6, rows = 3;
    private float time, zed, cheer, ouch, flash, look, nod, wave, served;
    private final float[] swapFrom = new float[4];
    /** Выбранная крышка (место) и показывать ли над ней стрелку. */
    int focus = -1;
    /** Показать все сладости: стол окончен. */
    boolean reveal;
    private float revealT;

    View(Model md) {
        this.md = md;
        parts = new Parts(md, 220);
        stat = md.id("static");
        plate = md.id("plate");
        lid = md.id("lid");
        dome = md.id("lid_dome");
        earL = md.id("lid_ear_l");
        earR = md.id("lid_ear_r");
        ring = md.id("ring");
        maBody = md.id("ma_body");
        thBody = md.id("th_body");
        shLid = md.id("shadow_lid");
        shPlate = md.id("shadow_plate");
        shUp = md.id("shadow_up");
        shThief = md.id("shadow_thief");
        decoL = md.id("deco_l");
        decoR = md.id("deco_r");
        shDeco = md.id("shadow_deco");
        bulbs = md.all("bulbs", "0", "1", "2", "3");
        face = md.all("lid_", FACE);
        dish = md.all("dish_", DISH);
        maHead = md.all("ma_head", "0", "1", "2", "3", "4");
        maArm = md.all("ma_", "arm_l", "arm_r");
        thHead = md.all("th_head", "0", "1", "2", "3");
        thArm = md.all("th_", "arm_l", "arm_r");
    }

    // ------------------------------------------------------------------ события
    /** Новый стол; serve — тарелки ещё не подали, появятся по одной. */
    void reset(Rules r, boolean serve) {
        served = serve ? 0 : 99;
        cols = r.table.cols();
        rows = r.table.rows();
        for (int i = 0; i < MAX; i++) {
            open[i] = aside[i] = hover[i] = shake[i] = done[i] = pat[i] = 0;
            sad[i] = false;
        }
        fx.clear();
        cheer = ouch = wave = revealT = 0;
        reveal = false;
        focus = -1;
    }

    void opened(Rules.Lid l) {
        sad[l.id] = false;
        float x = x(l.slot), z = z(l.slot);
        fx.burst(Fx.PLUS, 7, x, 0.35F, z, 0.45F, 0.9F, 1.3F, 0.5F, 1.6F, 0xFFFFF6C8, 0xFFFFFFFF, 0xFFFFE27A);
        if (l.dish == Rules.COFFEE) steam(x, z);
    }

    private void steam(float x, float z) {
        for (int i = 0; i < 3; i++) fx.add(Fx.STEAM, x - 0.12F + i * 0.12F, 0.52F, z, 0, 0.36F + 0.06F * i, 0, 1.1F + 0.15F * i, 0xFFFFFFFF, 0);
    }

    void closed(Rules.Lid l) {
        sad[l.id] = true;
        fx.burst(Fx.PUFF, 4, x(l.slot), 0.08F, z(l.slot), 0.5F, 0.7F, 0.25F, 0.35F, 0, 0xFFFFFFFF, 0xFFF3E4F6);
    }

    void pair(Rules.Lid a, Rules.Lid b, boolean gold) {
        for (Rules.Lid l : new Rules.Lid[] {a, b}) {
            done[l.id] = 1e-3F;
            float x = x(l.slot), z = z(l.slot);
            fx.burst(Fx.HEART, 5, x, 0.55F, z, 0.45F, 0.6F, 1.5F, 0.9F, 1.1F, 0xFFFF6E94, 0xFFFFA8C0, 0xFFFFD0DC);
            fx.burst(gold ? Fx.STAR : Fx.SPARK, gold ? 14 : 8, x, 0.4F, z, 0.5F, 1.4F, 1.4F, 0.7F, 2.2F, 0xFFFFE27A, 0xFFFFF6C8, 0xFFFFFFFF);
        }
        cheer = Math.max(cheer, 1.1F);
        flash = 1.2F;
    }

    void miss(Rules.Lid a, Rules.Lid b) {
        shake[a.id] = shake[b.id] = 1;
        sad[a.id] = sad[b.id] = true;
        ouch = 0.8F;
    }

    void bell() {
        flash = 1.6F;
    }

    void swapping(Rules.Lid a, Rules.Lid b) {                  // места уже поменяны: лететь — от чужого к своему
        swapFrom[0] = x(b.slot);
        swapFrom[1] = z(b.slot);
        swapFrom[2] = x(a.slot);
        swapFrom[3] = z(a.slot);
    }

    void swapped(int a, int b) {
        for (int s : new int[] {a, b}) fx.burst(Fx.PUFF, 5, x(s), 0.08F, z(s), 0.5F, 0.9F, 0.3F, 0.4F, 0, 0xFFFFFFFF, 0xFFE9E0F2);
    }

    /** Погладили крышку, которую сейчас не открыть. */
    void pat(int id) {
        pat[id] = 1;
    }

    void cheer(float seconds) {
        cheer = Math.max(cheer, seconds);
    }

    /** Стол накрыт: сладости пляшут. */
    void dance() {
        wave = 1e-3F;
        flash = 3;
    }

    // ------------------------------------------------------------------ места
    float x(int slot) {
        return (slot % cols - (cols - 1) / 2F) * (cols <= 3 ? 1.80F : cols == 4 ? 1.56F : 1.38F);
    }

    float z(int slot) {
        return (slot / cols - (rows - 1) / 2F) * (rows == 2 ? 1.80F : 1.5F) - 0.02F;
    }

    /** Крышка или тарелка под точкой экрана (номер места), −1 — мимо. */
    int pick(Cam cam, float mx, float my) {
        for (int s = cols * rows - 1; s >= 0; s--) {           // ближние ряды — первыми
            cam.project(x(s), 0.27F, z(s));
            float rx = 0.60F * Cam.F / cam.sd, ry = 0.47F * Cam.F / cam.sd, dx = (mx - cam.sx) / rx, dy = (my - cam.sy) / ry;
            if (dx * dx + dy * dy <= 1) return s;
        }
        return -1;
    }

    /** Точка над воришкой / метрдотелем — для облачка с репликой. */
    void thiefTop(Cam cam) {
        cam.project(-4.72F + 0.3F, 1.62F, 0.55F);
    }

    void matreTop(Cam cam) {
        cam.project(0, 2.62F, -3.1F);
    }

    /** Попали ли мышью в воришку. */
    boolean onThief(Cam cam, float mx, float my) {
        cam.project(-4.55F, 0.35F, 0.6F);
        float r = 1.05F * Cam.F / cam.sd, dx = mx - cam.sx, dy = my - cam.sy;
        return dx * dx + dy * dy <= r * r;
    }

    boolean onMatre(Cam cam, float mx, float my) {
        cam.project(0, 1.0F, -3.0F);
        float r = 0.95F * Cam.F / cam.sd;
        return Math.abs(mx - cam.sx) < r * 0.8F && Math.abs(my - cam.sy) < r * 1.2F;
    }

    // ------------------------------------------------------------------ ход времени
    void update(float dt, Rules r, float mx, float my) {
        time += dt;
        served += dt;
        fx.update(dt);
        cheer = down(cheer, dt);
        ouch = down(ouch, dt);
        flash = down(flash, dt);
        if (wave > 0) wave += dt;
        revealT = chase(revealT, reveal ? 1 : 0, 6, dt);
        boolean seen = mx > -900;
        look = chase(look, seen ? Math.max(-1, Math.min(1, (mx - 240) / 240)) * 0.42F : 0, 6, dt);
        nod = chase(nod, seen ? Math.max(-1, Math.min(1, (my - 130) / 190)) * 0.16F : 0, 6, dt);
        for (Rules.Lid l : r.lids) {
            int i = l.id;
            boolean on = l.open && !l.done;
            open[i] = on || l.done ? Math.min(1, open[i] + dt * 4.6F) : Math.max(0, open[i] - dt * 5.2F);
            hover[i] = chase(hover[i], l.slot == focus && !on && !l.done && r.state == Rules.State.RUN ? 1 : 0, 14, dt);
            if (hover[i] > 0.5F) sad[i] = false;
            aside[i] = chase(aside[i], on && blocks(r, l) ? 1 : 0, 12, dt);
            shake[i] = down(shake[i], dt * 1.8F);
            pat[i] = down(pat[i], dt * 2.2F);
            if (done[i] > 0) done[i] += dt;
        }
        zed -= dt;
        if (zed <= 0 && r.state == Rules.State.RUN) {           // сон крышек: «z» над кем-нибудь
            zed = 0.45F + fx.rnd.nextFloat() * 0.6F;
            List<Rules.Lid> ls = r.lids;
            Rules.Lid l = ls.get(fx.rnd.nextInt(ls.size()));
            if (!l.open && !l.done && hover[l.id] < 0.1F && r.reveal <= 0) fx.add(Fx.SNORE, x(l.slot) + 0.2F, 0.62F, z(l.slot), 0.10F, 0.34F, 0, 1.5F, 0xFFE6DEFF, 0);
        }
    }

    /** Поднятая крышка закрывает собой открытую сладость в ряду за ней. */
    private boolean blocks(Rules r, Rules.Lid l) {
        Rules.Lid b = l.slot >= cols ? r.at(l.slot - cols) : null;
        return b != null && (b.open || b.done && done[b.id] < 1.4F);
    }

    // ------------------------------------------------------------------ сборка кадра
    void draw(Stage st, Cam cam, Rules r) {
        parts.clear();
        for (Rules.Lid l : r.lids) place(r, l);
        matre();
        thief(r);
        if (cols < 6) {
            parts.put(decoL).move(-DECO, 0, DECO_Z);
            parts.put(decoR).move(DECO, 0, DECO_Z);
        }
        st.begin(cam);
        st.part(stat, t.id().m, 0xFFFFFFFF, false);
        for (int k = 0; k < 4; k++) st.part(bulbs[k], t.id().m, grey(shine(k)), false);
        parts.draw(st, false);
        shadows(st, r);
        st.part(stat, t.id().m, 0xFFFFFFFF, true);
        parts.draw(st, true);
        for (int i = 1; i < BULBS; i++) {
            float x = bulbX(i), y = bulbY(i), b = shine(i % 4);
            cam.project(x, y, WALL);
            st.spark(Math.round(cam.sx - 12), Math.round(cam.sy - 12), 24, 24, cam.sd - 0.3F, Art.GLOW_R, Ui.alpha(BULB[i % 4], 0.62F * b * b));
        }
        if (cols < 6) for (int i = 0; i < 3; i++) {             // огоньки свечей дрожат
            cam.project(-DECO + FLAME[i * 3], FLAME[i * 3 + 1], DECO_Z + FLAME[i * 3 + 2]);
            float f = 0.42F + 0.10F * sin(time * 11 + i * 2.1F) + 0.06F * sin(time * 23 + i);
            st.spark(Math.round(cam.sx - 18), Math.round(cam.sy - 18), 36, 36, cam.sd - 0.4F, Art.GLOW_R, Ui.alpha(0xFFFFC860, f));
        }
        fx.draw3(st, cam);
        st.end();
    }

    private static int grey(float k) {
        int v = Math.round(255 * Math.max(0, Math.min(1, k)));
        return 0xFF000000 | v << 16 | v << 8 | v;
    }

    /** Яркость лампочек группы k: лениво мерцают, а на радостях бегут огоньками. */
    private float shine(int k) {
        float calm = 0.80F + 0.20F * sin(time * 1.7F + k * 1.571F);
        if (flash <= 0) return calm;
        float run = ((int) (time * 9) + k) % 4 < 2 ? 1 : 0.35F, a = Math.min(1, flash * 2);
        return calm + (run - calm) * a;
    }

    static float bulbX(int i) {
        return -7 + 14F * i / BULBS;
    }

    static float bulbY(int i) {
        return 2.86F - 0.62F * Math.abs(sin((float) (i / (double) BULBS * 3 * Math.PI))) - 0.13F;
    }

    /** Огоньки гирлянды поверх темноты: свет погас, а она горит. */
    void lights(Ui ui, Cam cam, float a) {
        for (int i = 1; i < BULBS; i++) {
            cam.project(bulbX(i), bulbY(i), WALL);
            float b = shine(i % 4);
            ui.sprite(Art.GLOW_R, Math.round(cam.sx - 12), Math.round(cam.sy - 12), Ui.alpha(BULB[i % 4], a * b));
            ui.fill(Math.round(cam.sx - 2), Math.round(cam.sy - 2), 4, 4, Ui.alpha(Ui.mix(BULB[i % 4], 0xFFFFFFFF, 0.5F), a * b));
        }
    }

    /** Глаза метрдотеля и воришки светятся в темноте. */
    void eyes(Ui ui, Cam cam, Rules r, float a) {
        if ((time * 0.23F) % 1 < 0.962F) for (int i = -1; i <= 1; i += 2) {
            cam.project(i * 0.27F, 1.36F, -2.2F);
            ui.fill(Math.round(cam.sx) - 1, Math.round(cam.sy) - 2, 3, 4, Ui.alpha(0xFFC8F06A, a));
        }
        float in = thiefIn(r);
        if (in > 0.5F) for (int i = 0; i < 2; i++) {
            cam.project(-4.30F - 3.3F * (1 - in) - i * 0.30F, 0.60F, 1.02F + i * 0.24F);
            ui.fill(Math.round(cam.sx) - 1, Math.round(cam.sy) - 1, 4, 3, Ui.alpha(0xFFFFE27A, a));
        }
    }

    /** Под мышью открытая сладость: лапа её заслоняет. */
    boolean shows(Rules r, int slot) {
        Rules.Lid l = slot < 0 ? null : r.at(slot);
        return l != null && (l.open || l.done);
    }

    /** Сколько секунд назад нашли пару этой крышки (0 — ещё не нашли). */
    float since(Rules.Lid l) {
        return done[l.id];
    }

    // ------------------------------------------------------------------ места на столе
    /** Где сейчас стоит тарелка крышки: {x, y, z}; во время обмена обе летят по дуге. */
    private final float[] spot = new float[3];

    private float[] spot(Rules r, Rules.Lid l) {
        spot[0] = x(l.slot);
        spot[1] = 0;
        spot[2] = z(l.slot);
        if (r.thief == Rules.Thief.SWAP && (l == r.swapA || l == r.swapB)) {
            boolean a = l == r.swapA;
            float k = ease(part(r.thiefT / r.table.swap(), 0, 0.94F));
            spot[0] = swapFrom[a ? 0 : 2] + (spot[0] - swapFrom[a ? 0 : 2]) * k;
            spot[2] = swapFrom[a ? 1 : 3] + (spot[2] - swapFrom[a ? 1 : 3]) * k;
            spot[1] = sin(k * 3.1416F) * (a ? 1.45F : 0.62F);
        }
        return spot;
    }

    private void place(Rules r, Rules.Lid l) {
        int i = l.id, s = l.slot;
        float[] p = spot(r, l);
        float px = p[0], py = p[1], pz = p[2];
        parts.put(plate).move(px, py, pz).scale(back(part(served - 0.30F - 0.05F * s, 0, 0.26F)));
        float fall = r.state == Rules.State.LOOK ? part(FALL_ALL - r.look - FALL_GAP * s, 0, FALL) : 1;
        float o = ease(open[i]), high = high(r), d = done[i];
        if (o > 0.01F || d > 0 || fall < 1 || high > 0.01F || r.state == Rules.State.WON) {        // под закрытой крышкой сладость не рисуем
            float hop = 0, turn = 0, k = 1;
            if (d > 0 && d < JOY) {
                hop = Math.abs(sin(d / JOY * 6.2832F)) * 0.30F * (1 - d / JOY);
                turn = 6.2832F * ease(d / JOY);
            }
            if (wave > 0) hop += Math.max(0, sin(wave * 7 - px * 0.9F - pz * 0.4F)) * 0.24F;
            k = back(part(served - 0.52F - 0.05F * s, 0, 0.26F));
            parts.put(dish[l.dish]).move(px, py + 0.065F + hop, pz).rotY(turn).scale(k * (1 - 0.10F * hop), k * (1 + 0.25F * hop), k * (1 - 0.10F * hop));
        }
        if (d > FLY || fall <= 0) return;
        int f = lidFace(r, l, o, high);
        float side = s % cols * 2 < cols ? 1 : -1, a = aside[i], up = o * (s < cols ? 1.16F : 1.0F), x = px + side * (0.08F * o - 0.74F * a), y = py + 0.055F, z = pz - 0.20F * o;
        float rx = -TILT * o, rz = side * SIDE * o, k = 1 - 0.22F * a, ear = 0, sq = 1;
        up += 3.5F * ease(high) + 0.06F * hover[i];
        rz += 0.05F * hover[i] * sin(time * 8) + 0.16F * shake[i] * sin(shake[i] * 26) + 0.07F * pat[i] * sin(pat[i] * 30);
        ear = 0.16F * hover[i] * Math.max(0, sin(time * 5)) + (o > 0 ? 0.12F * sin(time * 11) * o : 0);
        if (fall < 1) up += 5.5F * (1 - bounce(fall));
        else if (r.state == Rules.State.RUN || r.state == Rules.State.LOST) sq = 1 + 0.02F * sin(time * 1.8F + i * 1.3F);
        if (d > 0) {                                            // радостно улетела, хлопая ушками
            float q = part(d, 0.18F, FLY);
            up += 5.6F * q * q;
            x += side * -1.3F * q * q;
            rz += side * 0.9F * q;
            ear = 0.75F * sin(time * 34) * Math.min(1, d * 5);
            sq = 1 + 0.12F * sin(part(d, 0, 0.3F) * 9.42F);
        }
        t.at(x, y + up, z).rotZ(rz).rotX(rx).scale(k * (2 - sq), k * sq, k * (2 - sq));
        if (f == SLEEP && ear == 0) {
            parts.put(lid).set(t);
            return;
        }
        parts.put(dome).set(t);
        parts.put(face[f]).set(t);
        parts.home(parts.put(earL).set(t), earL).rotZ(ear);
        parts.home(parts.put(earR).set(t), earR).rotZ(-ear);
    }

    /** Все крышки высоко: звенит звоночек или стол окончен. */
    private float high(Rules r) {
        float bell = r.reveal > 0 ? Math.min(part(Rules.REVEAL - r.reveal, 0, 0.3F), part(r.reveal, 0, 0.35F)) : 0;
        return Math.max(bell, revealT);
    }

    private int lidFace(Rules r, Rules.Lid l, float o, float high) {
        int i = l.id;
        if (l.done) return HAPPY;
        if (pat[i] > 0) return TICKLE;
        if (r.thief == Rules.Thief.SWAP && (l == r.swapA || l == r.swapB)) return WOW;
        if (o > 0.05F || high > 0.05F) return sad[i] || r.state == Rules.State.LOST ? SAD : WOW;
        if (shake[i] > 0.05F) return SAD;
        if (hover[i] > 0.35F) return PEEK;
        return SLEEP;
    }

    private void shadows(Stage st, Rules r) {
        for (Rules.Lid l : r.lids) {
            float[] p = spot(r, l);
            int i = l.id;
            float fall = r.state == Rules.State.LOOK ? part(FALL_ALL - r.look - FALL_GAP * l.slot, 0, FALL) : 1, far = Math.min(1, p[1] * 0.8F);
            boolean off = open[i] > 0.02F || l.done || fall < 1 || high(r) > 0.02F;
            float a = off ? 0 : 1 - far;
            if (served < 4) a *= part(served - 0.30F - 0.05F * l.slot, 0, 0.26F);
            if (a > 0) st.part(shLid, t.at(p[0], 0.008F, p[2]).m, Ui.alpha(0xFFFFFFFF, a), true);
            if (a < 1) st.part(shPlate, t.at(p[0], 0.008F, p[2]).m, Ui.alpha(0xFFFFFFFF, (1 - a) * (1 - 0.7F * far) * part(served - 0.30F - 0.05F * l.slot, 0, 0.26F)), true);
            float lifted = l.done ? Math.max(0, 1 - done[i] * 3) : ease(open[i]) * (1 - aside[i]);
            if (lifted > 0.02F) st.part(shUp, t.at(p[0], 0.066F, p[2]).m, Ui.alpha(0xFFFFFFFF, 0.55F * lifted), true);
            float d = done[i];
            if (d > 0 && d < 1.9F) {
                float g = Math.min(1, d * 7) * Math.min(1, (1.9F - d) * 1.6F), k = 1 + 0.10F * sin(d * 9) * (1 - Math.min(1, d));
                st.part(ring, t.at(p[0], 0.012F, p[2]).scale(k, 1, k).m, Ui.alpha(0xFFFFFFFF, g), true);
            }
        }
        if (cols < 6) for (int d = -1; d <= 1; d += 2) st.part(shDeco, t.at(d * DECO, 0.008F, DECO_Z).m, 0xFFFFFFFF, true);
        float in = thiefIn(r);
        if (in > 0.02F) st.part(shThief, t.at(0, 0.010F, 0).m, Ui.alpha(0xFFFFFFFF, in), true);
    }

    // ------------------------------------------------------------------ котики
    /** Повернуть вокруг осей кота, который стоит с поворотом yaw. */
    private static Mat turn(Mat m, float yaw, float rx, float ry, float rz) {
        return m.rotY(yaw).rotZ(rz).rotY(ry).rotX(rx).rotY(-yaw);
    }

    private void matre() {
        float p = time * 2, hop = cheer > 0 ? Math.abs(sin(time * 9)) * 0.10F : 0, breath = sin(p) * 0.012F;
        int f = cheer > 0 ? 2 : ouch > 0 ? 3 : (time * 0.23F) % 1 > 0.962F ? 1 : 0;
        parts.home(maBody).move(0, hop, 0);
        turn(parts.home(maHead[f]).move(0, hop + breath, 0), MA_YAW, nod + (ouch > 0 ? 0.10F : 0), -look + (ouch > 0 ? sin(time * 22) * 0.10F : 0), 0.04F * sin(p * 0.45F));
        for (int a = 0; a < 2; a++) {
            float clap = cheer > 0 ? 0.42F * Math.abs(sin(time * 11)) : 0.05F * sin(p + a), s = a == 0 ? 1 : -1;
            turn(parts.home(maArm[a]).move(0, hop, 0), MA_YAW, 0.06F * sin(p * 0.8F + a), s * clap, s * clap * 0.6F);
        }
    }

    /** Насколько воришка вылез из-за края: 0 — его нет, 1 — навис над столом. */
    float thiefIn(Rules r) {
        return switch (r.thief) {
            case AWAY -> 0;
            case SNEAK -> ease(r.thiefT / Rules.SNEAK);
            case GIGGLE, SWAP -> 1;
            case FLEE -> 1 - ease(r.thiefT / Rules.FLEE);
            case SCARED -> 1 - ease(part(r.thiefT, 0.28F, Rules.SCARED));
        };
    }

    private void thief(Rules r) {
        float in = thiefIn(r);
        if (in <= 0.001F) return;
        float x = -3.3F * (1 - in), y = 0, q = r.thiefT, wild = 0;
        boolean scared = r.thief == Rules.Thief.SCARED, laugh = r.thief == Rules.Thief.GIGGLE, busy = r.thief == Rules.Thief.SWAP;
        if (r.thief == Rules.Thief.SNEAK || r.thief == Rules.Thief.FLEE) y = Math.abs(sin(q * 16)) * 0.10F;
        if (scared) {
            y = q < 0.28F ? 0.55F * sin(q / 0.28F * 3.1416F) : 0;
            wild = sin(q * 60) * 0.10F;
        }
        if (laugh) y = Math.abs(sin(q * 17)) * 0.05F;
        int f = scared ? 3 : laugh && q > 0.25F || busy ? 2 : (time * 0.31F) % 1 > 0.95F ? 1 : 0;
        parts.home(thBody).move(x, y, 0);
        turn(parts.home(thHead[f]).move(x, y * 1.2F, 0), TH_YAW, laugh ? 0.05F * sin(q * 34) : 0, wild, busy ? 0.08F * sin(q * 7) : 0.03F * sin(time * 2));
        for (int a = 0; a < 2; a++) {
            float up = scared ? -1.5F : busy ? -0.75F - 0.35F * sin(q * 9 + a * 2) : laugh ? -0.18F * Math.abs(sin(q * 17)) : 0;
            turn(parts.home(thArm[a]).move(x, y, 0), TH_YAW, up, 0, 0);
        }
    }
}
