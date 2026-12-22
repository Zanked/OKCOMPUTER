package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.CasualAtlas.*;
import static com.retrotech.client.puzzle.CardTable.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.gen.PuzzleAtlas;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** «Котынка»: косынка, где валеты, дамы и короли — коты. Все расклады проверены: они сходятся. */
final class Cards extends Play {
    private static Cards it;
    static final String[] MODES = {"one", "three", "daily"};
    private static final int[] FELT_COLOR = {0xFF349A70, 0xFF3A7CC0, 0xFF9C4A7C, 0xFF5A4A9C};

    CardTable b;
    int mode;
    private final float[] x = new float[52], y = new float[52], flipAt = new float[52], shakeAt = new float[52];
    private final boolean[] faceUp = new boolean[52];
    private final int[] order = new int[52];
    private boolean fresh, won, record, auto, clean;
    private float dealAt, wonAt = -9, autoAt, hintAt = -9, idleAt;
    private int[] hint;
    private int cw, ch, dx, x0, y0, y1, lastW, lastH;
    // перетаскивание
    private int grabFrom = -1, grabCount;
    private float grabX, grabY;
    private boolean dragging;

    private Cards() {
        super("cards", new Skin(0xFF0E3A30, 0xF0143E34, 0xFF6CC8A0, 0xFFF2FFF8, 0xFFBFE4D2, 0xFFD84E72));
    }

    static Cards get() {
        if (it == null) it = new Cards();
        return it;
    }

    static void saveOpen() {
        if (it != null && !it.menu) it.save();
    }

    // ------------------------------------------------------------------ партия
    private static String key(int m) {
        return m == 2 ? "cards.daily." + PuzzleStore.today() : "cards.save." + MODES[m];
    }

    void play(int m, boolean anew) {
        begin();
        mode = m;
        b = anew ? null : CardTable.load(PuzzleStore.get(key(m)));
        boolean old = b != null;
        if (b == null) {
            int draw = m == 1 ? 3 : 1;
            int[] list = DealList.of(draw);
            b = new CardTable(m == 2 ? list[(int) Math.floorMod(PuzzleStore.today() * 37, (long) list.length)] : list[(int) (Math.random() * list.length)], draw);
        }
        won = record = auto = dragging = false;
        clean = true;
        hint = null;
        grabFrom = -1;
        wonAt = -9;
        t = MineTable.now();
        dealAt = old ? t - 9 : t;
        fresh = true;
        idleAt = t;
        java.util.Arrays.fill(flipAt, -9);
        java.util.Arrays.fill(shakeAt, -9);
        if (!old) PzSound.shuffle();
        speak(tr("os.retrotech.cards.say.start" + (int) (Math.random() * 2)));
    }

    @Override
    protected void save() {
        if (b != null) PuzzleStore.put(key(mode), won ? "" : b.save());
    }

    @Override
    protected void forget() {
        b = null;
    }

    private boolean busy() {
        return b == null || won || auto || t - dealAt < 0.9F;
    }

    private void after(Move m) {
        if (m == null) return;
        idleAt = t;
        hint = null;
        if (m.to() >= HOME && m.to() < PILE) PzSound.home(b.size[m.to()]);
        else PzSound.card();
        if (m.opened() && b.size[m.from()] > 0 && rank(b.top(m.from())) == 0) speak(tr("os.retrotech.cards.say.ace"));
        else if (m.to() >= PILE && m.count() > 0) {
            int c = b.cards[m.to()][b.size[m.to()] - m.count()];
            if (rank(c) == 11 && b.size[m.to()] == m.count() + 1) speak(tr("os.retrotech.cards.say.queen"));
            else if (rank(c) == 12) speak(tr("os.retrotech.cards.say.king"));
        }
        if (b.won()) win();
        else save();
    }

    private void win() {
        won = true;
        auto = false;
        wonAt = t + 0.5F;
        cardHidden = false;
        long ms = Math.max(1000, b.ms);
        boolean honest = b.hints == 0;
        if (mode == 2) PuzzleStore.dailyDone("cards", PuzzleStore.today(), ms);
        record = new PuzzleStore.Stats("cards", MODES[mode]).finish(true, ms, honest);
        PuzzleStore.put(key(mode), "");
        speak(tr("os.retrotech.cards.say.win"));
        PzSound.win();
    }

    void deal() {
        if (busy()) return;
        boolean turn = b.size[STOCK] == 0;
        Move m = b.deal();
        if (m == null) return;
        idleAt = t;
        hint = null;
        if (turn) PzSound.shuffle();
        else PzSound.card();
        save();
    }

    void undo() {
        if (busy() || b.undo() == null) return;
        idleAt = t;
        hint = null;
        PzSound.put();
        save();
    }

    void askHint() {
        if (busy()) return;
        hint = b.hint();
        hintAt = t;
        idleAt = t;
        if (hint == null) {
            speak(tr("os.retrotech.cards.say.stuck"));
            if (small) toast(tr("os.retrotech.cards.say.stuck"));
            PzSound.wrong();
            return;
        }
        b.hints++;
        PzSound.hint();
        speak(tr(hint[2] == 0 ? "os.retrotech.cards.say.deal" : hint[1] < PILE ? "os.retrotech.cards.say.home" : "os.retrotech.cards.say.move"));
    }

    /** Нажали на карту: сама ляжет, куда полезнее. */
    private void tap(int s, int n) {
        int to = b.target(s, n);
        if (to < 0) {
            int c = b.cards[s][b.size[s] - n];
            shakeAt[c] = t;
            PzSound.note();
            return;
        }
        after(b.move(s, to, n));
    }

    @Override
    protected void update() {
        if (b == null) {
            toMenu();
            return;
        }
        if (!won && t - dealAt > 0.9F) b.ms += (long) (dt * 1000);
        if (auto && t > autoAt) {
            int[] f = b.finish();
            if (f == null) {
                auto = false;
            } else {
                autoAt = t + 0.075F;
                Move m = b.move(f[0], f[1], f[2]);
                PzSound.home(b.size[m.to()]);
                if (b.won()) win();
            }
        }
        if (hint != null && t - hintAt > 2.2F) hint = null;
        if (!busy() && t - idleAt > 40 && spoke() > 20) speak(tr("os.retrotech.cards.say.idle"));
    }

    // ------------------------------------------------------------------ фон и меню
    static int felt() {
        return (int) Math.floorMod(PuzzleStore.num("cards.felt", 0), 4L);
    }

    static int back0() {
        return (int) Math.floorMod(PuzzleStore.num("cards.back", 0), 5L);
    }

    @Override
    protected void scene(GuiGraphics g) {
        blit(g, FELT[felt()], 0, 0, w, h, small ? 140 : 0, small ? 60 : 0, w, h, SCENE_W, SCENE_H);
        if (!small) for (int i = 0; i < w; i += WOOD.w()) pic(g, WOOD, i, 0);
        if (!small && menu) {
            int px = (w - 380) / 2 + 106;
            pic(g, COCOA, px, h - 54);
            pic(g, COOKIE, px - 24, h - 27);
            steam(g, px, h - 54);
        }
    }

    private void steam(GuiGraphics g, int px, int py) {
        for (int k = 0; k < 2; k++) for (int j = 0; j < 14; j++)
            box(g, px + 13 + k * 8 + Math.round(2 * (float) Math.sin(j / 2.6 + k + t * 2)), py + 2 + k * 3 - j, 2, 1, (int) (130 * (1 - j / 14F)) << 24 | 0xFFFFFF);
    }

    @Override
    protected int logo(GuiGraphics g, int lx, int ly, boolean draw) {
        Sprite s = russian() ? W_CARDS_RU : W_CARDS_EN;
        float k = small ? 0.5F : 1;
        if (draw) {
            stretch(g, s, lx, ly, s.w() * k, s.h() * k, WHITE);
            if (small) for (int i = 0; i < 4; i++) {                 // четыре масти под названием
                round(g, w / 2 - 34 + i * 17, 32, 16, 16, 2, 0xFF5A4668);
                round(g, w / 2 - 33 + i * 17, 33, 14, 14, 1, 0xFFFFFDF7);
                pic(g, SUIT[i], w / 2 - 30 + i * 17, 36 + (int) (1.5 * Math.sin(t * 3 + i)), SUIT_COLOR[i]);
            }
        }
        return Math.round(s.w() * k);
    }

    private static boolean russian() {
        return tr("os.retrotech.puzzle.lang").equals("ru");
    }

    @Override protected Sprite[] host() { return HOST_DEALER; }
    @Override protected int tips() { return 4; }

    @Override
    protected List<Row> rows() {
        ArrayList<Row> out = new ArrayList<>();
        for (int m = 0; m < 3; m++) {
            CardTable s = CardTable.load(PuzzleStore.get(key(m)));
            long best = new PuzzleStore.Stats("cards", MODES[m]).best(), day = PuzzleStore.daily("cards", PuzzleStore.today());
            boolean done = m == 2 && day > 0, on = !done && s != null && s.moves > 0;
            int k = m;
            out.add(new Row(tr("os.retrotech.cards.mode." + MODES[m]), tr("os.retrotech.cards.about." + MODES[m]), new Sprite[] {C_ONE, C_THREE, C_DAY}[m], new int[] {0xFFE0304E, 0xFF4E6CD8, 0xFFE8963A}[m],
                    done ? clock(day) : on ? clock(s.ms) : best > 0 && m != 2 ? clock(best) : "", on, done, () -> play(k, false)));
        }
        return out;
    }

    static String clock(long ms) {
        long s = ms / 1000;
        return s >= 6000 ? s / 3600 + ":" + two(s / 60 % 60) + ":" + two(s % 60) : s / 60 + ":" + two(s % 60);
    }

    private static String two(long v) {
        return v < 10 ? "0" + v : Long.toString(v);
    }

    /** Выбор рубашки и цвета стола. */
    @Override
    protected int extra(GuiGraphics g, int ex, int ey, int ew, boolean draw) {
        if (small) {
            if (draw) {
                for (int i = 0; i < 5; i++) swatch(g, i, ex + i * 19, ey - 2, 16, 15);
                for (int i = 0; i < 4; i++) color(g, i, ex + i * 19, ey + 15, 14);
            }
            return 34;
        }
        if (draw) {
            text(g, tr("os.retrotech.cards.back"), ex + 2, ey + 9, skin.ink2(), false, 70);
            for (int i = 0; i < 5; i++) swatch(g, i, ex + ew - 5 * 25 + i * 25, ey, 22, 28);
            text(g, tr("os.retrotech.cards.felt"), ex + 2, ey + 36, skin.ink2(), false, 70);
            for (int i = 0; i < 4; i++) color(g, i, ex + ew - 5 * 25 + i * 25, ey + 33, 16);
        }
        return 52;
    }

    private void swatch(GuiGraphics g, int i, int sx, int sy, int sw, int sh) {
        round(g, sx - 1, sy - 1, sw + 2, sh + 2, 3, i == back0() ? GOLD : 0x40FFFFFF);
        round(g, sx, sy, sw, sh, 2, 0xFFFFFDF7);
        Sprite s = BACK[i];
        stretch(g, new Sprite(s.u() + 5, s.v() + 5, sw - 4, sh - 4, s.tex(), s.size()), sx + 2, sy + 2, sw - 4, sh - 4, WHITE);
        hit(sx - 1, sy - 1, sw + 2, sh + 2, null, () -> {
            PuzzleStore.put("cards.back", i);
            PzSound.card();
        });
    }

    private void color(GuiGraphics g, int i, int sx, int sy, int s) {
        round(g, sx, sy, s, s, 3, i == felt() ? GOLD : 0xFF0E3A30);
        round(g, sx + 1, sy + 1, s - 2, s - 2, 2, FELT_COLOR[i]);
        hit(sx, sy, s, s, null, () -> {
            PuzzleStore.put("cards.felt", i);
            PzSound.click();
        });
    }

    // ------------------------------------------------------------------ стол
    private int pileX(int s) {
        return x0 + (s == STOCK ? 0 : s == WASTE ? 1 : s < PILE ? s + 1 : s - PILE) * dx;
    }

    /** Шаг открытых карт столбца: длинные столбцы сжимаются, чтобы влезть. */
    private float step(int s) {
        int open = b.size[s] - b.hidden[s], hid = b.hidden[s] * under(), room = h - y1 - ch - (small ? 2 : 5) - hid;
        return open < 2 ? 0 : Math.min(small ? 8 : 19, room / (float) (open - 1));
    }

    private int under() {
        return small ? 3 : h > 285 ? 7 : 5;
    }

    private float cardY(int s, int i) {
        return i <= b.hidden[s] ? y1 + i * under() : y1 + b.hidden[s] * under() + (i - b.hidden[s]) * step(s);
    }

    private int fan() {
        return small ? 5 : 11;
    }

    private void layout() {
        cw = small ? MINI[0].w() : CARD[0].w();
        ch = small ? MINI[0].h() : CARD[0].h();
        int side = small ? 0 : 104, room = w - side - (small ? 0 : 10);
        dx = small ? 17 : Math.min(cw + 9, (room - 6) / 7);
        x0 = small ? 3 : (room - dx * 7 + dx - cw) / 2 + 3;
        y0 = small ? 31 : 30;
        y1 = y0 + ch + (small ? 4 : 7);
        if (w != lastW || h != lastH) fresh = true;
        lastW = w;
        lastH = h;
    }

    @Override
    protected void drawGame(GuiGraphics g) {
        if (b == null) return;
        layout();
        if (!small) props(g);
        slots(g);
        cards(g);
        if (small) pocket(g);
        else panel(g);
        if (won && t > wonAt) {
            float s = t - wonAt;
            if (s < 5.2F && !cardHidden) cascade(g, s);
            if (s > 0.2F) {
                long best = new PuzzleStore.Stats("cards", MODES[mode]).best();
                int days = PuzzleStore.dailyStreak("cards");
                card(g, s - 4.2F, tr("os.retrotech.cards.won"), new String[] {tr("os.retrotech.cards.time", clock(b.ms)) + (record ? " — " + tr("os.retrotech.puzzle.record") : ""),
                        mode == 2 && days > 1 ? tr("os.retrotech.puzzle.days", days) : best > 0 && !record ? tr("os.retrotech.cards.best", clock(best)) : ""}, KITTEN[0], tr("os.retrotech.cards.new"), () -> play(mode == 2 ? 0 : mode, true), tr("os.retrotech.puzzle.levels"), this::toMenu);
            }
        }
    }

    private void props(GuiGraphics g) {
        int low = 0;
        for (int s = PILE + 3; s < PILE + 7; s++) low = Math.max(low, Math.round(cardY(s, Math.max(0, b.size[s] - 1))) + ch);
        int sx = pileX(PILE + 4) - 14, sy = h - 62;
        float a = Math.max(0, Math.min(1, (sy + 6 - low) / 8F));
        if (a > 0) {
            pic(g, SLEEPER, sx, sy, alpha(WHITE, a));
            for (int i = 0; i < 2; i++) {
                float z = Pz.frac(t * 0.35F + i * 0.5F);
                pic(g, PuzzleAtlas.G_ZED, sx + 24 + z * 8, sy + 8 - z * 16, alpha(0xFFFFFFFF, a * (1 - z)));
            }
        }
        low = 0;
        for (int s = PILE; s < PILE + 2; s++) low = Math.max(low, Math.round(cardY(s, Math.max(0, b.size[s] - 1))) + ch);
        a = Math.max(0, Math.min(1, (h - 52 - low) / 8F));
        if (a > 0) {
            pic(g, COCOA, x0 + 4, h - 48, alpha(WHITE, a));
            pic(g, COOKIE, x0 + 52, h - 24, alpha(WHITE, a));
            if (a == 1) steam(g, x0 + 4, h - 48);
        }
    }

    private void slots(GuiGraphics g) {
        for (int s = 0; s < STACKS; s++) {
            if (s == WASTE) continue;
            int sx = pileX(s), sy = s < PILE ? y0 : y1, r = small ? 2 : 4;
            round(g, sx, sy, cw, ch, r, 0x5CFFFFFF);
            round(g, sx + 1, sy + 1, cw - 2, ch - 2, Math.max(1, r - 1), Pz.WHITE & 0xFFFFFF | 0xFF000000 & 0);
            round(g, sx + 1, sy + 1, cw - 2, ch - 2, Math.max(1, r - 1), com.retrotech.client.os.Theme.mix(FELT_COLOR[felt()], 0xFF0A201A, 0.35F));
            if (s >= HOME && s < PILE) {
                Sprite m = small ? SUIT[s - HOME] : SUIT_BIG[s - HOME];
                if (small) pic(g, m, sx + (cw - m.w()) / 2, sy + (ch - m.h()) / 2, 0x50FFFFFF);
                else pic(g, m, sx + (cw - m.w()) / 2, sy + (ch - m.h()) / 2, 0x48FFFFFF);
            }
            if (s == STOCK) mid(g, C_AGAIN, sx + cw / 2F, sy + ch / 2F, small ? 1 : 2, 0x90FFFFFF);
        }
    }

    private void face(GuiGraphics g, int c, float cx, float cy, boolean full, int tint) {
        int s = suit(c), r = rank(c), l = russian() ? 0 : 1, ink = SUIT_COLOR[s] & (tint | 0xFFFFFF);
        if (small) {
            pic(g, MINI[c], cx, cy, tint);
            pic(g, RANK_S[l][r], cx + 2, cy + 2, ink);
            pic(g, SUIT_S[s], cx + 9, cy + 2, ink);
            return;
        }
        pic(g, CARD[c], cx, cy, tint);
        Sprite k = RANK[l][r];
        pic(g, k, cx + 3, cy + 3, ink);
        pic(g, SUIT[s], cx + 5 + k.w(), cy + 3, ink);
        if (!full) return;
        k = RANK_DOWN[l][r];
        pic(g, k, cx + cw - 3 - k.w(), cy + ch - 10, ink);
        pic(g, SUIT_DOWN[s], cx + cw - 12 - k.w(), cy + ch - 10, ink);
    }

    private void cards(GuiGraphics g) {
        float since = t - dealAt;
        int n = 0, flying = 0;
        boolean snap = fresh && since > 1;
        int[] fly = new int[52], full = new int[52];
        int k = 0;
        for (int s = 0; s < STACKS; s++) for (int i = 0; i < b.size[s]; i++) {
            int c = b.cards[s][i];
            boolean up = s != STOCK && (s < PILE || i >= b.hidden[s]), held = dragging && s == grabFrom && i >= b.size[s] - grabCount;
            float tx = pileX(s), ty = s < PILE ? y0 : cardY(s, i);
            if (s == STOCK) ty -= Math.min(2, i / 8);
            if (s == WASTE) tx += Math.max(0, i - Math.max(0, b.size[s] - 3)) * fan();
            if (held) {
                tx = mx - grabX;
                ty = my - grabY + (i - b.size[s] + grabCount) * (small ? 8 : 19);
            }
            if (fresh && since <= 1) {                               // раздача: все карты вылетают из колоды
                x[c] = pileX(STOCK);
                y[c] = y0;
                faceUp[c] = false;
            } else if (snap) {
                x[c] = tx;
                y[c] = ty;
                faceUp[c] = up;
            }
            float delay = s >= PILE && since < 1 ? 0.025F * dealOrder(s - PILE, i) : 0;
            boolean waits = since < delay;
            if (!waits) {
                float r = held ? 1 : 1 - (float) Math.exp(-dt * (small ? 22 : 17));
                x[c] += (tx - x[c]) * r;
                y[c] += (ty - y[c]) * r;
                if (Math.abs(tx - x[c]) + Math.abs(ty - y[c]) < 0.6F) {
                    x[c] = tx;
                    y[c] = ty;
                }
            }
            boolean show = up && !waits && (since > 1 || since > delay + 0.2F);
            if (show != faceUp[c]) {
                faceUp[c] = show;
                flipAt[c] = t;
            }
            boolean moving = held || x[c] != tx || y[c] != ty || waits && since < 1 && s >= PILE;
            full[c] = i == b.size[s] - 1 || s < PILE ? 1 : 0;
            if (moving) fly[flying++] = c;
            else {
                boolean covered = s == STOCK && i < b.size[s] - 1 && b.size[s] - i > 1 && ty == y0 - Math.min(2, (i + 1) / 8) || s == WASTE && i < b.size[s] - 4 || s >= HOME && s < PILE && i < b.size[s] - 2;
                if (!covered) order[n++] = c;
            }
            k++;
        }
        fresh = false;
        for (int i = 0; i < n; i++) one(g, order[i], full[order[i]] == 1, false);
        light(g);
        for (int i = 0; i < flying; i++) one(g, fly[i], full[fly[i]] == 1 || !dragging, true);
    }

    private static int dealOrder(int pile, int row) {
        int k = 0;
        for (int r = 0; r < row; r++) k += 7 - r;
        return k + pile - row;
    }

    private void one(GuiGraphics g, int c, boolean full, boolean high) {
        float f = (t - flipAt[c]) / 0.16F, cx = x[c], cy = y[c];
        if (t - shakeAt[c] < 0.3F) cx += (float) Math.sin((t - shakeAt[c]) * 60) * 2.5F * (1 - (t - shakeAt[c]) / 0.3F);
        cx = Math.round(cx);
        cy = Math.round(cy);
        int off = high ? small ? 2 : 4 : 1;
        box(g, cx + off, cy + 2, cw, ch + off - 2, high ? 0x30061E18 : 0x24061E18);
        if (f < 1) {                                                 // переворачивается
            float q = Math.abs(1 - 2 * f);
            boolean face = f > 0.5F == faceUp[c];
            Sprite s = face ? small ? MINI[c] : CARD[c] : small ? MINI_BACK[back0()] : BACK[back0()];
            stretch(g, s, cx + cw * (1 - q) / 2, cy, Math.max(1, cw * q), ch, WHITE);
        } else if (faceUp[c]) face(g, c, cx, cy, full, WHITE);
        else pic(g, small ? MINI_BACK[back0()] : BACK[back0()], cx, cy);
    }

    /** Подсветка: куда ляжет то, что тащат, и подсказка. */
    private void light(GuiGraphics g) {
        if (dragging && grabFrom >= 0) {
            int s = drop();
            if (s >= 0) glow(g, pileX(s), s < PILE ? y0 : Math.round(cardY(s, Math.max(0, b.size[s] - 1))), ch, 0xFFFFE27A);
        }
        if (hint == null) return;
        float a = 0.5F + 0.5F * (float) Math.sin((t - hintAt) * 8);
        int from = hint[0], n = hint[2];
        int sy = from < PILE ? y0 : Math.round(cardY(from, Math.max(0, b.size[from] - Math.max(1, n))));
        int sx = pileX(from) + (from == WASTE ? Math.min(2, Math.max(0, b.size[WASTE] - 1)) * fan() : 0), sh = from < PILE ? ch : Math.round(cardY(from, Math.max(0, b.size[from] - 1))) + ch - sy;
        glow(g, sx, sy, sh, alpha(0xFFFFE27A, 0.4F + 0.6F * a));
        if (n == 0) return;
        int to = hint[1];
        glow(g, pileX(to), to < PILE ? y0 : Math.round(cardY(to, Math.max(0, b.size[to] - 1))), ch, alpha(0xFF8CF2A4, 1 - 0.6F * a));
    }

    private void glow(GuiGraphics g, int gx, int gy, int gh, int c) {
        int e = small ? 1 : 2;
        Pz.frame(g, gx - e, gy - e, cw + 2 * e, gh + 2 * e, e, c);
        if (!small) Pz.frame(g, gx - 3, gy - 3, cw + 6, gh + 6, 1, alpha(c, 0.4F));
    }

    /** Победа как в старые времена: карты прыгают по столу и оставляют след. */
    private void cascade(GuiGraphics g, float s) {
        int trail = small ? 7 : 11;
        for (int i = 0; i < 52; i++) {
            int r = 12 - i / 4, c = i % 4 * 13 + r;
            float born = i * 0.075F, age = s - born;
            if (age < 0) continue;
            float side = (i * 7 % 5 < 2 ? -1 : 1) * (small ? 28 : 70) * (0.6F + Pz.frac(i * 0.618F)), up = (small ? 20 : 60) * Pz.frac(i * 0.37F);
            for (int k = trail; k >= 0; k--) {
                float a = age - k * 0.035F;
                if (a < 0) continue;
                float px = pileX(HOME + i % 4) + side * a, floor = h - ch, py = bounce(a, y0, up, floor);
                if (px < -cw || px > w) continue;
                face(g, c, Math.round(px), Math.round(py), k == 0, WHITE);
            }
        }
    }

    private float bounce(float a, float top, float up, float floor) {
        float grav = small ? 260 : 620, y = top, v = -up;
        for (int i = 0; i < 12; i++) {
            float land = (-v + (float) Math.sqrt(Math.max(0, v * v + 2 * grav * (floor - y)))) / grav;   // y + v·t + g·t²/2 = floor
            if (a <= land) return y + v * a + grav * a * a / 2;
            a -= land;
            v = -(v + grav * land) * 0.78F;
            y = floor;
            if (v > -12) return floor;
        }
        return floor;
    }

    // ------------------------------------------------------------------ панели
    private void panel(GuiGraphics g) {
        int rx = w - 110, rw = 104;
        home(g, 44, 3, 0xFFFFE9B8);
        Sprite s = russian() ? W_CARDS_RU : W_CARDS_EN;
        stretch(g, s, 66, 5, s.w() / 2F, s.h() / 2F, WHITE);
        int x = 72 + s.w() / 2;
        x = stat(g, x, tr("os.retrotech.cards.points"), Integer.toString(b.score));
        x = stat(g, x, tr("os.retrotech.cards.clock"), clock(b.ms));
        if (x < w - 80) stat(g, x, tr("os.retrotech.cards.turns"), Integer.toString(b.moves));
        sound(g, w - 22, 3, 17, 0xFFFFE9B8);
        int by = h - 66;
        boolean can = b.open() && !busy();
        button(g, rx, by, rw, 19, tr("os.retrotech.cards.undo"), C_UNDO, 0xFF4E6CD8, b.canUndo() && !busy(), this::undo);
        if (can) button(g, rx, by + 21, rw, 19, tr("os.retrotech.cards.finish"), C_AUTO, (int) (t * 3) % 2 == 0 ? 0xFF3EBE84 : 0xFF58D49C, true, this::finish);
        else button(g, rx, by + 21, rw, 19, tr("os.retrotech.puzzle.hint"), C_BULB, 0xFFE8963A, !busy(), this::askHint);
        button(g, rx, by + 42, rw, 19, tr("os.retrotech.cards.new"), C_DEAL, 0xFFD84E72, t - dealAt > 0.9F, () -> play(mode == 2 ? 0 : mode, true));
        int sy = by - 62;
        super.panel(g, rx, sy, rw, 58);
        for (int i = 0; i < 5; i++) swatch(g, i, rx + 7 + i * 19, sy + 7, 14, 24);
        for (int i = 0; i < 4; i++) color(g, i, rx + 13 + i * 21, sy + 37, 15);
        int cy = sy - 76, mood = won ? 2 : hint == null && t - idleAt < 1 && spoke() < 1 ? 1 : t - idleAt > 60 ? 4 : 0;
        if (cy > 20) {
            host(g, mood, rx + rw / 2 - 23, cy);
            if (spoke() < 4.5F) bubble(g, said(), rx - 2, cy + 12 < 62 ? 62 : cy + 12, rw + 4, rx + rw / 2, t - spoke());
        }
    }

    private int stat(GuiGraphics g, int sx, String name, String v) {
        sx += text(g, name, sx, 8, 0xFFF0C49A, false, 60) + 4;
        return sx + text(g, v, sx, 8, WHITE, true, 60) + 12;
    }

    void finish() {
        if (b == null || busy() || !b.open()) return;
        auto = true;
        autoAt = t;
        hint = null;
        speak(tr("os.retrotech.cards.say.finish"));
    }

    private void pocket(GuiGraphics g) {
        bar(g, 14);
        String time = clock(b.ms);
        int tw = text(g, time, 18, TOP + 3, skin.ink(), time.length() < 6, 48);
        if (tw < 32) text(g, Integer.toString(b.score), 54, TOP + 3, skin.ink2(), false, 20);
        icon(g, C_UNDO, w - 50, TOP, 15, b.canUndo() ? skin.ink() : 0xFF4E8A74, null, this::undo);
        if (b.open() && !busy()) icon(g, C_AUTO, w - 33, TOP, 15, (int) (t * 3) % 2 == 0 ? GOLD : WHITE, null, this::finish);
        else icon(g, C_BULB, w - 33, TOP, 15, hint != null ? GOLD : skin.ink(), null, this::askHint);
        icon(g, C_DEAL, w - 16, TOP, 15, skin.ink(), null, () -> play(mode == 2 ? 0 : mode, true));
    }

    // ------------------------------------------------------------------ ввод
    /** Стопка и сколько карт под пальцем: {стопка, карт} или null. */
    private int[] at(int px, int py) {
        for (int s = STACKS - 1; s >= PILE; s--) {
            int sx = pileX(s);
            if (px < sx || px >= sx + cw || py < y1) continue;
            for (int i = b.size[s] - 1; i >= 0; i--) {
                float cy = cardY(s, i);
                if (py >= cy && py < cy + ch) return i < b.hidden[s] ? null : new int[] {s, b.size[s] - i};
            }
            return null;
        }
        if (py < y0 || py >= y0 + ch) return null;
        for (int s = HOME; s < PILE; s++) if (px >= pileX(s) && px < pileX(s) + cw) return b.size[s] > 0 ? new int[] {s, 1} : null;
        if (px >= pileX(STOCK) && px < pileX(STOCK) + cw) return new int[] {STOCK, 0};
        int n = Math.min(2, Math.max(0, b.size[WASTE] - 1)), wx = pileX(WASTE) + n * fan();
        return b.size[WASTE] > 0 && px >= wx && px < wx + cw ? new int[] {WASTE, 1} : null;
    }

    @Override
    protected void touch(int px, int py) {
        grabFrom = -1;
        dragging = false;
        if (won) wonAt = Math.min(wonAt, t - 4.3F);
        if (busy()) return;
        int[] a = at(px, py);
        idleAt = t;
        if (a == null) return;
        if (a[0] == STOCK) {
            deal();
            return;
        }
        if (!b.liftable(a[0], a[1])) return;
        grabFrom = a[0];
        grabCount = a[1];
        int c = b.cards[grabFrom][b.size[grabFrom] - grabCount];
        grabX = px - x[c];
        grabY = py - y[c];
    }

    @Override
    protected void slide(int px, int py) {
        if (grabFrom < 0 || busy()) return;
        if (!dragging && Math.abs(px - downX) + Math.abs(py - downY) > (small ? 4 : 3)) {
            dragging = true;
            hint = null;
        }
    }

    /** Куда упадёт то, что тащат: стопка с наибольшим перекрытием, куда можно; −1 — никуда. */
    private int drop() {
        if (grabFrom < 0 || b.size[grabFrom] < grabCount) return -1;
        float px = mx - grabX, py = my - grabY, best = cw * 0.25F;
        int out = -1;
        for (int s = HOME; s < STACKS; s++) {
            if (!b.can(grabFrom, s, grabCount)) continue;
            float over = cw - Math.abs(px - pileX(s)), ty = s < PILE ? y0 : cardY(s, Math.max(0, b.size[s] - 1));
            if (py > ty + ch * 1.3F || py + ch < (s < PILE ? y0 : y1) || over <= best) continue;
            best = over;
            out = s;
        }
        return out;
    }

    @Override
    protected void lift(int px, int py, boolean moved) {
        int from = grabFrom, n = grabCount;
        boolean drag = dragging;
        int to = drag && !busy() ? drop() : -1;
        grabFrom = -1;
        dragging = false;
        if (from < 0 || busy()) return;
        if (!drag) {
            tap(from, n);
            return;
        }
        if (to >= 0) after(b.move(from, to, n));
        else PzSound.note();
    }

    @Override
    protected boolean rightClick(int px, int py) {
        if (busy()) return true;
        int[] a = at(px, py);                                       // правой кнопкой — сразу домой
        if (a == null || a[0] == STOCK || a[1] != 1 || a[0] >= HOME && a[0] < PILE) return true;
        int c = b.top(a[0]);
        if (b.can(a[0], HOME + suit(c), 1)) after(b.move(a[0], HOME + suit(c), 1));
        return true;
    }

    @Override
    protected boolean pressKey(int key, int mods) {
        if (b == null) return false;
        switch (key) {
            case GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_BACKSPACE -> undo();
            case GLFW.GLFW_KEY_H -> askHint();
            case GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_D -> deal();
            case GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_ENTER -> finish();
            default -> {
                return false;
            }
        }
        return true;
    }
}
