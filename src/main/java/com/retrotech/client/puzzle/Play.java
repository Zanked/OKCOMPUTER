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

/**
 * Общее у «2048», «Сладкого ряда» и «Котынки»: одна и та же партия рисуется и в окне на компьютере, и на экране телефона
 * ({@link #small}). Здесь кнопки, меню, котик с облачком, карточка итога и касания; правила и поле — у каждой игры свои.
 */
abstract class Play {
    static final int WHITE = 0xFFFFFFFF, GOLD = 0xFFFFD23F, INK = 0xFF3A2A5C;
    protected static final int TOP = 13;

    record Hit(int x, int y, int w, int h, String tip, Runnable run) {}

    /** Строка меню: название, пояснение, значок, цвет, что написать справа (пусто — ничего) и начата ли партия. */
    record Row(String name, String sub, Sprite icon, int color, String right, boolean started, boolean done, Runnable run) {}

    /** Цвета игры: край, лицо и блик плашек, текст, второй текст, главный цвет кнопок. */
    record Skin(int edge, int face, int shine, int ink, int ink2, int accent) {}

    final String id;
    protected Skin skin;
    protected int w, h, mx = -99, my = -99;
    protected boolean small, menu = true, cardHidden;
    protected float t, dt;
    protected final List<Hit> hits = new ArrayList<>();
    private boolean down, dragging;
    protected int downX, downY;
    private float last = -1, pageAt = -9, toastAt = -9, sayAt;
    private String toast = "", say = "";
    private int epoch = PuzzleStore.epoch, tip;
    private List<Row> rows;

    Play(String id, Skin skin) {
        this.id = id;
        this.skin = skin;
    }

    // ------------------------------------------------------------------ что своё у каждой игры
    protected abstract void scene(GuiGraphics g);

    protected abstract void update();

    protected abstract void drawGame(GuiGraphics g);

    /** Название (картинкой): возвращает ширину. */
    protected abstract int logo(GuiGraphics g, int x, int y, boolean draw);

    protected abstract Sprite[] host();

    protected abstract List<Row> rows();

    /** Сколько реплик у котика в меню. */
    protected abstract int tips();

    /** Записать начатую партию. */
    protected abstract void save();

    /** Другой мир: забыть всё, что в памяти. */
    protected abstract void forget();

    protected void touch(int x, int y) {}

    protected void slide(int x, int y) {}

    protected void lift(int x, int y, boolean moved) {}

    protected boolean pressKey(int key, int mods) {
        return false;
    }

    protected boolean rightClick(int x, int y) {
        return false;
    }

    protected void scrolled(double d) {}

    /** Своё меню вместо общего; true — нарисовано. */
    protected boolean ownMenu(GuiGraphics g) {
        return false;
    }

    /** Дополнение под строками общего меню; возвращает высоту. */
    protected int extra(GuiGraphics g, int x, int y, int cw, boolean draw) {
        return 0;
    }

    // ------------------------------------------------------------------ жизнь
    private void check() {
        if (epoch == PuzzleStore.epoch) return;
        epoch = PuzzleStore.epoch;
        forget();
        menu = true;
        rows = null;
    }

    final void show() {
        check();
        rows = null;
        down = dragging = false;
        last = -1;
        pageAt = MineTable.now();
    }

    final void hide() {
        check();
        if (!menu) save();
        menu = true;
        rows = null;
        down = dragging = false;
        PuzzleStore.flush();
    }

    protected final void toMenu() {
        if (!menu) save();
        menu = true;
        rows = null;
        pageAt = MineTable.now();
    }

    protected final void begin() {
        PzSound.click();
        menu = false;
        cardHidden = false;
        say = "";
        pageAt = MineTable.now();
    }

    final void render(GuiGraphics g, int w, int h, int mx, int my, boolean small) {
        check();
        this.w = w;
        this.h = h;
        this.mx = mx;
        this.my = my;
        this.small = small;
        t = MineTable.now();
        dt = last < 0 ? 0 : Math.max(0, Math.min(0.1F, t - last));
        last = t;
        hits.clear();
        PuzzleStore.tick();
        PzSound.tick();
        if (!menu) update();
        scene(g);
        if (!menu) drawGame(g);
        else if (!ownMenu(g)) drawMenu(g);
        float in = (t - pageAt) / 0.18F;
        if (in < 1) box(g, 0, 0, w, h, (int) (150 * (1 - Pz.ease(in))) << 24 | skin.face & 0xFFFFFF);
        if (t - toastAt < 1.8F) drawToast(g);
        if (small) return;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit b = hits.get(i);
            if (!in(b.x, b.y, b.w, b.h, mx, my)) continue;
            if (b.tip != null) tooltip(g, b);
            break;
        }
    }

    private void tooltip(GuiGraphics g, Hit b) {
        String s = fit(b.tip, 190, false);
        int tw = width(s, false) + 10, x = Math.max(3, Math.min(w - tw - 3, b.x + b.w / 2 - tw / 2)), y = b.y + b.h + 4;
        if (y + 13 > h) y = b.y - 17;
        round(g, x, y, tw, 13, 3, 0xF0241A36);
        text(g, s, x + 5, y + 3, WHITE);
    }

    protected final void toast(String s) {
        toast = s;
        toastAt = MineTable.now();
    }

    private void drawToast(GuiGraphics g) {
        List<String> l = Pz.wrap(toast, small ? w - 26 : 220);
        int tw = 0, th = l.size() * 9 + 6;
        for (String s : l) tw = Math.max(tw, width(s, false));
        int x = (w - tw - 12) / 2, y = h - th - (small ? 26 : 16);
        round(g, x, y, tw + 12, th, 4, 0xEE241A36);
        for (int i = 0; i < l.size(); i++) textCentered(g, l.get(i), w / 2, y + 4 + i * 9, WHITE, false, w - 20);
    }

    // ------------------------------------------------------------------ рисование: всё из одной картинки, одним пакетом
    static void box(GuiGraphics g, float x, float y, float w, float h, int c) {
        stretch(g, PX, x, y, w, h, c);
    }

    static void round(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        int[] p = corner(r);
        int n = Math.min(p.length, h / 2);
        for (int i = 0; i < n; i++) {
            box(g, x + p[i], y + i, w - 2 * p[i], 1, c);
            box(g, x + p[i], y + h - 1 - i, w - 2 * p[i], 1, c);
        }
        box(g, x, y + n, w, h - 2 * n, c);
    }

    static void pic(GuiGraphics g, Sprite s, float x, float y) {
        stretch(g, s, x, y, s.w(), s.h(), WHITE);
    }

    static void pic(GuiGraphics g, Sprite s, float x, float y, int c) {
        stretch(g, s, x, y, s.w(), s.h(), c);
    }

    /** Картинка серединой в (cx, cy), в k раз больше. */
    static void mid(GuiGraphics g, Sprite s, float cx, float cy, float k, int c) {
        stretch(g, s, cx - s.w() * k / 2, cy - s.h() * k / 2, s.w() * k, s.h() * k, c);
    }

    static int alpha(int c, float a) {
        return (int) ((c >>> 24) * Math.max(0, Math.min(1, a))) << 24 | c & 0xFFFFFF;
    }

    /** Число цифрами set, тысячи — с просветом. */
    static int number(GuiGraphics g, Sprite[] set, long v, int x, int y, int c, boolean draw) {
        String s = Long.toString(Math.max(0, v));
        int cx = x, gap = set[0].h() >= 9 ? 3 : 2;
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) cx += gap;
            Sprite n = set[s.charAt(i) - '0'];
            if (draw) pic(g, n, cx, y, c);
            cx += n.w() + 1;
        }
        return cx - 1 - x;
    }

    static void numberRight(GuiGraphics g, Sprite[] set, long v, int rx, int y, int c) {
        number(g, set, v, rx - number(g, set, v, 0, 0, c, false), y, c, true);
    }

    protected final void panel(GuiGraphics g, int x, int y, int w, int h) {
        round(g, x + 1, y + 2, w, h, 5, 0x30140A28);
        round(g, x, y, w, h, 5, skin.edge);
        round(g, x + 1, y + 1, w - 2, h - 2, 4, skin.face);
        box(g, x + 5, y + 1, w - 10, 1, skin.shine);
    }

    protected final boolean over(int x, int y, int w, int h) {
        return in(x, y, w, h, mx, my);
    }

    protected final void hit(int x, int y, int w, int h, String tip, Runnable run) {
        hits.add(new Hit(x, y, w, h, tip, run));
    }

    /** Кнопка с подписью и значком. */
    protected final void button(GuiGraphics g, int x, int y, int w, int h, String label, Sprite icon, int color, boolean on, Runnable run) {
        boolean ov = on && over(x, y, w, h), press = ov && down;
        int c = !on ? Theme.mix(color, 0xFF8A8494, 0.65F) : ov ? Theme.mix(color, WHITE, 0.14F) : color, dy = press ? 1 : 0;
        round(g, x, y + 2, w, h - 1, 4, Theme.mix(c, 0xFF1A0E30, 0.55F));
        round(g, x, y + 2, w, h - 2, 4, Theme.mix(c, 0xFF1A0E30, 0.32F));
        round(g, x, y + dy, w, h - 2 - dy, 4, c);
        box(g, x + 3, y + dy, w - 6, 1, Theme.mix(c, WHITE, 0.45F));
        int iw = icon == null ? 0 : icon.w() + (label.isEmpty() ? 0 : 5), ink = Pz.on(c);
        String s = label.isEmpty() ? "" : fit(label, w - 4 - iw, width(label, true) <= w - 6 - iw);
        boolean bold = !s.isEmpty() && width(s, true) <= w - 6 - iw;
        int tx = x + (w - (s.isEmpty() ? 0 : width(s, bold)) - iw) / 2;
        if (icon != null) pic(g, icon, tx, y + dy + (h - 2 - icon.h()) / 2, ink);
        if (!s.isEmpty()) text(g, s, tx + iw, y + dy + (h - 2 - 7) / 2, ink, bold, w);
        hit(x, y, w, h, null, on ? run : () -> {});
    }

    /** Круглая кнопочка-значок без подписи. */
    protected final void icon(GuiGraphics g, Sprite s, int x, int y, int size, int ink, String tip, Runnable run) {
        float k = Anim.hover(x, y, 171, over(x, y, size, size));
        if (k > 0.02F) round(g, x, y, size, size, 4, ink & 0xFFFFFF | (int) (0x30 * k) << 24);
        pic(g, s, x + (size - s.w()) / 2, y + (size - s.h()) / 2, ink);
        hit(x, y, size, size, tip, run);
    }

    protected final void sound(GuiGraphics g, int x, int y, int size, int ink) {
        boolean on = PzSound.on();
        icon(g, on ? PuzzleAtlas.G_SPEAKER : PuzzleAtlas.G_MUTE, x, y, size, ink, tr(on ? "os.retrotech.puzzle.sound_on" : "os.retrotech.puzzle.sound_off"), () -> {
            PuzzleStore.flip("sound", true);
            PzSound.click();
        });
    }

    // ------------------------------------------------------------------ котик
    /** Настроения: 0 — спокоен, 1 — смотрит вверх, 2 — радуется, 3 — ой, 4 — спит. */
    protected final void host(GuiGraphics g, int mood, int x, int y) {
        int beat = (int) (t * 2.2F) % 14;
        int k = switch (mood) {
            case 1 -> 4;
            case 2 -> 5;
            case 3 -> 7;
            case 4 -> 6;
            default -> t % 3.7F < 0.14F ? 3 : beat < 10 ? 0 : beat % 2 == 0 ? 1 : 2;
        };
        int hop = mood == 2 ? -Math.round(Math.abs((float) Math.sin(t * 7)) * 5) : 0;
        round(g, x + 6, y + 66, 34, 6, 3, 0x30140A28);
        pic(g, host()[k], x, y + hop);
    }

    protected final void speak(String s) {
        say = s;
        sayAt = MineTable.now();
    }

    protected final float spoke() {
        return t - sayAt;
    }

    protected final String said() {
        return say;
    }

    /** Облачко; нижний край у y, хвостик вниз над точкой tx. */
    protected final void bubble(GuiGraphics g, String s, int x, int y, int max, int tx, float since) {
        if (s.isEmpty()) return;
        List<String> l = Pz.wrap(s, max - 12);
        int bw = 0;
        for (String q : l) bw = Math.max(bw, width(q, false));
        bw += 12;
        int bh = l.size() * 10 + 6;
        y += Math.round(4 * (1 - Pz.ease((t - since) / 0.2F)));
        tx = Math.max(x + 8, Math.min(x + bw - 8, tx));
        round(g, x - 1, y - bh - 1, bw + 2, bh + 2, 4, INK);
        round(g, x, y - bh, bw, bh, 4, 0xFFFFFDF8);
        for (int i = 0; i < 4; i++) {
            box(g, tx - 4 + i, y + i, 8 - i * 2, 1, INK);
            if (i < 3) box(g, tx - 3 + i, y + i - 1, 6 - i * 2, 1, 0xFFFFFDF8);
        }
        for (int i = 0; i < l.size(); i++) text(g, l.get(i), x + 6, y - bh + 4 + i * 10, INK);
    }

    // ------------------------------------------------------------------ меню
    private void drawMenu(GuiGraphics g) {
        if (rows == null) rows = rows();
        if (small) {
            pocketMenu(g);
            return;
        }
        int cw = 212, lw = logo(g, 0, 0, false), rh = 32, eh = extra(g, 0, 0, cw - 14, false), ch = 12 + rows.size() * rh + eh, block = 380, left = (w - block) / 2;
        int cx = left + block - cw, cy = Math.max(22, (h - ch) / 2 + 2);
        logo(g, Math.max(8, left + (block - cw - 10 - lw) / 2), Math.max(26, cy + 6), true);
        int catX = left + 20, catY = h - 80;
        host(g, 0, catX, catY);
        if (say.isEmpty() || spoke() > 12) {
            say = tr("os.retrotech." + id + ".tip." + tip);
            tip = (tip + 1) % tips();
            sayAt = t;
        }
        bubble(g, say, left - 4, catY + 8, 156, catX + 24, sayAt);
        hit(catX, catY + 10, 46, 60, null, () -> say = "");
        panel(g, cx, cy, cw, ch);
        int y = cy + 7;
        for (Row r : rows) {
            row(g, r, cx + 7, y, cw - 14, rh - 5);
            y += rh;
        }
        extra(g, cx + 7, y, cw - 14, true);
        sound(g, w - 22, 4, 17, skin.ink);
    }

    private void row(GuiGraphics g, Row r, int x, int y, int rw, int rh) {
        boolean ov = over(x, y, rw, rh);
        float k = Anim.hover(x, y, 173, ov);
        int face = Theme.mix(skin.face | 0xFF000000, skin.ink, 0.10F + 0.08F * k), yy = y - Math.round(k), is = rh - 6;
        round(g, x, y + 2, rw, rh - 1, 4, Theme.mix(face, 0xFF140A28, 0.4F));
        round(g, x, yy, rw, rh, 4, face);
        round(g, x + 3, yy + 3, is, is, 4, r.color);
        box(g, x + 6, yy + 3, is - 6, 1, Theme.mix(r.color, WHITE, 0.4F));
        mid(g, r.icon, x + 3 + is / 2F, yy + 3 + is / 2F, 1, WHITE);
        int tx = x + is + 9, right = x + rw - 6;
        if (!r.right.isEmpty() || r.started) {
            int tw = width(r.right, false), pw = tw + (r.started ? 16 : r.done ? 11 : 0);
            if (r.started) {
                round(g, right - pw, yy + rh / 2 - 7, pw, 13, 6, skin.accent);
                pic(g, C_PLAY, right - pw + 5, yy + rh / 2 - 3, Pz.on(skin.accent));
                text(g, r.right, right - tw - 3, yy + rh / 2 - 4, Pz.on(skin.accent));
            } else {
                text(g, r.right, right - tw, yy + rh / 2 - 4, skin.ink2);
                if (r.done) pic(g, C_CHECK, right - pw - 1, yy + rh / 2 - 3, 0xFF4AC868);
            }
            right -= pw + 4;
        }
        text(g, r.name, tx, yy + rh / 2 - 10, skin.ink, width(r.name, true) <= right - tx, right - tx);
        text(g, r.sub, tx, yy + rh / 2 + 1, skin.ink2, false, right - tx);
        hit(x, y - 1, rw, rh + 2, null, r.run);
    }

    private void pocketMenu(GuiGraphics g) {
        int lw = logo(g, 0, 0, false);
        logo(g, (w - lw) / 2, 18, true);
        int y = 52, rh = 25;
        for (Row r : rows) {
            boolean ov = over(5, y, w - 10, rh - 3);
            round(g, 5, y, w - 10, rh - 1, 4, skin.edge);
            round(g, 6, y + 1, w - 12, rh - 4, 3, ov ? Theme.mix(skin.face | 0xFF000000, skin.ink, 0.15F) : skin.face | 0xFF000000);
            round(g, 8, y + 3, 17, 17, 3, r.color);
            mid(g, r.icon, 16.5F, y + 11.5F, 1, WHITE);
            int right = w - 9, tw = width(r.right, false);
            if (r.started) pic(g, C_PLAY, right - 6, y + 13, skin.accent);
            else if (r.done) pic(g, C_CHECK, right - 8, y + 13, 0xFF4AC868);
            text(g, r.name, 29, y + 3, skin.ink, width(r.name, true) <= w - 40, w - 38);
            text(g, r.right.isEmpty() ? r.sub : r.right, 29, y + 13, skin.ink2, false, right - 38);
            hit(5, y - 1, w - 10, rh, null, r.run);
            y += rh;
        }
        extra(g, 6, y + 2, w - 12, true);
        sound(g, w - 19, h - 18, 16, skin.ink);
    }

    /** Полоса-шапка телефона: «назад» слева. */
    protected final void bar(GuiGraphics g, int bh) {
        box(g, 0, 0, w, TOP + bh, skin.face | 0xFF000000);
        box(g, 0, TOP + bh, w, 1, skin.edge);
        pic(g, C_LEFT, 5, TOP + (bh - 5) / 2, skin.ink);
        hit(0, TOP, 16, bh, null, this::toMenu);
    }

    /** Кнопка «в меню» возле кнопок окна. */
    protected final void home(GuiGraphics g, int x, int y, int ink) {
        icon(g, C_LEFT, x, y, 17, ink, tr("os.retrotech.puzzle.menu"), this::toMenu);
    }

    // ------------------------------------------------------------------ карточка итога
    /** Две кнопки и до трёх строк; since — секунд с конца. face — рожица или картинка сверху (может быть null). */
    protected final void card(GuiGraphics g, float since, String title, String[] lines, Sprite face, String a, Runnable ra, String b, Runnable rb) {
        if (cardHidden || since < 0) return;
        int cw = small ? w - 10 : 226, fw = face == null ? 0 : face.w() + 8;
        List<String> head = Pz.wrap(title, cw - (small ? 32 : 24) - (small ? 0 : fw)), body = new ArrayList<>();
        for (String s : lines) if (!s.isEmpty()) body.addAll(Pz.wrap(s, cw - 18 - (small ? 0 : fw)));
        int up = small && face != null ? face.h() + 4 : 0, ch = 14 + up + Math.max((head.size() + body.size()) * 10 + 4, small || face == null ? 0 : face.h()) + 22, x = (w - cw) / 2, y = (h - ch) / 2 + (small ? 6 : 4);
        float k = Pz.ease(since / 0.35F);
        box(g, 0, 0, w, h, (int) (110 * k) << 24 | 0x140A28);
        hit(0, 0, w, h, null, () -> {});
        y += Math.round((1 - k) * 40);
        panel(g, x, y, cw, ch);
        int tx = x + 9, ty = y + 9;
        if (face != null) {
            int hop = Math.round(Math.abs((float) Math.sin(t * 5)) * 2);
            pic(g, face, small ? (w - face.w()) / 2F : x + 9, ty - hop);
            if (small) ty += up;
            else tx += fw;
        }
        for (String s : head) {
            if (small) textCentered(g, s, w / 2, ty, skin.ink, true, cw - 6);
            else text(g, s, tx, ty, skin.ink, true, cw);
            ty += 10;
        }
        ty += 2;
        for (String s : body) {
            if (small) textCentered(g, s, w / 2, ty, skin.ink2, false, cw - 10);
            else text(g, s, tx, ty, skin.ink2, false, cw);
            ty += 10;
        }
        int e = small ? 5 : 7, bw = (cw - 3 * e) / 2, by = y + ch - 25;
        button(g, x + e, by, bw, 19, a, null, skin.accent, true, ra);
        button(g, x + 2 * e + bw, by, bw, 19, b, null, 0xFF8A7CB0, true, rb);
        icon(g, C_CLOSE, x + cw - 16, y + 3, 13, skin.ink2, null, () -> cardHidden = true);
    }

    static void confetti(GuiGraphics g, int w, int h, float since) {
        PuzzleWindow.confetti(g, w, h, since);
    }

    // ------------------------------------------------------------------ касания и мышь
    private Hit find(int x, int y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit b = hits.get(i);
            if (in(b.x, b.y, b.w, b.h, x, y)) return b;
        }
        return null;
    }

    /** Нажали; true — это было в игре (окно не перетаскивать). */
    final boolean press(int x, int y) {
        check();
        mx = downX = x;
        my = downY = y;
        down = true;
        dragging = false;
        Hit b = find(x, y);
        if (b != null) {
            if (!small) {
                down = false;
                b.run.run();
            }
            return true;
        }
        if (!small && y < 22) {                                       // пустое место заголовка — окно: его тащат и разворачивают
            down = false;
            return false;
        }
        if (menu) return false;
        touch(x, y);
        return true;
    }

    final void move(int x, int y) {
        if (!down) return;
        mx = x;
        my = y;
        if (Math.abs(x - downX) > 3 || Math.abs(y - downY) > 3) dragging = true;
        if (!menu || small) slide(x, y);
    }

    final void release(int x, int y) {
        if (!down) return;
        down = false;
        mx = x;
        my = y;
        Hit b = small ? find(downX, downY) : null;
        if (b != null) {
            if (in(b.x - 3, b.y - 3, b.w + 6, b.h + 6, x, y)) b.run.run();
        } else lift(x, y, dragging);
    }

    protected final boolean holding() {
        return down;
    }

    final boolean right(int x, int y) {
        return !menu && find(x, y) == null && rightClick(x, y);
    }

    final boolean key(int key, int mods) {
        check();
        return !menu && pressKey(key, mods);
    }

    final boolean back() {
        if (menu) return false;
        toMenu();
        return true;
    }
}
