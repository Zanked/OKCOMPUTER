package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** «Судоку» на телефоне: доска во всю ширину, цифры снизу, инструменты в шапке. Начатое на компьютере продолжается здесь. */
public final class PocketSudoku extends Pocket {
    private static final int S = 12, HEAD = 15, BY = TOP + HEAD + 3, SIDE = SudokuTable.side(S), BX = (W - SIDE) / 2;

    public PocketSudoku() {
        super("sudoku");
    }

    private SudokuTable table() {
        return SudokuTable.get();
    }

    @Override List<PuzzleWindow.Row> levels() { return SudokuApp.list(); }
    @Override Sprite[] word() { return SudokuApp.title(tr("os.retrotech.puzzle.lang").equals("ru")); }
    @Override void start(int level, boolean fresh) { table().play(level, fresh); }
    @Override void pauseGame() { table().close(); }

    @Override
    Object[][] options() {
        return new Object[][] {{"sudoku.check", "os.retrotech.sudoku.check", true, G_CHECK}, {"sudoku.cats", "os.retrotech.sudoku.cats", false, G_CAT}};
    }

    @Override
    void tickGame() {
        table().tick();
        if (!menu && table().g == null && !table().making()) toMenu();
    }

    @Override
    void drawGame(GuiGraphics g) {
        SudokuTable tb = table();
        SudokuGame s = tb.g;
        bar(g, HEAD);
        Pz.round(g, BX - 2, BY - 2, SIDE + 4, SIDE + 5, 3, look.frameLo());
        Pz.round(g, BX - 2, BY - 2, SIDE + 4, SIDE + 4, 3, look.frame());
        tb.hover = -1;
        tb.draw(g, BX, BY, S, theme);
        if (s == null) {
            Pz.centered(g, G_AGAIN, W / 2, BY + SIDE / 2, look.ink2());
            return;
        }
        int cy = TOP + HEAD / 2;
        int tx = 16 + Pz.clock(g, NUM_S, s.ms, 16, cy - 3, look.ink(), true) + 5;
        if (SudokuTable.checks() && s.mistakes > 0 && tx < 52) {
            glyph(g, G_CROSS, tx, cy - 3, 0xFFE5303C);
            if (tx < 46) for (char c : Integer.toString(Math.min(99, s.mistakes)).toCharArray()) {
                glyph(g, NUM_S[c - '0'], tx + 9, cy - 3, look.ink());
                tx += 6;
            }
        }
        Object[][] tools = {{G_UNDO, (Runnable) tb::undo}, {G_ERASER, (Runnable) tb::erase}, {G_PENCIL, (Runnable) () -> {
            tb.pencil = !tb.pencil;
            PzSound.click();
        }}, {G_BULB, (Runnable) tb::askHint}};
        for (int i = 0; i < 4; i++) {
            int x = W - 59 + i * 15;
            boolean on = i == 2 && tb.pencil || i == 3 && tb.hint != null, off = i == 0 && !s.canUndo();
            if (on) Pz.round(g, x, TOP + 1, 14, 13, 3, look.accent());
            Pz.centered(g, (Sprite) tools[i][0], x + 7, cy, on ? Pz.on(look.accent()) : off ? Theme.alpha(look.ink2(), 90) : look.ink());
            hit(x, TOP, 15, HEAD, (Runnable) tools[i][1]);
        }
        // цифры
        boolean pics = SudokuTable.pictures();
        for (int d = 1; d <= 9; d++) {
            int x = 4 + (d - 1) * 13, y = H - 17, left = s.left(d);
            boolean noted = s.value(tb.sel) == 0 && (s.notes(tb.sel) >> d - 1 & 1) != 0;
            int base = theme == 4 ? 0xFFC6C6C6 : theme == 3 ? 0xFF423D8C : look.panel();
            if (noted) base = Theme.mix(base, look.accent(), 0.35F);
            Pz.button(g, x, y, 12, 15, left == 0 ? Theme.mix(base, look.panel2(), 0.8F) : base, left > 0 && over(x, y, 12, 15), false);
            if (pics) Pz.scaled(g, TILE[d - 1], x + 1, y + 1, 1, left == 0 ? 0x50FFFFFF : Pz.WHITE);
            else Pz.centered(g, NUM_M[d], x + 6, y + 6, left == 0 ? Theme.alpha(look.ink2(), 90) : tb.pencil ? look.accent() : look.ink());
            if (left > 0) Pz.box(g, x + 6 - left / 2F, y + 12, left, 1, look.accent());
            int n = d;
            hit(x, y - 1, 13, 18, () -> tb.press(n, tb.pencil));
        }
        float since = tb.sinceOver();
        if (since >= 0) {
            PuzzleWindow.confetti(g, W, H, since - 0.4F);
            if (since > 1.7F) result(g, true, tb.words(), tb.record, s.ms, new PuzzleStore.Stats("sudoku", SudokuGame.LEVEL_IDS[s.level]).best(), since - 1.7F, () -> go(s.level, true));
        } else if (tb.hint != null) note(g, tb.words(), tb.hint.cell() / 9 > 4, tb.hintAt(), tr("os.retrotech.sudoku.put"), tb::askHint);
    }

    // ------------------------------------------------------------------ касания
    @Override
    void touch(int x, int y) {
        SudokuTable tb = table();
        if (tb.over()) cardHidden = false;
        if (tb.hint != null) {                                      // касание мимо карточки прячет подсказку
            tb.dropHint();
            return;
        }
        tb.select(SudokuTable.cellAt(BX, BY, S, x, y));
    }

    @Override
    void slide(int x, int y) {
        if (moved && table().hint == null) table().select(SudokuTable.cellAt(BX, BY, S, x, y));
    }

    @Override
    public boolean key(int key, int mods) {
        SudokuTable tb = table();
        if (menu || tb.g == null) return false;
        int[] d = PuzzleWindow.arrow(key);
        if (d != null) {
            tb.step(d[0], d[1]);
            return true;
        }
        int n = key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9 ? key - GLFW.GLFW_KEY_0 : key >= GLFW.GLFW_KEY_KP_1 && key <= GLFW.GLFW_KEY_KP_9 ? key - GLFW.GLFW_KEY_KP_0 : 0;
        if (n > 0) {
            tb.press(n, tb.pencil);
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_0 -> tb.erase();
            case GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_N -> tb.pencil = !tb.pencil;
            case GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_ENTER -> tb.askHint();
            default -> {
                return false;
            }
        }
        return true;
    }
}
