package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Sprite;
import java.util.Arrays;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Партия сапёра «на столе»: поле, часы, анимация клеток, подсказка котика, рекорды. Один стол на компьютер и телефон —
 * начатое на одном доигрывается на другом.
 */
public final class MineTable implements MineField.Events {
    private static MineTable table;
    private static int epoch = -1;

    /** Стол текущего мира. */
    public static MineTable get() {
        if (table == null || epoch != PuzzleStore.epoch) {
            table = new MineTable();
            epoch = PuzzleStore.epoch;
        }
        return table;
    }

    private static final float GONE = 0.16F;
    static void saveOpen() {
        if (table != null && epoch == PuzzleStore.epoch) table.pause();
    }

    private final Random rnd = new Random();
    public MineField f;
    /** Когда (в секундах {@link #now()}) клетка раскрывается, получает флажок, взрывается. */
    private float[] openAt = {}, flagAt = {}, boomAt = {};
    private float movedAt, overAt, hintAt = -9, shakeAt = -9, winAt;
    MineLogic.Hint hint;
    /** Что говорит котик (ключ перевода и число) и с какого времени. */
    String say = "";
    int sayArg;
    float sayAt = -99;
    boolean record;
    /** Клетка под курсором, прижатая клетка и выбор с клавиатуры (−1 — нет). */
    int hover = -1, pressed = -1, cursor = -1;
    private int saved = -1, booms;
    private long lastNs, rest;
    private static final long T0 = System.nanoTime();

    /** Перемотка часов — только для проверок без игры. */
    static float ahead;

    static float now() {
        return (System.nanoTime() - T0) / 1e9F + ahead;
    }

    // ------------------------------------------------------------------ партии
    static String saveKey(int level) {
        return "mines." + MineField.LEVEL_IDS[level] + ".game";
    }

    /** Начатая партия уровня или null (вчерашнее «поле дня» уже не считается). */
    static MineField started(int level) {
        MineField g = MineField.load(PuzzleStore.get(saveKey(level)));
        return g == null || g.level != level || level == MineField.DAILY && g.day != PuzzleStore.today() ? null : g;
    }

    /** Сколько уже играли в начатую партию уровня, мс (−1 — нет такой). Не разбирает поле целиком. */
    static long startedMs(int level) {
        String s = PuzzleStore.get(saveKey(level));
        if (s.isEmpty()) return -1;
        String[] p = s.split(";", 5);
        try {
            return p.length < 5 || level == MineField.DAILY && Long.parseLong(p[2]) != PuzzleStore.today() ? -1 : Long.parseLong(p[3]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Продолжить уровень или начать новую партию. */
    void play(int level, boolean fresh) {
        MineField g = fresh ? null : started(level);
        if (g == null) {
            g = new MineField(level, level == MineField.DAILY ? PuzzleStore.today() : 0);
            PuzzleStore.put(saveKey(level), "");
        }
        set(g);
        if (level == MineField.DAILY) g.startDaily();
        saved = f.version;
        speak(g.phase == MineField.Phase.READY ? "start" : "", 0);
    }

    private void set(MineField g) {
        f = g;
        openAt = new float[g.n];
        flagAt = new float[g.n];
        boomAt = new float[g.n];
        Arrays.fill(openAt, -9);
        Arrays.fill(flagAt, -9);
        Arrays.fill(boomAt, 1e9F);
        g.events = this;
        hint = null;
        record = false;
        hover = pressed = cursor = -1;
        booms = 0;
        movedAt = now();
        overAt = 1e9F;
        lastNs = 0;
    }

    void close() {
        if (f != null) keep();
        f = null;
        hint = null;
        PuzzleStore.flush();
    }

    private void keep() {
        if (f.phase == MineField.Phase.PLAY) PuzzleStore.put(saveKey(f.level), f.save());
        saved = f.version;
    }

    /** Каждый кадр, пока поле на экране: часы, сохранение, звуки. */
    void tick() {
        long ns = System.nanoTime();
        long dt = lastNs == 0 ? 0 : ns - lastNs;
        lastNs = ns;
        PzSound.tick();
        PuzzleStore.tick();
        if (f == null) return;
        if (f.phase == MineField.Phase.PLAY && dt < 500_000_000L) {
            rest += dt;
            f.ms += rest / 1_000_000;
            rest %= 1_000_000;
        }
        if (f.version != saved) keep();
        float t = now();
        if (f.phase == MineField.Phase.LOST) {                     // хлопки идут вслед за вспышками
            int n = 0;
            for (int c = 0; c < f.n; c++) if (boomAt[c] <= t) n++;
            if (n > booms && t - popAt > 0.07F) {
                if (booms > 0) PzSound.pop(n);
                booms = n;
                popAt = t;
            }
        }
    }

    private float popAt;

    /** Партия стоит на экране, но её отложили (меню): в сохранение попадёт и время. */
    void pause() {
        if (f != null) {
            keep();
            lastNs = 0;
        }
        PuzzleStore.flush();
    }

    // ------------------------------------------------------------------ ходы
    private void moved() {
        movedAt = now();
        hint = null;
        if (!say.isEmpty() && !f.over()) speak("", 0);
    }

    void dig(int c) {
        if (f == null || f.over() || c < 0) return;
        int was = f.opened;
        if (f.state(c) == MineField.OPEN) {
            if (!f.chord(c)) return;
        } else if (f.state(c) == MineField.CLOSED) f.dig(c, PuzzleStore.on("mines.fair", true), rnd);
        else return;
        moved();
        after(was);
    }

    void flag(int c) {
        if (f == null || f.over() || c < 0 || f.phase == MineField.Phase.READY || f.state(c) == MineField.OPEN) return;
        f.flag(c);
        moved();
        PzSound.flag(f.state(c) == MineField.FLAG);
    }

    private void after(int was) {
        if (f.opened > was) {
            PzSound.dig(PuzzleStore.theme("mines"));
            PzSound.sweep(f.opened - was);
        }
        if (!f.over()) return;
        overAt = now();
        boolean win = f.phase == MineField.Phase.WON;
        record = new PuzzleStore.Stats("mines", MineField.LEVEL_IDS[f.level]).finish(win, f.ms, f.hints == 0);
        if (win && f.level == MineField.DAILY) PuzzleStore.dailyDone("mines", f.day, f.ms);
        PuzzleStore.put(saveKey(f.level), "");
        PuzzleStore.flush();
        if (win) PzSound.win();
        else {
            shakeAt = overAt;
            PzSound.boom();
        }
        speak(win ? record ? "record" : "win" + rnd.nextInt(3) : "lose" + rnd.nextInt(3), 0);
    }

    void askHint() {
        if (f == null || f.over()) return;
        MineLogic.Hint h = f.hint();
        if (h == null) return;
        hint = h;
        hintAt = now();
        if (h.why() != MineLogic.START) {
            f.hints++;
            f.version++;
        }
        PzSound.hint();
        speak(new String[] {"found", "pair", "rest", "cases", "risk", "feel", "flag", "start"}[h.why()], h.risk());
    }

    void speak(String key, int arg) {
        say = key;
        sayArg = arg;
        sayAt = now();
    }

    /** Реплика котика на языке игры или "" — молчит. */
    String words() {
        if (say.isEmpty() || f != null && !f.over() && hint == null && now() - sayAt > 9) return "";
        return tr("os.retrotech.mines.say." + say, sayArg);
    }

    /** Котик: 0 — спокоен, 1 — волнуется (клетку прижали), 2 — рад, 3 — в саже, 4 — думает, 5 — спит. */
    int mood() {
        if (f == null) return 0;
        if (f.phase == MineField.Phase.WON) return 2;
        if (f.phase == MineField.Phase.LOST) return 3;
        if (pressed >= 0) return 1;
        if (hint != null) return 4;
        return now() - movedAt > 40 ? 5 : 0;
    }

    /** Сколько секунд назад партия кончилась (меньше 0 — ещё идёт). */
    float sinceOver() {
        return f == null || !f.over() ? -1 : now() - overAt;
    }

    // ------------------------------------------------------------------ события поля
    @Override
    public void opened(int c, int step) {
        openAt[c] = now() + Math.min(step, 40) * 0.028F;
    }

    @Override
    public void flagged(int c, boolean on) {
        flagAt[c] = now();
    }

    @Override
    public void boom(int c, int step) {
        boomAt[c] = now() + (step == 0 ? 0 : 0.25F + step * 0.07F);
    }

    @Override
    public void won() {
        winAt = now() + 0.35F;
    }

    // ------------------------------------------------------------------ рисование
    /** Какой размер клетки влезает в место w x h (номер в {@link com.retrotech.client.os.gen.PuzzleAtlas#CELL}). */
    static int fitCell(int cols, int rows, int w, int h) {
        int k = CELL.length - 1;
        while (k > 0 && (cols * CELL[k] > w || rows * CELL[k] > h)) k--;
        return k;
    }

    private boolean seen(int c, float t) {
        return f.state(c) == MineField.OPEN && openAt[c] <= t;
    }

    /** Дрожь поля после взрыва, пикселей. */
    int shake() {
        float d = now() - shakeAt;
        return d > 0.4F ? 0 : Math.round((float) Math.sin(d * 70) * 3 * (1 - d / 0.4F));
    }

    /**
     * Поле с левым верхним углом (x, y) и клетками размера номер k. Видимая часть — прямоугольник (vx, vy, vw, vh):
     * клетки за ним не рисуются.
     */
    void draw(GuiGraphics g, int x, int y, int k, int theme, int vx, int vy, int vw, int vh) {
        int s = CELL[k];
        float t = now();
        Look look = LOOK[theme];
        int x0 = Math.max(0, (vx - x) / s), y0 = Math.max(0, (vy - y) / s), x1 = Math.min(f.w - 1, (vx + vw - 1 - x) / s), y1 = Math.min(f.h - 1, (vy + vh - 1 - y) / s);
        Sprite[] cl = CLOSED[theme][k], op = OPEN[theme][k];
        Sprite[] num = s >= 16 ? NUM_M : NUM_S;
        boolean lost = f.phase == MineField.Phase.LOST, won = f.phase == MineField.Phase.WON;
        // земля: закрытые и открытые клетки
        for (int cy = y0; cy <= y1; cy++)
            for (int cx = x0; cx <= x1; cx++) {
                int c = cy * f.w + cx, v = (cx * 7 + cy * 13 + cx * cy) % 11, px = x + cx * s, py = y + cy * s, odd = cx + cy & 1;
                boolean blown = lost && f.mine(c) && boomAt[c] <= t;
                if (seen(c, t) || blown) sprite(g, op[odd + (v % 3 == 0 ? 2 : 0)], px, py);
                else {
                    boolean down = !f.over() && (c == pressed && f.state(c) == MineField.CLOSED || pressed >= 0 && f.state(pressed) == MineField.OPEN && f.state(c) == MineField.CLOSED && near(c, pressed));
                    sprite(g, down ? op[odd] : cl[odd + (v == 3 ? 2 : 0)], px, py);
                    if (c == hover && !down && !f.over()) Pz.box(g, px, py, s, s, 0x40FFFFFF);
                }
            }
        // срезы и тени, цифры, флажки, бомбы
        for (int cy = y0; cy <= y1; cy++)
            for (int cx = x0; cx <= x1; cx++) {
                int c = cy * f.w + cx, px = x + cx * s, py = y + cy * s;
                boolean open = seen(c, t), blown = lost && f.mine(c) && boomAt[c] <= t;
                if (open || blown) {
                    if (cy > 0 && !flat(c - f.w, t, lost)) sprite(g, LIP[theme][k], px, py);
                    if (cx > 0 && !flat(c - 1, t, lost)) sprite(g, SHADE[theme][k], px, py);
                }
                if (open) {
                    float a = t - openAt[c];
                    int n = f.near(c);
                    if (n > 0) {
                        Sprite q = num[n];
                        Pz.scaled(g, q, px + (s - q.w() + 1) / 2, py + (s - q.h() + 1) / 2 + (s >= 16 ? 1 : 0), a < 0.12F ? 0.5F + a / 0.12F * 0.5F : 1, look.num()[n - 1]);
                    }
                    if (a < GONE) {                                 // клетка-крышка улетает
                        float q = a / GONE;
                        Pz.scaled(g, cl[cx + cy & 1], px, py - q * 5, 1 - q * 0.75F, (int) (255 * (1 - q * q)) << 24 | 0xFFFFFF);
                    }
                } else if (blown) {
                    if (c == f.hit) Pz.box(g, px, py, s, s, 0x80FF3B30);
                    Sprite b = BOMB[k][2];
                    sprite(g, b, px + (s - b.w()) / 2, py + (s - b.h()) / 2);
                } else if (f.state(c) == MineField.FLAG) {
                    float w = won ? t - winAt - (cx + cy) * 0.035F : -1;
                    if (w > 0) {                                     // победа: котобомба засыпает
                        Sprite b = BOMB[k][1];
                        float j = Math.min(1, w / 0.25F), up = (float) Math.sin(j * Math.PI) * 5;
                        Pz.scaled(g, b, px + (s - b.w()) / 2, py + (s - b.h()) / 2 - up, 0.5F + 0.5F * j, Pz.WHITE);
                        float z = Pz.frac(t * 0.5F + c * 0.37F);
                        if (j >= 1 && c % 3 == 0) glyph(g, G_ZED, px + s - 5 + Math.round(z * 3), py + 1 - Math.round(z * 7), (int) (220 * (1 - z)) << 24 | 0xFFFFFF);
                    } else {
                        Sprite q = FLAG[k];
                        float a = t - flagAt[c], drop = a < 0.16F ? (1 - a / 0.16F) * 7 : 0;
                        stretch(g, q, px + (s - q.w() + 1) / 2, py + (s - q.h()) / 2 - drop, q.w(), q.h(), Pz.WHITE);
                        if (lost && !f.mine(c)) Pz.centered(g, G_CROSS, px + s / 2, py + s / 2, 0xFFFF3B30);
                    }
                }
            }
        // вспышки — поверх всего
        if (lost) for (int cy = y0; cy <= y1; cy++)
            for (int cx = x0; cx <= x1; cx++) {
                int c = cy * f.w + cx;
                float a = t - boomAt[c];
                if (!f.mine(c) || a < 0 || a >= 0.3F) continue;
                Sprite b = BURST[k][Math.min(2, (int) (a / 0.1F))];
                sprite(g, b, x + cx * s + (s - b.w()) / 2, y + cy * s + (s - b.h()) / 2);
            }
        marks(g, x, y, s, t);
    }

    private boolean flat(int c, float t, boolean lost) {
        return seen(c, t) || lost && f.mine(c) && boomAt[c] <= t;
    }

    private boolean near(int a, int b) {
        return a != b && Math.abs(a % f.w - b % f.w) <= 1 && Math.abs(a / f.w - b / f.w) <= 1;
    }

    /** Рамки подсказки и клавиатурного выбора. */
    private void marks(GuiGraphics g, int x, int y, int s, float t) {
        if (hint != null) {
            int in = (int) (1.5F + 1.5F * (float) Math.sin((t - hintAt) * 6));
            for (int c : hint.mines()) mark(g, x, y, s, c, 0, 0xFFFF4F56);
            if (hint.a() >= 0) mark(g, x, y, s, hint.a(), 0, 0xFFFFC93C);
            if (hint.b() >= 0) mark(g, x, y, s, hint.b(), 0, 0xFFFFC93C);
            int c = hint.cell(), col = hint.why() == MineLogic.RISK ? 0xFFFF9500 : hint.why() == MineLogic.WRONG_FLAG ? 0xFFFF4F56 : 0xFF34E06A;
            Pz.box(g, x + c % f.w * s, y + c / f.w * s, s, s, col & 0xFFFFFF | 0x50000000);
            mark(g, x, y, s, c, 1 + in, col);
            if (hint.why() != MineLogic.WRONG_FLAG) Pz.centered(g, G_PAWS, x + c % f.w * s + s / 2, y + c / f.w * s + s / 2, Pz.WHITE);
        }
        if (cursor >= 0 && !f.over()) mark(g, x, y, s, cursor, 0, Pz.WHITE);
    }

    private void mark(GuiGraphics g, int x, int y, int s, int c, int out, int color) {
        int px = x + c % f.w * s - out, py = y + c / f.w * s - out, q = s + 2 * out;
        Pz.frame(g, px - 1, py - 1, q + 2, q + 2, 1, 0x70140A28);
        Pz.frame(g, px, py, q, q, s >= 16 ? 2 : 1, color);
    }

    /** Клетка под точкой или −1. */
    int cellAt(int x, int y, int s, int mx, int my) {
        if (f == null || mx < x || my < y) return -1;
        int cx = (mx - x) / s, cy = (my - y) / s;
        return cx >= f.w || cy >= f.h ? -1 : cy * f.w + cx;
    }

    /** Сдвинуть клавиатурный выбор. */
    void step(int dx, int dy) {
        if (f == null) return;
        if (cursor < 0) cursor = hint != null ? hint.cell() : f.h / 2 * f.w + f.w / 2;
        else cursor = Math.floorMod(cursor / f.w + dy, f.h) * f.w + Math.floorMod(cursor % f.w + dx, f.w);
    }
}
