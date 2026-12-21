package com.retrotech.games.granny;

import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.engine.*;

/** Приборы поверх кухни: плашки, ярлычки попыток, лапки-ответы, памятка, клавиши вкусов и кнопка «дать бабушке». */
final class Hud {
    static final int PX = 139, PY = 254, KEY = 39, GIVE_X = PX + 249, UNDO_X = 270, UNDO_Y = 212, PEEK_X = 358, PEEK_Y = 226, PEEK_W = 52;
    static final int[] PAW = {0xFFD8CCD8, 0xFFF2A92C, 0xFF3FB86A};
    private static final int[] FACE = {0xFFFFEFD0, 0xFFE6CBB8, 0xFFFFD3DE, 0xFFCDF3E2, 0xFFD3D6FA, 0xFFFFF3B8};
    private static final int TEAL = 0xFF4FA595;

    private final Ui ui;
    private final Host host;
    final Purse purse = new Purse();
    final Pops pops = new Pops();
    private final float[] down = new float[Rules.FLAVORS], pawAt = new float[Rules.MOST];
    private float give, nope, slide, tryPop;
    /** Узнали нижний слой: его вкус висит на бирке у золотой крышки. */
    private int known = -1;
    private float knownAt;

    Hud(Ui ui, Host host) {
        this.ui = ui;
        this.host = host;
    }

    void reset(int coins, int hearts) {
        purse.reset(coins, hearts);
        pops.clear();
        java.util.Arrays.fill(down, 0);
        java.util.Arrays.fill(pawAt, 0);
        give = nope = tryPop = 0;
        known = -1;
        slide = 1;
    }

    void pressed(int key) {
        down[key] = 1;
    }

    void given() {
        give = 1;
        java.util.Arrays.fill(pawAt, 0);
    }

    void nope() {
        nope = 1;
    }

    void paw(int i) {
        pawAt[i] = 1e-3F;
    }

    void shelved() {
        tryPop = 1;
    }

    void known(int flavor) {
        known = flavor;
        knownAt = 0;
    }

    /** hide — убрать пульт вниз (торт угадан, показывают секрет). */
    void update(float dt, Rules r, boolean hide) {
        purse.update(dt, r.coins);
        pops.update(dt);
        for (int i = 0; i < down.length; i++) down[i] = Motion.down(down[i], dt * 5);
        for (int i = 0; i < pawAt.length; i++) if (pawAt[i] > 0) pawAt[i] += dt;
        give = Motion.down(give, dt * 4);
        nope = Motion.down(nope, dt * 2.4F);
        tryPop = Motion.down(tryPop, dt * 2.4F);
        slide = Motion.chase(slide, hide ? 1 : 0, 9, dt);
        knownAt += dt;
    }

    // ------------------------------------------------------------------ верх
    void plates(Rules r) {
        String t = host.tr("hud.try", r.attempt(), r.level.tries());
        ui.plate(6, 6, 23 + width(t, true) + 7, 22);
        ui.sprite(Art.CAKE16, 9, 9);
        ui.text(t, 29, 13 - Math.round(3 * Motion.sin(tryPop * 3.1416F)), mix(WHITE, GOLD, tryPop), SHADE, true);
        String n = host.tr("hud.cake", r.level.no());
        int left = 6 + 23 + width(t, true) + 7 + 4, right = purse.draw(ui, 6, true) - 4, w = Math.min(right - left, width(n, true) + 24), x = Math.max(left, Math.min(right - w, Cam.W / 2 - w / 2));
        ui.plate(x, 6, w, 22);
        ui.fit(n, x + w / 2F, 13, w - 6, GOLD, SHADE, true);
    }

    // ------------------------------------------------------------------ полка и ответы
    void labels(Rules r, View v, Cam cam, int over) {
        for (int i = 0; i < r.shelf.size(); i++) {
            Rules.Guess g = r.shelf.get(i);
            if (v.flying(i)) continue;
            v.shelfEdge(cam, i);
            int n = g.layers().length, step = n > 4 ? 7 : 8, w = Math.max(37, n * step + 3), x = Math.round(cam.sx) - w / 2, y = Math.round(cam.sy) + 2;
            ui.fill(x + w / 2F - 1, y - 2, 3, 3, 0xFF8A7AA0);
            if (over == i) ui.fill(x - 1, y - 1, w + 2, 13, 0xFFFFD23F);
            ui.fill(x, y, w, 11, INK);
            ui.fill(x + 1, y + 1, w - 2, 9, PAPER);
            int x0 = x + (w - n * step + 1) / 2;
            for (int k = 0; k < n; k++) ui.sprite(Art.PAW_S, x0 + k * step, y + 2, PAW[g.paw(k)]);
        }
    }

    /** Лапки над тортом: выскакивают по одной, а потом улетают на полку вместе с ним. */
    void paws(Rules r, View v, Cam cam) {
        boolean fly = v.flight() >= 0;
        if (r.state != Rules.State.TASTE && !fly || r.answer == null) return;
        int n = r.level.layers();
        v.cakeTop(cam, n);
        float x = cam.sx - n * 18 / 2F + 9, y = cam.sy - 12, k = 0, tx = 0, ty = 0;
        if (fly) {
            k = Motion.ease(v.flight());
            v.shelfEdge(cam, r.shelf.size() - 1);
            tx = cam.sx - n * 4 + 4;
            ty = cam.sy + 7;
        }
        for (int i = 0; i < n; i++) {
            if (pawAt[i] <= 0) continue;
            float s = Motion.back(Math.min(1, pawAt[i] / 0.2F)), px = x + i * 18, py = y - 5 * Motion.sin(Math.min(1, pawAt[i] / 0.3F) * 3.1416F);
            if (k < 0.55F) ui.scaled(Art.PAW_B, px + (tx + i * 8 - px) * k, py + (ty - py) * k, s, PAW[r.answer.paw(i)]);
            else ui.sprite(Art.PAW_S, Math.round(px + (tx + i * 8 - px) * k) - 3, Math.round(py + (ty - py) * k) - 3, PAW[r.answer.paw(i)]);
        }
    }

    /** Вопросы над золотой крышкой и бирка с тем, что подсмотрели. */
    void secret(View v, Cam cam, boolean open) {
        v.goldTop(cam);
        float x = cam.sx, y = cam.sy;
        if (!open) {
            float a = ui.time * 2;
            ui.title("?", x, y - 16 + 2 * Motion.sin(a), 2, WHITE, INK);
            ui.title("?", x - 24, y - 3 + 2 * Motion.sin(a + 1.3F), 1, GOLD, INK);
            ui.title("?", x + 24, y - 5 + 2 * Motion.sin(a + 2.4F), 1, GOLD, INK);
        }
        if (known >= 0 && !open) {
            int bx = PEEK_X + 2, by = PEEK_Y - 8 + Math.round(6 * (1 - Motion.back(Math.min(1, knownAt / 0.3F))));
            String s = host.tr("known");
            int w = width(s, false) + 34;
            ui.plate(bx, by, w, 24, 0xD022183C);
            ui.text(s, bx + 6, by + 8, WHITE, 0, false);
            ui.sprite(Art.FLAVOR[known], bx + w - 26, by - 1);
        }
    }

    boolean onUndo(double x, double y) {
        return x >= UNDO_X - 3 && x < UNDO_X + 21 && y >= UNDO_Y - 3 && y < UNDO_Y + 18;
    }

    boolean onPeek(double x, double y) {
        return x >= PEEK_X - 2 && x < PEEK_X + PEEK_W + 2 && y >= PEEK_Y - 2 && y < PEEK_Y + 18;
    }

    /** Маленькие кнопки на столе: убрать слой и подсмотреть под крышку. */
    void buttons(Rules r) {
        if (r.state != Rules.State.BUILD) return;
        if (r.count > 0) {
            ui.plate(UNDO_X, UNDO_Y, 18, 15, onUndo(ui.mx, ui.my) ? 0xE08C7BD8 : 0xBE22183C);
            ui.sprite(Art.UNDO, UNDO_X + 5, UNDO_Y + 4);
        }
        if (!r.peeked) {
            boolean can = r.coins >= Rules.PEEK;
            ui.plate(PEEK_X, PEEK_Y, PEEK_W, 16, can && onPeek(ui.mx, ui.my) ? 0xE08C7BD8 : can ? 0xBE22183C : 0x7022183C);
            ui.sprite(Art.EYE, PEEK_X + 4, PEEK_Y + 5, can ? WHITE : 0x90FFFFFF);
            ui.sprite(Art.COIN[0], PEEK_X + 18, PEEK_Y + 4, can ? WHITE : 0x90FFFFFF);
            ui.text(Integer.toString(Rules.PEEK), PEEK_X + 29, PEEK_Y + 5, can ? GOLD : 0x90FFE27A, 0, true);
        }
    }

    // ------------------------------------------------------------------ низ
    static int keyX(int k) {
        return PX + 11 + k * KEY;
    }

    static int keyAt(double x, double y) {
        for (int k = 0; k < Rules.FLAVORS; k++) if (x >= keyX(k) - 1 && x < keyX(k) + 37 && y >= PY + 19) return k;
        return -1;
    }

    static boolean onGive(double x, double y) {
        return x >= GIVE_X && x < GIVE_X + 79 && y >= PY + 9;
    }

    /** Памятка: что значат лапки. */
    void legend() {
        int x = 6, y = PY + Math.round(slide * 80), w = 126;
        if (slide > 0.98F) return;
        ui.fill(x + 2, y + 2, w, 70, 0x6E3A2A5C);
        ui.fill(x, y, w, 70, PAPER);
        ui.fill(x, y, w, 13, TEAL);
        ui.fill(x, y, w, 1, 0xFF8AD8C8);
        ui.fit(host.tr("legend"), x + w / 2F, y + 3, w - 6, WHITE, 0, true);
        for (int i = 0; i < 3; i++) {
            ui.sprite(Art.PAW_S, x + 6, y + 19 + i * 14, PAW[2 - i]);
            ui.text(cut(host.tr("legend." + i), w - 20, false), x + 17, y + 17 + i * 14, INK, 0, false);
        }
    }

    /** hint: 0..5 — стрелка над клавишей, 6 — над кнопкой, −1 — нет. */
    void console(Rules r, boolean live, int hint) {
        if (slide > 0.98F) return;
        int y = PY + Math.round(slide * 80), w = 335;
        ui.fill(PX + 3, y + 3, w, 80, 0x783A2A5C);
        ui.fill(PX + 2, y, w - 4, 80, INK);
        ui.fill(PX, y + 2, w, 80, INK);
        ui.fill(PX + 3, y + 2, w - 6, 80, 0xFFF7EFE6);
        ui.fill(PX + 2, y + 3, w - 4, 80, 0xFFF7EFE6);
        ui.fill(PX + 3, y + 2, w - 6, 2, WHITE);
        boolean build = live && r.state == Rules.State.BUILD, pick = build && !r.full();
        float beat = 0.5F + 0.5F * Motion.sin(ui.time * 7);
        ui.fill(PX + 7, y + 7, 236, 73, 0xFFE4D6EA);
        ui.fill(PX + 7, y + 7, 236, 1, 0xFFC9B8D6);
        ui.fill(PX + 8, y + 8, 234, 11, nope > 0 && !r.full() ? RED(nope) : TEAL);
        ui.fit(host.tr(r.state != Rules.State.BUILD ? "wait" : r.full() ? "ready" : "pick"), PX + 125, y + 10, 230, WHITE, 0, true);
        int over = build ? keyAt(ui.mx, ui.my) : -1;
        for (int k = 0; k < Rules.FLAVORS; k++) {
            boolean lock = r.locked(k), no = !lock && r.excluded(k);
            key(keyX(k), y + 21, k, over == k && !lock || hint == k && ui.time * 2.4F % 1 < 0.6F, down[k] > 0.4F, lock, pick, no);
            ui.center(Integer.toString(k + 1), keyX(k) + 18, y + 56, over == k ? INK : 0xFF8A74A8, 0, false);
        }
        boolean ready = build && r.full(), hot = ready && onGive(ui.mx, ui.my);
        int face = ready ? mix(0xFFF2566B, 0xFFFF7E90, hot ? 1 : beat * 0.5F) : 0xFFC9A3B4, dy = give > 0.3F ? 2 : 0;
        if (ready) ui.fill(GIVE_X - 1, y + 8, 81, 68, hot || beat > 0.5F ? 0xFFFFD23F : 0xFFE8B02C);
        ui.fill(GIVE_X, y + 9, 79, 66, INK);
        ui.fill(GIVE_X + 1, y + 10, 77, 64, mix(face, 0xFF000000, 0.28F));
        ui.fill(GIVE_X + 1, y + 10 + dy, 77, 56, face);
        ui.fill(GIVE_X + 1, y + 10 + dy, 77, 2, mix(face, WHITE, 0.45F));
        int edge = mix(face, 0xFF2A1040, 0.5F);
        ui.fit(host.tr(r.state != Rules.State.BUILD || r.full() ? "give.1" : "left"), GIVE_X + 40, y + 22 + dy, 73, WHITE, edge, true);
        ui.fit(r.state != Rules.State.BUILD || r.full() ? host.tr("give.2") : r.count + "/" + r.level.layers(), GIVE_X + 40, y + 34 + dy, 73, WHITE, edge, true);
        ui.center(host.tr("give.key"), GIVE_X + 40, y + 49 + dy, ready ? 0xFFFFE0E6 : 0xFFEFDDE4, 0, false);
        if (hint >= 0) {
            int hx = hint == 6 ? GIVE_X + 40 : keyX(hint) + 18;
            ui.sprite(Art.ARROW, hx - Art.ARROW.w() / 2, y - 11 - Math.round(3 * Math.abs(Motion.sin(ui.time * 5))));
        }
    }

    private static int RED(float k) {
        return mix(TEAL, 0xFFD8405C, Math.min(1, k * 2));
    }

    private void key(int x, int y, int k, boolean over, boolean pressed, boolean lock, boolean bright, boolean no) {
        int dy = pressed ? 2 : 0, c = lock ? 0xFFCBBFD6 : no ? mix(FACE[k], 0xFFB9ACC6, 0.55F) : bright ? FACE[k] : mix(FACE[k], 0xFFD6CBE2, 0.30F);
        ui.fill(x, y + 1, 35, 31, INK);
        if (over || pressed) {
            ui.fill(x - 2, y - 1, 39, 35, 0xFFFFD23F);
            ui.fill(x - 1, y - 2, 37, 37, 0xFFFFD23F);
            ui.fill(x, y, 35, 33, INK);
        }
        ui.fill(x + 1, y + 1 + dy, 33, 29 - dy + (pressed ? 1 : 0), mix(c, 0xFF000000, 0.2F));
        ui.fill(x + 1, y + 1 + dy, 33, 26, c);
        ui.fill(x + 1, y + 1 + dy, 33, 1, mix(c, WHITE, 0.7F));
        if (lock) {
            ui.sprite(Art.LOCK, x + 18 - Art.LOCK.w() / 2, y + 9);
            return;
        }
        Spr p = Art.FLAVOR[k];
        ui.sprite(p, x + 18 - p.w() / 2, y + 1 + dy, no ? 0x80FFFFFF : bright ? WHITE : 0xFFE6E0EE);
        if (no) ui.sprite(Art.CROSS, x + 27, y + 4 + dy);                       // этого вкуса в торте точно нет
    }
}
