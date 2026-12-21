package com.retrotech.games.engine;

/** Плоский интерфейс: заливки, пиксельный текст двумя шрифтами, панели и кнопки. Всё — из одной картинки. */
public final class Ui {
    public static final int INK = 0xFF3A2A5C, WHITE = 0xFFFFFFFF, GOLD = 0xFFFFE27A, SHADE = 0xFF2A1F48, PAPER = 0xFFFFFBF2, MUTED = 0xFF9A8CB4;
    /** Середина белого квадратика — для заливок. */
    public static final Spr PIXEL = new Spr(Art.WHITE.u() + 1, Art.WHITE.v() + 1, 2, 2);
    private static final short[] INDEX = new short[0x2200];
    private static final int SPACE8 = 8, SPACE5 = 3;

    static {
        java.util.Arrays.fill(INDEX, (short) -1);
        for (int i = 0; i < Art.CHARS.length(); i++) INDEX[Art.CHARS.charAt(i)] = (short) i;
    }

    public Stage st;
    /** Мышь (−999 — мимо экрана) и щелчок, который ещё никто не забрал. */
    public float mx = -999, my = -999;
    private boolean click, enter;
    /** Выбранная кнопка: её выбирают и стрелки, и мышь (когда двигается). */
    private int buttons, focus = -1, move;
    private boolean mouseMoved;
    /** Сдвиг всего, что рисуется (для выезжающих панелей). */
    public float ox, oy;
    public Runnable onClick = () -> {};
    public float time;

    public void begin(Stage st, float mx, float my, float time) {
        this.st = st;
        mouseMoved = mx != this.mx || my != this.my;
        this.mx = mx;
        this.my = my;
        this.time = time;
        buttons = 0;
        ox = oy = 0;
    }

    public void end() {
        if (move != 0 && buttons > 0) focus = focus < 0 ? (move > 0 ? 0 : buttons - 1) : Math.floorMod(focus + move, buttons);
        if (focus >= buttons) focus = -1;
        move = 0;
        click = enter = false;
    }

    public void clicked() {
        click = true;
    }

    public void entered() {
        if (focus < 0) focus = 0;
        enter = true;
    }

    public void step(int d) {
        move += d;
    }

    public void unfocus() {
        focus = -1;
    }

    // ------------------------------------------------------------------ рисование
    public void fill(float x, float y, float w, float h, int c) {
        if (w > 0 && h > 0 && c >>> 24 != 0) st.sprite(PIXEL, x + ox, y + oy, w, h, c);
    }

    public void sprite(Spr s, float x, float y) {
        st.sprite(s, x + ox, y + oy, s.w(), s.h(), WHITE);
    }

    public void sprite(Spr s, float x, float y, int c) {
        st.sprite(s, x + ox, y + oy, s.w(), s.h(), c);
    }

    /** Картинка с целым увеличением, серединой в (cx, cy). */
    public void scaled(Spr s, float cx, float cy, float k, int c) {
        st.sprite(s, Math.round(cx - s.w() * k / 2) + ox, Math.round(cy - s.h() * k / 2) + oy, s.w() * k, s.h() * k, c);
    }

    public static int alpha(int c, float a) {
        return Math.round((c >>> 24) * Math.max(0, Math.min(1, a))) << 24 | c & 0xFFFFFF;
    }

    public static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int o = 0;
        for (int i = 0; i < 32; i += 8) o |= Math.round((a >>> i & 255) + ((b >>> i & 255) - (a >>> i & 255)) * t) << i;
        return o;
    }

    // ------------------------------------------------------------------ текст
    private static int index(char c) {
        return c < INDEX.length ? INDEX[c] : -1;
    }

    public static int width(String s, boolean big) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            int k = index(s.charAt(i));
            w += k < 0 ? big ? SPACE8 : SPACE5 : big ? Art.P8[k * 4 + 3] : Art.T5[k * 4 + 3];
        }
        return Math.max(0, w - 1);
    }

    /** Все ли буквы строки есть в шрифте. */
    public static boolean known(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) != ' ' && s.charAt(i) != '\n' && index(s.charAt(i)) < 0) return false;
        return true;
    }

    private void glyphs(String s, float x, float y, int c, boolean big, int k) {
        short[] f = big ? Art.P8 : Art.T5;
        x += ox;
        y += oy - (big ? 2 : 1) * k;
        for (int i = 0; i < s.length(); i++) {
            int g = index(s.charAt(i));
            if (g < 0) {
                x += (big ? SPACE8 : SPACE5) * k;
                continue;
            }
            int w = f[g * 4 + 2];
            st.glyph(f[g * 4], f[g * 4 + 1], w, 10, x, y, w * k, 10 * k, c);
            x += f[g * 4 + 3] * k;
        }
    }

    /** Строка; shadow = 0 — без тени. big — крупный шрифт (8 пикселей), иначе мелкий. */
    public void text(String s, float x, float y, int c, int shadow, boolean big) {
        if (shadow != 0) glyphs(s, x + 1, y + 1, shadow, big, 1);
        glyphs(s, x, y, c, big, 1);
    }

    public void center(String s, float cx, float y, int c, int shadow, boolean big) {
        text(s, Math.round(cx - width(s, big) / 2F), y, c, shadow, big);
    }

    /** Крупная надпись в k раз больше, с обводкой. */
    public void title(String s, float cx, float y, int k, int c, int edge) {
        float x = Math.round(cx - width(s, true) * k / 2F);
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 2; dy++) if (dx != 0 || dy != 0) glyphs(s, x + dx * k, y + dy * k, edge, true, k);
        glyphs(s, x, y, c, true, k);
    }

    /** Строка не шире max: сначала крупный шрифт, не влезла — мелкий, и в крайнем случае с многоточием. */
    public void fit(String s, float cx, float y, float max, int c, int shadow, boolean big) {
        if (big && width(s, true) > max) {
            big = false;
            if (onCut != null) onCut.accept("(мелко) " + s);
        }
        center(cut(s, max, big), cx, y, c, shadow, big);
    }

    /** Проверкам: что пришлось обрезать (в игре не используется). */
    public static java.util.function.Consumer<String> onCut;

    public static String cut(String s, float max, boolean big) {
        if (width(s, big) <= max) return s;
        if (onCut != null) onCut.accept(s);
        int n = s.length();
        while (n > 0 && width(s.substring(0, n) + "…", big) > max) n--;
        return s.substring(0, n) + "…";
    }

    // ------------------------------------------------------------------ панели
    /** Тёмная полупрозрачная плашка со срезанными углами. */
    public void plate(float x, float y, float w, float h) {
        plate(x, y, w, h, 0xBE22183C);
    }

    public void plate(float x, float y, float w, float h, int c) {
        fill(x + 2, y, w - 4, 1, mix(c | 0xFF000000, 0xFFFFFFFF, 0.28F) & 0xFFFFFF | c & 0xFF000000);
        fill(x + 2, y + 1, w - 4, h - 1, c);
        fill(x, y + 2, 2, h - 4, c);
        fill(x + w - 2, y + 2, 2, h - 4, c);
    }

    /** Кремовая карточка с тёмным контуром и тенью. */
    public void card(float x, float y, float w, float h, int face) {
        fill(x + 3, y + 3, w, h, 0x783A2A5C);
        fill(x + 2, y, w - 4, h, INK);
        fill(x, y + 2, w, h - 4, INK);
        fill(x + 3, y + 2, w - 6, h - 4, face);
        fill(x + 2, y + 3, w - 4, h - 6, face);
        fill(x + 3, y + 2, w - 6, 2, mix(face, WHITE, 0.8F));
    }

    /** Белое облачко с хвостиком вниз; (cx, bottom) — кончик хвостика. */
    public void bubble(String text, float cx, float bottom, float open) {
        if (open <= 0) return;
        String[] rows = text.split("\n");
        int w = 0;
        for (String s : rows) w = Math.max(w, width(s, false));
        w += 12;
        int h = rows.length * 9 + 8, x = Math.round(Math.max(4, Math.min(Cam.W - 5 - w, cx - w / 2F))), y = Math.round(bottom) - h - 5 + Math.round((1 - Math.min(1, open)) * 6);
        fill(x + 2, y, w - 4, h, INK);
        fill(x, y + 2, w, h - 4, INK);
        fill(x + 2, y + 2, w - 4, h - 4, WHITE);
        float tx = Math.round(Math.max(x + 6, Math.min(x + w - 10, cx)));
        fill(tx - 2, y + h, 7, 2, INK);
        fill(tx - 1, y + h + 2, 5, 2, INK);
        fill(tx, y + h + 4, 3, 2, INK);
        fill(tx, y + h - 2, 3, 3, WHITE);
        fill(tx + 1, y + h + 1, 1, 2, WHITE);
        for (int i = 0; i < rows.length; i++) center(rows[i], x + w / 2F, y + 4 + i * 9, INK, 0, false);
    }

    /** Секунды как «1:05». */
    public static String clock(float s) {
        int t = Math.max(0, (int) Math.ceil(s));
        return t / 60 + ":" + (t % 60 < 10 ? "0" : "") + t % 60;
    }

    public boolean over(float x, float y, float w, float h) {
        return mx >= x + ox && my >= y + oy && mx < x + ox + w && my < y + oy + h;
    }

    /** Кнопка; true — её нажали. */
    public boolean button(float x, float y, float w, float h, String label, int face, Spr icon) {
        int id = buttons++;
        boolean over = over(x, y, w, h);
        if (over && (mouseMoved || click)) focus = id;
        else if (!over && focus == id && mouseMoved) focus = -1;
        boolean on = focus == id;
        float dy = on ? -1 : 0;
        if (on) {
            fill(x - 1, y - 2, w + 2, h + 4, 0xFFFFD23F);
            fill(x - 2, y - 1, w + 4, h + 2, 0xFFFFD23F);
        }
        fill(x + 1, y, w - 2, h, INK);
        fill(x, y + 1, w, h - 2, INK);
        int top = on ? mix(face, WHITE, 0.18F) : face;
        fill(x + 1, y + 1, w - 2, h - 2, mix(face, 0xFF000000, 0.24F));
        fill(x + 1, y + 1, w - 2, h - 4, top);
        fill(x + 1, y + 1, w - 2, 1, mix(top, WHITE, 0.55F));
        int iw = icon == null ? 0 : icon.w() + 5, max = (int) w - 10 - iw;
        boolean big = width(label, true) <= max;
        if (!big && onCut != null) onCut.accept("(мелко) " + label);
        String s = cut(label, max, big);
        float tx = Math.round(x + (w - width(s, big) - iw) / 2), ty = y + Math.round((h - 3 - 7) / 2F) + dy + 1;
        if (icon != null) sprite(icon, tx, y + Math.round((h - 2 - icon.h()) / 2F) + dy);
        text(s, tx + iw, ty, WHITE, mix(face, 0xFF2A1040, 0.55F), big);
        boolean hit = over && click || focus == id && enter;
        if (hit) {
            click = enter = false;
            onClick.run();
        }
        return hit;
    }
}
