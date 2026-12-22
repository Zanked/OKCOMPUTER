package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.CasualAtlas.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.gen.PuzzleAtlas;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** «2048» с котами: одинаковые коты обнимаются и превращаются в следующего, от котёнка до звёздного. */
final class Tiles extends Play {
    private static Tiles it;
    static final String[] MODES = {"classic", "big", "daily"};
    /** Цель поля дня — плитка 512. */
    static final int DAILY = 9;
    private static final float SLIDE = 0.1F, POP = 0.16F;

    TileBoard b;
    int mode;
    private float moveAt = -9, overAt = -9, winAt = -9, idleAt;
    private int queued = -1, seen, advice = -1;
    private boolean won, lost, record;
    private int bx, by, cell, gap, board, set;

    private Tiles() {
        super("tiles", new Skin(0xFF1A1240, 0xF0281A5C, 0xFF8E70E0, 0xFFF2EDFF, 0xFFB8A8F0, 0xFF6A5CD8));
    }

    static Tiles get() {
        if (it == null) it = new Tiles();
        return it;
    }

    static void saveOpen() {
        if (it != null && !it.menu) it.save();
    }

    // ------------------------------------------------------------------ партия
    private String key(int m) {
        return "tiles." + MODES[m] + (m == 2 ? "." + PuzzleStore.today() : ".save");
    }

    private static int side(int m) {
        return m == 1 ? 5 : 4;
    }

    void play(int m, boolean fresh) {
        begin();
        mode = m;
        b = fresh ? null : TileBoard.load(PuzzleStore.get(key(m)), side(m));
        if (b == null) b = new TileBoard(side(m), m == 2 ? 7000 + PuzzleStore.today() : System.nanoTime() ^ 0x3C5A);
        won = lost = record = false;
        moveAt = overAt = winAt = -9;
        queued = advice = -1;
        idleAt = t = MineTable.now();
        b.slides = new TileBoard.Slide[0];
        seen = (int) PuzzleStore.num("tiles.cats", 2);
        if (m == 2 && b.top() >= DAILY) won = true;
        else if (b.stuck()) lost = true;
        if (won || lost) overAt = t;
        speak(tr("os.retrotech.tiles.say.start"));
    }

    @Override
    protected void save() {
        if (b == null) return;
        PuzzleStore.put(key(mode), lost && mode != 2 ? "" : b.save());
        note();
    }

    /** Рекорды и открытые коты. */
    private void note() {
        if (b.score > PuzzleStore.num("tiles." + MODES[mode] + ".best", 0) && mode != 2) PuzzleStore.put("tiles." + MODES[mode] + ".best", b.score);
        if (b.top() > PuzzleStore.num("tiles.cats", 2)) PuzzleStore.put("tiles.cats", b.top());
    }

    @Override
    protected void forget() {
        b = null;
    }

    void shift(int dir) {
        if (b == null || menu || won && mode == 2 || lost || winAt > 0 && !cardHidden) return;
        if (t - moveAt < SLIDE) {                                   // быстрые пальцы: следующий сдвиг подождёт
            queued = dir;
            return;
        }
        long best = PuzzleStore.num("tiles." + MODES[mode] + ".best", 0);
        if (!b.move(dir)) {
            if (!b.stuck()) PzSound.note();
            return;
        }
        moveAt = MineTable.now();
        idleAt = moveAt;
        advice = -1;
        int top = 0;
        for (TileBoard.Slide s : b.slides) if (s.merged()) top = Math.max(top, s.value() + 1);
        PzSound.slide();
        if (top > 0) PzSound.merge(top);
        if (b.score > best && best > 0) record = true;
        if (top > seen) {
            seen = top;
            if (top >= 4) speak(tr("os.retrotech.tiles.new", tr("os.retrotech.tiles.cat." + Math.min(12, top))));
            PzSound.line();
            note();
        } else if (top >= 7) speak(tr("os.retrotech.tiles.say.merge" + (b.moves % 3)));
        if (mode == 2 && b.top() >= DAILY) {
            won = true;
            overAt = moveAt + 0.5F;
            PuzzleStore.dailyDone("tiles", PuzzleStore.today(), b.moves);
            cardHidden = false;
            PzSound.win();
        } else if (mode != 2 && !b.passed && b.top() >= TileBoard.TOP) {
            b.passed = true;
            winAt = moveAt + 0.5F;
            cardHidden = false;
            PzSound.win();
        }
        if (b.stuck()) {
            lost = true;
            overAt = moveAt + 0.6F;
            cardHidden = false;
            PzSound.wrong();
            PuzzleStore.put("tiles." + MODES[mode] + ".played", PuzzleStore.num("tiles." + MODES[mode] + ".played", 0) + 1);
        }
        PuzzleStore.put(key(mode), lost && mode != 2 ? "" : b.save());
        note();
    }

    void undo() {
        if (b == null || won || !b.undo()) return;
        lost = false;
        overAt = moveAt = -9;
        queued = -1;
        idleAt = t;
        PzSound.put();
        PuzzleStore.put(key(mode), b.save());
    }

    @Override
    protected void update() {
        if (b == null) {
            toMenu();
            return;
        }
        if (queued >= 0 && t - moveAt >= SLIDE) {
            int d = queued;
            queued = -1;
            shift(d);
        }
        if (advice < 0 && t - idleAt > 14 && !won && !lost && !b.stuck()) {
            advice = b.advise();
            if (advice >= 0) speak(tr("os.retrotech.tiles.try" + advice));
        }
    }

    // ------------------------------------------------------------------ рисование
    @Override
    protected void scene(GuiGraphics g) {
        int u = small ? 96 : Math.max(0, (SCENE_W - w) / 2), v = Math.max(0, SCENE_H - h);
        blit(g, SPACE, 0, 0, w, h, u, v, w, h, SCENE_W, SCENE_H);
        for (int i = 0; i < (small ? 6 : 16); i++) {                // мерцают звёзды
            float a = 0.5F + 0.5F * (float) Math.sin(t * (1.4 + i % 3) + i * 1.9);
            int x = Math.round(Pz.frac(i * 0.618034F) * w), y = Math.round(Pz.frac(i * 0.271F) * h * 0.4F);
            if (i % 4 == 0) pic(g, C_SPARK, x, y, (int) (a * 150) << 24 | 0xFFF3C4);
            else box(g, x, y, 1, 1, (int) (a * 255) << 24 | 0xFFFFFF);
        }
        float s = t % 9;
        if (s < 0.7F) for (int k = 0; k < 14; k++) box(g, w * 0.62F + s * 220 - k * 3, h * 0.05F + s * 80 - k, 2, 1, Math.max(0, 220 - k * 16) << 24 | 0xFFFFFF);
    }

    @Override
    protected int logo(GuiGraphics g, int x, int y, boolean draw) {
        if (draw) for (int i = 0; i < 4; i++) {
            float q = Pz.frac((t * 0.9F - i * 0.09F) / 3.6F) * 3.6F / 0.5F, hop = Math.max(0, (float) Math.sin(Math.min(1, q) * Math.PI));
            pic(g, DIGIT[i], x + i * 23, y - Math.round(hop * 4) + (i % 2) * 2);
        }
        return 4 * 23 - 3;
    }

    @Override protected Sprite[] host() { return HOST_SPACE; }
    @Override protected int tips() { return 4; }

    @Override
    protected List<Row> rows() {
        java.util.ArrayList<Row> out = new java.util.ArrayList<>();
        for (int m = 0; m < 3; m++) {
            TileBoard s = TileBoard.load(PuzzleStore.get(key(m)), side(m));
            long best = PuzzleStore.num("tiles." + MODES[m] + ".best", 0), day = PuzzleStore.daily("tiles", PuzzleStore.today());
            boolean done = m == 2 && day > 0;
            int k = m;
            String right = done ? tr("os.retrotech.tiles.moves", day) : s != null && s.moves > 0 ? group(s.score) : best > 0 ? tr("os.retrotech.tiles.best", group(best)) : "";
            out.add(new Row(tr("os.retrotech.tiles.mode." + MODES[m]), tr("os.retrotech.tiles.about." + MODES[m]), new Sprite[] {C_GRID, C_BIG, C_DAY}[m], new int[] {0xFFF2568C, 0xFF2FA8E8, 0xFFFF9A3C}[m],
                    right, !done && s != null && s.moves > 0, done, () -> play(k, false)));
        }
        return out;
    }

    static String group(long v) {
        String s = Long.toString(v);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) b.append(' ');
            b.append(s.charAt(i));
        }
        return b.toString();
    }

    private Sprite cat(int v) {
        return CATS[set][Math.min(CATS[set].length, v) - 1];
    }

    private int px(int c) {
        return bx + gap + c % b.n * (cell + gap);
    }

    private int py(int c) {
        return by + gap + c / b.n * (cell + gap);
    }

    @Override
    protected void drawGame(GuiGraphics g) {
        if (b == null) return;
        gap = small ? 2 : b.n == 5 ? 4 : 5;
        int free = small ? 118 : h - 32;
        set = 0;
        while (set < TILE_SIZE.length - 1 && TILE_SIZE[set] * b.n + gap * (b.n + 1) + (small ? 0 : 3) > free) set++;
        cell = TILE_SIZE[set];
        board = cell * b.n + gap * (b.n + 1);
        bx = (w - board) / 2;
        by = small ? h - board - 8 : h - board - 11;
        frame(g);
        tiles(g);
        if (small) header(g);
        else sides(g);
        if (winAt > 0 && t > winAt) {
            confetti(g, w, h, t - winAt);
            card(g, t - winAt, tr("os.retrotech.tiles.win"), new String[] {tr("os.retrotech.tiles.win_more")}, small ? CATS[4][10] : CATS[2][10], tr("os.retrotech.tiles.go_on"), () -> cardHidden = true, tr("os.retrotech.tiles.new_game"), () -> play(mode, true));
            if (cardHidden) winAt = -9;
        }
        if (overAt > 0 && t > overAt) {
            float s = t - overAt;
            if (won) {
                confetti(g, w, h, s);
                int days = PuzzleStore.dailyStreak("tiles");
                card(g, s, tr("os.retrotech.tiles.daily_done"), new String[] {tr("os.retrotech.tiles.moves", b.moves), days > 1 ? tr("os.retrotech.puzzle.days", days) : ""}, small ? CATS[4][8] : CATS[2][8], tr("os.retrotech.tiles.once_more"), () -> play(mode, true), tr("os.retrotech.puzzle.levels"), this::toMenu);
            } else {
                boolean can = b.canUndo();
                card(g, s, tr("os.retrotech.tiles.over"), new String[] {tr("os.retrotech.tiles.score", group(b.score)), record && mode != 2 ? tr("os.retrotech.puzzle.record") : ""}, cat(b.top()).w() > 45 || small ? CATS[small ? 4 : 2][Math.min(13, b.top()) - 1] : cat(b.top()),
                        tr(can ? "os.retrotech.tiles.undo" : "os.retrotech.tiles.once_more"), can ? this::undo : () -> play(mode, true), tr(can ? "os.retrotech.tiles.once_more" : "os.retrotech.puzzle.levels"), can ? () -> play(mode, true) : this::toMenu);
            }
        }
    }

    /** Доска с ушками. */
    private void frame(GuiGraphics g) {
        int e = small ? 2 : 6;
        if (!small) for (int pass = 0; pass < 2; pass++) for (int s = 0; s < 2; s++) for (int i = 0; i < 20; i++) {
            float k = i / 20F;
            int half = Math.round(3 + 17 * k), cx = Math.round((s == 0 ? bx + 24 : bx + board - 25) + (s == 0 ? -1 : 1) * 9 * (1 - k)), y = by - e - 18 + i;
            if (pass == 0) {
                box(g, cx - half - 1, y, half * 2 + 2, 1, 0xFF1A1240);
                continue;
            }
            box(g, cx - half, y + 1, half * 2, 1, 0xFF6A4CC0);
            if (i > 7) box(g, cx - half * 0.55F, y + 1, half * 1.1F, 1, 0xFFFF9DC0);
        }
        round(g, bx - e, by - e + 3, board + 2 * e, board + 2 * e, 5, 0xFF1A1240);
        round(g, bx - e, by - e, board + 2 * e, board + 2 * e, 5, 0xFF6A4CC0);
        if (!small) box(g, bx - e + 5, by - e + 1, board + 2 * e - 10, 2, 0xFF8E70E0);
        round(g, bx - 1, by - 1, board + 2, board + 2, small ? 3 : 5, 0xFF33226C);
        for (int c = 0; c < b.n * b.n; c++) {
            int x = px(c), y = py(c);
            round(g, x, y, cell, cell, small ? 3 : 5, 0xFF453088);
            box(g, x + 4, y, cell - 8, small ? 1 : 2, 0xFF2C1C60);
            if (cell >= 40) mid(g, C_PAW, x + cell / 2F, y + cell / 2F, 2, 0xFF513A9A);
        }
    }

    private void tiles(GuiGraphics g) {
        float p = (t - moveAt) / SLIDE;
        if (p < 1 && b.slides.length > 0) {
            float k = Pz.ease(p);
            for (int pass = 0; pass < 2; pass++) for (TileBoard.Slide s : b.slides) {
                if ((pass == 0) != s.merged()) continue;
                pic(g, cat(s.value()), px(s.from()) + (px(s.to()) - px(s.from())) * k, py(s.from()) + (py(s.to()) - py(s.from())) * k);
            }
            return;
        }
        float q = (t - moveAt - SLIDE) / POP;
        boolean grown = false;
        for (int pass = 0; pass < 2; pass++) for (int c = 0; c < b.n * b.n; c++) {
            int v = b.cells[c];
            if (v == 0) continue;
            boolean pop = q < 1 && merged(c);
            if (pop != (pass == 1)) continue;
            Sprite s = cat(v);
            float x = px(c) + cell / 2F, y = py(c) + s.h() / 2F, k = 1;
            if (pop) {
                k = 1 + 0.16F * (float) Math.sin(Math.PI * Math.max(0, q));
                grown = true;
            } else if (c == b.born && q < 1) k = Math.max(0.05F, com.retrotech.client.os.Anim.easeOutBack(q));
            if (k == 1) pic(g, s, px(c), py(c));
            else mid(g, s, x, y, k, WHITE);
        }
        float f = (t - moveAt - SLIDE) / 0.45F;
        if (f < 1 && f >= 0) for (TileBoard.Slide s : b.slides) {     // искры вокруг слившихся
            if (!s.merged()) continue;
            int n = Math.min(12, 3 + s.value()), col = CAT_COLOR[Math.min(12, s.value())];
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n + s.to();
                float r = cell * (0.45F + 0.45F * Pz.ease(f)), sz = s.value() > 5 && !small ? 3 : 2;
                box(g, px(s.to()) + cell / 2F + (float) Math.cos(a) * r, py(s.to()) + cell / 2F + (float) Math.sin(a) * r, sz * (1 - f * 0.5F), sz * (1 - f * 0.5F), alpha(i % 2 == 0 ? WHITE : col, 1.4F * (1 - f)));
            }
        }
        if (advice >= 0) {                                          // котик подсказывает, куда сдвинуть
            float a = 0.55F + 0.45F * (float) Math.sin(t * 5), d = 3 * (float) Math.sin(t * 5);
            int cx = bx + board / 2, cy = by + board / 2, r = board / 2 - (small ? 4 : 1);
            for (int i = 0; i < 5; i++) for (int s = 0; s < (small ? 1 : 2); s++) {
                float len = 1 + i * 2, o = r + d - i - s * 7;
                int c = alpha(GOLD, a);
                if (advice < 2) box(g, advice == 0 ? cx - o : cx + o - 1, cy - len, 1, len * 2, c);
                else box(g, cx - len, advice == 2 ? cy - o : cy + o - 1, len * 2, 1, c);
            }
        }
    }

    private boolean merged(int c) {
        for (TileBoard.Slide s : b.slides) if (s.merged() && s.to() == c) return true;
        return false;
    }

    private void sides(GuiGraphics g) {
        int side = Math.min(92, bx - 12), lx = Math.max(6, (bx - 6 - side) / 2), rx = w - lx - side;
        home(g, 44, 3, skin.ink());
        sound(g, w - 22, 3, 17, skin.ink());
        logo(g, lx + (side - 89) / 2, 24, true);
        panel(g, lx, 55, side, 28);
        text(g, tr("os.retrotech.tiles.points"), lx + 6, 60, skin.ink2(), false, side - 12);
        numberRight(g, PuzzleAtlas.NUM_M, b.score, lx + side - 6, 70, WHITE);
        float up = (t - moveAt) / 0.9F;
        if (up < 1 && b.gained > 0) textRight(g, "+" + b.gained, lx + side - 6, 59 - Math.round(3 * up), alpha(0xFF8CF2A4, 2 * (1 - up)), false, 60);
        panel(g, lx, 86, side, 28);
        long best = PuzzleStore.num("tiles." + MODES[mode] + ".best", 0);
        text(g, mode == 2 ? tr("os.retrotech.tiles.goal") : tr("os.retrotech.tiles.top"), lx + 6, 91, skin.ink2(), false, side - 12);
        if (mode == 2) {
            pic(g, MUG[DAILY - 1], lx + side - 18, 90);
            numberRight(g, PuzzleAtlas.NUM_M, 1 << DAILY, lx + side - 6, 102, GOLD);
        } else numberRight(g, PuzzleAtlas.NUM_M, Math.max(best, b.score), lx + side - 6, 101, record ? 0xFF8CF2A4 : GOLD);
        button(g, lx, 118, side, 19, tr("os.retrotech.tiles.undo_n", b.undos), C_UNDO, 0xFF6A5CD8, b.canUndo() && !won, this::undo);
        button(g, lx, 140, side, 19, tr("os.retrotech.tiles.new_game"), C_AGAIN, 0xFFD8568C, true, () -> play(mode, true));
        int cx = lx + side / 2 - 23, cy = h - 74;
        int mood = lost && t > overAt ? 3 : won || winAt > 0 || t - moveAt < 0.7F && top() >= 6 ? 2 : t - idleAt > 40 ? 4 : advice >= 0 ? 1 : 0;
        host(g, mood, cx, cy);
        if (spoke() < 5 || advice >= 0) bubble(g, said(), 4, cy + 8, Math.max(96, bx - 6), cx + 24, t - spoke());
        // справа: кто дальше
        int next = Math.min(13, Math.max(3, b.top() + 1)), known = (int) PuzzleStore.num("tiles.cats", 2);
        int tall = h >= 296 ? 0 : 1, th = tall == 0 ? 100 : 84;
        panel(g, rx, 24, side, th);
        textCentered(g, tr("os.retrotech.tiles.next"), rx + side / 2, 30, skin.ink2(), true, side - 8);
        Sprite p = next <= known ? CATS[tall == 0 ? 0 : 1][next - 1] : next == 11 ? MYSTERY : CATS[tall == 0 ? 0 : 1][next - 1];
        int px = rx + (side - p.w()) / 2, py = 41;
        if (next > known && next != 11) {
            stretch(g, p, px, py, p.w(), p.h(), 0xFF2A2060);
            mid(g, C_PAW, rx + side / 2F, py + p.h() / 2F, 3, 0xFF6A5CD8);
        } else pic(g, p, px, py);
        if (tall == 0 || p != MYSTERY) textCentered(g, next > known ? tr("os.retrotech.tiles.secret") : tr("os.retrotech.tiles.cat." + Math.min(12, next)), rx + side / 2, 24 + th - 13 + (p == MYSTERY ? 2 : 0), WHITE, false, side - 6);
        int ly = 24 + th + 5;
        panel(g, rx, ly, side, 47);
        text(g, tr("os.retrotech.tiles.cats"), rx + 6, ly + 5, WHITE, false, side - 40);
        textRight(g, Math.min(11, known) + "/11", rx + side - 6, ly + 5, GOLD, false, 40);
        for (int i = 0; i < 11; i++) {
            int x = rx + (side - 71) / 2 + i % 6 * 12 + (i > 5 ? 6 : 0), y = ly + 17 + i / 6 * 14;
            pic(g, MUG[i], x, y, i < known ? WHITE : 0xFF3A2C74);
            if (i < known) hit(x, y, 11, 12, tr("os.retrotech.tiles.cat." + (i + 1)) + " — " + (1 << i + 1), () -> {});
        }
        // стрелки
        int kx = rx + side / 2, ky = h - 44;
        arrowKey(g, 2, kx - 8, ky);
        arrowKey(g, 0, kx - 25, ky + 17);
        arrowKey(g, 3, kx - 8, ky + 17);
        arrowKey(g, 1, kx + 9, ky + 17);
    }

    private int top() {
        int m = 0;
        for (TileBoard.Slide s : b.slides) if (s.merged()) m = Math.max(m, s.value() + 1);
        return m;
    }

    private void arrowKey(GuiGraphics g, int dir, int x, int y) {
        boolean ov = over(x, y, 16, 16), lit = advice == dir && t % 0.8F < 0.4F;
        round(g, x, y + 1, 16, 16, 3, 0xFF1A1240);
        round(g, x, y, 16, 15, 3, lit ? GOLD : ov ? 0xFFE0D8FF : 0xFFF6F2FF);
        for (int i = 0; i < 4; i++) {
            float l = 1 + i * 2, cx = x + 8, cy = y + 7.5F, o = 3.5F - i;
            if (dir < 2) box(g, dir == 0 ? cx - o - 1 : cx + o - 1, cy - l / 2, 1, l, INK);
            else box(g, cx - l / 2, dir == 2 ? cy - o - 0.5F : cy + o - 0.5F, l, 1, INK);
        }
        hit(x, y, 16, 16, null, () -> shift(dir));
    }

    private void header(GuiGraphics g) {
        bar(g, 18);
        text(g, tr("os.retrotech.tiles.points"), 19, TOP + 1, skin.ink2(), false, 60);
        number(g, PuzzleAtlas.NUM_S, b.score, 19, TOP + 10, WHITE, true);
        long best = Math.max(b.score, PuzzleStore.num("tiles." + MODES[mode] + ".best", 0));
        int x = 66;
        if (mode == 2) {
            pic(g, MUG[DAILY - 1], x, TOP + 5);
            number(g, PuzzleAtlas.NUM_S, 1 << DAILY, x + 14, TOP + 7, GOLD, true);
        } else {
            pic(g, C_CROWN, x, TOP + 2, GOLD);
            number(g, PuzzleAtlas.NUM_S, best, x, TOP + 10, GOLD, true);
        }
        icon(g, C_UNDO, w - 17, TOP + 1, 16, b.canUndo() ? skin.ink() : 0xFF6A5CA0, null, this::undo);
        if (spoke() < 2.2F && t - moveAt < 3) {
            String s = fit(said(), w - 16, false);
            int tw = width(s, false) + 8, y = TOP + 21;
            round(g, (w - tw) / 2, y, tw, 11, 3, 0xE8241A36);
            textCentered(g, s, w / 2, y + 2, WHITE, false, w - 10);
        }
    }

    // ------------------------------------------------------------------ ввод
    private boolean swiped;

    @Override
    protected void touch(int x, int y) {
        swiped = false;
    }

    @Override
    protected void slide(int x, int y) {
        if (menu || swiped) return;
        int dx = x - downX, dy = y - downY, far = small ? 11 : 18;
        if (Math.max(Math.abs(dx), Math.abs(dy)) < far) return;
        swiped = true;
        shift(Math.abs(dx) > Math.abs(dy) ? dx < 0 ? 0 : 1 : dy < 0 ? 2 : 3);
    }

    @Override
    protected boolean pressKey(int key, int mods) {
        int[] d = PuzzleWindow.arrow(key);
        if (d != null) shift(d[0] < 0 ? 0 : d[0] > 0 ? 1 : d[1] < 0 ? 2 : 3);
        else if (key == GLFW.GLFW_KEY_Z || key == GLFW.GLFW_KEY_BACKSPACE) undo();
        else return false;
        return true;
    }
}
