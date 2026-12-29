package com.retrotech.client.english;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.EnglishArt;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Основа «Котоглиша»: кнопки, абзацы, полоски, котик и касания — одни и те же в окне на компьютере и на экране телефона
 * ({@link #small}). Списки едут плавно и останавливаются на целой строке.
 */
abstract class Ui {
    static final int WHITE = 0xFFFFFFFF, FISH = 0xFFF29A1F, WARM = 0xFFFF7A5C;

    record Hit(int x, int y, int w, int h, Runnable run) {}

    int w, h, mx = -99, my = -99;
    boolean small;
    float t, dt;
    private float last = -1;
    private final List<Hit> hits = new ArrayList<>();
    private boolean down;
    private int downX, downY;
    private String tip;
    private int tipX, tipY;
    private static final long T0 = System.nanoTime();
    private static final Map<String, List<String>> WRAPS = new LinkedHashMap<>(128, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<String>> e) {
            return size() > 700;
        }
    };

    static float now() {
        return (System.nanoTime() - T0) / 1e9F;
    }

    // ------------------------------------------------------------------ кадр
    final void begin(int w, int h, int mx, int my, boolean small) {
        this.w = w;
        this.h = h;
        this.mx = mx;
        this.my = my;
        this.small = small;
        t = now();
        dt = last < 0 ? 0 : Math.max(0, Math.min(0.1F, t - last));
        last = t;
        hits.clear();
        tip = null;
        top0 = -9999;
        top1 = 9999;
    }

    /** Границы прокручиваемого списка: за ними ничего не рисуется и не нажимается. */
    private int top0 = -9999, top1 = 9999;

    final void window(GuiGraphics g, int x, int y, int w, int h) {
        clip(g, x, y, w, h);
        top0 = y;
        top1 = y + h;
    }

    final void windowEnd(GuiGraphics g) {
        unclip(g);
        top0 = -9999;
        top1 = 9999;
    }

    /** Шаг плавной прокрутки: at мягко догоняет строку to. */
    final float glide(float at, float to) {
        at += (to - at) * (1 - (float) Math.exp(-dt * 18));
        return Math.abs(to - at) < 0.03F ? to : at;
    }

    final void end(GuiGraphics g) {
        if (tip == null) return;
        List<String> l = wrap(tip, small ? 104 : 190, false);
        int tw = 0;
        for (String s : l) tw = Math.max(tw, width(s, false));
        tw += 10;
        int th = l.size() * 9 + 5, x = Math.max(2, Math.min(w - tw - 2, tipX - tw / 2)), y = tipY - th - 3;
        if (y < 2) y = tipY + 13;
        rect(g, x, y, tw, th, 3, 0xF0282830);
        for (int i = 0; i < l.size(); i++) text(g, l.get(i), x + 5, y + 4 + i * 9, WHITE);
    }

    // ------------------------------------------------------------------ касания
    final void hit(int x, int y, int w, int h, Runnable run) {
        int y0 = Math.max(y, top0), y1 = Math.min(y + h, top1);
        if (y1 > y0) hits.add(new Hit(x, y0, w, y1 - y0, run));
    }

    final boolean over(int x, int y, int w, int h) {
        return my >= top0 && my < top1 && in(x, y, w, h, mx, my);
    }

    final boolean pressed(int x, int y, int w, int h) {
        return down && in(x, y, w, h, downX, downY) && over(x, y, w, h);
    }

    private Hit at(int x, int y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit b = hits.get(i);
            if (in(b.x, b.y, b.w, b.h, x, y)) return b;
        }
        return null;
    }

    /** true — под пальцем что-то есть (окно тогда не тащим). */
    final boolean press(int x, int y) {
        down = true;
        downX = mx = x;
        downY = my = y;
        return at(x, y) != null;
    }

    final void move(int x, int y) {
        if (small && down && Math.abs(y - downY) > 8) {                      // на телефоне списки листают пальцем
            scroll(y > downY ? 1 : -1);
            downY = y;
            downX = -999;
        }
        mx = x;
        my = y;
    }

    final void release(int x, int y) {
        if (!down) return;
        down = false;
        if (downX == -999) return;
        Hit a = at(downX, downY);
        if (a != null && in(a.x - 3, a.y - 3, a.w + 6, a.h + 6, x, y)) a.run.run();
    }

    final boolean holding() {
        return down;
    }

    abstract void scroll(double d);

    // ------------------------------------------------------------------ текст
    static List<String> wrap(String s, int max, boolean bold) {
        String key = (bold ? "b" : "n") + max + s;
        List<String> l = WRAPS.get(key);
        if (l != null) return l;
        l = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        for (String q : s.split(" ")) {
            while (width(q, bold) > max && q.length() > 4) {               // слово длиннее строки — перенос после гласной
                if (!b.isEmpty()) {
                    l.add(b.toString());
                    b.setLength(0);
                }
                int n = q.length() - 2;
                while (n > 3 && (width(q.substring(0, n) + "-", bold) > max || "аеёиоуыэюяaeiouy".indexOf(Character.toLowerCase(q.charAt(n - 1))) < 0 || "ьъй".indexOf(q.charAt(n)) >= 0)) n--;
                while (width(q.substring(0, n) + "-", bold) > max && n > 2) n--;
                l.add(q.substring(0, n) + "-");
                q = q.substring(n);
            }
            String next = b.isEmpty() ? q : b + " " + q;
            if (!b.isEmpty() && width(next, bold) > max) {
                l.add(b.toString());
                b.setLength(0);
                b.append(q);
            } else {
                b.setLength(0);
                b.append(next);
            }
        }
        l.add(b.toString());
        WRAPS.put(key, l);
        return l;
    }

    static int lines(String s, int max, boolean bold) {
        return wrap(s, max, bold).size();
    }

    /** Абзац; возвращает нижний край. */
    final int para(GuiGraphics g, String s, int x, int y, int max, int color, boolean bold) {
        bold = bold && bold(s);
        for (String q : wrap(s, max, bold)) {
            text(g, q, x, y, color, bold, max + 4);
            y += 9;
        }
        return y;
    }

    final int paraC(GuiGraphics g, String s, int cx, int y, int max, int color, boolean bold) {
        bold = bold && bold(s);
        for (String q : wrap(s, max, bold)) {
            textCentered(g, q, cx, y, color, bold, max + 4);
            y += 9;
        }
        return y;
    }

    /** Заголовок: крупно, если помещается в одну строку, иначе обычным жирным. */
    final int title(GuiGraphics g, String s, int x, int y, int max, int color, boolean center) {
        int tw = width(s, false) * 2;
        if (tw <= max) {
            big(g, s, center ? x - tw / 2 : x, y, color);
            return y + 20;
        }
        return (center ? paraC(g, s, x, y + 1, max, color, true) : para(g, s, x, y + 1, max, color, true)) + 3;
    }

    /** Вдвое крупнее и чуть жирнее: вторая копия сдвинута на полпикселя шрифта — «ш», «ж» и «ф» не слипаются. */
    static void big(GuiGraphics g, String s, int x, int y, int color) {
        for (int i = 0; i < 2; i++) {
            g.pose().pushPose();
            g.pose().translate(x + i, y, 0);
            g.pose().scale(2, 2, 1);
            text(g, s, 0, 0, color, false, 9999);
            g.pose().popPose();
        }
    }

    /** Жирным шрифтом игры эти буквы сливаются в пятно — такие строки пишем обычным. */
    static boolean bold(String s) {
        for (int i = 0; i < s.length(); i++) if ("шщжфюмыШЩЖФЮМЫmwMW".indexOf(s.charAt(i)) >= 0) return false;
        return true;
    }

    static int titleH(String s, int max) {
        return width(s, false) * 2 <= max ? 20 : lines(s, max, bold(s)) * 9 + 4;
    }

    /** Английский текст, где по любому знакомому слову можно подсмотреть перевод. */
    final int english(GuiGraphics g, String s, int x, int y, int max, int color, boolean center) {
        for (String q : wrap(s, max, false)) {
            int cx = center ? x - width(q, false) / 2 : x;
            text(g, q, cx, y, color, false, max + 4);
            int at = cx;
            for (String token : q.split(" ")) {
                int tw = width(token, false);
                if (over(at, y - 1, tw, 10)) {
                    Course.Word word = lookup(token);
                    if (word != null) {
                        for (int i = 0; i < tw - 1; i += 3) fill(g, at + i, y + 9, 2, 1, Theme.ACCENT);
                        tip = word.en() + " — " + word.ru();
                        tipX = at + tw / 2;
                        tipY = y;
                    }
                }
                at += tw + width(" ", false);
            }
            y += 10;
        }
        return y;
    }

    final void tooltip(String s, int x, int y) {
        tip = s;
        tipX = x;
        tipY = y;
    }

    private static final Map<String, Course.Word> FOUND = new HashMap<>();

    /** Слово курса по форме из текста: cats → cat, played → play, running → run. */
    static Course.Word lookup(String token) {
        String s = token.toLowerCase(Locale.ROOT).replaceAll("^[^a-z]+|[^a-z]+$", "");
        if (s.length() < 2) return null;
        if (FOUND.containsKey(s)) return FOUND.get(s);
        Map<String, Course.Word> all = Course.get().byName;
        Course.Word r = all.get(s);
        String[][] ends = {{"'s", ""}, {"s", ""}, {"es", ""}, {"ies", "y"}, {"ed", ""}, {"d", ""}, {"ied", "y"}, {"ing", ""}, {"ing", "e"}, {"er", ""}, {"est", ""}, {"ly", ""}};
        for (int i = 0; r == null && i < ends.length; i++)
            if (s.endsWith(ends[i][0]) && s.length() > ends[i][0].length() + 2) {
                String root = s.substring(0, s.length() - ends[i][0].length()) + ends[i][1];
                r = all.get(root);
                int n = root.length();
                if (r == null && n > 3 && root.charAt(n - 1) == root.charAt(n - 2)) r = all.get(root.substring(0, n - 1));
            }
        FOUND.put(s, r);
        return r;
    }

    // ------------------------------------------------------------------ кусочки интерфейса
    final void button(GuiGraphics g, int x, int y, int w, int h, String label, int color, boolean on, Runnable run) {
        boolean soft = color == Theme.CONTROL;
        int c = !on ? Theme.CONTROL : color;
        float k = on ? Anim.hover(x, y, 311 + w, over(x, y, w, h)) : 0;
        c = Theme.mix(c, soft ? Theme.CONTROL2 : WHITE, k * (soft ? 0.7F : 0.12F));
        if (on && pressed(x, y, w, h)) c = Theme.mix(c, 0xFF000000, 0.14F);
        pill(g, x, y, w, h, c);
        textCentered(g, label, x + w / 2, y + (h - 7) / 2, !on ? Theme.TEXT3 : soft ? Theme.TEXT : WHITE, false, w - 6);
        if (on) hit(x, y, w, h, () -> {
            Snd.click();
            run.run();
        });
    }

    static void pill(GuiGraphics g, int x, int y, int w, int h, int c) {
        rect(g, x, y, w, h, h / 2, c);
    }

    final void bar(GuiGraphics g, int x, int y, int w, int h, float k, int color) {
        pill(g, x, y, w, h, Theme.CONTROL);
        k = Math.max(0, Math.min(1, k));
        if (k > 0) pill(g, x, y, Math.max(h, Math.round(w * k)), h, color);
    }

    /** Карточка-ответ: выбранная — с рамкой цвета. */
    final void option(GuiGraphics g, int x, int y, int w, int h, int mark) {
        boolean ov = mark == 0 && over(x, y, w, h);
        int edge = mark == 0 ? ov ? Theme.TEXT3 : Theme.CONTROL2 : mark;
        rect(g, x, y, w, h, 5, edge);
        rect(g, x + 1, y + 1, w - 2, h - 2 - (mark == 0 && !pressed(x, y, w, h) ? 1 : 0), 4, mark == 0 ? Theme.CARD : Theme.mix(mark, Theme.CARD, Theme.dark ? 0.72F : 0.88F));
    }

    static void pic(GuiGraphics g, Sprite s, int x, int y) {
        stretch(g, s, x, y, s.w(), s.h(), WHITE);
    }

    /** Кадр кота: (x, y) — точка между задними лапами. */
    static void cat(GuiGraphics g, EnglishArt.Fr f, int x, int y) {
        stretch(g, f.s(), x + f.dx(), y + f.dy(), f.s().w(), f.s().h(), WHITE);
    }

    static void shade(GuiGraphics g, int x, int y, int r) {
        int c = Theme.dark ? 0x38000000 : 0x1E1E2A50, n = Math.max(2, r / 9);
        for (int k = -n; k <= n; k++) {
            int m = (int) (r * Math.sqrt(1 - k * k / ((n + 0.5) * (n + 0.5))));
            fill(g, x - m, y + k, 2 * m, 1, c);
        }
    }

    /** Котик в движении: size 0 — большой, 1 — средний, 2 — для телефона. */
    final void cat(GuiGraphics g, int size, int act, float since, int x, int y) {
        EnglishArt.Fr[] f = EnglishArt.CATS[size][act];
        int k, hop = 0;
        switch (act) {
            case EnglishArt.IDLE -> {
                k = (int) (t * 1.6F) % 2;
                if (t % 4.3F < 0.13F) f = EnglishArt.CATS[size][EnglishArt.BLINK];
                if (f.length == 1) k = 0;
            }
            case EnglishArt.WAVE -> k = new int[] {0, 1, 2, 1}[(int) (t * 7) % 4];
            case EnglishArt.YAY -> {
                float q = since * 2.4F % 1;
                hop = since < 2.5F ? Math.round((float) Math.sin(q * Math.PI) * (size == 0 ? 14 : size == 1 ? 10 : 7)) : 0;
                k = since < 2.5F ? q < 0.12F || q > 0.88F ? 2 : (int) (t * 8) % 2 : (int) (t * 2) % 2;
            }
            case EnglishArt.TALK -> k = since < 2.6F ? (int) (t * 7) % 2 : 1;
            default -> k = (int) (t * 1.4F) % f.length;
        }
        shade(g, x, y, (size == 0 ? 44 : size == 1 ? 32 : 21) - hop / 2);
        cat(g, f[k], x, y - hop);
    }

    final void speaker(GuiGraphics g, int x, int y, int d, int color, Runnable run) {
        float k = Anim.hover(x, y, 377, over(x, y, d, d));
        pill(g, x, y, d, d, Theme.mix(Theme.mix(color, Theme.CARD, Theme.dark ? 0.7F : 0.86F), color, k * 0.35F));
        Glyphs.draw(g, Glyphs.SPEAKER, x + (d - 7) / 2, y + (d - 7) / 2, color);
        hit(x, y, d, d, run);
    }

    /** Ползунок сбоку, если список длиннее экрана. */
    static void rail(GuiGraphics g, int x, int y, int h, int from, int shown, int all) {
        if (all <= shown) return;
        int len = Math.max(10, h * shown / all), at = (h - len) * from / Math.max(1, all - shown);
        rect(g, x, y + at, 2, len, 1, Theme.CONTROL2);
    }
}
