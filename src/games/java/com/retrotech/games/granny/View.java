package com.retrotech.games.granny;

import static com.retrotech.games.engine.Motion.*;

import com.retrotech.games.engine.*;
import java.util.ArrayList;
import java.util.List;

/** Кухня в объёме: слои падают на подставку, бабушка пробует, торты улетают на полку, золотая крышка стережёт секрет. */
final class View {
    private static final String[] FLAVOR = {"van", "choc", "straw", "mint", "blue", "lem"}, FACE = {"sleep", "peek", "wow", "happy", "sad", "tick"};
    static final int[] COLOR = {0xFFF7D08A, 0xFF8A5638, 0xFFFF7F9F, 0xFF8FE0BC, 0xFF8088EA, 0xFFFFE04F};
    private static final int SLEEP = 0, PEEK = 1, WOW = 2, HAPPY = 3, SAD = 4, TICKLE = 5;
    static final float LAYER = 6 / 22F, CREAM = 2 / 22F, STEP = LAYER + CREAM;
    private static final float CX = -0.2F, CY = 1.28F, CZ = -0.1F, GX = 3.12F, GY = 1.12F, GZ = -0.2F, GYAW = -0.22F, MINI = 0.434F;
    private static final float DROP = 0.36F, FLY = 0.75F, YAW = (float) Math.PI - 0.10F;
    private static final float[] SHX = {-4.05F, -3.02F, -1.99F}, SHY = {3.12F, 1.72F};
    private static final float SHZ = -3.6F;

    private final Model md;
    private final Parts parts;
    private final int stat, onions, fish, handH, handM, body, armL, armR, dome, earL, earR, cream, topping, shCake, shGold;
    private final int[] matr, head, face, layer;
    private final Mat t = new Mat();
    final Fx fx = new Fx();

    private record Flight(Rules.Guess g, int slot, float[] t) {}

    private record Gone(int flavor, float y, float[] t) {}

    private final List<Flight> flights = new ArrayList<>();
    private final List<Gone> gone = new ArrayList<>();
    /** Сколько секунд назад положен каждый слой. */
    private final float[] age = new float[Rules.MOST], toy = new float[6];
    private float time, look, nod, cheer, sigh, chew, bite, steam, boil, wake, pat, peek, open, trophyT, wobble, lean;
    private int wakeFace, biteFlavor;
    /** Угаданный торт остаётся на подставке; секрет открыт; удался ли он. */
    private int[] trophy;
    private boolean opened, won;

    View(Model md) {
        this.md = md;
        parts = new Parts(md, 160);
        stat = md.id("static");
        onions = md.id("onions");
        fish = md.id("fish");
        handH = md.id("hand_h");
        handM = md.id("hand_m");
        body = md.id("gr_body");
        armL = md.id("gr_arm_l");
        armR = md.id("gr_arm_r");
        dome = md.id("gold_dome");
        earL = md.id("gold_ear_l");
        earR = md.id("gold_ear_r");
        cream = md.id("cream");
        topping = md.id("topping");
        shCake = md.id("shadow_cake");
        shGold = md.id("shadow_gold");
        matr = md.all("matr", "0", "1", "2");
        head = md.all("gr_head", "0", "1", "2", "3", "4");
        face = md.all("gold_", FACE);
        layer = md.all("layer_", FLAVOR);
    }

    // ------------------------------------------------------------------ события
    void reset() {
        flights.clear();
        gone.clear();
        fx.clear();
        cheer = sigh = chew = bite = wake = pat = peek = open = trophyT = wobble = boil = 0;
        opened = won = false;
        trophy = null;
        java.util.Arrays.fill(toy, 0);
    }

    void added(int at, int flavor) {
        age[at] = 0;
    }

    void removed(int at, int flavor) {
        gone.add(new Gone(flavor, CY + at * STEP, new float[1]));
    }

    /** Слой приземлился — забрать один раз (для звука). */
    private int landed;

    int takeLanded() {
        int n = landed;
        landed = 0;
        return n;
    }

    void bite(int flavor) {
        bite = 1e-3F;
        biteFlavor = flavor;
        fx.burst(Fx.CRUMB, 10, CX + 0.6F, CY + 0.75F, CZ, 0.2F, 0.9F, 1.5F, 0.6F, 7, COLOR[flavor], 0xFFFFF6E8);
    }

    /** Ответ готов: крышка волнуется, бабушка радуется или вздыхает. */
    void judged(Rules.Guess g, int layers) {
        int n = g.right() * 2 + g.near();
        if (g.right() >= layers - 1) wake(WOW, 1.6F);
        else if (n >= layers) wake(PEEK, 1.4F);
        if (n >= layers) cheer = Math.max(cheer, 0.8F);
        else if (n <= 1) sigh = 1.0F;
    }

    private void wake(int f, float sec) {
        wakeFace = f;
        wake = sec;
    }

    void shelved(Rules.Guess g, int slot, boolean won) {
        if (won) {
            trophy = g.layers();
            trophyT = 0;
        } else flights.add(new Flight(g, slot, new float[1]));
    }

    /** Золотая крышка взлетает: показать, что было внутри. */
    void reveal(boolean won) {
        opened = true;
        this.won = won;
        fx.burst(won ? Fx.STAR : Fx.PUFF, won ? 16 : 8, GX, 1.6F, GZ, 0.7F, 1.7F, 1.6F, 0.9F, won ? 2 : 0, 0xFFFFE27A, 0xFFFFF6C8, 0xFFFFFFFF);
        if (won) cheer = 3;
        else sigh = 2.5F;
    }

    void peek() {
        peek = 1e-3F;
        wake(PEEK, 2.2F);
    }

    void cheer(float s) {
        cheer = Math.max(cheer, s);
    }

    /** Пока идёт полёт на полку, торт ещё не на месте. */
    boolean flying(int slot) {
        for (Flight f : flights) if (f.slot == slot) return true;
        return false;
    }

    float flight() {
        return flights.isEmpty() ? -1 : flights.get(0).t[0] / FLY;
    }

    // ------------------------------------------------------------------ потрогать кухню
    private static final float[] DOLLX = {2.67F, 3.13F, 3.51F};
    static final int GRANNY = 0, GOLD = 1, SAMOVAR = 2, ONIONS = 3, DOLL = 4, CLOCK = 7, FISH = 8;

    private static boolean near(Cam cam, float mx, float my, float x, float y, float z, float r) {
        cam.project(x, y, z);
        float k = r * Cam.F / cam.sd, dx = mx - cam.sx, dy = my - cam.sy;
        return dx * dx + dy * dy <= k * k;
    }

    /** Что под мышью (−1 — ничего): бабушка, золотая крышка, самовар, лук, матрёшки, часы, рыбка. */
    int thing(Cam cam, float mx, float my) {
        for (int i = 0; i < 3; i++) if (near(cam, mx, my, DOLLX[i], 2.86F - 0.05F * i, -3.7F, 0.25F - 0.03F * i)) return DOLL + i;
        if (near(cam, mx, my, 1.5F, 1.75F, -1.8F, 0.72F)) return GRANNY;
        if (near(cam, mx, my, GX, 1.5F, GZ, 0.95F)) return GOLD;
        if (near(cam, mx, my, 4.72F, 1.65F, -1, 0.55F)) return SAMOVAR;
        if (near(cam, mx, my, -6.05F, 3.3F, -3.8F, 0.65F)) return ONIONS;
        if (near(cam, mx, my, 6.25F, 3.75F, -3.9F, 0.55F)) return CLOCK;
        if (near(cam, mx, my, 0.35F, 3.95F, -3.9F, 0.55F)) return FISH;
        return -1;
    }

    void touch(int what) {
        switch (what) {
            case GRANNY -> cheer = Math.max(cheer, 0.7F);
            case GOLD -> pat = 1;
            case SAMOVAR -> boil = 1.6F;
            case ONIONS -> toy[3] = 1;
            case CLOCK -> toy[4] = 1;
            case FISH -> toy[5] = 1;
            default -> toy[what - DOLL] = 1;
        }
    }

    // ------------------------------------------------------------------ места
    static float shelfX(int slot) {
        return SHX[slot % 3];
    }

    static float shelfY(int slot) {
        return SHY[slot / 3];
    }

    /** Край полки под тортом — для ярлычка. */
    void shelfEdge(Cam cam, int slot) {
        cam.project(shelfX(slot), shelfY(slot) - 0.12F, -3.2F);
    }

    /** Торт на полке под точкой экрана, −1 — мимо. */
    int pickShelf(Cam cam, float mx, float my, int n) {
        for (int i = 0; i < n; i++) if (near(cam, mx, my, shelfX(i), shelfY(i) + 0.45F, SHZ, 0.52F)) return i;
        return -1;
    }

    boolean onCake(Cam cam, float mx, float my, int count) {
        cam.project(CX, CY, CZ);
        float w = 0.78F * Cam.F / cam.sd, bottom = cam.sy + 10;
        cam.project(CX, CY + count * STEP, CZ);
        return count > 0 && Math.abs(mx - cam.sx) < w && my > cam.sy - 12 && my < bottom;
    }

    void cakeTop(Cam cam, int layers) {
        cam.project(CX, CY + layers * STEP + 0.24F, CZ);
    }

    void grannyTop(Cam cam) {
        cam.project(1.42F, 2.62F, -2.2F);
    }

    void goldTop(Cam cam) {
        cam.project(GX, 2.45F, GZ);
    }

    // ------------------------------------------------------------------ ход времени
    void update(float dt, Rules r, float mx, float my) {
        time += dt;
        fx.update(dt);
        for (int i = 0; i < r.count; i++) {
            float was = age[i];
            age[i] += dt;
            if (was < DROP && age[i] >= DROP) {
                landed++;
                wobble = 1;
                fx.burst(Fx.PUFF, 5, CX, CY + i * STEP + 0.04F, CZ + 0.2F, 0.75F, 0.9F, 0.2F, 0.35F, 0, 0xFFFFFFFF, 0xFFFFF3E4);
            }
        }
        flights.removeIf(f -> {
            f.t[0] += dt;
            if (f.t[0] < FLY) return false;
            fx.burst(Fx.PLUS, 6, shelfX(f.slot), shelfY(f.slot) + 0.4F, SHZ + 0.3F, 0.35F, 0.7F, 0.9F, 0.5F, 1.5F, 0xFFFFF6C8, 0xFFFFFFFF);
            return true;
        });
        gone.removeIf(g -> (g.t[0] += dt) > 0.4F);
        cheer = down(cheer, dt);
        sigh = down(sigh, dt);
        chew = down(chew, dt);
        wake = down(wake, dt);
        pat = down(pat, dt * 1.6F);
        wobble = down(wobble, dt * 2.6F);
        boil = down(boil, dt);
        for (int i = 0; i < toy.length; i++) toy[i] = down(toy[i], dt * (i >= 3 ? 0.6F : 1.7F));
        if (bite > 0) {
            bite += dt;
            if (bite > 0.42F) {
                bite = 0;
                chew = 0.85F;
            }
        }
        if (peek > 0) {
            peek += dt;
            if (peek > 2.3F) peek = 0;
        }
        open = Math.max(0, Math.min(1.5F, open + (opened ? dt * 1.25F : -9)));
        if (trophy != null) trophyT += dt;
        lean = chase(lean, r.state == Rules.State.TASTE && r.taste < Rules.PAWS ? 1 : 0, 7, dt);
        boolean seen = mx > -900;
        look = chase(look, r.state == Rules.State.TASTE ? -0.35F : seen ? Math.max(-1, Math.min(1, (mx - 300) / 240)) * 0.36F : 0, 6, dt);
        nod = chase(nod, r.state == Rules.State.TASTE ? 0.10F : seen ? Math.max(-1, Math.min(1, (my - 130) / 190)) * 0.14F : 0, 6, dt);
        steam -= dt * (boil > 0 ? 5 : 1);
        if (steam <= 0) {
            steam = 0.55F;
            fx.add(Fx.STEAM, 4.72F + 0.36F, 2.44F, -0.8F, 0.05F, 0.40F, 0, 1.25F, 0xD8FFFFFF, 0);
        }
    }

    // ------------------------------------------------------------------ сборка кадра
    void draw(Stage st, Cam cam, Rules r) {
        parts.clear();
        float sway = 0.03F * sin(time * 1.1F) + 0.30F * toy[3] * sin(toy[3] * 18);
        parts.home(onions).rotZ(sway);
        for (int i = 0; i < 3; i++) {
            float k = toy[i];
            parts.home(matr[i]).move(0, 0.24F * Math.abs(sin(k * 6.2832F)) * k, 0).rotY(6.2832F * ease(1 - k)).rotZ(0.12F * sin(k * 20) * k);
        }
        parts.home(fish).move(0.35F + 0.16F * sin(time * 0.8F) + 0.20F * toy[5] * sin(toy[5] * 24), 3.98F + 0.02F * sin(time * 1.9F), -3.90F).scale(sin(time * 0.8F + 1.57F) > 0 ? -1 : 1, 1, 1);
        float min = time * 0.105F + 12 * ease(toy[4]);
        parts.put(handM).move(6.25F, 3.75F, -3.865F).rotZ(-min);
        parts.put(handH).move(6.25F, 3.75F, -3.870F).rotZ(-min / 12 - 1.047F);
        granny();
        cakes(r);
        gold(r);
        st.begin(cam);
        st.part(stat, t.id().m, 0xFFFFFFFF, false);
        parts.draw(st, false);
        shadows(st, r);
        st.part(stat, t.id().m, 0xFFFFFFFF, true);
        parts.draw(st, true);
        lights(st, cam);
        fx.draw3(st, cam);
        st.end();
    }

    private void shadows(Stage st, Rules r) {
        float under = trophy != null ? 1 : r.count > 0 ? ease(age[0] / DROP) : 0;
        if (under > 0) st.part(shCake, t.at(CX, CY + 0.004F, CZ).m, Ui.alpha(0xFFFFFFFF, under), true);
        st.part(shGold, t.at(GX, 1.006F, GZ).rotY(GYAW).m, Ui.alpha(0xFFFFFFFF, 1 - 0.55F * Math.min(1, open)), true);
    }

    /** Огонь в печке, свечки и сияние за угаданным тортом. */
    private void lights(Stage st, Cam cam) {
        float f = 0.36F + 0.08F * sin(time * 9) + 0.05F * sin(time * 21);
        cam.project(-8.8F, 1.6F, -3.3F);
        if (cam.sd > 1) st.spark(Math.round(cam.sx - 48), Math.round(cam.sy - 48), 96, 96, cam.sd - 0.6F, Art.GLOW_R, Ui.alpha(0xFFFFA83C, f));
        if (trophy != null && trophyT > 0.5F) for (int i = -1; i <= 1; i++) {
            cam.project(CX + i * 0.21F, CY + trophy.length * STEP + (i == 0 ? 0.83F : 0.68F), CZ + 0.05F);
            st.spark(Math.round(cam.sx - 14), Math.round(cam.sy - 14), 28, 28, cam.sd - 0.5F, Art.GLOW_R, Ui.alpha(0xFFFFD060, f + 0.12F));
        }
    }

    // ------------------------------------------------------------------ торты
    /** Готовый торт в системе координат t. */
    private void whole(int[] layers) {
        for (int i = 0; i < layers.length; i++) {
            parts.put(layer[layers[i]]).set(t).move(0, i * STEP, 0);
            parts.put(cream).set(t).move(0, i * STEP + LAYER, 0);
        }
    }

    /** Насколько сплющить торт по высоте, чтобы он влез на полку. */
    private static float flat(int n) {
        return Math.min(0.72F, 1.02F / (n * STEP)) ;
    }

    private void cakes(Rules r) {
        for (int i = 0; i < r.shelf.size(); i++) {
            Rules.Guess g = r.shelf.get(i);
            if (flying(i) || g.layers() == trophy) continue;
            t.at(shelfX(i), shelfY(i) + 0.05F, SHZ).scale(MINI, flat(g.layers().length), MINI);
            whole(g.layers());
        }
        for (Flight f : flights) {
            float k = ease(f.t[0] / FLY), n = f.g.layers().length;
            t.at(lerp(CX, shelfX(f.slot), k), lerp(CY, shelfY(f.slot) + 0.05F, k) + 0.9F * sin(k * 3.1416F), lerp(CZ, SHZ, k) + 0.5F * sin(k * 3.1416F))
                    .scale(lerp(1, MINI, k), lerp(1, flat((int) n), k), lerp(1, MINI, k)).rotY(k * 6.2832F).rotZ(0.18F * sin(k * 6.2832F));
            whole(f.g.layers());
        }
        if (trophy != null) {
            float hop = cheer > 0 ? 0.05F * Math.abs(sin(time * 8)) : 0;
            t.at(CX, CY + hop, CZ);
            whole(trophy);
            float d = bounce(part(trophyT, 0.15F, 0.6F));
            if (trophyT > 0.15F) parts.put(topping).set(t).move(0, trophy.length * STEP - 0.02F + 2.2F * (1 - d), 0);
            return;
        }
        float sq = 1 - 0.05F * wobble * Math.abs(sin(wobble * 9));
        for (int i = 0; i < r.count; i++) {
            float k = age[i] / DROP, y = CY + i * STEP * sq, up = k < 1 ? 2.3F * (1 - k * k) : 0, land = part(age[i], DROP, DROP + 0.22F), s = k < 1 ? 1.05F : 1 - 0.14F * sin(land * 3.1416F);
            float jig = i == r.count - 1 ? 0 : 0.012F * wobble * sin(wobble * 22 + i);
            parts.put(layer[r.cake[i]]).move(CX + jig, y + up, CZ).rotY(k < 1 ? (1 - k) * 1.2F : 0).scale(2 - s, s, 2 - s);
            float c = back(part(age[i], DROP + 0.04F, DROP + 0.26F));
            if (c > 0.02F) parts.put(cream).move(CX + jig, y + LAYER * s, CZ).scale(0.25F + 0.75F * c, sq * c, 0.25F + 0.75F * c);
        }
        for (Gone g : gone) {
            float k = g.t[0] / 0.4F, s = 1 - 0.75F * k * k;
            parts.put(layer[g.flavor]).move(CX - 2.0F * k, g.y + 1.4F * k * (1.4F - k), CZ + 0.4F * k).rotZ(1.5F * k).scale(s);
        }
        if (bite > 0) {
            float k = ease(bite / 0.42F);
            parts.put(layer[biteFlavor]).move(lerp(CX + 0.65F, 1.25F, k), lerp(CY + 0.75F, 1.62F, k) + 0.45F * sin(k * 3.1416F), lerp(CZ + 0.2F, -1.45F, k)).rotY(k * 7).scale(0.20F * (1 - 0.4F * k));
        }
    }

    private void gold(Rules r) {
        float o = ease(Math.min(1, open)), small = LAYER * 0.62F + 0.05F, p = peek > 0 ? Math.min(ease(part(peek, 0, 0.35F)), ease(part(2.3F - peek, 0, 0.3F))) : 0;
        int n = r.secret.length;
        float hop = opened && won ? 0.06F * Math.abs(sin(time * 8 + 1)) : 0, sy = lerp(0.62F, 0.86F, part(open, 0.5F, 1)), sx = lerp(0.80F, 0.92F, part(open, 0.5F, 1));
        if (open > 0.02F) {
            t.at(GX, GY + hop, GZ).rotY(GYAW).scale(sx, sy, sx);
            whole(r.secret);
            if (won) parts.put(topping).set(t).move(0, n * STEP - 0.02F, 0);
        } else if (p > 0) {
            parts.put(layer[r.secret[0]]).move(GX, GY, GZ).rotY(GYAW).scale(0.80F, 0.62F, 0.80F);
            parts.put(cream).move(GX, GY + LAYER * 0.62F, GZ).rotY(GYAW).scale(0.80F, 0.62F, 0.80F);
        }
        float breath = 1 + 0.012F * sin(time * 1.6F), ear = 0, x = GX, y = GY, rz = 0;
        int f = pat > 0 ? TICKLE : wake > 0 ? wakeFace : r.state == Rules.State.TASTE ? PEEK : SLEEP;
        if (wake > 0) {
            ear = 0.22F * sin(time * 17) * Math.min(1, wake);
            rz = wakeFace == WOW ? 0.03F * sin(time * 30) * Math.min(1, wake) : 0;
        }
        if (pat > 0) {
            rz = 0.06F * sin(pat * 30) * pat;
            ear = 0.25F * sin(pat * 24);
        }
        y += small * p;
        if (o > 0) {                                            // взлетела и парит рядом
            y += 1.95F * back(Math.min(1, open)) + 0.05F * sin(time * 2.4F);
            x += 0.95F * o;
            rz = -0.32F * o + 0.03F * sin(time * 2);
            ear = 0.4F * sin(time * 14) * (won ? 1 : 0);
            f = won ? HAPPY : SAD;
        }
        float k = 1 - 0.28F * o;
        t.at(x, y, GZ - 0.6F * o).rotY(GYAW).rotZ(rz).rotX(-0.18F * o).scale(k * (2 - breath), k * breath, k * (2 - breath));
        parts.put(dome).set(t);
        parts.put(face[f]).set(t);
        parts.home(parts.put(earL).set(t), earL).rotZ(ear);
        parts.home(parts.put(earR).set(t), earR).rotZ(-ear);
    }

    // ------------------------------------------------------------------ бабушка
    private static Mat turn(Mat m, float rx, float ry, float rz) {
        return m.rotY(YAW).rotZ(rz).rotY(ry).rotX(rx).rotY(-YAW);
    }

    private void granny() {
        float p = time * 1.9F, hop = cheer > 0 ? Math.abs(sin(time * 8.5F)) * 0.09F : 0, x = -0.16F * lean, z = 0.22F * lean, breath = sin(p) * 0.012F;
        boolean munch = chew > 0;
        int f = munch || cheer > 0 ? 2 : sigh > 0 ? 3 : (time * 0.21F) % 1 > 0.96F ? 1 : 0;
        parts.home(body).move(x, hop, z);
        turn(parts.home(head[f]).move(x, hop + breath + (munch ? Math.abs(sin(time * 19)) * 0.03F : 0), z), nod + (munch ? 0.05F * sin(time * 19) : 0) + (sigh > 0 ? 0.10F : 0),
                -look + (sigh > 0 ? 0.13F * sin(time * 6) : 0), 0.04F * sin(p * 0.5F));
        float scoop = bite > 0 ? 0.9F * sin(bite / 0.42F * 3.1416F) : lean * 0.35F;
        turn(parts.home(armL).move(x, hop, z), 0.10F * sin(p * 0.7F) + scoop + (cheer > 0 ? 0.35F * sin(time * 12) : 0), 0, 0.05F * sin(p));
        turn(parts.home(armR).move(x, hop, z), cheer > 0 ? -1.7F + 0.25F * sin(time * 12) : 0.05F * sin(p * 0.9F), 0, 0);
    }
}
