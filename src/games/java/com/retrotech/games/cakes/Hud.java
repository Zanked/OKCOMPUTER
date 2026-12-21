package com.retrotech.games.cakes;

import static com.retrotech.games.cakes.Ui.*;

/** Надписи и приборы поверх цеха: плашки, билет с заказом, пульт, бирки, облачка. */
final class Hud {
    static final int PX = 101, PY = 254, GROUP = 97, KEY_W = 29, KEY_H = 30;
    private static final int TX = 6, TY = 199, TW = 86, TH = 117;
    private static final int[] HEAD = {0xFFF0A03C, 0xFFE8638C, 0xFF5A9CE0}, FACE = {0xFFFFD894, 0xFFFFC4D8, 0xFFBFE0FF};
    private static final String[][] NAMES = {{"round", "square", "flower"}, {"pink", "choc", "mint"}, {"berry", "cherry", "star"}};
    private static final String[] GROUPS = {"shape", "cream", "decor"}, LETTERS = {"Q", "W", "E", "A", "S", "D", "Z", "X", "C"};

    private final Ui ui;
    private final Host host;
    /** Монеты на табло догоняют настоящие; удар по сердечкам, звону монет и билету. */
    private float coins, coinPop, heartPop, ticketAt = 9, comboPop, keysAt = 9;
    private int hearts = 3, ticketNo = -1;
    private final float[] down = new float[9], wrong = new float[3];
    private final int[][] oldKeys = new int[3][3];
    private Rules.Cake ticket, before;

    private record Pop(String text, float x, float y, int color, boolean big, float[] t) {}

    private final java.util.List<Pop> pops = new java.util.ArrayList<>();

    Hud(Ui ui, Host host) {
        this.ui = ui;
        this.host = host;
    }

    // ------------------------------------------------------------------ события
    void reset(int c, int h) {
        coins = c;
        hearts = h;
        pops.clear();
        coinPop = heartPop = comboPop = 0;
        ticket = before = null;
        ticketNo = -1;
        ticketAt = keysAt = 9;
        java.util.Arrays.fill(down, 0);
        java.util.Arrays.fill(wrong, 0);
    }

    void pop(String text, float x, float y, int color, boolean big) {
        pops.add(new Pop(text, x, y, color, big, new float[1]));
    }

    void coin() {
        coinPop = 1;
    }

    void heart(int left) {
        hearts = left;
        heartPop = 1;
    }

    void heartsNow(int h) {
        hearts = h;
    }

    void combo() {
        comboPop = 1;
    }

    void pressed(int key) {
        down[key] = 1;
    }

    void wrong(int station) {
        wrong[station] = 1;
    }

    void shuffled(int[][] was) {
        for (int i = 0; i < 3; i++) System.arraycopy(was[i], 0, oldKeys[i], 0, 3);
        keysAt = 0;
    }

    void update(float dt, Rules r) {
        coins += (r.coins - coins) * Math.min(1, dt * 9);
        if (Math.abs(r.coins - coins) < 0.6F) coins = r.coins;
        coinPop = Math.max(0, coinPop - dt * 2.4F);
        heartPop = Math.max(0, heartPop - dt * 1.3F);
        comboPop = Math.max(0, comboPop - dt * 2.5F);
        keysAt += dt;
        ticketAt += dt;
        for (int i = 0; i < 9; i++) down[i] = Math.max(0, down[i] - dt * 5);
        for (int i = 0; i < 3; i++) wrong[i] = Math.max(0, wrong[i] - dt * 2.2F);
        Rules.Cake c = r.newest();
        if (c != null && c.no != ticketNo) {
            before = ticket;
            ticket = c;
            ticketNo = c.no;
            ticketAt = 0;
        }
        pops.removeIf(p -> (p.t[0] += dt) > 1.15F);
    }

    // ------------------------------------------------------------------ верхние плашки
    static String clock(float s) {
        int t = Math.max(0, (int) Math.ceil(s));
        return t / 60 + ":" + (t % 60 < 10 ? "0" : "") + t % 60;
    }

    void plates(Rules r, boolean live) {
        String cakes = host.tr("hud.cakes", r.delivered, r.shift.quota());
        ui.plate(6, 6, 23 + width(cakes, true) + 7, 22);
        ui.sprite(Art.CAKE16, 9, 9);
        ui.text(cakes, 29, 13, WHITE, SHADE, true);

        String c = Integer.toString(Math.round(coins));
        int cw = width(c, true), rw = 16 + cw + 9 + 39, rx = Cam.W - 6 - rw;
        ui.plate(rx, 6, rw, 22);
        ui.sprite(Art.COIN[(int) (coinPop * 11) % 4], rx + 5, 11 - Math.round(3 * (float) Math.sin(coinPop * Math.PI)));
        ui.text(c, rx + 16, 13, mix(GOLD, WHITE, coinPop), SHADE, true);
        for (int i = 0; i < 3; i++) {
            int hx = rx + rw - 41 + i * 13;
            boolean on = i < hearts;
            if (i == hearts && heartPop > 0.35F) {                 // сердечко раскололось
                float k = (1 - heartPop) * 9;
                ui.sprite(Art.HEART_OFF, hx, 13);
                ui.sprite(Art.HEART_L, hx - k * 0.6F, 13 + k * k * 0.35F);
                ui.sprite(Art.HEART_R, hx + k * 0.6F, 13 + k * k * 0.35F);
            } else ui.sprite(on ? Art.HEART : Art.HEART_OFF, hx, on && hearts == 1 && ui.time * 2.2F % 1 < 0.25F ? 12 : 13);
        }

        float k = r.time / r.total;
        boolean hurry = r.time < 12 && r.state == Rules.State.RUN, beat = hurry && r.time % 1 > 0.6F;
        String t = host.tr("hud.wait", clock(r.time));
        int w = Math.max(184, width(t, true) + 24), x = Cam.W / 2 + 4 - w / 2;
        ui.plate(x, 6, w, 22, hurry && beat ? 0xD08A2048 : 0xBE22183C);
        ui.center(t, x + w / 2F, 10, beat ? 0xFFFFB0BC : WHITE, SHADE, true);
        int bar = w - 16, len = Math.round(bar * Math.min(1, k)), col = k > 0.5F ? 0xFF7CE08C : k > 0.25F ? 0xFFFFC94A : 0xFFFF6478;
        ui.fill(x + 8, 21, bar, 3, 0xFF5A4878);
        ui.fill(x + 8, 21, len, 3, col);
        ui.fill(x + 8, 21, len, 1, mix(col, WHITE, 0.55F));

        if (live && r.combo >= 2) {
            String s = host.tr("hud.combo", r.combo);
            int sw = width(s, true) + 10, sx = Cam.W - 6 - sw, up = Math.round(4 * (float) Math.sin(comboPop * Math.PI));
            ui.plate(sx, 31 - up, sw, 13, r.combo >= 5 ? 0xE0E8455E : 0xD0E8902E);
            ui.text(s, sx + 5, 34 - up, WHITE, 0xFF7A3018, true);
        }
    }

    // ------------------------------------------------------------------ билет
    void ticket(Rules r) {
        ui.fill(TX + 7, TY - 6, TW, TH, 0x783A2A5C);
        ui.fill(TX + 6, TY - 6, TW, TH, 0xFFD9CBE6);
        ui.fill(TX + 4, TY - 3, TW, TH, 0x783A2A5C);
        ui.fill(TX + 3, TY - 3, TW, TH, 0xFFEADFF2);
        float k = Math.min(1, ticketAt / 0.32F), e = 1 - (1 - k) * (1 - k);
        if (ticket == null) {
            paper(null, r, 0, 0);
            return;
        }
        paper(ticket, r, (1 - e) * 3, -(1 - e) * 3);
        if (before != null && k < 1) paper(before, r, -e * (TW + 14), e * e * 10);       // прежний билет уезжает
    }

    private void paper(Rules.Cake c, Rules r, float dx, float dy) {
        float ox = ui.ox, oy = ui.oy;
        ui.ox += Math.round(dx);
        ui.oy += Math.round(dy);
        boolean gold = c != null && c.gold;
        ui.fill(TX + 2, TY + 2, TW, TH, 0x6E3A2A5C);
        ui.fill(TX, TY, TW, TH, gold ? 0xFFFFF3C4 : PAPER);
        int head = gold ? 0xFFF0B02C : 0xFFF2688A;
        ui.fill(TX, TY, TW, 15, head);
        ui.fill(TX, TY, TW, 1, mix(head, WHITE, 0.45F));
        for (int i = 0; i < TW; i += 4) ui.fill(TX + i, TY + TH - 2, 2, 2, gold ? 0xFFE9CF82 : 0xFFE6D9CC);
        ui.fill(TX + TW / 2F - 5, TY - 4, 10, 7, 0xFF8A90A8);
        ui.fill(TX + TW / 2F - 5, TY - 4, 10, 1, 0xFFD6DBEA);
        if (c != null) {
            ui.fit(host.tr("ticket", c.no), TX + TW / 2F, TY + 4, TW - 6, WHITE, gold ? 0xFFA0660E : 0xFFA83A5C, true);
            Spr p = Art.ORDER[c.picture()];
            ui.sprite(p, TX + (TW - p.w()) / 2, TY + 16);
            if (gold) for (int i = 0; i < 3; i++) {
                float a = (ui.time * 0.9F + i / 3F) % 1;
                ui.sprite(a < 0.5F ? Art.P_PLUS : Art.P_DOT, TX + 7 + i * 32, TY + 22 + i % 2 * 36, alpha(0xFFFFC22E, (float) Math.sin(a * Math.PI)));
            }
            for (int i = 0; i < 3; i++) {
                int y = TY + 80 + i * 12;
                boolean ok = c.got[i] == c.want[i], now = !ok && (i == 0 || c.got[i - 1] >= 0);
                ui.fill(TX + 6, y, 9, 9, 0xFFB9A9CC);
                ui.fill(TX + 7, y + 1, 7, 7, now ? 0xFFFFE9A0 : WHITE);
                if (ok) ui.sprite(Art.TICK, TX + 7, y);
                else if (now) ui.fill(TX + 9, y + 3, 3, 3, ui.time * 2.5F % 1 < 0.7F ? 0xFFF2A63C : 0xFFFFD894);
                ui.text(cut(host.tr("item." + NAMES[i][c.want[i]]), TW - 21, false), TX + 19, y, ok || now ? INK : MUTED, 0, false);
            }
        }
        else ui.scaled(Art.PAWMARK, TX + TW / 2F, TY + 60, 4, 0xFFF0E6F2);
        ui.ox = ox;
        ui.oy = oy;
    }

    /** Бирки под остальными тортами: маленькая картинка заказа едет вместе с тортом. */
    void tags(Rules r, View v, Cam cam) {
        for (Rules.Cake c : r.line) {
            if (c.boxed || c.slot < 1 || c.slot > 2 || c == r.newest()) continue;
            cam.project(v.cakeX(r, c.slot), View.BY - 0.02F, View.BZ + 1.02F);
            int x = Math.round(cam.sx) - 17, y = Math.round(cam.sy) + 5;
            float in = c.slot == 1 && r.moving ? Rules.ease(Math.min(1, r.moveT * 1.4F)) : 1;
            y += Math.round((1 - in) * 14);
            ui.fill(x + 11, y - 5, 1, 7, INK);
            ui.fill(x + 22, y - 5, 1, 7, INK);
            ui.fill(x + 2, y + 2, 34, 31, 0x603A2A5C);
            ui.fill(x, y, 34, 31, INK);
            ui.fill(x + 1, y + 1, 32, 29, c.gold ? 0xFFFFE9A0 : PAPER);
            ui.fill(x + 1, y + 1, 32, 1, WHITE);
            if (r.shift.memory() && !(c.slot == 1 && r.moving && r.moveT < 0.55F)) ui.scaled(Art.PAWMARK, x + 17, y + 15.5F, 2, c.gold ? 0xFFE0B040 : 0xFFD9CBE6);
            else {
                Spr p = Art.TAG[c.picture()];
                ui.sprite(p, x + 17 - p.w() / 2, y + 16 - p.h() / 2);
            }
        }
    }

    // ------------------------------------------------------------------ пульт
    static int keyX(int station, int key) {
        return PX + 7 + station * GROUP + 2 + key * 31;
    }

    static int keyY() {
        return PY + 21;
    }

    /** Клавиша под точкой: станция * 3 + номер, −1 — мимо. */
    static int keyAt(double x, double y) {
        for (int s = 0; s < 3; s++)
            for (int k = 0; k < 3; k++) {
                int kx = keyX(s, k);
                if (x >= kx - 1 && x < kx + 30 && y >= keyY() - 2 && y < Cam.H + 40) return s * 3 + k;
            }
        return -1;
    }

    /** hint — клавиша, которую показывает стрелка (−1 — никакую). */
    void console(Rules r, boolean live, int hint) {
        int pw = 303;
        ui.fill(PX + 3, PY + 3, pw, 80, 0x783A2A5C);
        ui.fill(PX + 2, PY, pw - 4, 80, INK);
        ui.fill(PX, PY + 2, pw, 80, INK);
        ui.fill(PX + 3, PY + 2, pw - 6, 80, 0xFFF7EFE6);
        ui.fill(PX + 2, PY + 3, pw - 4, 80, 0xFFF7EFE6);
        ui.fill(PX + 3, PY + 2, pw - 6, 2, WHITE);
        for (int x : new int[] {PX + 5, PX + pw - 9}) {
            ui.fill(x, PY + 6, 4, 4, 0xFFB9A9CC);
            ui.fill(x + 1, PY + 7, 2, 2, 0xFF8A7AA8);
        }
        int over = live ? keyAt(ui.mx, ui.my) : -1;
        for (int s = 0; s < 3; s++) {
            int gx = PX + 7 + s * GROUP;
            boolean wait = live && r.waiting(s);
            float beat = wait ? 0.5F + 0.5F * (float) Math.sin(ui.time * 7) : 0;
            int shake = wrong[s] > 0 ? Math.round(2.4F * (float) Math.sin(wrong[s] * 30) * wrong[s]) : 0;
            ui.fill(gx + shake, PY + 7, GROUP - 3, 73, wait ? mix(0xFFE4D6EA, 0xFFFFF0B8, 0.35F + 0.4F * beat) : 0xFFE4D6EA);
            ui.fill(gx + shake, PY + 7, GROUP - 3, 1, 0xFFC9B8D6);
            ui.fill(gx + 1 + shake, PY + 8, GROUP - 5, 11, wrong[s] > 0 ? 0xFFD8405C : mix(HEAD[s], WHITE, beat * 0.22F));
            ui.fit(host.tr("group." + GROUPS[s]), gx + (GROUP - 3) / 2F + 1 + shake, PY + 10, GROUP - 10, WHITE, 0, true);
            for (int k = 0; k < 3; k++) {
                int id = s * 3 + k, what = r.keys[s][k];
                boolean lock = r.locked(s, k), busy = r.work[s] >= 0 && r.choice[s] == what || r.queued[s] == what || r.done[s] && r.choice[s] == what && !r.moving;
                float slide = 0;
                if (keysAt < 0.5F) {                                 // кот переставляет клавиши: картинки едут на новые места
                    int from = 0;
                    for (int j = 0; j < 3; j++) if (oldKeys[s][j] == what) from = j;
                    slide = (from - k) * 31 * (1 - Rules.ease(keysAt / 0.5F));
                }
                key(keyX(s, k) + shake, keyY(), FACE[s], s * 3 + what, over == id && !lock || hint == id && ui.time * 2.4F % 1 < 0.6F, busy || down[id] > 0.4F, lock, wait || busy, slide);
                ui.center(LETTERS[id], keyX(s, k) + 15 + shake, PY + 55, over == id || busy ? INK : 0xFF8A74A8, 0, false);
            }
        }
        if (hint >= 0) {
            int hx = keyX(hint / 3, hint % 3) + 15, hy = PY - 11 - Math.round(3 * Math.abs((float) Math.sin(ui.time * 5)));
            ui.sprite(Art.ARROW, hx - Art.ARROW.w() / 2, hy);
        }
    }

    private void key(int x, int y, int face, int pic, boolean over, boolean pressed, boolean lock, boolean bright, float slide) {
        int dy = pressed ? 2 : 0, c = lock ? 0xFFCBBFD6 : bright ? face : mix(face, 0xFFD6CBE2, 0.30F);
        ui.fill(x, y + 1, 29, 30, INK);
        if (over || pressed) {
            ui.fill(x - 2, y - 1, 33, 34, 0xFFFFD23F);
            ui.fill(x - 1, y - 2, 31, 36, 0xFFFFD23F);
            ui.fill(x, y, 29, 32, INK);
        }
        ui.fill(x + 1, y + 1 + dy, 27, 28 - dy + (pressed ? 1 : 0), mix(c, 0xFF000000, 0.2F));
        ui.fill(x + 1, y + 1 + dy, 27, pressed ? 25 : 25, c);
        ui.fill(x + 1, y + 1 + dy, 27, 1, mix(c, WHITE, 0.7F));
        if (lock) {
            ui.sprite(Art.LOCK, x + 15 - Art.LOCK.w() / 2, y + 9);
            return;
        }
        Spr p = Art.KEY[pic];
        ui.sprite(p, Math.round(x + 15 - p.w() / 2 + slide), y + 2 + dy, bright ? WHITE : 0xFFE6E0EE);
    }

    // ------------------------------------------------------------------ облачка и всплывающие числа
    /** Белое облачко с хвостиком вниз; (cx, bottom) — кончик хвостика. */
    void bubble(String text, float cx, float bottom, float open) {
        if (open <= 0) return;
        String[] rows = text.split("\n");
        int w = 0;
        for (String s : rows) w = Math.max(w, width(s, false));
        w += 12;
        int h = rows.length * 9 + 8, x = Math.round(Math.max(4, Math.min(Cam.W - 5 - w, cx - w / 2F))), y = Math.round(bottom) - h - 5 + Math.round((1 - Math.min(1, open)) * 6);
        ui.fill(x + 2, y, w - 4, h, INK);
        ui.fill(x, y + 2, w, h - 4, INK);
        ui.fill(x + 2, y + 2, w - 4, h - 4, WHITE);
        float tx = Math.round(Math.max(x + 6, Math.min(x + w - 10, cx)));
        ui.fill(tx - 2, y + h, 7, 2, INK);
        ui.fill(tx - 1, y + h + 2, 5, 2, INK);
        ui.fill(tx, y + h + 4, 3, 2, INK);
        ui.fill(tx, y + h - 2, 3, 3, WHITE);
        ui.fill(tx + 1, y + h + 1, 1, 2, WHITE);
        for (int i = 0; i < rows.length; i++) ui.center(rows[i], x + w / 2F, y + 4 + i * 9, INK, 0, false);
    }

    void pops() {
        for (Pop p : pops) {
            float k = p.t[0] / 1.15F, up = 22 * (1 - (1 - k) * (1 - k)), pop = Math.min(1, p.t[0] / 0.1F), a = Math.min(1, (1 - k) * 3.5F);
            float px = p.x, py = p.y - up + (1 - pop) * 4;
            int edge = alpha(INK, a);
            for (int i = 0; i < 4; i++) ui.center(p.text, px + (i == 0 ? -1 : i == 1 ? 1 : 0), py + (i == 2 ? -1 : i == 3 ? 1 : 0), edge, 0, p.big);
            ui.center(p.text, px, py, alpha(p.color, a), 0, p.big);
        }
    }
}
