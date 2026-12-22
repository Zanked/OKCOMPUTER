package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** «Судоку» на компьютере: доска слева, цифры, инструменты и котик-помощник справа. Работают мышь и клавиатура. */
public final class SudokuApp extends PuzzleWindow {
    private static final int[] TINTS = {0xFF4FB43F, 0xFF3AA0E8, 0xFFF2A03A, 0xFFE5484D, 0xFF9B6BF2};
    private int bx, by, cell = 24;

    public SudokuApp() {
        super("sudoku");
    }

    private SudokuTable table() {
        return SudokuTable.get();
    }

    static List<Row> list() {
        List<Row> out = new ArrayList<>();
        Sprite[] ic = {G_PAWS, G_HEART, G_STAR, G_FLAME, G_DAY};
        for (int i = 0; i < 5; i++) {
            boolean day = i == SudokuGame.DAILY;
            String id = SudokuGame.LEVEL_IDS[i];
            PuzzleStore.Stats s = new PuzzleStore.Stats("sudoku", id);
            out.add(new Row(i, tr("os.retrotech.sudoku.level." + id), day ? MinesApp.today() : tr("os.retrotech.sudoku.about." + id), ic[i], TINTS[i],
                    SudokuTable.startedMs(i), s.best(), day ? PuzzleStore.daily("sudoku", PuzzleStore.today()) : 0));
        }
        return out;
    }

    static Sprite[] title(boolean ru) {
        return ru ? WORD_SUDOKU_RU : WORD_SUDOKU_EN;
    }

    static Object[][] switches() {
        return new Object[][] {{"sudoku.check", "os.retrotech.sudoku.check", true}, {"sudoku.cats", "os.retrotech.sudoku.cats", false}};
    }

    @Override List<Row> levels() { return list(); }
    @Override Sprite[] word() { return title(tr("os.retrotech.puzzle.lang").equals("ru")); }
    @Override Sprite[] cats() { return CAT_SUDOKU; }
    @Override int tips() { return 5; }
    @Override Object[][] options() { return switches(); }
    @Override void start(int level, boolean fresh) { table().play(level, fresh); }
    @Override void pauseGame() { table().close(); }

    @Override
    void tickGame() {
        table().tick();
        if (!menu && table().g == null && !table().making()) toMenu();
    }

    // ------------------------------------------------------------------ кадр
    @Override
    void drawGame(GuiGraphics g) {
        SudokuTable tb = table();
        SudokuGame s = tb.g;
        Look k = look();
        bar(g);
        cell = h - BAR >= 9 * 28 + 18 && w >= 440 ? 28 : 24;
        int side = SudokuTable.side(cell), pw = 146, block = side + 12 + pw;
        bx = Math.max(9, (w - block) / 2);
        by = BAR + 1 + (h - BAR - 1 - side) / 2;
        int px = bx + side + 12;
        // доска
        Pz.round(g, bx - 4, by - 1, side + 8, side + 8, 5, 0x40140A28);
        Pz.round(g, bx - 4, by - 4, side + 8, side + 8, 5, k.frameLo());
        Pz.round(g, bx - 4, by - 4, side + 8, side + 7, 5, k.frame());
        Pz.box(g, bx, by - 4, side, 1, k.frameHi());
        tb.hover = over(bx, by, side, side) && tb.sinceOver() < 0 ? SudokuTable.cellAt(bx, by, cell, mx, my) : -1;
        tb.draw(g, bx, by, cell, theme);
        if (s == null) {                                            // задача ещё собирается
            Pz.centered(g, G_AGAIN, bx + side / 2, by + side / 2, k.ink2());
            cat(g, CAT_SUDOKU, 4, px + pw - 48, h - 64);
            return;
        }
        // шапка: уровень, время, ошибки
        text(g, tr("os.retrotech.sudoku.level." + SudokuGame.LEVEL_IDS[s.level]), 70, 9, k.ink(), true, 110);
        int cx = px + 2;
        glyph(g, G_CLOCK, cx, 8, k.ink2());
        Pz.clock(g, NUM_S, s.ms, cx + 13, 9, k.ink(), true);
        if (SudokuTable.checks()) {
            glyph(g, G_CROSS, cx + 62, 9, s.mistakes > 0 ? 0xFFE5303C : k.ink2());
            int n = Math.min(99, s.mistakes), nx = cx + 72;
            for (char c : Integer.toString(n).toCharArray()) {
                glyph(g, NUM_S[c - '0'], nx, 9, k.ink());
                nx += 6;
            }
            hit(cx + 60, 4, 30, 17, tr("os.retrotech.sudoku.mistakes"), () -> {});
        }
        pad(g, tb, s, k, px, by - 3, pw);
        // котик и его облачко
        int catX = px + pw - 47, catY = h - 62;
        cat(g, CAT_SUDOKU, tb.mood(), catX, catY);
        String words = tb.sinceOver() < 0 ? tb.words() : "";
        if (!words.isEmpty()) speech(g, words, px - 1, by + 146, catX - px + 10, k);
        float since = tb.sinceOver();
        if (since >= 0) {
            confetti(g, w, h, since - 0.4F);
            if (since > 1.6F) result(g, bx + side / 2, by + side / 2 + 34 + Math.round(20 * (1 - Pz.ease((since - 1.6F) / 0.3F))), true, tb.words(), tb.record, s.ms,
                    new PuzzleStore.Stats("sudoku", SudokuGame.LEVEL_IDS[s.level]).best(),
                    s.hints > 0 ? tr("os.retrotech.puzzle.hinted", s.hints) : "", () -> go(s.level, true));
        }
    }

    /** Кнопки: девять цифр (под каждой — сколько ещё осталось) и инструменты. */
    private void pad(GuiGraphics g, SudokuTable tb, SudokuGame s, Look k, int x, int y, int pw) {
        boolean pics = SudokuTable.pictures();
        int bw = (pw - 8) / 3, bh = 29;
        for (int d = 1; d <= 9; d++) {
            int cx = x + (d - 1) % 3 * (bw + 4), cy = y + (d - 1) / 3 * (bh + 3), left = s.left(d);
            boolean ov = over(cx, cy, bw, bh) && left > 0, noted = tb.pencil && (s.notes(tb.sel) >> d - 1 & 1) != 0;
            int plain = theme == 4 ? 0xFFC6C6C6 : theme == 3 ? 0xFF423D8C : k.panel(), base = theme != 4 && noted ? Theme.mix(plain, k.accent(), 0.35F) : plain;
            int dy = Pz.button(g, cx, cy, bw, bh, left == 0 ? Theme.mix(base, k.panel2(), 0.8F) : base, ov, false);
            if (pics) {
                Sprite i = ICON[d - 1];
                Pz.scaled(g, i, cx + (bw - i.w()) / 2, cy + (bh - i.h()) / 2 - 3 + dy, 1, left == 0 ? 0x50FFFFFF : Pz.WHITE);
            } else Pz.centered(g, NUM_L[d], cx + bw / 2, cy + bh / 2 - 3 + dy, left == 0 ? Theme.alpha(k.ink2(), 90) : tb.pencil ? k.accent() : k.ink());
            for (int i = 0; i < left; i++) Pz.box(g, cx + bw / 2 - left * 3 / 2 + i * 3, cy + bh - 6 + dy, 2, 2, Theme.alpha(k.accent(), 170));
            int n = d;
            hit(cx, cy, bw, bh + 2, null, () -> tb.press(n, tb.pencil));
        }
        int ty = y + 3 * (bh + 3) + 2, tw = (pw - 4) / 2;
        Object[][] tools = {{G_UNDO, "undo", (Runnable) tb::undo}, {G_ERASER, "erase", (Runnable) tb::erase}, {G_PENCIL, "notes", (Runnable) () -> {
            tb.pencil = !tb.pencil;
            PzSound.click();
        }}, {G_BULB, tb.hint == null ? "hint" : "place", (Runnable) tb::askHint}};
        for (int i = 0; i < 4; i++) {
            int cx = x + i % 2 * (tw + 4), cy = ty + i / 2 * 22;
            boolean on = i == 2 && tb.pencil || i == 3 && tb.hint != null, off = i == 0 && !s.canUndo();
            int c = on ? k.accent() : theme == 4 ? 0xFFC6C6C6 : theme == 3 ? 0xFF423D8C : k.panel2();
            boolean ov = !off && over(cx, cy, tw, 19);
            Pz.button(g, cx, cy, tw, 19, c, ov, false);
            int ink = on ? Pz.on(c) : off ? Theme.alpha(k.ink2(), 110) : k.ink();
            Sprite ic = (Sprite) tools[i][0];
            glyph(g, ic, cx + 5 + (11 - ic.w()) / 2, cy + (18 - ic.h()) / 2, ink);
            text(g, tr("os.retrotech.sudoku.tool." + tools[i][1]), cx + 19, cy + 6, ink, false, tw - 22);
            String tip = i == 2 ? tr("os.retrotech.sudoku.tip.notes_key") : null;
            hit(cx, cy, tw, 21, tip, (Runnable) tools[i][2]);
        }
    }

    /** Облачко слева от котика: сколько строк нужно, столько и места; длинное — поверх доски не лезет, а растёт вверх. */
    private void speech(GuiGraphics g, String s, int x, int y, int bw, Look k) {
        int max = bw - 10;
        List<String> lines = Pz.wrap(s, max);
        int room = h - 5 - y, need = lines.size() * 9 + 8;
        if (need > room) {                                          // не влезло рядом с котиком — широкая карточка над ним
            int cw = 146;
            lines = Pz.wrap(s, cw - 14);
            need = lines.size() * 10 + 9;
            int cy = h - 66 - need;
            plate(g, x + 1, cy, cw, need);
            for (int i = 0; i < 4; i++) {
                Pz.box(g, x + 112, cy + need + i, 6 - i, 1, 0xFF4B2616);
                Pz.box(g, x + 113, cy + need + i - 1, 4 - i, 1, 0xFFFFFDF8);
            }
            for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), x + 8, cy + 5 + i * 10, 0xFF4B3426);
            return;
        }
        int cy = Math.min(h - 8 - need, h - 50 - need / 2 + 14);
        plate(g, x, cy, bw, need);
        for (int i = 0; i < 4; i++) {
            Pz.box(g, x + bw + i, cy + need / 2 - 3 + i, 1, 6 - i, 0xFF4B2616);
            Pz.box(g, x + bw + i - 1, cy + need / 2 - 2 + i, 1, 4 - i, 0xFFFFFDF8);
        }
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), x + 5, cy + 4 + i * 9, 0xFF4B3426);
    }

    private void plate(GuiGraphics g, int x, int y, int bw, int bh) {
        Pz.round(g, x - 1, y - 1, bw + 2, bh + 2, 4, 0xFF4B2616);
        Pz.round(g, x, y, bw, bh, 4, 0xFFFFFDF8);
    }

    // ------------------------------------------------------------------ ввод
    @Override
    boolean press(int mx, int my) {
        SudokuTable tb = table();
        if (tb.g == null) return false;
        int c = SudokuTable.cellAt(bx, by, cell, mx, my);
        if (c < 0) return in(bx, by, SudokuTable.side(cell), SudokuTable.side(cell), mx, my);
        if (tb.over()) hideCard = false;
        tb.select(c);
        return true;
    }

    @Override
    public boolean key(int key, int mods) {
        SudokuTable tb = table();
        if (menu || tb.g == null) return false;
        if ((mods & GLFW.GLFW_MOD_CONTROL) != 0) {
            if (key != GLFW.GLFW_KEY_Z) return false;
            tb.undo();
            return true;
        }
        int[] d = arrow(key);
        if (d != null) {
            tb.step(d[0], d[1]);
            return true;
        }
        int n = key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9 ? key - GLFW.GLFW_KEY_0 : key >= GLFW.GLFW_KEY_KP_1 && key <= GLFW.GLFW_KEY_KP_9 ? key - GLFW.GLFW_KEY_KP_0 : 0;
        if (n > 0) {
            tb.press(n, tb.pencil != ((mods & GLFW.GLFW_MOD_SHIFT) != 0));
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_KP_0 -> tb.erase();
            case GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_N -> {
                tb.pencil = !tb.pencil;
                PzSound.click();
            }
            case GLFW.GLFW_KEY_H -> tb.askHint();
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (tb.over()) go(tb.g.level, true);
                else if (tb.hint != null) tb.askHint();
            }
            default -> {
                return false;
            }
        }
        return true;
    }
}
