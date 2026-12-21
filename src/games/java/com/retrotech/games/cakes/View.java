package com.retrotech.games.cakes;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Цех в объёме: ставит детали на места, двигает машины, торты, котиков и частицы. Правила не меняет — только показывает. */
final class View {
    static final float[] SX = {-6.18F, -3.2F, -0.22F, 2.76F, 4.18F};
    static final float STEP = 2.98F, BY = 1.0F, BZ = -1.2F, BELT_END = 4.62F;
    private static final float ZF = -1.03F, ZC = -1.61F, TOPY = 3.48F, BOX_K = 0.42F;
    private static final float[] CO = {4.95F, 0, 0.3F};
    private static final float CO_YAW = (float) (Math.PI / 2 + 0.72);
    private static final float DX = -0.7518F, DZ = 0.6594F;                 // куда смотрит курьер
    static final int[] GLOW = {0xFFFFD36E, 0xFFFF9CC8, 0xFF8CE8F2};
    static final int[] CREAM = {0xFFFF9CC0, 0xFF7A4530, 0xFF9FE3C4}, SPONGE = {0xFFF4C983, 0xFF8A5638, 0xFFFFDF7E};
    static final int OK = 0, BLINK = 1, WORKING = 2, HAPPY = 3, SAD = 4, WOW = 5, LEFT = 6, RIGHT = 7;
    private static final String[] SHAPES = {"round", "square", "flower"}, CREAMS = {"pink", "choc", "mint"}, DECORS = {"berry", "cherry", "star"};
    static final int CALM = 0, HAPPY_CAT = 2, SQUINT = 3, ANGRY = 4;

    private final Model md;
    private final int stat, claw, spoon, chevron, plate, dough, box, bow, shadowCake, shadowCourier;
    private final int[] label, ears, press, tank, held, stream, chefHead, chefBody, chefArm, coHead, coPart, sponge, icing, drips, decor;
    /** Список деталей кадра: их рисуем дважды — непрозрачное, затем полупрозрачное. */
    private final int[] ids = new int[160], tint = new int[160];
    private final Mat[] mats = new Mat[160];
    private int n;
    private final Mat t = new Mat();
    private final float[] q = new float[12];
    final Fx fx = new Fx();
    private final Random rnd = new Random();

    private record Fly(boolean gold, int coins, float[] t) {}

    private record Eaten(Rules.Cake cake, int station, int chef, float[] t) {}

    private final List<Fly> flying = new ArrayList<>();
    private final List<Eaten> eaten = new ArrayList<>();
    private final float[] kick = new float[3], mood = new float[3], wait = new float[3], chefHappy = new float[2], chefSad = new float[2], chefYum = new float[2],
            chefWork = new float[2];
    private final int[] face = new int[3];
    private final float[] level = {0.72F, 0.9F, 0.62F}, levelShown = level.clone();
    private int stamp;
    private boolean swap;
    private float time, stir, sinceStop = 9, belt, blink, shake;
    /** Курьер: 0 — на месте, 1 — далеко за кадром; away — уезжает (иначе приезжает). */
    float drive;
    boolean away;
    private float caught = 9, cheer, wheel;
    int courierMood = CALM;
    boolean english;

    View(Model md) {
        this.md = md;
        stat = md.id("static");
        claw = md.id("claw");
        spoon = md.id("spoon");
        chevron = md.id("chevron");
        plate = md.id("plate");
        dough = md.id("dough");
        box = md.id("box");
        bow = md.id("bow");
        shadowCake = md.id("shadow_cake");
        shadowCourier = md.id("shadow_courier");
        label = md.all("label_en", "0", "1", "2");
        ears = md.all("ear", "0", "1", "2", "3", "4", "5");
        press = md.all("press_", SHAPES);
        tank = md.all("tank_", CREAMS);
        held = md.all("held_", DECORS);
        stream = md.all("stream_", CREAMS);
        chefHead = md.all("chef_", "a_head0", "a_head1", "a_head2", "a_head3", "b_head0", "b_head1", "b_head2", "b_head3");
        chefBody = md.all("chef_", "a_body", "b_body");
        chefArm = md.all("chef_", "a_arm_l", "a_arm_r", "b_arm_l", "b_arm_r");
        coHead = md.all("courier_head", "0", "1", "2", "3", "4");
        coPart = md.all("courier_", "scooter", "wheel_f", "wheel_b", "body", "arm_l", "arm_r", "bag", "tail");
        sponge = md.all("sponge_", SHAPES);
        icing = new int[9];
        drips = new int[9];
        decor = new int[9];
        for (int a = 0; a < 3; a++)
            for (int b = 0; b < 3; b++) {
                icing[a * 3 + b] = md.id("icing_" + SHAPES[a] + "_" + CREAMS[b]);
                drips[a * 3 + b] = md.id("drips_" + SHAPES[a] + "_" + CREAMS[b]);
                decor[a * 3 + b] = md.id("decor_" + SHAPES[a] + "_" + DECORS[b]);
            }
        for (int i = 0; i < mats.length; i++) mats[i] = new Mat();
    }

    // ------------------------------------------------------------------ события
    void reset() {
        flying.clear();
        eaten.clear();
        fx.clear();
        for (int i = 0; i < 3; i++) kick[i] = mood[i] = wait[i] = 0;
        for (int i = 0; i < 2; i++) chefHappy[i] = chefSad[i] = chefYum[i] = chefWork[i] = 0;
        sinceStop = 9;
        caught = 9;
        cheer = shake = 0;
        courierMood = CALM;
    }

    private static int chefOf(int station) {
        return station == 0 ? 0 : 1;
    }

    void started(int s, int what) {
        if (s == 1) level[what] = Math.max(0.12F, level[what] - 0.12F);
        if (s == 0) swap = stamp != what;
        chefWork[chefOf(s)] = 0.5F;
    }

    void hit(int s, Rules.Cake c, boolean ok, int combo) {
        kick[s] = 1;
        face[s] = ok ? combo >= 3 ? WOW : HAPPY : SAD;
        mood[s] = ok ? 1.1F : 1.5F;
        float x = SX[s + 1];
        if (s == 0) {
            shake = 1;
            fx.burst(Fx.PUFF, 7, x, BY + 0.35F, BZ, 0.75F, 1.7F, 0.5F, 0.45F, 0, 0xFFFFFFFF, 0xFFFFF3DC);
            fx.burst(Fx.CRUMB, 9, x, BY + 0.55F, BZ, 0.6F, 1.3F, 1.8F, 0.6F, 7, SPONGE[c.got[0]], 0xFFFFE9B8);
            fx.steam(x, BY + 0.62F, BZ);
        } else if (s == 1) {
            fx.burst(Fx.CRUMB, 8, x, BY + 0.85F, BZ, 0.35F, 0.9F, 1.5F, 0.5F, 7, CREAM[c.got[1]]);
        } else {
            fx.burst(Fx.PLUS, 8, x, BY + 0.95F, BZ, 0.5F, 1.2F, 1.4F, 0.55F, 2.2F, 0xFFFFF6C8, 0xFFFFE27A, 0xFFFFFFFF);
        }
        int ch = chefOf(s);
        if (ok) chefHappy[ch] = Math.max(chefHappy[ch], 0.8F);
        else {
            chefSad[ch] = 0.9F;
            fx.burst(Fx.PUFF, 5, x, BY + 0.7F, BZ + 0.3F, 0.5F, 0.8F, 0.6F, 0.5F, 0, 0xFFB9A9CC, 0xFF9A8CB4);
        }
    }

    void spoiled(int s, Rules.Cake c) {
        eaten.add(new Eaten(c, s, chefOf(s), new float[1]));
    }

    void boxed(Rules.Cake c, int coins) {
        flying.add(new Fly(c.gold, coins, new float[1]));
        fx.burst(Fx.PUFF, 9, SX[4], BY + 0.35F, BZ, 0.4F, 1.5F, 0.7F, 0.42F, 0, 0xFFFFFFFF, 0xFFFFE3EC);
        fx.burst(Fx.PLUS, c.gold ? 12 : 6, SX[4], BY + 0.6F, BZ, 0.45F, 1.3F, 1.5F, 0.6F, 2, 0xFFFFE27A, 0xFFFFF6C8, 0xFFFFFFFF);
    }

    void moving() {
        sinceStop = 0;
    }

    /** Станция недовольна: ошиблись в учебной смене. */
    void oops(int s) {
        face[s] = SAD;
        mood[s] = 0.7F;
        kick[s] = 0.7F;
    }

    void cheer(float seconds) {
        cheer = Math.max(cheer, seconds);
        chefHappy[0] = chefHappy[1] = Math.max(chefHappy[0], seconds);
    }

    /** Поймал коробку в этот миг (для звука и облачка) — забрать один раз. */
    private int caughtNow;

    int takeCaught() {
        int c = caughtNow;
        caughtNow = 0;
        return c;
    }

    private int yumNow = -1;

    /** Какой повар только что съел торт (−1 — никто). */
    int takeYum() {
        int c = yumNow;
        yumNow = -1;
        return c;
    }

    /** Сколько секунд станция ждёт решения. */
    float waited(int s) {
        return wait[s];
    }

    boolean busy() {
        return !flying.isEmpty() || !eaten.isEmpty();
    }

    // ------------------------------------------------------------------ ход времени
    void update(float dt, Rules r) {
        time += dt;
        fx.update(dt);
        for (int s = 0; s < 3; s++) {
            kick[s] = Math.max(0, kick[s] - dt * 3.2F);
            mood[s] = Math.max(0, mood[s] - dt);
            wait[s] = r.waiting(s) ? wait[s] + dt : 0;
            level[s] = Math.min(0.9F, level[s] + dt * 0.012F);
            levelShown[s] += (level[s] - levelShown[s]) * Math.min(1, dt * 5);
        }
        for (int i = 0; i < 2; i++) {
            chefHappy[i] = Math.max(0, chefHappy[i] - dt);
            chefSad[i] = Math.max(0, chefSad[i] - dt);
            chefYum[i] = Math.max(0, chefYum[i] - dt);
            chefWork[i] = Math.max(0, chefWork[i] - dt);
        }
        shake = Math.max(0, shake - dt * 6);
        caught += dt;
        cheer = Math.max(0, cheer - dt);
        stir += dt * (r.work[0] >= 0 ? 9 : 1.6F);
        blink += dt;
        if (!r.moving) sinceStop += dt;
        else sinceStop = 0;
        belt = r.steps - 1 + (r.moving ? Rules.ease(r.moveT) : 1);
        if (r.work[0] >= 0) {
            if (r.work[0] > 0.11F) stamp = r.choice[0];
        }
        for (int i = flying.size() - 1; i >= 0; i--) {
            Fly f = flying.get(i);
            f.t[0] += dt;
            if (f.t[0] >= FLY_AT + FLY) {
                flying.remove(i);
                caught = 0;
                caughtNow++;
                courierMood = HAPPY_CAT;
                float[] b = bag();
                fx.burst(Fx.HEART, 4, b[0], b[1] + 0.5F, b[2], 0.3F, 0.7F, 1.5F, 0.7F, 1.2F, 0xFFFF7F92, 0xFFFFC2CC);
            }
        }
        for (int i = eaten.size() - 1; i >= 0; i--) {
            Eaten e = eaten.get(i);
            e.t[0] += dt;
            if (e.t[0] >= EAT) {
                eaten.remove(i);
                chefYum[e.chef] = 1.3F;
                chefSad[e.chef] = 0;
                yumNow = e.chef;
                float[] m = mouth(e.chef);
                fx.burst(Fx.CRUMB, 14, m[0], m[1], m[2] + 0.1F, 0.12F, 1.1F, 1.6F, 0.7F, 7, SPONGE[Math.max(0, e.cake.got[0])], 0xFFFFF3DC, e.cake.got[1] < 0 ? 0xFFFFE9B8 : CREAM[e.cake.got[1]]);
            }
        }
    }

    static final float FLY_AT = 0.42F, FLY = 0.5F, EAT = 0.5F;

    private float[] bag() {
        return new float[] {CO[0] - DX * 0.45F, 2.05F, CO[2] - DZ * 0.45F};
    }

    private float[] mouth(int chef) {
        int p = chefHead[chef * 4] * 3;
        return new float[] {md.pivot[p], md.pivot[p + 1] + 0.18F, md.pivot[p + 2] + 0.5F};
    }

    // ------------------------------------------------------------------ сборка кадра
    private Mat put(int id, int color) {
        ids[n] = id;
        tint[n] = color;
        return mats[n++].id();
    }

    private Mat put(int id) {
        return put(id, 0xFFFFFFFF);
    }

    private Mat home(Mat m, int id) {
        return m.move(md.pivot[id * 3], md.pivot[id * 3 + 1], md.pivot[id * 3 + 2]);
    }

    private static float back(float k) {
        if (k <= 0) return 0;
        if (k >= 1) return 1;
        float p = k - 1;
        return 1 + 2.4F * p * p * p + 1.4F * p * p;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * Math.max(0, Math.min(1, t));
    }

    private static float part(float t, float a, float b) {
        return Math.max(0, Math.min(1, (t - a) / (b - a)));
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private float cakeX(Rules r, Rules.Cake c) {
        float from = SX[Math.max(0, c.slot)], to = SX[Math.min(4, c.slot + 1)];
        if (!r.moving) return to;
        float e = Rules.ease(r.moveT);
        return c.slot == 3 ? Math.min(SX[4], SX[3] + STEP * e) : from + (to - from) * e;
    }

    float cakeX(Rules r, int slot) {
        Rules.Cake c = r.at(slot);
        return c == null ? SX[Math.min(4, slot + 1)] : cakeX(r, c);
    }

    void draw(Stage st, Cam cam, Rules r) {
        n = 0;
        machines(r);
        for (Rules.Cake c : r.line) if (!c.boxed) cake(r, c);
        for (Fly f : flying) box(f);
        for (Eaten e : eaten) eaten(e);
        chefs();
        courier();
        st.begin(cam);
        st.part(stat, t.id().m, 0xFFFFFFFF, false);
        if (english) for (int l : label) st.part(l, t.m, 0xFFFFFFFF, false);
        for (int i = 0; i < n; i++) st.part(ids[i], mats[i].m, tint[i], false);
        chevrons(st);
        shadows(st, r);
        st.part(stat, t.id().m, 0xFFFFFFFF, true);
        for (int i = 0; i < n; i++) st.part(ids[i], mats[i].m, tint[i], true);
        faces(st, r);
        fx.draw3(st, cam);
        st.end();
    }

    /** Лёгкий толчок камеры от удара пресса. */
    float shake() {
        return shake <= 0 ? 0 : sin(shake * 14) * shake * 0.018F;
    }

    private void chevrons(Stage st) {
        float off = belt * STEP % 1;
        for (float x = -7 + off; x < BELT_END - 0.86F; x += 1) {
            float a = Math.min(1, (BELT_END - 0.86F - x) * 2.5F);
            st.part(chevron, t.at(x, BY + 0.004F, BZ).m, Ui.alpha(0xFFFFFFFF, a), true);
        }
    }

    private void shadows(Stage st, Rules r) {
        for (Rules.Cake c : r.line)
            if (!c.boxed) {
                float k = c.slot == 3 ? cakeK(r) : 1, x = cakeX(r, c);
                if (x < 4) st.part(shadowCake, t.at(x, BY + 0.008F, BZ).scale(k, 1, k).m, 0xFFFFFFFF, true);
            }
        for (Fly f : flying)
            if (f.t[0] < FLY_AT) st.part(shadowCake, t.at(SX[4], BY + 0.008F, BZ).scale(0.36F, 1, 0.36F).m, 0xFFFFFFFF, true);
        float[] d = place();
        if (d[2] < 0.6F) st.part(shadowCourier, t.at(d[0], 0.006F, d[1]).m, Ui.alpha(0xFFFFFFFF, 1 - d[2] / 0.6F), true);
    }

    // ------------------------------------------------------------------ машины
    private void machines(Rules r) {
        for (int i = 0; i < 6; i++) {
            float k = kick[i / 2], a = k > 0 ? sin(k * 18) * k * 0.28F : sin(time * 1.3F + i * 2) > 0.985F ? 0.16F : 0;
            home(put(ears[i]), ears[i]).rotZ(i % 2 == 0 ? a : -a);
        }
        float w = r.work[0], y = 0;
        if (w >= 0) {
            y = w < 0.2F ? 0.03F * sin(w / 0.2F * 3.14F) : w < Rules.HIT ? -0.42F * (float) Math.pow(part(w, 0.2F, Rules.HIT), 1.8) : w < 0.6F ? -0.42F : lerp(-0.42F, 0, Rules.ease(part(w, 0.6F, 0.95F)));
        }
        Mat m = home(put(press[stamp]), press[stamp]).move(0, y, 0);
        if (w >= 0 && w < 0.22F && swap) {                    // штамп сжимается и раскрывается уже другой формой
            float k = Math.max(0.16F, Math.abs(1 - w / 0.11F));
            m.scale(k, 1, k);
        } else if (w >= Rules.HIT && w < 0.6F) m.scale(1.04F, 1, 1.04F);
        // венчик в миске: ходит по кругу
        t.at(SX[1], TOPY + 0.6F, ZC).rotY(-stir).move(-SX[1], -TOPY - 0.6F, -ZC);
        home(put(spoon).set(t), spoon);
        float cw = r.work[1];
        for (int i = 0; i < 3; i++) {
            float x = md.pivot[tank[i] * 3], jig = r.choice[1] == i && cw >= 0 ? sin(cw * 40) * 0.012F * (1 - cw) : 0;
            put(tank[i]).move(x + jig, TOPY, ZC).scale(1, levelShown[i], 1);
        }
        if (cw >= 0) {
            float top = 2.05F, cakeTop = BY + 0.7F, a = part(cw, 0.10F, 0.28F), b = part(cw, 0.72F, 0.88F);
            float y1 = lerp(top, cakeTop, Rules.ease(b)), y0 = lerp(top, cakeTop, a * a);
            if (y1 - y0 > 0.01F) put(stream[r.choice[1]]).move(SX[2] + sin(cw * 34) * 0.02F, y0, BZ).scale(1.05F + 0.1F * sin(cw * 50), y1 - y0, 1.05F);
        }
        float dw = r.work[2], cy = 0;
        if (dw >= 0) cy = dw < 0.16F ? lerp(0, 0.42F, Rules.ease(dw / 0.16F)) : dw < 0.42F ? lerp(0.42F, -0.12F, Rules.ease(part(dw, 0.16F, 0.42F))) : lerp(-0.12F, 0, Rules.ease(part(dw, 0.5F, 0.9F)));
        float sway = dw >= 0 ? 0 : sin(time * 1.7F) * 0.05F;
        t.at(SX[3], 2.6F + cy, BZ).rotZ(sway);
        put(claw).set(t).move(0, md.pivot[claw * 3 + 1] - 2.6F, 0);
        if (dw >= 0.2F && dw < Rules.HIT) put(held[r.choice[2]]).set(t).move(0, 1.72F - 2.6F, 0).scale(0.15F + 0.85F * Rules.ease(part(dw, 0.22F, 0.36F)));
    }

    /** Мордочка на экране машины, лампочки и мягкий свет вокруг экрана. */
    private void faces(Stage st, Rules r) {
        for (int s = 0; s < 3; s++) {
            int f = OK;
            boolean closed = (time * 0.31F + s * 0.37F) % 1 > 0.955F;
            if (r.work[s] >= 0 && r.work[s] < Rules.HIT) f = WORKING;
            else if (mood[s] > 0) f = face[s];
            else if (closed) f = BLINK;
            else if (wait[s] > 2.2F) f = sin(wait[s] * 2.4F + s) > 0.45F ? RIGHT : sin(wait[s] * 2.4F + s) < -0.45F ? LEFT : OK;
            else if (r.moving) f = LEFT;
            float x = SX[s + 1], x0 = x - 0.68F, y1 = 3.22F, on = r.work[s] >= 0 || mood[s] > 0 ? 1 : 0.62F + 0.1F * sin(time * 2 + s);
            plane(x - 1.25F, 3.62F, x + 1.25F, 2.34F, ZF + 0.075F);
            st.quad(q, Art.GLOW, Ui.alpha(GLOW[s], 0.20F * on));
            plane(x0, y1, x0 + 1.36F, y1 - 0.48F, ZF);
            st.quad(q, Art.FACE[s * 8 + f], 0xFFFFFFFF);
            int leds = r.work[s] >= 0 ? 1 + (int) (r.work[s] * 3) : r.done[s] ? 3 : r.waiting(s) ? (int) (time * 4) % 4 : 0;
            for (int k = 0; k < Math.min(3, leds); k++)
                for (int side = 0; side < 2; side++) {
                    float lx = x - 0.88F + (side == 0 ? 2 : 41) / 25F, ly = 3.38F - (5 + 4 * (2 - k)) / 25F;
                    plane(lx, ly, lx + 0.04F, ly - 0.08F, ZF);
                    st.quad(q, Ui.PIXEL, 0xFFB6FFC4);
                }
        }
    }

    private void plane(float x0, float y1, float x1, float y0, float z) {
        q[0] = q[9] = x0;
        q[3] = q[6] = x1;
        q[1] = q[4] = y1;
        q[7] = q[10] = y0;
        q[2] = q[5] = q[8] = q[11] = z;
    }

    // ------------------------------------------------------------------ торты
    private static float cakeK(Rules r) {
        return lerp(1, BOX_K, Rules.ease(part(Rules.ease(r.moveT) / Rules.BOX, 0.3F, 1)));
    }

    private void cake(Rules r, Rules.Cake c) {
        float x = cakeX(r, c), lean = r.moving ? -0.045F * sin(r.moveT * 6.2832F) : 0.035F * (float) Math.exp(-7 * sinceStop) * sin(sinceStop * 26);
        t.at(x, BY, BZ);
        if (c.slot == 3) t.scale(cakeK(r));
        int s = c.slot < 0 || c.slot > 2 ? -1 : c.slot;
        cake(c, s >= 0 ? r.work[s] : -1, s, s >= 0 ? r.choice[s] : -1, lean);
    }

    /** Торт в системе координат t; w — работа станции s над ним (или −1). */
    private void cake(Rules.Cake c, float w, int s, int what, float lean) {
        put(plate, c.gold ? 0xFFFFD45C : 0xFFFFFFFF).set(t);
        int sh = c.got[0];
        if (sh < 0) {
            float squash = s == 0 && w >= 0 ? part(w, 0.36F, Rules.HIT) : 0, breath = 1 + 0.02F * sin(time * 5 + c.no);
            put(dough).set(t).scale(1 + squash * 0.5F, breath * (1 - squash * 0.62F), 1 + squash * 0.5F).rotZ(lean);
            return;
        }
        float rise = 1, wide = 1;
        if (s == 0 && w >= 0) {
            rise = w < 0.6F ? 0.92F : 0.92F + 0.08F * back(part(w, 0.6F, 0.95F)) + 0.10F * sin(part(w, 0.6F, 1) * 3.14F);
            wide = 1 + (1 - rise) * 0.35F;
        }
        Mat base = put(sponge[sh]).set(t).rotZ(lean).scale(wide, rise, wide);
        int cr = c.got[1];
        float grow = 1, drip = 1;
        if (s == 1 && w >= 0) {
            if (w >= 0.28F) cr = what;
            grow = part(w, 0.28F, 0.74F);
            drip = part(w, 0.5F, 1);
            grow = 1 - (1 - grow) * (1 - grow);
            if (grow > 0.9F) grow = 1;
            drip = 1 - (1 - drip) * (1 - drip);
        }
        if (cr < 0) return;
        put(icing[sh * 3 + cr]).set(base).move(0, 0.63F, 0).scale(0.18F + 0.82F * grow, 0.55F + 0.45F * grow, 0.18F + 0.82F * grow);
        if (drip > 0.02F) put(drips[sh * 3 + cr]).set(base).move(0, 0.70F, 0).scale(1, drip, 1);
        int d = c.got[2];
        if (d < 0) return;
        float drop = 0, sq = 1, big = 1;
        if (s == 2 && w >= 0) {
            float k = part(w, Rules.HIT, 0.68F);
            drop = 0.44F * (1 - k * k);
            big = 0.35F + 0.65F * Math.min(1, k * 2.2F);
            if (k >= 1) sq = 1 - 0.16F * sin(part(w, 0.68F, 1) * 3.14F);
        }
        put(decor[sh * 3 + d]).set(base).move(0, 0.72F + drop, 0).scale((2 - sq) * big, sq * big, (2 - sq) * big);
    }

    private void eaten(Eaten e) {
        float k = e.t[0] / EAT, u = Rules.ease(k);
        float[] m = mouth(e.chef);
        float x = SX[e.station + 1], s = lerp(1, 0.14F, u * u);
        t.at(x + (m[0] - x) * u, BY + (m[1] - 0.1F - BY) * u + 0.75F * sin(k * 3.1416F), BZ + (m[2] - BZ) * u).scale(s).rotY(k * 4).rotX(-0.35F * sin(k * 3.14F));
        cake(e.cake, -1, -1, -1, 0);
    }

    private void box(Fly f) {
        float a = f.t[0], pop = back(part(a, 0, 0.22F)), sq = 1 + 0.10F * sin(part(a, 0.1F, 0.42F) * 9.4F) * (1 - part(a, 0.1F, 0.42F));
        float x = SX[4], y = BY, z = BZ, k = BOX_K * (0.55F + 0.45F * pop), rot = 0;
        if (a > FLY_AT) {
            float u = (a - FLY_AT) / FLY;
            float[] b = bag();
            x += (b[0] - x) * u;
            z += (b[2] - z) * u;
            y += (b[1] - y) * u + 1.35F * 4 * u * (1 - u) * 0.62F;
            k *= lerp(1, 0.4F, part(u, 0.55F, 1));
            rot = u * 1.2F;
        } else if (a > FLY_AT - 0.1F) sq = 1 - 0.14F * sin(part(a, FLY_AT - 0.1F, FLY_AT) * 3.14F);
        t.at(x, y, z).rotY(rot).rotZ(-rot * 0.35F).scale(k * (2 - sq), k * sq, k * (2 - sq));
        put(box, f.gold ? 0xFFFFE08A : 0xFFFFFFFF).set(t);
        float bw = back(part(a, 0.12F, 0.3F));
        if (bw > 0.02F) put(bow).set(t).move(0, 1.22F + (1 - Math.min(1, bw)) * 0.8F, 0).scale(bw);
    }

    // ------------------------------------------------------------------ котики
    /** Повернуть вокруг осей кота, который стоит с поворотом yaw. */
    private static Mat turn(Mat m, float yaw, float rx, float ry, float rz) {
        return m.rotY(yaw).rotZ(rz).rotY(ry).rotX(rx).rotY(-yaw);
    }

    private void chefs() {
        for (int c = 0; c < 2; c++) {
            float yaw = (float) Math.PI + (c == 0 ? 0.3F : 0.06F), p = time * 2.1F + c * 1.9F;
            boolean yum = chefYum[c] > 0, happy = chefHappy[c] > 0 || cheer > 0;
            float hop = cheer > 0 ? Math.abs(sin(time * 9 + c)) * 0.13F : yum ? Math.abs(sin(time * 14)) * 0.03F : happy ? Math.abs(sin(chefHappy[c] * 8)) * 0.05F : 0;
            int f = yum ? 2 : chefSad[c] > 0 ? 3 : happy ? 2 : (time * 0.27F + c * 0.41F) % 1 > 0.96F ? 1 : 0;
            float nod = yum ? sin(time * 20) * 0.07F : chefSad[c] > 0 ? 0.12F : sin(p) * 0.03F, look = chefSad[c] > 0 ? sin(time * 16) * 0.12F : sin(p * 0.43F) * 0.12F;
            int hd = chefHead[c * 4 + f];
            turn(home(put(hd), hd).move(0, hop + sin(p) * 0.012F, 0), yaw, nod, look, sin(p * 0.7F) * 0.03F);
            home(put(chefBody[c]), chefBody[c]).move(0, hop, 0);
            for (int a = 0; a < 2; a++) {
                int id = chefArm[c * 2 + a];
                float up = cheer > 0 ? 1.5F + 0.3F * sin(time * 12 + a) : chefWork[c] > 0 ? 0.5F * sin(chefWork[c] * 12.6F + a * 1.5F) : 0.05F * sin(p + a);
                turn(home(put(id), id).move(0, hop, 0), yaw, -up, 0, 0);
            }
        }
    }

    /** Где курьер: {x, z, насколько развернулся 0..1, добавка к повороту}. */
    private final float[] spot = new float[4];

    private float[] place() {
        float d = drive;
        spot[3] = 0;
        spot[2] = 0;
        if (d <= 0) {
            spot[0] = CO[0];
            spot[1] = CO[2];
        } else if (!away) {                                  // приезжает справа, глядя туда же, куда и встанет
            float k = d * d;
            spot[0] = CO[0] - DX * 6.2F * k;
            spot[1] = CO[2] - DZ * 6.2F * k;
        } else {                                             // разворот на месте — и газ вправо
            float a = Rules.ease(part(d, 0, 0.35F)), go = part(d, 0.28F, 1);
            spot[2] = a;
            spot[3] = a * 2.72F;
            spot[0] = CO[0] + go * go * 6.5F;
            spot[1] = CO[2] - go * go * 1.2F;
        }
        return spot;
    }

    private Mat co(int id) {
        return co(id, 0);
    }

    private Mat co(int id, float up) {
        float[] d = place();
        Mat m = put(id).move(d[0], up, d[1]).rotY(d[3]).move(-CO[0], 0, -CO[2]);
        return home(m, id);
    }

    private void courier() {
        if (drive >= 1) return;
        float ride = drive > 0 ? 1 : 0, p = time * 2.3F, got = Math.max(0, 1 - caught * 2.2F);
        float bounce = cheer > 0 ? Math.abs(sin(time * 10)) * 0.13F : got * Math.abs(sin(caught * 14)) * 0.10F, buzz = ride * sin(time * 60) * 0.008F;
        wheel = drive * 40;
        co(coPart[0], buzz);
        turn(co(coPart[1], buzz), CO_YAW, wheel, 0, 0);
        turn(co(coPart[2], buzz), CO_YAW, wheel, 0, 0);
        co(coPart[3], bounce + buzz);
        boolean arms = cheer > 0 && drive <= 0;
        for (int a = 0; a < 2; a++) turn(co(coPart[4 + a], bounce + buzz), CO_YAW, arms ? -1.15F - 0.3F * sin(time * 11 + a * 2) : 0, 0, 0);
        co(coPart[6], bounce + buzz).scale(1 + 0.12F * got, 1 - 0.14F * got, 1 + 0.12F * got);
        turn(co(coPart[7], bounce + buzz), CO_YAW, 0.18F * sin(p * 1.4F), 0.35F * sin(p * (courierMood == ANGRY ? 3.4F : 1.1F)), 0);
        boolean closed = (time * 0.29F) % 1 > 0.955F;
        int f = cheer > 0 || caught < 1.2F ? 2 : courierMood == ANGRY ? 4 : courierMood == SQUINT ? 3 : closed ? 1 : 0;
        float rage = courierMood == ANGRY && cheer <= 0 && caught > 1.2F ? sin(time * 30) * 0.025F : 0;
        turn(co(coHead[f], bounce * 1.25F + buzz), CO_YAW, 0.03F * sin(p), rage + 0.05F * sin(p * 0.4F), 0.04F * sin(p * 0.6F) + rage);
    }

    /** Точка над головой курьера — для облачка с репликой. */
    void courierTop(Cam cam) {
        float[] d = place();
        cam.project(d[0], 3.15F, d[1]);
    }

    void chefTop(Cam cam, int chef) {
        int p = chefHead[chef * 4] * 3;
        cam.project(md.pivot[p], md.pivot[p + 1] + 1.55F, md.pivot[p + 2]);
    }
}
