package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** «Сапёр» на телефоне: касание копает или ставит флажок (кнопки внизу), долгое касание — наоборот, большое поле двигается пальцем. */
public final class PocketMines extends Pocket {
    private static final int HEAD = 16, VY = TOP + HEAD + 1, VH = H - VY - 17, S = 12;
    private static final float HOLD = 0.32F;
    private boolean flagging, held;
    private float px, py, downPx, downPy, downAt;
    private MineLogic.Hint shown;

    public PocketMines() {
        super("mines");
    }

    private MineTable table() {
        return MineTable.get();
    }

    @Override List<PuzzleWindow.Row> levels() { return MinesApp.list(); }
    @Override Sprite[] word() { return MinesApp.title(tr("os.retrotech.puzzle.lang").equals("ru")); }
    @Override Object[][] options() { return new Object[][] {{"mines.fair", "os.retrotech.mines.fair", true, G_FAIR}}; }
    @Override void pauseGame() { table().close(); }

    @Override
    void start(int level, boolean fresh) {
        table().play(level, fresh);
        flagging = false;
        MineField f = table().f;
        px = (W - f.w * S) / 2F;
        py = VY + (VH - f.h * S) / 2F;
        clamp();
    }

    @Override
    void tickGame() {
        MineTable tb = table();
        tb.tick();
        if (!menu && tb.f == null) toMenu();
        if (menu || tb.f == null) return;
        if (holding() && !held && tb.pressed >= 0 && MineTable.now() - downAt > HOLD) {   // долгое касание — другой инструмент
            held = true;
            act(tb.pressed, !flagging);
            tb.pressed = -1;
        }
        if (tb.hint != shown) {                                     // подсказка за краем экрана — подвинуть поле к ней
            shown = tb.hint;
            if (shown != null) look(shown.cell());
        }
    }

    private void look(int c) {
        MineField f = table().f;
        int x = c % f.w * S + S / 2, y = c / f.w * S + S / 2;
        if (f.w * S > W && (px + x < 20 || px + x > W - 20)) px = W / 2F - x;
        if (f.h * S > VH && (py + y < VY + 20 || py + y > VY + VH - 20)) py = VY + VH / 2F - y;
        clamp();
    }

    private void clamp() {
        MineField f = table().f;
        int fw = f.w * S, fh = f.h * S;
        px = fw <= W - 6 ? (W - fw) / 2F : Math.max(W - fw - 5, Math.min(5, px));
        py = fh <= VH - 6 ? VY + (VH - fh) / 2F : Math.max(VY + VH - fh - 5, Math.min(VY + 5, py));
    }

    private void act(int c, boolean flag) {
        MineTable tb = table();
        if (tb.f.state(c) == MineField.OPEN || !flag) tb.dig(c);
        else tb.flag(c);
    }

    // ------------------------------------------------------------------ кадр
    @Override
    void drawGame(GuiGraphics g) {
        MineTable tb = table();
        MineField f = tb.f;
        int x = Math.round(px) + tb.shake(), y = Math.round(py), fw = f.w * S, fh = f.h * S;
        Pz.round(g, x - 3, y - 3, fw + 6, fh + 7, 4, look.frameLo());
        Pz.round(g, x - 3, y - 3, fw + 6, fh + 6, 4, look.frame());
        Pz.box(g, x - 1, y - 1, fw + 2, fh + 2, Theme.mix(look.frameLo(), 0xFF140A28, 0.3F));
        tb.hover = -1;
        tb.draw(g, x, y, 0, theme, 0, VY, W, VH);
        if (f.phase == MineField.Phase.WON) PuzzleWindow.confetti(g, W, H, tb.sinceOver());
        // шапка — поверх поля
        bar(g, HEAD);
        int cy = TOP + HEAD / 2;
        sprite(g, FLAG[0], 18, cy - 5);
        String n = Integer.toString(f.left());
        int nx = 29;
        for (char c : n.toCharArray()) {
            if (c == '-') Pz.box(g, nx, cy, 4, 1, look.ink());
            else glyph(g, NUM_S[c - '0'], nx, cy - 3, look.ink());
            nx += 6;
        }
        int face = switch (tb.mood()) {
            case 1 -> 4;
            case 2 -> 6;
            case 3 -> 5;
            case 4 -> 2;
            case 5 -> 1;
            default -> t % 3.7F < 0.14F ? 1 : 0;
        };
        Pz.round(g, 51, TOP, 22, HEAD, 3, theme == 4 ? 0xFFAFAFAF : 0xFFFFD86A);
        stretch(g, FACE[face], 53, TOP + 1, 18, 14 + (FACE[face].h() > 16 ? 0 : 0), Pz.WHITE);
        hit(50, TOP, 24, HEAD, () -> go(f.level, true));
        Pz.clock(g, NUM_S, f.ms, 78, cy - 3, look.ink(), true);
        Pz.centered(g, G_BULB, W - 10, cy, tb.hint != null ? look.accent() : look.ink());
        hit(W - 19, TOP, 19, HEAD, tb::askHint);
        // инструменты
        Pz.box(g, 0, H - 17, W, 17, look.panel() & 0xFFFFFF | 0xF0000000);
        Pz.box(g, 0, H - 17, W, 1, look.frameLo());
        for (int i = 0; i < 2; i++) {
            boolean on = flagging == (i == 1), fl = i == 1;
            int bx = 3 + i * 60;
            Pz.button(g, bx, H - 15, 58, 13, on ? look.accent() : look.panel2(), false, false);
            int ink = on ? Pz.on(look.accent()) : look.ink2();
            String s = tr(fl ? "os.retrotech.mines.flag" : "os.retrotech.mines.dig");
            Sprite ic = fl ? G_FLAG : G_SHOVEL;
            int tw = width(s, false), tx = bx + (58 - tw - 12) / 2;
            glyph(g, ic, tx, H - 15 + (12 - ic.h()) / 2, ink);
            text(g, s, tx + 12, H - 12, ink, false, 44);
            hit(bx - 2, H - 17, 61, 17, () -> {
                flagging = fl;
                PzSound.click();
            });
        }
        float since = tb.sinceOver();
        boolean win = f.phase == MineField.Phase.WON;
        if (since > (win ? 1.6F : 1.2F)) result(g, win, tb.words(), tb.record, f.ms, new PuzzleStore.Stats("mines", MineField.LEVEL_IDS[f.level]).best(), since - (win ? 1.6F : 1.2F), () -> go(f.level, true));
        else if (since < 0) {
            String s = tb.words();
            if (!s.isEmpty()) note(g, tb.say.equals("start") ? tr("os.retrotech.mines.tip.touch") : s, tb.hint != null && py + tb.hint.cell() / f.w * S > 84, tb.sayAt, null, null);
        }
    }

    // ------------------------------------------------------------------ касания
    @Override
    void touch(int x, int y) {
        MineTable tb = table();
        downAt = MineTable.now();
        held = false;
        downPx = px;
        downPy = py;
        tb.pressed = y >= VY && y < VY + VH ? tb.cellAt(Math.round(px), Math.round(py), S, x, y) : -1;
        if (tb.f != null && tb.f.over()) tb.pressed = -1;
    }

    @Override
    void slide(int x, int y) {
        if (!moved || table().f == null || held) return;
        table().pressed = -1;
        px = downPx + x - downX;
        py = downPy + y - downY;
        clamp();
    }

    @Override
    void lift(int x, int y) {
        MineTable tb = table();
        int c = tb.pressed;
        tb.pressed = -1;
        if (tb.f == null) return;
        if (tb.f.over()) {
            cardHidden = false;
            return;
        }
        if (moved || held || c < 0) return;
        act(c, flagging);
    }

    @Override
    public void scroll(double d) {
        if (menu || table().f == null) return;
        py += (float) d * S;
        clamp();
    }

    @Override
    public boolean key(int key, int mods) {
        MineTable tb = table();
        if (menu || tb.f == null) return false;
        int[] d = PuzzleWindow.arrow(key);
        if (d != null) {
            tb.step(d[0], d[1]);
            look(tb.cursor);
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_ENTER -> {
                if (tb.f.over()) go(tb.f.level, true);
                else if (tb.cursor >= 0) tb.dig(tb.cursor);
                else tb.step(0, 0);
            }
            case GLFW.GLFW_KEY_F -> tb.flag(tb.cursor);
            case GLFW.GLFW_KEY_H -> tb.askHint();
            default -> {
                return false;
            }
        }
        return true;
    }
}
