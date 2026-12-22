package com.retrotech.client.puzzle;

import static com.retrotech.client.os.OsDraw.*;
import static com.retrotech.client.os.gen.CasualAtlas.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.PuzzleAtlas;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** «Сладкий ряд»: собирай по три, рыбки-ракеты съедают ряд, котята спят в коробках, сироп надо слизать. */
final class Sweets extends Play {
    private static Sweets it;
    private static final int N = SweetBoard.N, CELLS = SweetBoard.CELLS;
    private static final float SWAP = 0.15F, G = 62;
    static final int DAILY = -1;

    enum Phase { IDLE, SWAP, BACK, CLEAR, FALL, SHUFFLE, TREAT, DONE }

    SweetBoard b;
    int level;
    Phase phase = Phase.IDLE;
    private SweetLevels.Level info;
    private float phaseAt, idleAt, startAt, endAt = -9, clearEnd, fallEnd, shakeAt = -9;
    private List<SweetBoard.Event> events = List.of();
    private int next, sel = -1, swapA = -1, swapB = -1, boost = -1, stars, cx, cy, bx, by, cs, page = -1, cursor = -1, treats;
    private boolean won, secondUsed, parade, newBest;
    private int[] hint;
    /** Что видно сейчас: правила уже ушли вперёд, а сладости ещё лопаются. */
    private final byte[] seeItem = new byte[CELLS], seePower = new byte[CELLS], seeBox = new byte[CELLS], seeSyrup = new byte[CELLS];
    private final float[] made = new float[CELLS];
    // частицы: x, y, vx, vy, возраст, жизнь, размер, цвет
    private static final int MAX = 220;
    private final float[][] dots = new float[MAX][7];
    private final int[] dotColor = new int[MAX];
    private int dotCount;

    private record Beam(int kind, int cell, float at, int a) {}

    private record Pop(String text, float x, float y, float at, int color) {}

    private final List<Beam> beams = new ArrayList<>();
    private final List<Pop> pops = new ArrayList<>();
    static final int[] TINT = {0xFFF2455A, 0xFFFF8CC0, 0xFFFFDC6A, 0xFF86E6B8, 0xFF4E9CF2, 0xFFB47A5A, 0xFFB65CE0};

    private Sweets() {
        super("sweets", new Skin(0xFF8A3A5C, 0xFFFFFBF6, 0xFFFFFFFF, 0xFF6A2A48, 0xFFA86A88, 0xFFF2688E));
    }

    static Sweets get() {
        if (it == null) it = new Sweets();
        return it;
    }

    static void saveOpen() {
        if (it != null && !it.menu) it.save();
    }

    // ------------------------------------------------------------------ прогресс
    static int starsOf(int n) {
        String s = PuzzleStore.get("sweets.stars");
        return n < s.length() ? Math.max(0, Math.min(3, s.charAt(n) - '0')) : 0;
    }

    static int open() {
        int n = 0;
        while (n < SweetLevels.count() && starsOf(n) > 0) n++;
        return n;
    }

    static int allStars() {
        int k = 0;
        for (int i = 0; i < SweetLevels.count(); i++) k += starsOf(i);
        return k;
    }

    static int boosts(int k) {
        return (int) Math.max(0, Math.min(9, PuzzleStore.num("sweets.b" + k, 3 - k)));
    }

    // ------------------------------------------------------------------ партия
    void play(int n, boolean fresh) {
        begin();
        level = n;
        long day = PuzzleStore.today();
        info = n == DAILY ? SweetLevels.daily(day) : SweetLevels.get(n);
        b = new SweetBoard(info, n == DAILY ? day * 31 + 5 : System.nanoTime());
        String key = n == DAILY ? "d" + day : Integer.toString(n), s = PuzzleStore.get("sweets.save");
        secondUsed = false;
        if (!fresh && s.startsWith(key + ":")) {
            String[] p = s.split(":", 3);
            if (p.length == 3) {
                secondUsed = p[1].equals("1");
                if (!b.load(p[2])) b = new SweetBoard(info, System.nanoTime());
            }
        }
        won = parade = newBest = false;
        sel = boost = cursor = -1;
        hint = null;
        stars = treats = 0;
        endAt = -9;
        dotCount = 0;
        beams.clear();
        pops.clear();
        t = MineTable.now();
        startAt = idleAt = t;
        look();
        if (b.won() || b.moves <= 0) finish();
        else settle();
        speak(tr(level == DAILY ? "os.retrotech.sweets.say.daily" : n == 0 ? "os.retrotech.sweets.say.first" : "os.retrotech.sweets.say.start"));
    }

    /** Уровень из сохранения или −2. */
    private static int saved() {
        String s = PuzzleStore.get("sweets.save");
        int i = s.indexOf(':');
        if (i < 1) return -2;
        try {
            if (s.charAt(0) == 'd') return Long.parseLong(s.substring(1, i)) == PuzzleStore.today() ? DAILY : -2;
            return Integer.parseInt(s.substring(0, i));
        } catch (NumberFormatException e) {
            return -2;
        }
    }

    @Override
    protected void save() {
        if (b == null) return;
        flushMove();
        if (phase == Phase.DONE || b.won() || b.moves <= 0) {
            if (won || b.won()) reward();
            PuzzleStore.put("sweets.save", "");
        } else PuzzleStore.put("sweets.save", (level == DAILY ? "d" + PuzzleStore.today() : Integer.toString(level)) + ":" + (secondUsed ? 1 : 0) + ":" + b.save());
    }

    /** Досчитать ход, который ещё показывается: уходить можно в любой миг. */
    private void flushMove() {
        if (phase == Phase.DONE) return;
        if (phase == Phase.SWAP) b.swap(swapA, swapB);
        if (phase == Phase.SWAP || phase == Phase.CLEAR || phase == Phase.FALL) {
            b.fall();
            for (int i = 0; i < 100 && !b.clear().isEmpty(); i++) b.fall();
        }
        phase = Phase.IDLE;
        look();
    }

    @Override
    protected void forget() {
        b = null;
        page = -1;
    }

    private void look() {
        System.arraycopy(b.item, 0, seeItem, 0, CELLS);
        System.arraycopy(b.power, 0, seePower, 0, CELLS);
        System.arraycopy(b.box, 0, seeBox, 0, CELLS);
        System.arraycopy(b.syrup, 0, seeSyrup, 0, CELLS);
        java.util.Arrays.fill(made, -9);
    }

    private void go(Phase p) {
        phase = p;
        phaseAt = t;
    }

    /** Всё замерло: конец уровня, перемешать или ждать хода. */
    private void settle() {
        look();
        idleAt = t;
        hint = null;
        if (b.won() && !won) {
            won = true;
            speak(tr("os.retrotech.sweets.say.win"));
            treats = 0;
            PzSound.line();
            go(Phase.TREAT);
            return;
        }
        if (won) {
            go(Phase.TREAT);
            return;
        }
        if (b.moves <= 0) {
            finish();
            return;
        }
        if (b.best(false) == null) {
            b.shuffle();
            if (b.best(false) == null) {                             // такое поле не перемешать: начать уровень заново
                play(level, true);
                return;
            }
            toast(tr("os.retrotech.sweets.shuffle"));
            PzSound.shuffle();
            look();
            go(Phase.SHUFFLE);
            return;
        }
        go(Phase.IDLE);
    }

    private void finish() {
        go(Phase.DONE);
        endAt = t + 0.4F;
        cardHidden = false;
        if (won) {
            stars = secondUsed ? 1 : b.score >= info.star3() ? 3 : b.score >= info.star2() ? 2 : 1;
            reward();
            PzSound.win();
        } else {
            PzSound.wrong();
            speak(tr("os.retrotech.sweets.say.lost"));
        }
        PuzzleStore.put("sweets.save", "");
    }

    /** Звёзды и подарки за пройденный уровень — один раз. */
    private void reward() {
        if (stars == 0) stars = 1;
        if (level == DAILY) {
            if (PuzzleStore.daily("sweets", PuzzleStore.today()) == 0) gift(2);
            PuzzleStore.dailyDone("sweets", PuzzleStore.today(), Math.max(1, b.score));
            return;
        }
        int was = starsOf(level);
        if (stars > was) {
            StringBuilder s = new StringBuilder(PuzzleStore.get("sweets.stars"));
            while (s.length() <= level) s.append('0');
            s.setCharAt(level, (char) ('0' + stars));
            PuzzleStore.put("sweets.stars", s.toString());
            newBest = was > 0;
            if (stars == 3) gift(level % 3);
            else if (was == 0 && level % 5 == 4) gift(level / 5 % 3);
        }
    }

    private int given = -1;

    private void gift(int k) {
        PuzzleStore.put("sweets.b" + k, Math.min(9, boosts(k) + 1));
        given = k;
    }

    void second() {
        if (secondUsed || won || b == null) return;
        secondUsed = true;
        b.moves += 5;
        endAt = -9;
        PzSound.special();
        settle();
    }

    /** Попробовать обменять две клетки. */
    void swap(int p, int q) {
        if (phase != Phase.IDLE || b == null || b.moves <= 0 || b.won() || !SweetBoard.near(p, q) || b.solid(p) || b.solid(q)) return;
        sel = -1;
        hint = null;
        swapA = p;
        swapB = q;
        boolean ok = b.works(p, q);
        PzSound.swap(ok);
        go(ok ? Phase.SWAP : Phase.BACK);
    }

    private void use(int c) {
        if (b.moves <= 0 || b.won()) return;
        List<SweetBoard.Event> e = b.boost(boost, c);
        if (e.isEmpty()) return;
        PuzzleStore.put("sweets.b" + boost, Math.max(0, boosts(boost) - 1));
        boost = -1;
        show(e);
    }

    private void show(List<SweetBoard.Event> e) {
        events = new ArrayList<>(e);
        events.sort((x, y) -> Float.compare(x.at(), y.at()));
        next = 0;
        clearEnd = 0;
        for (SweetBoard.Event q : events) clearEnd = Math.max(clearEnd, q.at());
        clearEnd += 0.2F;
        go(Phase.CLEAR);
    }

    @Override
    protected void update() {
        if (b == null) {
            toMenu();
            return;
        }
        float p = t - phaseAt;
        switch (phase) {
            case SWAP -> {
                if (p < SWAP) break;
                b.swap(swapA, swapB);
                look();
                show(b.clear());
            }
            case BACK -> {
                if (p >= SWAP * 2) go(Phase.IDLE);
            }
            case CLEAR -> {
                while (next < events.size() && events.get(next).at() <= p) apply(events.get(next++));
                if (p < clearEnd) break;
                while (next < events.size()) apply(events.get(next++));
                fall();
            }
            case FALL -> {
                if (p < fallEnd) break;
                look();
                List<SweetBoard.Event> e = b.clear();
                if (e.isEmpty()) settle();
                else show(e);
            }
            case SHUFFLE -> {
                if (p > 0.6F) go(Phase.IDLE);
            }
            case TREAT -> {
                if (p < 0.09F) break;
                int c = b.treat();
                if (c >= 0) {
                    treats++;
                    look();
                    made[c] = t;
                    if (treats % 2 == 0 || b.moves < 3) PzSound.special();
                    burst(c, 5, TINT[b.item[c] - 1]);
                    phaseAt = t;
                    break;
                }
                if (p < 0.35F) break;
                List<SweetBoard.Event> e = b.parade();
                if (e.isEmpty()) finish();
                else show(e);
            }
            case IDLE -> {
                if (b.won() || b.moves <= 0) {                      // партию закрывали посреди хода
                    settle();
                    break;
                }
                if (hint == null && t - idleAt > 7) {
                    hint = b.best(true);
                    if (hint != null && t - idleAt > 7) speak(tr("os.retrotech.sweets.say.hint" + b.moves % 2));
                }
            }
            default -> {}
        }
        for (int i = dotCount - 1; i >= 0; i--) {                    // частицы
            float[] d = dots[i];
            d[4] += dt;
            if (d[4] >= d[5]) {
                dotCount--;
                float[] o = dots[dotCount];
                dots[dotCount] = d;
                dots[i] = o;
                dotColor[i] = dotColor[dotCount];
                continue;
            }
            d[3] += 190 * dt * (small ? 0.5F : 1);
            d[0] += d[2] * dt;
            d[1] += d[3] * dt;
        }
        beams.removeIf(q -> t - q.at > 0.45F);
        pops.removeIf(q -> t - q.at > 0.95F);
    }

    private void fall() {
        b.fall();
        look();
        int far = 0;
        for (int c = 0; c < CELLS; c++) far = Math.max(far, b.fell[c]);
        fallEnd = Math.max(0.16F, (float) Math.sqrt(2 * far / G) + 0.07F);
        go(Phase.FALL);
    }

    private float mx(int c) {
        return bx + c % N * cs + cs / 2F;
    }

    private float my(int c) {
        return by + c / N * cs + cs / 2F;
    }

    private void burst(int c, int n, int color) {
        for (int i = 0; i < n && dotCount < MAX; i++) {
            double a = Math.PI * 2 * (i + Math.random()) / n;
            float v = (small ? 24 : 48) * (0.5F + (float) Math.random());
            float[] d = dots[dotCount];
            d[0] = mx(c);
            d[1] = my(c);
            d[2] = (float) Math.cos(a) * v;
            d[3] = (float) Math.sin(a) * v - (small ? 20 : 44);
            d[4] = 0;
            d[5] = 0.35F + (float) Math.random() * 0.3F;
            d[6] = small ? 1 : 1 + (float) Math.random() * 2;
            dotColor[dotCount++] = i % 3 == 0 ? WHITE : color;
        }
    }

    private void apply(SweetBoard.Event e) {
        int c = e.cell();
        switch (e.kind()) {
            case SweetBoard.POP -> {
                seeItem[c] = seePower[c] = 0;
                burst(c, small ? 4 : 6, TINT[Math.max(1, e.a()) - 1]);
                if (next % 3 == 1) PzSound.eat(b.combo);
            }
            case SweetBoard.ROW, SweetBoard.COLUMN -> {
                beams.add(new Beam(e.kind(), c, t, 0));
                PzSound.fish();
            }
            case SweetBoard.BOOM -> {
                beams.add(new Beam(SweetBoard.BOOM, c, t, e.a()));
                shakeAt = t;
                PzSound.cake();
            }
            case SweetBoard.ZAP -> {
                beams.add(new Beam(SweetBoard.ZAP, c, t, e.b()));
                PzSound.zap(next % 8);
            }
            case SweetBoard.MAKE -> {
                seeItem[c] = (byte) (e.a() == SweetBoard.YARN ? SweetBoard.YARN : e.b());
                seePower[c] = (byte) (e.a() == SweetBoard.YARN ? 0 : e.a());
                made[c] = t;
                PzSound.special();
            }
            case SweetBoard.WAKE -> {
                seeBox[c] = 0;
                burst(c, 10, 0xFFE8AE70);
                beams.add(new Beam(SweetBoard.WAKE, c, t, c % 3));
                speak(tr("os.retrotech.sweets.say.wake" + c % 3));
                PzSound.meow();
            }
            case SweetBoard.CRACK -> {
                seeBox[c] = (byte) (e.b() == 1 ? 0 : seeBox[c] - 1);
                burst(c, 7, 0xFFE8AE62);
                PzSound.crack();
            }
            case SweetBoard.LICK -> {
                seeSyrup[c] = (byte) e.a();
                burst(c, 4, 0xFFFFC96A);
            }
            case SweetBoard.POINTS -> {
                pops.add(new Pop("+" + e.a(), mx(c), my(c), t, e.b() > 1 ? GOLD : WHITE));
                if (e.b() == 3) speak(tr("os.retrotech.sweets.say.combo"));
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ фон и меню
    @Override
    protected void scene(GuiGraphics g) {
        int u = small ? 160 : Math.max(0, (SCENE_W - w) / 2), v = Math.max(0, SCENE_H - h);
        blit(g, SHOP, 0, 0, w, h, u, v, w, h, SCENE_W, SCENE_H);
        if (!small) for (int x = -8; x < w; x += AWNING.w()) stretch(g, AWNING, x, -6, AWNING.w(), AWNING.h(), WHITE);
    }

    @Override
    protected int logo(GuiGraphics g, int x, int y, boolean draw) {
        Sprite s = tr("os.retrotech.puzzle.lang").equals("ru") ? W_SWEET_RU : W_SWEET_EN;
        float k = small ? 0.5F : 1;
        if (draw) stretch(g, s, x, y, s.w() * k, s.h() * k, WHITE);
        return Math.round(s.w() * k);
    }

    @Override protected Sprite[] host() { return HOST_CHEF; }
    @Override protected int tips() { return 5; }
    @Override protected List<Row> rows() { return List.of(); }

    /** Витрина с уровнями-печеньями. */
    @Override
    protected boolean ownMenu(GuiGraphics g) {
        int cols = small ? 4 : 5, rowsN = small ? 3 : 4, per = cols * rowsN, all = SweetLevels.count(), pages = (all + per - 1) / per, now = Math.min(all - 1, open());
        if (page < 0 || page >= pages) page = now / per;
        int sw = small ? 30 : 46, sh = small ? 36 : 44, gw = cols * sw, gh = rowsN * sh, gx = small ? 2 : w - gw - 26, gy = small ? 36 : (h - gh) / 2 + 18;
        int lw = logo(g, 0, 0, false);
        if (small) logo(g, (w - lw) / 2, 17, true);
        else {
            panel(g, gx - 12, gy - 12, gw + 24, gh + 18);
            round(g, gx + (gw - lw - 20) / 2, 6, lw + 20, 28, 6, skin.edge());
            round(g, gx + (gw - lw - 20) / 2 + 1, 7, lw + 18, 24, 5, 0xFFFFF6EE);
            logo(g, gx + (gw - lw) / 2, 8, true);
        }
        int save = saved();
        for (int i = 0; i < per; i++) {
            int n = page * per + i, r = i / cols, c = r % 2 == 0 ? i % cols : cols - 1 - i % cols;
            if (n >= all) break;
            int x = gx + c * sw + sw / 2, y = gy + r * sh + (small ? 14 : 14);
            if (i % cols < cols - 1 && n + 1 < all) for (int k = 0; k < 3; k++) box(g, x + (r % 2 == 0 ? 1 : -1) * ((small ? 14 : 16) + k * (small ? 1 : 5)) - 1, y - 1, small ? 1 : 2, 2, 0xFFE8A8C0);
            else if (n + 1 < all && r + 1 < rowsN) for (int k = 0; k < 2; k++) box(g, x - 1, y + (small ? 20 : 23) + k * 5, 2, 2, 0xFFE8A8C0);
            int st = starsOf(n);
            boolean can = n <= now, ov = can && over(x - 14, y - 14, 28, small ? 32 : 38), cur = n == now;
            float hop = cur ? 2 * Math.abs((float) Math.sin(t * 3)) : ov ? 1 : 0;
            pic(g, st > 0 ? NODE_DONE : can ? NODE_ON : NODE_OFF, x - 14, y - 14 - Math.round(hop));
            if (can) {
                Sprite[] d = n < 9 ? PuzzleAtlas.NUM_M : PuzzleAtlas.NUM_S;
                int nw = Pz.numWidth(d, n + 1);
                number(g, d, n + 1, x - nw / 2, y - d[0].h() / 2 - Math.round(hop), st > 0 ? WHITE : 0xFF7A4A28, true);
            } else pic(g, LOCK, x - LOCK.w() / 2, y - LOCK.h() / 2);
            if (can) for (int k = 0; k < 3; k++) pic(g, k < st ? STAR_S : STAR_N, x - 14 + k * 9 + (k == 1 ? 0 : 0), y + (small ? 11 : 13) + (k == 1 ? 2 : 0));
            if (n == save) pic(g, C_PLAY, x + 10, y - 13, 0xFF3DAA5C);
            int m = n;
            if (can) hit(x - 14, y - 14, 28, small ? 34 : 38, small ? null : tr("os.retrotech.sweets.level", n + 1), () -> play(m, false));
        }
        int k0 = page;
        if (small) {
            int y = h - 15;
            if (page > 0) button(g, 3, y, 18, 14, "", C_PREV, skin.accent(), true, () -> page = k0 - 1);
            if (page + 1 < pages) button(g, w - 21, y, 18, 14, "", C_NEXT, skin.accent(), true, () -> page = k0 + 1);
            boolean done = PuzzleStore.daily("sweets", PuzzleStore.today()) > 0;
            button(g, 23, y, 60, 14, tr("os.retrotech.sweets.today"), done ? C_CHECK : C_DAY, done ? 0xFF5AB88A : 0xFFFF9A3C, true, () -> play(DAILY, false));
            sound(g, 84, y - 1, 16, skin.ink());
            return true;
        }
        int lx = 8, side = gx - 28;
        panel(g, lx, 36, side, 52);
        text(g, tr("os.retrotech.sweets.stars"), lx + 8, 42, skin.ink2(), false, side - 12);
        pic(g, STAR_ON, lx + 8, 52);
        number(g, PuzzleAtlas.NUM_L, allStars(), lx + 28, 53, skin.ink(), true);
        text(g, "/ " + all * 3, lx + 34 + number(g, PuzzleAtlas.NUM_L, allStars(), 0, 0, 0, false), 57, skin.ink2());
        for (int k = 0; k < 3; k++) {
            pic(g, BOOST[k], lx + 8 + k * 36, 68 + (17 - BOOST[k].h()) / 2);
            text(g, "×" + boosts(k), lx + 25 + k * 36, 74, skin.ink());
        }
        boolean done = PuzzleStore.daily("sweets", PuzzleStore.today()) > 0;
        button(g, lx, 93, side, 22, tr("os.retrotech.sweets.day"), done ? C_CHECK : C_DAY, done ? 0xFF5AB88A : 0xFFFF9A3C, true, () -> play(DAILY, false));
        int days = PuzzleStore.dailyStreak("sweets");
        if (days > 1) textCentered(g, tr("os.retrotech.puzzle.days", days), lx + side / 2, 119, skin.ink(), false, side);
        int cx = lx + side / 2 - 23, cy = h - 76;
        host(g, 0, cx, cy);
        tip(g, cx, cy, side + 6);
        if (page > 0) button(g, gx - 10, h - 24, 24, 19, "", C_PREV, skin.accent(), true, () -> page = k0 - 1);
        if (page + 1 < pages) button(g, gx + gw - 14, h - 24, 24, 19, "", C_NEXT, skin.accent(), true, () -> page = k0 + 1);
        textCentered(g, tr("os.retrotech.sweets.part" + Math.min(2, page)), gx + gw / 2, h - 18, skin.ink(), true, gw - 60);
        sound(g, w - 22, 3, 17, skin.ink());
        return true;
    }

    private int tipNo;
    private float tipAt = -99;

    private void tip(GuiGraphics g, int cx, int cy, int max) {
        if (t - tipAt > 11) {
            tipAt = t;
            tipNo = (tipNo + 1) % tips();
        }
        bubble(g, tr("os.retrotech.sweets.tip." + tipNo), 6, cy + 12, max, cx + 24, tipAt);
        hit(cx, cy + 12, 46, 60, null, () -> tipAt = -99);
    }

    @Override
    protected void scrolled(double d) {
        if (menu && d != 0) page = Math.max(0, page + (d > 0 ? -1 : 1));
    }

    // ------------------------------------------------------------------ игра
    @Override
    protected void drawGame(GuiGraphics g) {
        if (b == null) return;
        int side = Math.min(120, w - 440 + 116), right = 70;
        cs = small ? 15 : Math.min(33, (h - 34) / N);
        bx = small ? 2 : side + 10 + (w - side - right - 16 - cs * N) / 2;
        by = small ? 28 : h - cs * N - 7;
        int shake = t - shakeAt < 0.25F ? Math.round((float) Math.sin(t * 70) * 2 * (1 - (t - shakeAt) / 0.25F)) : 0;
        bx += small ? 0 : shake;
        board(g);
        sweets(g);
        effects(g);
        if (small) pocket(g);
        else {
            left(g, side);
            right(g, w - right - 6, right);
        }
        ending(g);
    }

    private void board(GuiGraphics g) {
        int s = cs * N;
        if (!small) {
            round(g, bx - 6, by - 5, s + 13, s + 14, 5, 0x40783C50);
            round(g, bx - 7, by - 7, s + 14, s + 14, 5, 0xFF7A4420);
            round(g, bx - 6, by - 6, s + 12, s + 12, 5, 0xFFFFD594);
            for (int q = 0; q < s; q += 8) {
                box(g, bx + q + 1, by - 5, 6, 3, 0xFFE8AE62);
                box(g, bx + q + 1, by + s + 2, 6, 3, 0xFFE8AE62);
                box(g, bx - 5, by + q + 1, 3, 6, 0xFFE8AE62);
                box(g, bx + s + 2, by + q + 1, 3, 6, 0xFFE8AE62);
            }
        }
        box(g, bx - 2, by - 2, s + 4, s + 4, 0xFFA8627A);
        for (int c = 0; c < CELLS; c++) {
            int x = bx + c % N * cs, y = by + c / N * cs;
            if (b.hole[c]) {
                box(g, x, y, cs, cs, 0xFFF6C078);
                int q = cs > 20 ? 7 : 5;
                for (int j = 0; j + 1 < cs; j += q) for (int i = 0; i + 1 < cs; i += q) box(g, x + i + 1, y + j + 1, Math.min(q - 2, cs - i - 1), Math.min(q - 2, cs - j - 1), 0xFFE8AE62);
                continue;
            }
            box(g, x, y, cs, cs, (c % N + c / N) % 2 == 0 ? 0xFFFBE2E8 : 0xFFFFF6F0);
            if (seeSyrup[c] > 0) syrup(g, c, x, y);
        }
    }

    private boolean sticky(int c, int d) {
        int q = c + d;
        return q >= 0 && q < CELLS && SweetBoard.near(c, q) && seeSyrup[q] > 0;
    }

    private void syrup(GuiGraphics g, int c, int x, int y) {
        boolean l = sticky(c, -1), r = sticky(c, 1), u = sticky(c, -N), d = sticky(c, N);
        int e = 1, face = seeSyrup[c] > 1 ? 0xFFF0A23C : 0xFFFFC96A, edge = seeSyrup[c] > 1 ? 0xFFB8701E : 0xFFE8A04A;
        int x0 = l ? x : x + e, y0 = u ? y : y + e, x1 = r ? x + cs : x + cs - e, y1 = d ? y + cs : y + cs - e;
        box(g, x0, y0, x1 - x0, y1 - y0, edge);
        box(g, l ? x0 : x0 + 1, u ? y0 : y0 + 1, x1 - x0 - (l ? 0 : 1) - (r ? 0 : 1), y1 - y0 - (u ? 0 : 1) - (d ? 0 : 2), face);
        if (!u && cs > 20) box(g, x + 5, y + 3, 11, 1, 0xFFFFEFC0);
        if (!l && !u) box(g, x0, y0, 1, 1, 0xFFFBE2E8);
        if (!r && !u) box(g, x1 - 1, y0, 1, 1, 0xFFFBE2E8);
        if (!l && !d) box(g, x0, y1 - 1, 1, 1, 0xFFFBE2E8);
        if (!r && !d) box(g, x1 - 1, y1 - 1, 1, 1, 0xFFFBE2E8);
    }

    private Sprite sweet(int k, int p) {
        int z = small ? 1 : 0;
        if (k == SweetBoard.YARN) return YARN[z];
        return (p == SweetBoard.FISH_H ? FISH_H : p == SweetBoard.FISH_V ? FISH_V : p == SweetBoard.CAKE ? CAKE : SWEET)[z][k - 1];
    }

    private void sweets(GuiGraphics g) {
        float p = t - phaseAt;
        int z = small ? 1 : 0;
        if (boost >= 0 && cursorCell() >= 0) {                      // куда ударит помощник
            int c = cursorCell(), y = by + c / N * cs;
            float a = 0.35F + 0.2F * (float) Math.sin(t * 6);
            if (boost == 1) box(g, bx, y, cs * N, cs, alpha(0xFFFF6E9C, a));
            else box(g, bx + c % N * cs, y, cs, cs, alpha(0xFFFF6E9C, a));
        }
        for (int c = 0; c < CELLS; c++) {
            if (seeBox[c] != 0) {
                float x = bx + c % N * cs + cs / 2F, y = by + c / N * cs + cs / 2F;
                Sprite s = seeBox[c] > 10 ? WAFFLE[z][seeBox[c] - 11] : CRATE[z][seeBox[c] == 2 ? 3 : c % 3];
                pic(g, s, Math.round(x - s.w() / 2F), Math.round(y - s.h() / 2F));
                if (seeBox[c] < 10 && !small) {
                    float q = Pz.frac(t * 0.35F + c * 0.37F);
                    if (q < 0.6F) pic(g, PuzzleAtlas.G_ZED, x + 5 + q * 5, y - 10 - q * 8, alpha(0xFF6A5CD8, 1 - q / 0.6F));
                }
                continue;
            }
            int k = seeItem[c];
            if (k == 0) continue;
            Sprite s = sweet(k, seePower[c]);
            float x = bx + c % N * cs + cs / 2F, y = by + c / N * cs + cs / 2F, sc = 1;
            if ((phase == Phase.SWAP || phase == Phase.BACK) && (c == swapA || c == swapB)) {
                int o = c == swapA ? swapB : swapA;
                float q = phase == Phase.SWAP ? Pz.ease(p / SWAP) : p < SWAP ? Pz.ease(p / SWAP) * 0.6F : (1 - Pz.ease((p - SWAP) / SWAP)) * 0.6F;
                x += (o % N - c % N) * cs * q;
                y += (o / N - c / N) * cs * q;
                if (c == swapA) sc = 1 + 0.12F * (float) Math.sin(Math.PI * Math.min(1, q));
            } else if (phase == Phase.FALL) {
                if (b.fell[c] > 0) {
                    float d = Math.max(0, b.fell[c] - 0.5F * G * p * p);
                    y -= d * cs;
                    if (y < by - cs * 0.1F) {
                        if (y < by - cs * 0.9F) continue;           // выезжает из-под верхнего края поля
                        float in = Math.max(0.1F, 1 + (y - by) / cs);
                        mid(g, s, x, by + in * cs / 2F, in, WHITE);
                        continue;
                    }
                    if (d == 0) {
                        float land = p - (float) Math.sqrt(2F * b.fell[c] / G);
                        if (land < 0.07F) y -= Math.round(1.5F * (float) Math.sin(Math.PI * land / 0.07F));
                    }
                } else if (b.fresh[c]) sc = Math.max(0.05F, Anim.easeOutBack(p / 0.16F));
            } else if (phase == Phase.SHUFFLE) sc = 0.3F + 0.7F * Pz.ease(Math.max(0, p - 0.1F - c % N * 0.03F) / 0.25F);
            float born = t - made[c];
            if (born < 0.3F) sc *= 1 + 0.35F * (float) Math.sin(Math.PI * born / 0.3F);
            if (phase == Phase.IDLE && c == sel) sc *= 1 + 0.06F * (float) Math.sin(t * 9);
            if (seePower[c] != 0 || k == SweetBoard.YARN) y += (float) Math.sin(t * 4 + c) * (small ? 0.5F : 1.2F);
            if (hint != null && phase == Phase.IDLE && (c == hint[0] || c == hint[1]) && t % 1.6F < 0.7F) {
                int o = c == hint[0] ? hint[1] : hint[0];
                float q = (float) Math.sin(t % 1.6F / 0.7F * Math.PI) * 0.22F * cs;
                x += (o % N - c % N) * q;
                y += (o / N - c / N) * q;
            }
            if (sc == 1) pic(g, s, Math.round(x - s.w() / 2F), Math.round(y - s.h() / 2F));
            else mid(g, s, x, y, sc, WHITE);
            if (seePower[c] == SweetBoard.CAKE && !small && (int) (t * 9 + c) % 2 == 0) box(g, Math.round(x) - 1, Math.round(y - 14), 2, 2, 0xFFFFF6C8);
        }
        if (sel >= 0 && phase == Phase.IDLE) outline(g, sel, WHITE, 0xFFF2566E);
        if (cursor >= 0 && phase == Phase.IDLE && !small) outline(g, cursor, 0xFFFFF0A0, 0xFFE8922E);
    }

    private void outline(GuiGraphics g, int c, int in, int out) {
        int x = bx + c % N * cs, y = by + c / N * cs;
        Pz.frame(g, x - 1, y - 1, cs + 2, cs + 2, 1, out);
        Pz.frame(g, x, y, cs, cs, small ? 1 : 2, in);
    }

    private void effects(GuiGraphics g) {
        int s = cs * N;
        for (Beam q : beams) {
            float k = (t - q.at) / 0.45F, x = mx(q.cell), y = my(q.cell), a = Math.min(1, 2 * (1 - k)), go = Pz.ease(k * 1.5F) * s;
            if (q.kind == SweetBoard.ROW || q.kind == SweetBoard.COLUMN) {
                boolean row = q.kind == SweetBoard.ROW;
                float c0 = row ? x : y, lo = Math.max(row ? bx : by, c0 - go), hi = Math.min((row ? bx : by) + s, c0 + go);
                int[] col = {0xFFFFDC8C, 0xFFFFC85A, 0xFFFFE27A, 0xFFFFFFFF};
                for (int i = 0; i < 4; i++) {
                    float hh = cs * (0.42F - i * 0.1F) * a;
                    if (row) box(g, lo, y - hh, hi - lo, hh * 2, alpha(col[i], a * 0.85F));
                    else box(g, x - hh, lo, hh * 2, hi - lo, alpha(col[i], a * 0.85F));
                }
                float f = small ? 0.5F : 1;
                if (k < 0.8F) {
                    mid(g, FLY[row ? 0 : 2], row ? lo + 8 * f : x, row ? y : lo + 8 * f, f, alpha(WHITE, a));
                    mid(g, FLY[row ? 1 : 3], row ? hi - 8 * f : x, row ? y : hi - 8 * f, f, alpha(WHITE, a));
                }
            } else if (q.kind == SweetBoard.BOOM) {
                float r = cs * (q.a + 0.7F) * Pz.ease(k * 1.6F);
                int n = small ? 14 : 26;
                for (int i = 0; i < n; i++) {
                    double e = Math.PI * 2 * i / n;
                    float z = (small ? 3 : 6) * (1 - k);
                    box(g, x + (float) Math.cos(e) * r - z / 2, y + (float) Math.sin(e) * r - z / 2, z, z, alpha(i % 3 == 0 ? WHITE : i % 3 == 1 ? 0xFFFFB3D0 : 0xFFFFE27A, a));
                }
                if (k < 0.35F) round(g, Math.round(x - r * 0.7F), Math.round(y - r * 0.7F), Math.round(r * 1.4F), Math.round(r * 1.4F), 5, alpha(0xFFFFF6E0, 0.7F * (1 - k / 0.35F)));
            } else if (q.kind == SweetBoard.ZAP) {
                float x0 = mx(q.a), y0 = my(q.a);
                int n = 9;
                for (int i = 0; i <= n; i++) {
                    float f = i / (float) n, wob = (float) Math.sin(i * 2.4 + t * 40) * 3 * (small ? 0.4F : 1);
                    box(g, x0 + (x - x0) * f + wob, y0 + (y - y0) * f - wob, small ? 1 : 3, small ? 1 : 3, alpha(i % 2 == 0 ? WHITE : 0xFFFFA0D0, a * (k < 0.5F ? 1 : 0.5F)));
                }
            } else if (q.kind == SweetBoard.WAKE) {                  // котёнок выпрыгнул и убежал
                Sprite c = KITTEN[q.a];
                mid(g, c, x, y - (small ? 10 : 26) * (float) Math.sin(Math.PI * Math.min(1, k * 1.1F)) - k * 6, small ? 0.6F : 1, alpha(WHITE, a * 1.6F));
            }
        }
        for (int i = 0; i < dotCount; i++) {
            float[] d = dots[i];
            box(g, d[0], d[1], d[6], d[6], alpha(dotColor[i], 2 * (1 - d[4] / d[5])));
        }
        for (Pop q : pops) {
            float k = (t - q.at) / 0.95F, up = (small ? 8 : 16) * Pz.ease(k);
            int tw = width(q.text, true), x = Math.round(Math.max(3, Math.min(w - tw - 3, q.x - tw / 2F))), y = Math.round(q.y - 4 - up), a = alpha(0xFFA8325C, 3 * (1 - k)), c = alpha(q.color, 3 * (1 - k));
            if (k > 0.97F) continue;
            text(g, q.text, x + 1, y, a, true, 99);
            text(g, q.text, x - 1, y, a, true, 99);
            text(g, q.text, x, y + 1, a, true, 99);
            text(g, q.text, x, y - 1, a, true, 99);
            text(g, q.text, x, y, c, true, 99);
        }
    }

    private Sprite goalIcon(int k) {
        return k == SweetBoard.GOAL_CATS ? KITTEN[0] : k == SweetBoard.GOAL_SYRUP ? SYRUP : SWEET[0][k - 1];
    }

    private void left(GuiGraphics g, int side) {
        home(g, 44, 3, skin.ink());
        int gh = 20 + b.goalKind.length * 30;
        panel(g, 6, 26, side, gh);
        text(g, level == DAILY ? tr("os.retrotech.sweets.day") : tr("os.retrotech.sweets.level", level + 1), 13, 32, skin.accent(), true, side - 14);
        for (int i = 0; i < b.goalKind.length; i++) {
            int y = 43 + i * 30, k = b.goalKind[i], left = shown(i);
            Sprite s = goalIcon(k);
            pic(g, s, 24 - s.w() / 2, y + 13 - s.h() / 2);
            text(g, tr("os.retrotech.sweets.goal." + (k == 0 ? "cats" : k == 7 ? "syrup" : "eat")), 41, y + 3, skin.ink2(), false, side - 40);
            if (left == 0) {
                pic(g, C_CHECK, 41, y + 15, 0xFF3DAA5C);
                text(g, tr("os.retrotech.sweets.goal.done"), 51, y + 14, 0xFF3DAA5C, false, side - 50);
            } else {
                number(g, PuzzleAtlas.NUM_M, left, 41, y + 13, skin.ink(), true);
                int tx = 47 + number(g, PuzzleAtlas.NUM_M, left, 0, 0, 0, false);
                float q = 1 - left / (float) Math.max(1, b.goalAll[i]);
                box(g, tx, y + 16, side - tx - 2, 4, 0xFFEBD6E0);
                box(g, tx, y + 16, (side - tx - 2) * q, 4, skin.accent());
            }
        }
        int cx = 6 + side / 2 - 23, cy = h - 74;
        host(g, phase == Phase.DONE ? won ? 2 : 3 : won || t - lastWake() < 1 ? 2 : hint != null ? 1 : t - idleAt > 45 ? 4 : 0, cx, cy);
        if (spoke() < 4.5F && cy + 10 - 26 > 26 + gh) bubble(g, said(), 6, cy + 10, side + 2, cx + 24, t - spoke());
    }

    private float lastWake() {
        float m = -9;
        for (Beam q : beams) if (q.kind == SweetBoard.WAKE) m = Math.max(m, q.at);
        return m;
    }

    /** Сколько осталось по заданию — с учётом того, что ещё не лопнуло на экране. */
    private int shown(int i) {
        int n = b.goalLeft[i];
        if (phase == Phase.CLEAR) for (int e = next; e < events.size(); e++) {
            SweetBoard.Event q = events.get(e);
            int k = b.goalKind[i];
            if (q.kind() == SweetBoard.POP && k == q.a() || q.kind() == SweetBoard.WAKE && k == 0 || q.kind() == SweetBoard.LICK && k == 7) n++;
        }
        return Math.min(b.goalAll[i], n);
    }

    private float scoreShown;

    private void scoreBar(GuiGraphics g, int x, int y, int bw, int bh) {
        scoreShown += (b.score - scoreShown) * Math.min(1, dt * 8);
        if (Math.abs(b.score - scoreShown) < 3 || scoreShown > b.score) scoreShown = b.score;
        float full = info.star3() * 1.12F, k = Math.min(1, scoreShown / full);
        round(g, x, y, bw, bh, bh > 6 ? 4 : 2, 0xFF7A2C50);
        round(g, x + 1, y + 1, bw - 2, bh - 2, bh > 6 ? 3 : 1, 0xFFC86A8C);
        if (k > 0.02F) {
            round(g, x + 1, y + 1, Math.max(4, Math.round((bw - 2) * k)), bh - 2, bh > 6 ? 3 : 1, 0xFFFFC23A);
            box(g, x + 4, y + 2, Math.max(0, (bw - 2) * k - 7), 1, 0xFFFFE9A0);
        }
        float[] at = {0.02F, info.star2() / full, info.star3() / full};
        for (int i = 1; i < 3; i++) {
            Sprite s = small ? b.score >= at[i] * full ? STAR_S : STAR_N : b.score >= at[i] * full ? STAR_ON : STAR_OFF;
            pic(g, s, x + Math.round(bw * at[i]) - s.w() / 2, y + bh / 2 - s.h() / 2);
        }
    }

    private void right(GuiGraphics g, int x, int rw) {
        scoreBar(g, bx, by - 21, cs * N, 11);
        sound(g, w - 22, 3, 17, skin.ink());
        panel(g, x, 20, rw, 47);
        textCentered(g, tr("os.retrotech.sweets.moves"), x + rw / 2, 25, skin.ink2(), false, rw - 6);
        int nw = Pz.numWidth(PuzzleAtlas.NUM_L, b.moves);
        boolean few = b.moves <= 3 && !won;
        number(g, PuzzleAtlas.NUM_L, b.moves, x + (rw - nw) / 2, 37 - (few && t % 0.7F < 0.15F ? 1 : 0), few ? 0xFFE0304E : skin.accent(), true);
        textCentered(g, Tiles.group(b.score), x + rw / 2, 54, skin.ink2(), false, rw - 6);
        for (int k = 0; k < 3; k++) {
            int y = 70 + k * 37, n = boosts(k), q = k;
            boolean on = boost == k, can = n > 0 && !won;
            button(g, x + (rw - 40) / 2, y, 40, 32, "", null, on ? 0xFFFFC23A : can ? 0xFFFFB4CC : 0xFFE0D0DA, true, () -> {
                if (!can) toast(tr("os.retrotech.sweets.no_boost"));
                else if (phase == Phase.IDLE) boost = boost == q ? -1 : q;
            });
            mid(g, BOOST[k], x + rw / 2F, y + 14, 1, can ? WHITE : 0x80FFFFFF);
            round(g, x + rw / 2 + 11, y + 21, 13, 12, 4, skin.edge());
            round(g, x + rw / 2 + 12, y + 22, 11, 10, 4, 0xFFFFC23A);
            text(g, Integer.toString(n), x + rw / 2 + 15, y + 23, skin.ink());
            hit(x + (rw - 40) / 2, y, 40, 32, tr("os.retrotech.sweets.boost." + k), hits.remove(hits.size() - 1).run());
        }
        if (h > 285) button(g, x, h - 28, rw, 19, tr("os.retrotech.sweets.again"), C_AGAIN, 0xFFB48CF0, true, () -> play(level, true));
        else button(g, x, h - 26, rw, 19, tr("os.retrotech.sweets.again"), C_AGAIN, 0xFFB48CF0, true, () -> play(level, true));
        if (boost >= 0) {
            String s = tr("os.retrotech.sweets.aim." + boost);
            int tw = width(s, false) + 12;
            round(g, bx + (cs * N - tw) / 2, by - 4, tw, 14, 4, 0xF0241A36);
            textCentered(g, s, bx + cs * N / 2, by - 1, WHITE, false, cs * N);
        }
    }

    private void pocket(GuiGraphics g) {
        bar(g, 14);
        int x = 17;
        pic(g, C_PLAY, x, TOP + 5, skin.accent());
        x += 7 + number(g, PuzzleAtlas.NUM_S, b.moves, x + 7, TOP + 4, b.moves <= 3 ? 0xFFE0304E : skin.ink(), true);
        x = Math.max(x + 6, w - 3 - b.goalKind.length * 28);
        for (int i = 0; i < b.goalKind.length; i++) {
            int k = b.goalKind[i], n = shown(i), gx = w - 2 - (b.goalKind.length - i) * 28;
            Sprite s = k == 0 ? CRATE[1][0] : k == 7 ? SYRUP : SWEET[1][k - 1];
            float z = k == 7 ? 0.5F : 0.8F;
            mid(g, s, gx + 7, TOP + 7, z, WHITE);
            if (n == 0) pic(g, C_CHECK, gx + 15, TOP + 5, 0xFF3DAA5C);
            else number(g, PuzzleAtlas.NUM_S, n, gx + 15, TOP + 4, skin.ink(), true);
        }
        int y = by + cs * N + 1;
        box(g, 0, y, w, h - y, skin.face());
        scoreBar(g, 3, y + 3, 52, 6);
        for (int k = 0; k < 3; k++) {
            int bw = 20, xx = 60 + k * 21, n = boosts(k), q = k;
            boolean on = boost == k, can = n > 0 && !won;
            round(g, xx, y + 1, bw, 10, 3, on ? 0xFFFFC23A : can ? skin.accent() : 0xFFD0B8C4);
            pic(g, new Sprite[] {C_PAW, C_PIN, C_BALL}[k], xx + 2, y + (k == 0 ? 3 : 2), WHITE);
            number(g, PuzzleAtlas.NUM_S, n, xx + 12, y + 2, WHITE, true);
            hit(xx, y - 1, bw + 1, 13, null, () -> {
                if (!can) toast(tr("os.retrotech.sweets.no_boost"));
                else if (phase == Phase.IDLE) {
                    boost = boost == q ? -1 : q;
                    if (boost >= 0) toast(tr("os.retrotech.sweets.aim." + boost));
                }
            });
        }
    }

    private void ending(GuiGraphics g) {
        float intro = t - startAt;
        if (intro < 1.3F && phase == Phase.IDLE) {                  // какой уровень
            float a = Math.min(1, Math.min(intro / 0.2F, (1.3F - intro) / 0.3F));
            String s = level == DAILY ? tr("os.retrotech.sweets.day") : tr("os.retrotech.sweets.level", level + 1);
            int y = by + cs * N / 2 - 10, tw = width(s, true) + 26;
            if (a > 0.05F) {
                round(g, bx + (cs * N - tw) / 2, y, tw, 20, 5, alpha(0xF0F2566E, a));
                textCentered(g, s, bx + cs * N / 2, y + 6, alpha(WHITE, a), true, cs * N);
            }
        }
        if (endAt < 0 || t < endAt) return;
        float s = t - endAt;
        if (won) {
            confetti(g, w, h, s);
            boolean last = level + 1 >= SweetLevels.count(), day = level == DAILY;
            String gift = given >= 0 ? tr("os.retrotech.sweets.gift", tr("os.retrotech.sweets.boost." + given)) : "";
            card(g, s, tr(day ? "os.retrotech.sweets.won_day" : "os.retrotech.sweets.won"), new String[] {"", tr("os.retrotech.tiles.score", Tiles.group(b.score)), gift}, null,
                    tr(day || last ? "os.retrotech.puzzle.levels" : "os.retrotech.sweets.next"), () -> {
                        given = -1;
                        page = -1;
                        if (day || last) toMenu();
                        else play(level + 1, true);
                    }, tr("os.retrotech.sweets.again"), () -> {
                        given = -1;
                        play(level, true);
                    });
            if (!cardHidden) for (int i = 0; i < 3; i++) {          // звёзды над карточкой
                float k = (s - 0.25F - i * 0.22F) / 0.25F;
                if (k <= 0) continue;
                float z = (small ? 1.5F : 2.4F) * (k < 1 ? 1.7F - 0.7F * Pz.ease(k) : 1);
                mid(g, i < stars ? STAR_ON : STAR_OFF, w / 2F + (i - 1) * (small ? 27 : 44), h / 2F - (small ? 58 : 62) - (i == 1 ? 6 : 0), z, WHITE);
            }
        } else card(g, s, tr("os.retrotech.sweets.lost"), new String[] {tr(secondUsed ? "os.retrotech.sweets.lost_more" : "os.retrotech.sweets.lost_help")}, null,
                tr(secondUsed ? "os.retrotech.sweets.again" : "os.retrotech.sweets.five"), secondUsed ? () -> play(level, true) : this::second, tr(secondUsed ? "os.retrotech.puzzle.levels" : "os.retrotech.sweets.again"), secondUsed ? this::toMenu : () -> play(level, true));
    }

    // ------------------------------------------------------------------ ввод
    private int cell(int x, int y) {
        if (cs == 0 || x < bx || y < by || x >= bx + cs * N || y >= by + cs * N) return -1;
        return (y - by) / cs * N + (x - bx) / cs;
    }

    private int cursorCell() {
        return cell(mx, my);
    }

    private int from = -1;

    @Override
    protected void touch(int x, int y) {
        from = -1;
        if (phase != Phase.IDLE || b == null || b.moves <= 0 || b.won()) return;
        int c = cell(x, y);
        cursor = -1;
        idleAt = t;
        hint = null;
        if (c < 0) {
            sel = boost = -1;
            return;
        }
        if (boost >= 0) {
            use(c);
            return;
        }
        if (b.solid(c)) return;
        if (sel >= 0 && SweetBoard.near(sel, c)) {
            swap(sel, c);
            return;
        }
        from = c;
        sel = sel == c ? -1 : c;
        PzSound.note();
    }

    @Override
    protected void slide(int x, int y) {
        if (from < 0 || phase != Phase.IDLE || b == null) return;
        int dx = x - downX, dy = y - downY;
        if (Math.max(Math.abs(dx), Math.abs(dy)) < cs / 2) return;
        int fx = from % N, fy = from / N, a = from;
        from = -1;
        if (Math.abs(dx) > Math.abs(dy)) fx += dx > 0 ? 1 : -1;
        else fy += dy > 0 ? 1 : -1;
        if (fx >= 0 && fy >= 0 && fx < N && fy < N) swap(a, fy * N + fx);
    }

    @Override
    protected boolean rightClick(int x, int y) {
        sel = boost = -1;
        return true;
    }

    @Override
    protected boolean pressKey(int key, int mods) {
        if (b == null) return false;
        int[] d = PuzzleWindow.arrow(key);
        if (d != null && phase == Phase.IDLE) {
            if (cursor < 0) cursor = 27;
            else {
                int x = cursor % N + d[0], y = cursor / N + d[1];
                if (x < 0 || y < 0 || x >= N || y >= N) return true;
                int c = y * N + x;
                if (sel == cursor) swap(sel, c);
                else cursor = c;
            }
            idleAt = t;
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
            if (cursor >= 0 && phase == Phase.IDLE) {
                if (boost >= 0) use(cursor);
                else if (!b.solid(cursor)) sel = sel == cursor ? -1 : cursor;
            }
            return true;
        }
        return d != null;
    }
}
