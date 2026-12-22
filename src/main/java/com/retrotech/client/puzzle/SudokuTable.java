package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.PuzzleAtlas.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;

/** Партия судоку «на столе»: доска, выбор клетки, пометки, анимация, подсказка котика. Один стол на компьютер и телефон. */
public final class SudokuTable {
    private static SudokuTable table;
    private static int epoch = -1;

    public static SudokuTable get() {
        if (table == null || epoch != PuzzleStore.epoch) {
            table = new SudokuTable();
            epoch = PuzzleStore.epoch;
        }
        return table;
    }

    static void saveOpen() {
        if (table != null && epoch == PuzzleStore.epoch) table.pause();
    }

    private final Random rnd = new Random();
    public SudokuGame g;
    /** Новая задача собирается в фоне, чтобы кадр не дёрнулся. */
    private CompletableFuture<SudokuGame> making;
    int sel = 40, hover = -1;
    boolean pencil;
    private final float[] putAt = new float[81], waveAt = new float[81], shakeAt = new float[81];
    private float movedAt, overAt, hintAt;
    SudokuLogic.Hint hint;
    String say = "";
    float sayAt = -99;
    boolean record;
    private int saved = -1;
    private long lastNs, rest;

    // ------------------------------------------------------------------ партии
    static String saveKey(int level) {
        return "sudoku." + SudokuGame.LEVEL_IDS[level] + ".game";
    }

    private static SudokuGame started(int level) {
        SudokuGame s = SudokuGame.load(PuzzleStore.get(saveKey(level)));
        return s == null || s.level != level || level == SudokuGame.DAILY && s.day != PuzzleStore.today() ? null : s;
    }

    /** Сколько уже играли в начатую партию, мс (−1 — нет такой). */
    static long startedMs(int level) {
        String s = PuzzleStore.get(saveKey(level));
        if (s.isEmpty()) return -1;
        String[] p = s.split(";", 5);
        try {
            return p.length < 5 || level == SudokuGame.DAILY && Long.parseLong(p[2]) != PuzzleStore.today() ? -1 : Long.parseLong(p[3]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    void play(int level, boolean fresh) {
        SudokuGame s = fresh ? null : started(level);
        g = null;
        hint = null;
        say = "";
        if (s != null) {
            set(s);
            return;
        }
        PuzzleStore.put(saveKey(level), "");
        long day = level == SudokuGame.DAILY ? PuzzleStore.today() : 0;
        Random r = new Random(rnd.nextLong());
        making = CompletableFuture.supplyAsync(() -> SudokuGame.create(level, day, r));
    }

    private void set(SudokuGame s) {
        g = s;
        making = null;
        float t = MineTable.now();
        for (int c = 0; c < 81; c++) putAt[c] = t + 0.05F + (c / 9 + c % 9) * 0.022F;   // цифры появляются волной
        Arrays.fill(waveAt, -9);
        Arrays.fill(shakeAt, -9);
        hint = null;
        record = false;
        pencil = false;
        sel = 40;
        hover = -1;
        movedAt = t;
        overAt = 1e9F;
        lastNs = 0;
        saved = s.version;
    }

    boolean making() {
        return making != null;
    }

    private void keep() {
        if (!g.won) PuzzleStore.put(saveKey(g.level), g.save());
        saved = g.version;
    }

    void pause() {
        if (g != null) {
            keep();
            lastNs = 0;
        }
        PuzzleStore.flush();
    }

    void close() {
        if (g != null) keep();
        g = null;
        making = null;
        hint = null;
        PuzzleStore.flush();
    }

    void tick() {
        long ns = System.nanoTime(), dt = lastNs == 0 ? 0 : ns - lastNs;
        lastNs = ns;
        PzSound.tick();
        PuzzleStore.tick();
        if (making != null && making.isDone()) {
            SudokuGame s = null;
            try {
                s = making.join();
            } catch (RuntimeException ignored) {
                // не получилось — ниже просто соберём ещё раз прямо здесь
            }
            set(s != null ? s : SudokuGame.create(SudokuLogic.EASY, 0, rnd));
        }
        if (g == null) return;
        if (!g.won && dt < 500_000_000L) {
            rest += dt;
            g.ms += rest / 1_000_000;
            rest %= 1_000_000;
        }
        if (g.version != saved) keep();
    }

    // ------------------------------------------------------------------ ходы
    static boolean checks() {
        return PuzzleStore.on("sudoku.check", true);
    }

    static boolean pictures() {
        return PuzzleStore.on("sudoku.cats", false);
    }

    boolean over() {
        return g != null && g.won;
    }

    private void moved() {
        movedAt = MineTable.now();
        hint = null;
        say = "";
    }

    void select(int c) {
        if (g == null || c < 0) return;
        if (sel != c) movedAt = MineTable.now();
        sel = c;
    }

    void step(int dx, int dy) {
        select(Math.floorMod(sel / 9 + dy, 9) * 9 + Math.floorMod(sel % 9 + dx, 9));
    }

    /** Нажали цифру d: поставить или, если включён карандаш, пометить. */
    void press(int d, boolean note) {
        if (g == null || g.won || d < 1 || d > 9) return;
        int c = sel;
        if (g.given(c)) {
            shakeAt[c] = MineTable.now();
            return;
        }
        if (note) {
            if (g.note(c, d)) {
                moved();
                PzSound.note();
            }
            return;
        }
        int was = g.closedBy(c);
        if (!g.put(c, d)) return;
        moved();
        putAt[c] = MineTable.now();
        if (g.value(c) == 0) {
            PzSound.note();
            return;
        }
        if (checks() && g.wrong(c)) {
            shakeAt[c] = MineTable.now();
            PzSound.wrong();
            return;
        }
        PzSound.put();
        landed(c, was);
    }

    /** Цифра встала: закрылись дома — волна по ним, закрылось всё — победа. */
    private void landed(int c, int was) {
        float t = MineTable.now();
        if (g.won) {
            overAt = t;
            for (int k = 0; k < 81; k++) waveAt[k] = t + 0.1F + dist(k, c) * 0.06F;
            record = new PuzzleStore.Stats("sudoku", SudokuGame.LEVEL_IDS[g.level]).finish(true, g.ms, g.hints == 0);
            if (g.level == SudokuGame.DAILY) PuzzleStore.dailyDone("sudoku", g.day, g.ms);
            PuzzleStore.put(saveKey(g.level), "");
            PuzzleStore.flush();
            PzSound.win();
            say = record ? "record" : "win" + rnd.nextInt(3);
            sayAt = t;
            return;
        }
        int now = g.closedBy(c) & ~was;
        if (now == 0) return;
        for (int k = 0; k < 81; k++) {
            boolean in = (now & 1) != 0 && k / 9 == c / 9 || (now & 2) != 0 && k % 9 == c % 9 || (now & 4) != 0 && SudokuLogic.box(k) == SudokuLogic.box(c);
            if (in) waveAt[k] = t + dist(k, c) * 0.05F;
        }
        PzSound.line();
    }

    private static float dist(int a, int b) {
        int dx = a % 9 - b % 9, dy = a / 9 - b / 9;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    void erase() {
        if (g != null && g.erase(sel)) {
            moved();
            PzSound.note();
        }
    }

    void undo() {
        if (g != null && g.undo()) {
            moved();
            PzSound.note();
        }
    }

    void fillNotes() {
        if (g != null && g.fillNotes()) {
            moved();
            PzSound.note();
        }
    }

    /** Подсказка: первый раз котик объясняет, второй — ставит цифру сам. */
    void askHint() {
        if (g == null || g.won) return;
        if (hint != null) {
            SudokuLogic.Hint h = hint;
            int was = g.closedBy(h.cell());
            g.accept(h);
            moved();
            sel = h.cell();
            putAt[h.cell()] = MineTable.now();
            PzSound.put();
            landed(h.cell(), was);
            return;
        }
        hint = g.hint();
        if (hint == null) return;
        sel = hint.cell();
        hintAt = movedAt = MineTable.now();
        g.hints++;
        g.version++;
        PzSound.hint();
    }

    float hintAt() {
        return hintAt;
    }

    void dropHint() {
        moved();
    }

    // ------------------------------------------------------------------ котик
    /** 0 — спокоен, 2 — рад, 4 — думает, 5 — спит. */
    int mood() {
        if (g == null) return making != null ? 4 : 0;
        if (g.won) return 2;
        if (hint != null) return 4;
        return MineTable.now() - movedAt > 60 ? 5 : 0;
    }

    float sinceOver() {
        return g == null || !g.won ? -1 : MineTable.now() - overAt;
    }

    private static String name(int d) {
        return pictures() ? tr("os.retrotech.sudoku.pic." + d) : Integer.toString(d);
    }

    private static String names(int bits) {
        StringBuilder b = new StringBuilder();
        int left = Integer.bitCount(bits);
        for (int d = 1; d <= 9; d++) {
            if ((bits >> d - 1 & 1) == 0) continue;
            if (!b.isEmpty()) b.append(left == 1 ? " " + tr("os.retrotech.sudoku.and") + " " : ", ");
            b.append(name(d));
            left--;
        }
        return b.toString();
    }

    private Object said;
    private String text = "";

    String words() {
        if (hint == null) return say.isEmpty() ? "" : tr("os.retrotech.sudoku.say." + say);
        if (said != hint) {                                       // собрать один раз, а не каждый кадр
            said = hint;
            String key = new String[] {"naked", "box", "row", "col", "locked", "pair", "pair", "triple", "triple", "xwing", "xywing", "mistake", "luck"}[hint.tech()];
            String to = name(hint.digit());
            text = hint.tech() >= SudokuLogic.LOCKED && hint.tech() <= SudokuLogic.XY_WING ? tr("os.retrotech.sudoku.why." + key, names(hint.digits()), to)
                    : tr("os.retrotech.sudoku.why." + key, to);
        }
        return text;
    }

    // ------------------------------------------------------------------ доска
    /** Сторона доски с клетками по s: тонкие линии внутри клеток, толстые — между квадратами. */
    static int side(int s) {
        return 9 * s + 2 * (s >= 20 ? 2 : 1) + 1;
    }

    private static int at(int i, int s) {
        return i * s + i / 3 * (s >= 20 ? 2 : 1) + 1;
    }

    static int cellAt(int x, int y, int s, int mx, int my) {
        for (int c = 0; c < 81; c++) if (in(x + at(c % 9, s), y + at(c / 9, s), s, s, mx, my)) return c;
        return -1;
    }

    void draw(GuiGraphics gr, int x, int y, int s, int theme) {
        Look k = LOOK[theme];
        float t = MineTable.now();
        int side = side(s);
        boolean night = theme == 3, pics = pictures();
        int paper = theme == 4 ? 0xFFFFFFFF : k.panel(), paper2 = theme == 4 ? 0xFFEDEDED : Theme.mix(k.panel(), k.panel2(), 0.55F);
        int thin = Theme.mix(paper2, k.ink(), night ? 0.22F : 0.16F), thick = theme == 4 ? 0xFF101010 : night ? k.frameHi() : theme == 1 ? 0xFF6BAFCB : k.frameLo();
        int peer = Theme.mix(paper, k.accent(), night ? 0.16F : 0.10F), same = Theme.mix(paper, k.accent(), night ? 0.42F : 0.30F), pick = Theme.mix(paper, k.accent(), night ? 0.62F : 0.50F);
        Pz.box(gr, x, y, side, side, thin);
        int look = g == null ? 0 : g.value(sel);
        // клетки
        for (int c = 0; c < 81; c++) {
            int px = x + at(c % 9, s), py = y + at(c / 9, s), v = g == null ? 0 : g.value(c);
            int bg = (SudokuLogic.box(c) & 1) == 0 ? paper : paper2;
            if (g != null && !g.won) {
                if (SudokuLogic.sees(c, sel) && c != sel) bg = Theme.mix(bg, peer, 0.75F);
                if (look != 0 && v == look && c != sel) bg = same;
                if (hint != null) bg = hintColor(c, bg, paper);
                if (c == sel) bg = hint != null ? Theme.mix(paper, 0xFF34C46A, night ? 0.35F : 0.28F) : pick;
                if (c == hover && c != sel) bg = Theme.mix(bg, k.accent(), 0.12F);
            }
            float w = t - waveAt[c];
            if (w > 0 && w < 0.45F) bg = Theme.mix(bg, theme == 4 ? 0xFFFFFF80 : k.accent(), 0.75F * (float) Math.sin(w / 0.45F * Math.PI));
            Pz.box(gr, px, py, s - 1, s - 1, bg);
        }
        // жирные линии и кант
        int d = s >= 20 ? 2 : 1;
        for (int i = 1; i < 3; i++) {
            int p = at(i * 3, s) - d - 1 + (d == 1 ? 0 : 0);
            Pz.box(gr, x + p, y, d + 1, side, thick);
            Pz.box(gr, x, y + p, side, d + 1, thick);
        }
        if (g == null) return;
        // цифры и пометки
        Sprite[] num = s >= 20 ? NUM_L : NUM_S, pic = s >= 20 ? ICON : TILE;
        for (int c = 0; c < 81; c++) {
            int px = x + at(c % 9, s), py = y + at(c / 9, s), v = g.value(c), q = s - 1;
            float a = t - putAt[c], sh = t - shakeAt[c], w = t - waveAt[c];
            if (a < 0) continue;
            if (sh < 0.35F) px += Math.round((float) Math.sin(sh * 55) * 2 * (1 - sh / 0.35F));
            if (w > 0 && w < 0.45F) py -= Math.round((float) Math.sin(w / 0.45F * Math.PI) * (s >= 20 ? 4 : 2));
            if (v != 0) {
                boolean bad = checks() ? g.wrong(c) : g.clash(c) && !g.given(c);
                float z = a < 0.16F ? 0.4F + 0.6F * Pz.ease(a / 0.16F) : 1;
                if (pics) {
                    Sprite i = pic[v - 1];
                    if (bad) Pz.box(gr, px, py, q, q, 0x70FF3B30);
                    else if (g.given(c)) Pz.box(gr, px + 1, py + q - (s >= 20 ? 3 : 2), q - 2, 1, Theme.alpha(k.ink(), 90));
                    Pz.scaled(gr, i, px + (q - i.w() + 1) / 2, py + (q - i.h()) / 2, z, Pz.WHITE);
                } else {
                    int ink = bad ? 0xFFE5303C : g.given(c) ? k.ink() : theme == 4 ? 0xFF0000E0 : night ? 0xFF7DE8FF : Theme.mix(k.accent(), 0xFF1A0E30, 0.18F);
                    Sprite n = num[v];
                    if (bad && s >= 20) Pz.box(gr, px + 5, py + q - 4, q - 10, 1, 0xFFE5303C);
                    Pz.scaled(gr, n, px + (q - n.w() + 1) / 2, py + (q - n.h() + 1) / 2, z, ink);
                }
            } else if (hint == null || c != hint.cell()) {
                int m = g.notes(c);
                for (int n = 1; n <= 9; n++) {
                    if ((m >> n - 1 & 1) == 0) continue;
                    int cx = (n - 1) % 3, cy = (n - 1) / 3;
                    boolean lit = n == look;
                    int ink = lit ? k.accent() : k.ink2();
                    if (s >= 20) {
                        int step = q / 3, ox = px + (q - step * 3) / 2 + cx * step, oy = py + (q - step * 3) / 2 + cy * step;
                        if (pics) sprite(gr, MINI[n - 1], ox + (step - 5) / 2, oy + (step - 5) / 2);
                        else glyph(gr, NUM_T[n], ox + (step - 3) / 2 + (step - 3 & 1), oy + (step - 5) / 2 + (step - 5 & 1), ink);
                    } else {                                          // на телефоне — точка на своём месте, цветная в «котиках»
                        Pz.box(gr, px + 1 + cx * 3 + (q - 10) / 2, py + 1 + cy * 3 + (q - 10) / 2, 2, 2, pics ? COLORS[n - 1] : ink);
                    }
                }
            }
        }
        if (hint != null) {
            int px = x + at(hint.cell() % 9, s), py = y + at(hint.cell() / 9, s), q = s - 1;
            float p = 0.55F + 0.35F * (float) Math.sin((t - hintAt) * 6);
            Pz.frame(gr, px, py, q, q, s >= 20 ? 2 : 1, 0xFF34C46A);
            if (hint.tech() != SudokuLogic.MISTAKE) {
                Sprite n = pics ? pic[hint.digit() - 1] : num[hint.digit()];
                glyph(gr, n, px + (q - n.w() + 1) / 2, py + (q - n.h() + (pics ? 0 : 1)) / 2, (int) (p * 255) << 24 | (pics ? 0xFFFFFF : night ? 0x7DFFA8 : 0x138A40));
            }
        }
    }

    /** Цвета картинок 1..9 — для точек-пометок и кнопок. */
    static final int[] COLORS = {0xFFF08020, 0xFFF0608E, 0xFF2F86E8, 0xFF58AEDC, 0xFF868CA2, 0xFFE0A21E, 0xFFE03550, 0xFF3FA856, 0xFF8656E0};

    private int hintColor(int c, int bg, int paper) {
        for (int l : hint.look()) if (l == c) return Theme.mix(paper, 0xFFFFC93C, 0.55F);
        int u = hint.unit();
        if (u >= 0) for (int l : SudokuLogic.UNIT[u]) if (l == c) return Theme.mix(bg, 0xFFFFC93C, 0.22F);
        return bg;
    }
}
