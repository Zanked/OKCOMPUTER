package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** Окно головоломки на компьютере: пейзаж темы, меню с уровнями и темами, шапка, реплики котика и карточка итога. */
abstract class PuzzleWindow implements OsApp {
    static final int BAR = 24;

    record Hit(int x, int y, int w, int h, String tip, Runnable run) {}

    /** Строка меню: уровень, подпись, сколько уже сыграно (−1 — не начат), лучшее время, решено ли задание дня. */
    record Row(int level, String name, String sub, Sprite icon, int color, long started, long best, long done) {}

    protected final String game;
    protected int w = 404, h = 262, mx, my, theme;
    protected float t;
    protected boolean menu = true, hideCard;
    protected final List<Hit> hits = new ArrayList<>();
    private List<Row> rows = List.of();
    private int tip, days, wins;
    private float tipAt, pageAt = -9;
    private Look look;

    PuzzleWindow(String game) {
        this.game = game;
    }

    @Override public String title() { return tr("os.retrotech.app." + game); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 404; }
    @Override public int defaultHeight() { return 262; }
    @Override public int minWidth() { return 398; }
    @Override public int minHeight() { return 256; }

    // ------------------------------------------------------------------ что своё у каждой игры
    abstract List<Row> levels();

    abstract Sprite[] word();

    abstract Sprite[] cats();

    /** Переключатели меню: {ключ настройки, ключ подписи, включено по умолчанию}. */
    abstract Object[][] options();

    abstract void start(int level, boolean fresh);

    abstract void pauseGame();

    abstract void drawGame(GuiGraphics g);

    abstract void tickGame();

    abstract int tips();

    // ------------------------------------------------------------------ жизнь окна
    @Override
    public void opened() {
        if (menu) toMenu();                                         // окно просто подняли — игра продолжается
    }

    @Override
    public void closed() {
        pauseGame();
        menu = true;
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
        hideCard = false;
        pageAt = MineTable.now();
    }

    protected Look look() {
        return look;
    }

    protected boolean over(int x, int y, int w, int h) {
        return in(x, y, w, h, mx, my);
    }

    protected void hit(int x, int y, int w, int h, String tip, Runnable run) {
        hits.add(new Hit(x, y, w, h, tip, run));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        this.mx = mx;
        this.my = my;
        hits.clear();
        t = MineTable.now();
        theme = PuzzleStore.theme(game);
        look = LOOK[theme];
        tickGame();
        Pz.scene(g, theme, w, h, 0, t);
        if (menu) drawMenu(g);
        else drawGame(g);
        float in = (t - pageAt) / 0.18F;
        if (in < 1) Pz.box(g, 0, 0, w, h, (int) (150 * (1 - Pz.ease(in))) << 24 | look.panel() & 0xFFFFFF);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit b = hits.get(i);
            if (!in(b.x, b.y, b.w, b.h, mx, my)) continue;
            if (b.tip != null) tooltip(g, b);
            break;
        }
    }

    private void tooltip(GuiGraphics g, Hit b) {
        String s = fit(b.tip, 190, false);
        int tw = com.retrotech.client.os.OsDraw.width(s, false) + 10, x = Math.max(3, Math.min(w - tw - 3, b.x + b.w / 2 - tw / 2)), y = b.y + b.h + 4;
        if (y + 13 > h) y = b.y - 17;
        rect(g, x, y, tw, 13, 3, 0xF0241A36);
        text(g, s, x + 5, y + 3, Pz.WHITE);
    }

    // ------------------------------------------------------------------ меню
    private void drawMenu(GuiGraphics g) {
        if (rows == null || rows.isEmpty()) {
            rows = levels();
            days = PuzzleStore.dailyStreak(game);
            wins = 0;
            for (Row r : rows) wins += new PuzzleStore.Stats(game, levelId(r.level)).won();
        }
        Object[][] opts = options();
        int rh = rows.size() > 4 ? 26 : 30, cw = 208, block = 374, left = (w - block) / 2;
        int ch = 8 + rows.size() * rh + 4 + opts.length * 15 + 28, cx = left + block - cw, cy = Math.max(26, (h - ch) / 2 + 4);
        // название и котик
        int lw = word().length * 21, lx = left + (block - cw - 12 - lw) / 2;
        Pz.logo(g, word(), lx, Math.max(30, cy + 4), theme, 3, t);
        int catX = left + 14, catY = h - 62;
        cat(g, cats(), 0, catX, catY);
        bubble(g, catX + 40, catY - 6, tr("os.retrotech." + game + ".tip." + tip), tipAt, 106);
        hit(catX, catY, 46, 56, null, this::nextTip);
        if (t - tipAt > 14) nextTip();
        // карточка с уровнями
        Pz.card(g, cx, cy, cw, ch, look);
        int y = cy + 7;
        for (Row r : rows) {
            row(g, r, cx + 7, y, cw - 14, rh - 4);
            y += rh;
        }
        y += 3;
        for (Object[] o : opts) {
            String key = (String) o[0];
            boolean def = (Boolean) o[2], hv = over(cx + 7, y - 1, cw - 14, 14);
            text(g, tr((String) o[1]), cx + 10, y + 2, hv ? look.ink() : look.ink2(), false, cw - 46);
            Pz.toggle(g, cx + cw - 30, y, PuzzleStore.on(key, def), look);
            hit(cx + 7, y - 1, cw - 14, 14, null, () -> {
                PuzzleStore.flip(key, def);
                PzSound.click();
            });
            y += 15;
        }
        y += 3;
        for (int i = 0; i < THEMES.length; i++) {                  // темы — кусочками поля
            int sx = cx + 10 + i * 26;
            boolean hv = over(sx - 2, y, 22, 20);
            Pz.round(g, sx - 2, y - 1, 21, 21, 3, i == theme ? look.accent() : hv ? look.ink2() : look.panel2());
            sprite(g, CLOSED[i][2][i % 2 == 0 ? 2 : 3], sx, y + 1);
            int n = i;
            hit(sx - 2, y - 1, 22, 22, tr("os.retrotech.puzzle.theme." + THEMES[i]), () -> {
                PuzzleStore.put(game + ".theme", n);
                PzSound.click();
            });
        }
        sound(g, cx + cw - 26, y + 1, look.ink());
        if (wins > 0 || days > 0) {                                 // победы и серия дней — под названием
            String s = days > 1 ? tr("os.retrotech.puzzle.days", days) : tr("os.retrotech.puzzle.wins", wins);
            Sprite ic = days > 1 ? G_FLAME : G_CUP;
            int tw = com.retrotech.client.os.OsDraw.width(s, true) + ic.w() + 14, px = lx + (lw - tw) / 2, py = Math.max(30, cy + 4) + 28;
            Pz.round(g, px, py, tw, 13, 6, 0xA0241A36);
            glyph(g, ic, px + 5, py + 2, 0xFFFFC93C);
            text(g, s, px + 9 + ic.w(), py + 3, Pz.WHITE, true, 130);
        }
    }

    protected String levelId(int level) {
        return game.equals("mines") ? MineField.LEVEL_IDS[level] : SudokuGame.LEVEL_IDS[level];
    }

    private void nextTip() {
        tip = (tip + 1) % tips();
        tipAt = t;
    }

    private void row(GuiGraphics g, Row r, int x, int y, int rw, int rh) {
        boolean hv = over(x, y, rw, rh);
        float k = Anim.hover(x, y, 73, hv);
        Pz.round(g, x, y + 1, rw, rh, 4, Theme.mix(look.panel2(), look.ink(), 0.16F));
        Pz.round(g, x, y - Math.round(k), rw, rh, 4, Theme.mix(look.panel2(), look.panel(), 0.6F * k));
        int yy = y - Math.round(k), is = rh - 6;
        Pz.round(g, x + 3, yy + 3, is, is, 3, r.color);
        Pz.box(g, x + 5, yy + 3, is - 4, 1, Theme.mix(r.color, Pz.WHITE, 0.4F));
        Pz.centered(g, r.icon, x + 3 + is / 2, yy + 3 + is / 2, Pz.WHITE);
        int tx = x + is + 9, right = x + rw - 6;
        if (r.done > 0) {
            int tw = Pz.clock(g, NUM_S, r.done, 0, 0, 0, false);
            Pz.clock(g, NUM_S, r.done, right - tw, yy + rh / 2 - 3, look.ink(), true);
            glyph(g, G_CHECK, right - tw - 13, yy + rh / 2 - 3, 0xFF3DBB5A);
            right -= tw + 16;
        } else if (r.started >= 0) {
            int tw = Pz.clock(g, NUM_S, r.started, 0, 0, 0, false), pw = tw + 18;
            Pz.round(g, right - pw, yy + rh / 2 - 7, pw, 13, 6, look.accent());
            int ink = Pz.on(look.accent());
            glyph(g, G_PLAY, right - pw + 5, yy + rh / 2 - 4, ink);
            Pz.clock(g, NUM_S, r.started, right - tw - 4, yy + rh / 2 - 4, ink, true);
            right -= pw + 3;
        } else if (r.best > 0) {
            int tw = Pz.clock(g, NUM_S, r.best, 0, 0, 0, false);
            Pz.clock(g, NUM_S, r.best, right - tw, yy + rh / 2 - 3, look.ink2(), true);
            glyph(g, G_CUP, right - tw - 12, yy + rh / 2 - 4, 0xFFE8A92A);
            right -= tw + 15;
        }
        text(g, r.name, tx, yy + rh / 2 - 9, look.ink(), true, right - tx);
        text(g, r.sub, tx, yy + rh / 2 + 2, look.ink2(), false, right - tx);
        hit(x, y - 1, rw, rh + 2, null, () -> go(r.level, false));
    }

    protected void sound(GuiGraphics g, int x, int y, int ink) {
        Pz.iconButton(g, PzSound.on() ? G_SPEAKER : G_MUTE, x, y, 17, ink, over(x, y, 17, 17), false);
        hit(x, y, 17, 17, tr(PzSound.on() ? "os.retrotech.puzzle.sound_on" : "os.retrotech.puzzle.sound_off"), () -> {
            PuzzleStore.flip("sound", true);
            PzSound.click();
        });
    }

    // ------------------------------------------------------------------ шапка игры
    /** Полоса сверху: «в меню» слева, звук справа. */
    protected void bar(GuiGraphics g) {
        Pz.box(g, 0, 0, w, BAR, look.panel() & 0xFFFFFF | 0xEC000000);
        Pz.box(g, 0, BAR, w, 1, look.frameLo());
        Pz.iconButton(g, G_BACK, 48, 4, 17, look.ink(), over(48, 4, 17, 17), false);
        hit(48, 3, 18, 18, tr("os.retrotech.puzzle.menu"), this::toMenu);
        sound(g, w - 22, 4, look.ink());
    }

    // ------------------------------------------------------------------ котик и карточки
    /** Котик в настроении mood (см. {@link MineTable#mood}). */
    protected void cat(GuiGraphics g, Sprite[] set, int mood, int x, int y) {
        int beat = (int) (t * 2.2F) % 14;
        int k = switch (mood) {
            case 2 -> 5;
            case 3 -> set.length > 7 ? 7 : 3;
            case 4 -> 4;
            case 5 -> 6;
            default -> t % 3.7F < 0.14F ? 3 : beat < 10 ? 0 : beat % 2 == 0 ? 1 : 2;
        };
        int hop = mood == 2 ? -Math.round(Math.abs((float) Math.sin(t * 7)) * 5) : 0;
        Pz.round(g, x + 6, y + 50, 34, 6, 3, 0x30140A28);
        sprite(g, set[k], x, y + hop);
        if (mood == 5) for (int i = 0; i < 2; i++) {
            float z = Pz.frac(t * 0.4F + i * 0.5F);
            glyph(g, G_ZED, x + 36 + Math.round(z * 8), y + 14 - Math.round(z * 14), (int) (230 * (1 - z)) << 24 | 0xFFFFFF, 1);
        }
        if (mood == 4) glyph(g, G_BULB, x + 40, y + 2 + Math.round((float) Math.sin(t * 5)), 0xFFFFD23F);
    }

    /** Облачко с хвостиком вниз-влево; нижний левый угол — (x, y). */
    protected void bubble(GuiGraphics g, int x, int y, String s, float since, int max) {
        if (s.isEmpty()) return;
        List<String> lines = Pz.wrap(s, max - 14);
        int bw = 0;
        for (String l : lines) bw = Math.max(bw, com.retrotech.client.os.OsDraw.width(l, false));
        bw += 14;
        int bh = lines.size() * 10 + 7, pop = Math.round(4 * (1 - Pz.ease((t - since) / 0.2F)));
        y += pop;
        Pz.round(g, x - 1, y - bh - 1, bw + 2, bh + 2, 4, 0xFF4B2616);
        Pz.round(g, x, y - bh, bw, bh, 4, 0xFFFFFDF8);
        for (int i = 0; i < 4; i++) {
            Pz.box(g, x + 6 - 1, y + i, 6 - i + 1, 1, 0xFF4B2616);
            Pz.box(g, x + 6, y + i - 1, 5 - i, 1, 0xFFFFFDF8);
        }
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), x + 7, y - bh + 4 + i * 10, 0xFF4B3426);
    }

    /** Карточка итога: рожица, реплика, время и кнопки. Нижний край — у y. */
    protected void result(GuiGraphics g, int cx, int bottom, boolean win, String words, boolean record, long ms, long best, String extra, Runnable again) {
        if (hideCard) return;
        int cw = 256, ch = 62, x = Math.max(6, Math.min(w - cw - 6, cx - cw / 2)), y = bottom - ch;
        Pz.card(g, x, y, cw, ch, look);
        Pz.round(g, x + 7, y + 8, 28, 26, 4, win ? 0xFFFFD86A : 0xFFB7A9C4);
        Sprite face = FACE[win ? 6 : 5];
        sprite(g, face, x + 7 + (28 - face.w()) / 2, y + 8 + (26 - face.h()) / 2);
        text(g, words, x + 42, y + 8, look.ink(), true, cw - 62);
        int tx = x + 42;
        glyph(g, G_CLOCK, tx, y + 22, look.ink2());
        tx += 13 + Pz.clock(g, NUM_S, ms, tx + 13, y + 23, look.ink(), true) + 8;
        if (record) {
            String r = tr("os.retrotech.puzzle.record");
            int rw = com.retrotech.client.os.OsDraw.width(r, true) + 10;
            Pz.round(g, tx, y + 20, rw, 13, 6, Theme.mix(0xFFFFC93C, 0xFFFFEFA6, 0.5F + 0.5F * (float) Math.sin(t * 6)));
            text(g, r, tx + 5, y + 23, 0xFF7A4B00, true, rw);
        } else if (best > 0) {
            glyph(g, G_CUP, tx, y + 22, 0xFFE8A92A);
            tx += 12 + Pz.clock(g, NUM_S, best, tx + 12, y + 23, look.ink2(), true) + 8;
            text(g, extra, tx, y + 23, look.ink2(), false, x + cw - 8 - tx);
        } else text(g, extra, tx, y + 23, look.ink2(), false, x + cw - 8 - tx);
        int bw = (cw - 21) / 2;
        Pz.textButton(g, x + 7, y + ch - 23, bw, 17, tr("os.retrotech.puzzle.again"), G_AGAIN, look.accent(), over(x + 7, y + ch - 23, bw, 17));
        Pz.textButton(g, x + 14 + bw, y + ch - 23, bw, 17, tr("os.retrotech.puzzle.levels"), null, look.ink2(), over(x + 14 + bw, y + ch - 23, bw, 17));
        hit(x, y, cw, ch, null, () -> {});
        hit(x + 7, y + ch - 23, bw, 18, null, again);
        hit(x + 14 + bw, y + ch - 23, bw, 18, null, this::toMenu);
        Pz.iconButton(g, G_CROSS, x + cw - 17, y + 4, 13, look.ink2(), over(x + cw - 17, y + 4, 13, 13), false);
        hit(x + cw - 17, y + 4, 13, 13, null, () -> hideCard = true);
    }

    /** Конфетти: since — секунд с победы. */
    static void confetti(GuiGraphics g, int w, int h, float since) {
        if (since < 0 || since > 5) return;
        for (int i = 0; i < 70; i++) {
            float a = Pz.frac(i * 0.6180339F), b = Pz.frac(i * 0.7548776F), d = since - b * 0.9F;
            if (d < 0) continue;
            float x = a * w + (float) Math.sin(d * 3 + i) * 9, y = -8 + d * (70 + 60 * Pz.frac(i * 0.33F));
            if (y > h) continue;
            boolean flat = ((int) (d * 8 + i) & 1) == 0;
            Pz.box(g, Math.round(x), Math.round(y), flat ? 3 : 1, flat ? 2 : 3, SudokuTable.COLORS[i % 9]);
        }
    }

    // ------------------------------------------------------------------ ввод
    /** Нажатие мимо кнопок. */
    abstract boolean press(int mx, int my);

    @Override
    public boolean click(int mx, int my) {
        this.mx = mx;
        this.my = my;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit b = hits.get(i);
            if (in(b.x, b.y, b.w, b.h, mx, my)) {
                b.run.run();
                return true;
            }
        }
        return !menu && press(mx, my);
    }

    @Override
    public void drag(int mx, int my) {
        this.mx = mx;
        this.my = my;
    }

    @Override
    public boolean ownSounds() {
        return true;
    }

    @Override
    public boolean back() {
        if (menu) return false;
        toMenu();
        return true;
    }

    /** Стрелки и WASD → сдвиг {dx, dy} или null. */
    static int[] arrow(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> new int[] {-1, 0};
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> new int[] {1, 0};
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> new int[] {0, -1};
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> new int[] {0, 1};
            default -> null;
        };
    }
}
