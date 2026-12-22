package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** Головоломка на телефоне (экран 124x160): меню с уровнями, темами и переключателями, карточка итога, касания. */
public abstract class Pocket implements PocketGame {
    protected static final int W = 124, H = 160, TOP = 13;

    record Hit(int x, int y, int w, int h, Runnable run) {}

    protected final String game;
    protected int mx, my, theme;
    protected float t;
    protected boolean menu = true;
    protected Look look;
    protected final List<Hit> hits = new ArrayList<>();
    private List<PuzzleWindow.Row> rows;
    private float pageAt = -9, toastAt = -9;
    private String toast = "";
    private boolean down;
    protected boolean moved, cardHidden;
    protected int downX, downY;

    Pocket(String game) {
        this.game = game;
    }

    abstract List<PuzzleWindow.Row> levels();

    abstract Sprite[] word();

    /** Переключатели: {ключ, подпись, по умолчанию, значок}. */
    abstract Object[][] options();

    abstract void start(int level, boolean fresh);

    abstract void pauseGame();

    abstract void tickGame();

    abstract void drawGame(GuiGraphics g);

    void touch(int x, int y) {}

    void slide(int x, int y) {}

    void lift(int x, int y) {}

    // ------------------------------------------------------------------ телефон
    /** Телефон убрали или вышли из приложения: всё сохранить. */
    public void hide() {
        if (!menu) toMenu();
        PuzzleStore.flush();
    }

    protected void toMenu() {
        pauseGame();
        menu = true;
        rows = null;
        pageAt = MineTable.now();
    }

    protected void go(int level, boolean fresh) {
        PzSound.click();
        start(level, fresh);
        menu = false;
        cardHidden = false;
        pageAt = MineTable.now();
    }

    public boolean lightStatus() {
        int th = PuzzleStore.theme(game);
        return menu ? th < 3 : th != 3;
    }

    public void render(GuiGraphics g, int mx, int my) {
        this.mx = mx;
        this.my = my;
        hits.clear();
        t = MineTable.now();
        theme = PuzzleStore.theme(game);
        look = LOOK[theme];
        tickGame();
        Pz.scene(g, theme, W, H, new int[] {150, 160, -178, 148, 178}[theme], t);
        if (menu) drawMenu(g);
        else drawGame(g);
        float in = (t - pageAt) / 0.16F;
        if (in < 1) Pz.box(g, 0, 0, W, H, (int) (140 * (1 - Pz.ease(in))) << 24 | look.panel() & 0xFFFFFF);
        if (t - toastAt < 1.8F) {
            List<String> l = Pz.wrap(toast, W - 26);
            int tw = 0, th = l.size() * 9 + 6;
            for (String s : l) tw = Math.max(tw, width(s, false));
            int x = (W - tw - 12) / 2, y = 124 - th;
            Pz.round(g, x, y, tw + 12, th, 4, 0xEE241A36);
            for (int i = 0; i < l.size(); i++) textCentered(g, l.get(i), W / 2, y + 4 + i * 9, Pz.WHITE, false, W - 20);
        }
    }

    protected boolean over(int x, int y, int w, int h) {
        return in(x, y, w, h, mx, my);
    }

    protected void hit(int x, int y, int w, int h, Runnable r) {
        hits.add(new Hit(x, y, w, h, r));
    }

    private void drawMenu(GuiGraphics g) {
        if (rows == null || rows.isEmpty()) rows = levels();
        Sprite[] word = word();
        Pz.logo(g, word, (W - word.length * 17 + 1) / 2, 19, theme, 2, t);
        int n = rows.size(), rh = n > 4 ? 17 : 21, y = 41;
        for (PuzzleWindow.Row r : rows) {
            int h = rh - 3, x = 6, rw = W - 12;
            boolean hv = over(x, y, rw, h);
            Pz.round(g, x, y + 1, rw, h, 4, look.frameLo());
            Pz.round(g, x, y, rw, h, 4, hv ? Theme.mix(look.panel(), look.panel2(), 0.5F) : look.panel());
            int is = h - 4;
            if (is >= 13) Pz.round(g, x + 2, y + 2, is, is, 3, r.color());
            Pz.centered(g, r.icon(), x + 2 + is / 2, y + 2 + is / 2, is >= 13 ? Pz.WHITE : r.color());
            int right = x + rw - 5, cy = y + h / 2;
            long ms = Math.min(5_999_000, r.done() > 0 ? r.done() : r.started() >= 0 ? r.started() : r.best());
            if (ms > 0 || r.started() >= 0) {
                int tw = Pz.clock(g, NUM_S, ms, 0, 0, 0, false);
                boolean go = r.done() == 0 && r.started() >= 0;
                if (go) Pz.round(g, right - tw - 11, cy - 5, tw + 14, 11, 5, look.accent());
                int ink = go ? Pz.on(look.accent()) : look.ink2();
                Pz.clock(g, NUM_S, ms, right - tw, cy - 3, ink, true);
                if (go) glyph(g, G_PLAY, right - tw - 8, cy - 3, ink);
                else glyph(g, r.done() > 0 ? G_CHECK : G_CUP, right - tw - 11, cy - 4, r.done() > 0 ? 0xFF3DBB5A : 0xFFE8A92A);
                right -= tw + 15;
            }
            String name = r.color() == rows.get(n - 1).color() ? tr("os.retrotech.puzzle.today") : r.name();
            int room = right - x - is - 6;
            text(g, name, x + is + 6, cy - 3, look.ink(), width(name, true) <= room, room);
            hit(x, y - 1, rw, rh, () -> go(r.level(), false));
            y += rh;
        }
        for (int i = 0; i < THEMES.length; i++) {
            int x = W / 2 - 41 + i * 17;
            Pz.round(g, x - 2, 127, 16, 16, 3, i == theme ? Pz.WHITE : 0x60140A28);
            sprite(g, CLOSED[i][0][i % 2 == 0 ? 2 : 3], x, 129);
            int k = i;
            hit(x - 2, 126, 17, 18, () -> {
                PuzzleStore.put(game + ".theme", k);
                PzSound.click();
            });
        }
        Object[][] opts = options();
        int x = (W - (opts.length + 1) * 19 + 3) / 2;
        for (int i = 0; i <= opts.length; i++) {
            boolean snd = i == opts.length;
            String key = snd ? "sound" : (String) opts[i][0], label = snd ? "os.retrotech.puzzle.sound" : (String) opts[i][1];
            boolean def = snd || (Boolean) opts[i][2], on = PuzzleStore.on(key, def);
            Sprite ic = snd ? on ? G_SPEAKER : G_MUTE : (Sprite) opts[i][3];
            Pz.round(g, x, 145, 16, 13, 4, on ? look.accent() : 0x90241A36);
            Pz.centered(g, ic, x + 8, 151, on ? Pz.on(look.accent()) : 0xB0FFFFFF);
            hit(x - 1, 144, 18, 16, () -> {
                PuzzleStore.flip(key, def);
                PzSound.click();
                toast = tr(PuzzleStore.on(key, def) ? "os.retrotech.puzzle.is_on" : "os.retrotech.puzzle.is_off", tr(label));
                toastAt = MineTable.now();
            });
            x += 19;
        }
    }

    /** Шапка игры: полоса под строкой состояния и «назад». */
    protected void bar(GuiGraphics g, int h) {
        Pz.box(g, 0, 0, W, TOP + h, look.panel() & 0xFFFFFF | 0xF0000000);
        Pz.box(g, 0, TOP + h, W, 1, look.frameLo());
        glyph(g, G_BACK, 5, TOP + (h - 7) / 2, look.ink());
        hit(0, TOP, 15, h, this::toMenu);
    }

    /** Карточка на весь низ экрана с репликой; возвращает её верх. */
    protected int note(GuiGraphics g, String s, boolean top, float since, String button, Runnable run) {
        List<String> l = Pz.wrap(s, W - 20);
        int h = l.size() * 9 + 8 + (button == null ? 0 : 14), in = Math.round(20 * (1 - Pz.ease((t - since) / 0.2F)));
        int y = top ? 31 - in : H - h - 4 + in;
        Pz.card(g, 4, y, W - 8, h, look);
        for (int i = 0; i < l.size(); i++) text(g, l.get(i), 10, y + 5 + i * 9, look.ink());
        hit(4, y, W - 8, h, () -> {});
        if (button != null) {
            int bw = width(button, true) + 14, bx = W - 8 - bw, by = y + h - 16;
            Pz.textButton(g, bx, by, bw, 13, button, null, 0xFF34A85C, over(bx, by, bw, 13));
            hit(bx - 2, by - 2, bw + 4, 17, run);
        }
        return y;
    }

    protected void result(GuiGraphics g, boolean win, String words, boolean record, long ms, long best, float since, Runnable again) {
        if (cardHidden) return;
        List<String> l = Pz.wrap(words, W - 40);
        int h = 45 + l.size() * 9, y = H - h - 4 + Math.round(h * (1 - Pz.ease(since / 0.3F)));
        Pz.card(g, 4, y, W - 8, h, look);
        for (int i = 0; i < l.size(); i++) text(g, l.get(i), 10, y + 6 + i * 9, look.ink(), true, W - 20);
        Pz.iconButton(g, G_CROSS, W - 17, y + 3, 11, look.ink2(), false, false);
        int cy = y + 9 + l.size() * 9;
        glyph(g, G_CLOCK, 10, cy, look.ink2());
        int x = 22 + Pz.clock(g, NUM_S, ms, 22, cy + 1, look.ink(), true) + 6;
        if (record) {
            String s = tr("os.retrotech.puzzle.record");
            int rw = width(s, true) + 8;
            Pz.round(g, x, cy - 2, rw, 13, 6, Theme.mix(0xFFFFC93C, 0xFFFFEFA6, 0.5F + 0.5F * (float) Math.sin(t * 6)));
            text(g, s, x + 4, cy + 1, 0xFF7A4B00, true, rw);
        } else if (best > 0) {
            glyph(g, G_CUP, x, cy, 0xFFE8A92A);
            Pz.clock(g, NUM_S, best, x + 12, cy + 1, look.ink2(), true);
        }
        int by = y + h - 20;
        Pz.textButton(g, 9, by, 56, 15, tr("os.retrotech.puzzle.again_short"), null, look.accent(), over(9, by, 56, 15));
        Pz.textButton(g, 69, by, 46, 15, tr("os.retrotech.puzzle.menu_short"), null, look.ink2(), over(69, by, 46, 15));
        hit(4, y, W - 8, h, () -> {});
        hit(9, by - 1, 56, 18, again);
        hit(69, by - 1, 46, 18, this::toMenu);
        hit(W - 20, y, 16, 15, () -> cardHidden = true);
    }

    // ------------------------------------------------------------------ касания
    public void press(int x, int y) {
        down = true;
        moved = false;
        downX = mx = x;
        downY = my = y;
        if (!menu && button(x, y) == null) touch(x, y);
    }

    public void drag(int x, int y) {
        if (!down) return;
        mx = x;
        my = y;
        if (Math.abs(x - downX) > 4 || Math.abs(y - downY) > 4) moved = true;
        if (!menu) slide(x, y);
    }

    public void release(int x, int y) {
        if (!down) return;
        down = false;
        mx = x;
        my = y;
        Hit h = button(downX, downY);
        if (h != null) {
            if (in(h.x - 3, h.y - 3, h.w + 6, h.h + 6, x, y)) h.run.run();
        } else if (!menu) lift(x, y);
    }

    protected boolean holding() {
        return down && !moved;
    }

    private Hit button(int x, int y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (in(h.x, h.y, h.w, h.h, x, y)) return h;
        }
        return null;
    }

    public void scroll(double d) {}

    public boolean key(int key, int mods) {
        return false;
    }

    public boolean back() {
        if (menu) return false;
        toMenu();
        return true;
    }
}
