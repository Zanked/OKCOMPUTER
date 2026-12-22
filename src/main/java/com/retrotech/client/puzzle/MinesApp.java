package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** «Сапёр» на компьютере: левая кнопка копает, правая ставит флажок, нажатие на цифру открывает соседей. */
public final class MinesApp extends PuzzleWindow {
    private static final int[] TINTS = {0xFF4FB43F, 0xFFF2A03A, 0xFFE5484D, 0xFF4A8FF0};
    private int fx, fy, cell;

    public MinesApp() {
        super("mines");
    }

    private MineTable table() {
        return MineTable.get();
    }

    static String today() {
        LocalDate d = LocalDate.now();
        return d.getDayOfMonth() + " " + tr("os.retrotech.puzzle.month." + d.getMonthValue());
    }

    static List<Row> list() {
        List<Row> out = new ArrayList<>();
        Sprite[] ic = {G_PAWS, G_STAR, G_FLAME, G_DAY};
        for (int i = 0; i < 4; i++) {
            int[] l = MineField.LEVELS[i];
            boolean day = i == MineField.DAILY;
            out.add(new Row(i, tr("os.retrotech.mines.level." + MineField.LEVEL_IDS[i]), day ? today() : l[0] + "×" + l[1] + " · " + tr("os.retrotech.mines.count", l[2]), ic[i], TINTS[i],
                    MineTable.startedMs(i), new PuzzleStore.Stats("mines", MineField.LEVEL_IDS[i]).best(), day ? PuzzleStore.daily("mines", PuzzleStore.today()) : 0));
        }
        return out;
    }

    static Sprite[] title(boolean ru) {
        return ru ? WORD_MINES_RU : WORD_MINES_EN;
    }

    @Override List<Row> levels() { return list(); }
    @Override Sprite[] word() { return title(tr("os.retrotech.puzzle.lang").equals("ru")); }
    @Override Sprite[] cats() { return CAT_MINES; }
    @Override int tips() { return 5; }
    @Override Object[][] options() { return new Object[][] {{"mines.fair", "os.retrotech.mines.fair", true}}; }
    @Override void start(int level, boolean fresh) { table().play(level, fresh); }
    @Override void pauseGame() { table().close(); }

    @Override
    void tickGame() {
        table().tick();
        if (!menu && table().f == null) toMenu();                    // сменился мир — стол пустой
    }

    // ------------------------------------------------------------------ кадр
    @Override
    void drawGame(GuiGraphics g) {
        MineTable tb = table();
        MineField f = tb.f;
        Look k = look();
        bar(g);
        // табло и рожица
        int mid = w / 2, face = switch (tb.mood()) {
            case 1 -> 4;
            case 2 -> 6;
            case 3 -> 5;
            case 4 -> 2;
            case 5 -> 1;
            default -> t % 3.7F < 0.14F ? 1 : 0;
        };
        boolean fo = over(mid - 14, 1, 28, 22);
        Pz.button(g, mid - 14, 1, 28, 21, theme == 4 ? 0xFFC6C6C6 : 0xFFFFD86A, fo, false);
        sprite(g, FACE[face], mid - FACE[face].w() / 2, 2);
        hit(mid - 14, 1, 28, 22, tr("os.retrotech.puzzle.again"), () -> go(f.level, true));
        Pz.lcd(g, mid - 52, 4, f.left(), k);
        sprite(g, FLAG[0], mid - 65, 7);
        Pz.lcd(g, mid + 21, 4, (int) Math.min(999, f.ms / 1000), k);
        glyph(g, G_CLOCK, mid + 56, 8, k.ink2());
        String name = tr("os.retrotech.mines.level." + MineField.LEVEL_IDS[f.level]);
        text(g, name, 70, 9, k.ink(), true, mid - 70 - 70);
        int bx = w - 42;
        Pz.iconButton(g, G_BULB, bx, 4, 17, k.ink(), over(bx, 4, 17, 17), tb.hint != null);
        hit(bx, 4, 17, 17, tr("os.retrotech.puzzle.hint"), tb::askHint);
        // поле
        int size = MineTable.fitCell(f.w, f.h, w - 12, h - BAR - 11);
        cell = CELL[size];
        int fw = f.w * cell, fh = f.h * cell, sh = tb.shake();
        fx = (w - fw) / 2;
        fy = BAR + 1 + (h - BAR - 1 - fh) / 2;
        boolean side = fx >= 66;
        if (side) cat(g, CAT_MINES, tb.mood(), (fx - 4 - 46) / 2, h - 64);
        int x = fx + sh, y = fy;
        Pz.round(g, x - 4, y - 1, fw + 8, fh + 8, 5, 0x40140A28);
        Pz.round(g, x - 4, y - 4, fw + 8, fh + 8, 5, k.frameLo());
        Pz.round(g, x - 4, y - 4, fw + 8, fh + 7, 5, k.frame());
        Pz.box(g, x, y - 4, fw, 1, k.frameHi());
        Pz.box(g, x - 1, y - 1, fw + 2, fh + 2, Theme.mix(k.frameLo(), 0xFF140A28, 0.3F));
        tb.hover = over(fx, fy, fw, fh) && !cardAt(mx, my) ? tb.cellAt(fx, fy, cell, mx, my) : -1;
        if (tb.pressed >= 0 && tb.hover != tb.pressed) tb.pressed = tb.hover < 0 ? -1 : tb.hover;
        tb.draw(g, x, y, size, theme, x, y, fw, fh);
        // реплика и итог
        float since = tb.sinceOver();
        boolean win = f.phase == MineField.Phase.WON;
        if (win) confetti(g, w, h, since);
        if (since > (win ? 1.5F : 1.1F)) {
            long best = new PuzzleStore.Stats("mines", MineField.LEVEL_IDS[f.level]).best();
            result(g, side ? Math.max(w / 2, (fx - 50) / 2 + 52 + 128) : w / 2, h - 6 + Math.round(70 * (1 - Pz.ease((since - (win ? 1.5F : 1.1F)) / 0.3F))), win, tb.words(), tb.record, f.ms, best,
                    f.hints > 0 ? tr("os.retrotech.puzzle.hinted", f.hints) : "", () -> go(f.level, true));
        } else if (since < 0) say(g, tb, side);
    }

    private boolean cardAt(int mx, int my) {
        for (Hit b : hits) if (in(b.x(), b.y(), b.w(), b.h(), mx, my)) return true;
        return false;
    }

    /** Слова котика: облачком над ним, а если сбоку нет места — карточкой внизу (или вверху, если внизу нужная клетка). */
    private void say(GuiGraphics g, MineTable tb, boolean side) {
        String s = tb.words();
        if (s.isEmpty()) return;
        if (side && fx > 100) {
            int x = Math.max(4, (fx - 50) / 2 - 18);
            bubble(g, x, h - 70, s, tb.sayAt, fx - 7 - x);
            return;
        }
        int from = side ? (fx - 50) / 2 + 52 : 12, cw = Math.min(w - from - 8, 300);
        List<String> lines = Pz.wrap(s, cw - 44);
        int ch = Math.max(24, lines.size() * 10 + 9), x = Math.max(from, (w - cw) / 2), in = Math.round(30 * (1 - Pz.ease((t - tb.sayAt) / 0.22F))), y = h - ch - 6 + in;
        if (tb.hint != null) {                                      // не закрывать клетку, о которой речь
            int cy = fy + tb.hint.cell() / tb.f.w * cell;
            if (cy + cell + 4 > h - ch - 6) y = BAR + 6 - in;
        }
        Pz.card(g, x, y, cw, ch, look());
        sprite(g, FACE[tb.hint == null ? 0 : 2], x + 7, y + (ch - 18) / 2);
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), x + 33, y + (ch - lines.size() * 10) / 2 + 1 + i * 10, look().ink());
    }

    // ------------------------------------------------------------------ ввод
    @Override
    boolean press(int mx, int my) {
        MineTable tb = table();
        if (tb.f == null) return false;
        int c = tb.cellAt(fx, fy, cell, mx, my);
        if (c < 0) return false;
        tb.cursor = -1;
        if (tb.f.over()) {
            hideCard = false;
            return true;
        }
        tb.pressed = c;
        return true;
    }

    @Override
    public void release() {
        MineTable tb = table();
        int c = tb.pressed;
        tb.pressed = -1;
        if (menu || tb.f == null || c < 0 || tb.cellAt(fx, fy, cell, mx, my) != c) return;
        tb.dig(c);
    }

    @Override
    public boolean grabbing() {
        return !menu && table().pressed >= 0;
    }

    @Override
    public boolean rightClick(int mx, int my) {
        MineTable tb = table();
        if (menu || tb.f == null) return false;
        int c = tb.cellAt(fx, fy, cell, mx, my);
        if (c < 0) return false;
        tb.pressed = -1;
        if (tb.f.state(c) == MineField.OPEN) tb.dig(c);
        else tb.flag(c);
        return true;
    }

    @Override
    public boolean key(int key, int mods) {
        MineTable tb = table();
        if (menu || tb.f == null) return false;
        int[] d = arrow(key);
        if (d != null) {
            tb.step(d[0], d[1]);
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (tb.f.over()) go(tb.f.level, true);
                else if (tb.cursor >= 0) tb.dig(tb.cursor);
                else tb.step(0, 0);
            }
            case GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_E -> tb.flag(tb.cursor >= 0 ? tb.cursor : tb.hover);
            case GLFW.GLFW_KEY_H -> tb.askHint();
            case GLFW.GLFW_KEY_N, GLFW.GLFW_KEY_R -> go(tb.f.level, true);
            default -> {
                return false;
            }
        }
        return true;
    }
}
