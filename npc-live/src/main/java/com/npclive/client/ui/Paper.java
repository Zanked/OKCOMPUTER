package com.npclive.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.npclive.NpcLive;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * Бумажное окно. Всё рисуется и нажимается в одном месте: кнопка — это рисунок плюс вопрос «по ней щёлкнули?».
 * Точка окна всегда целая на экране, поэтому рисунки не мылятся при любом размере интерфейса.
 */
public abstract class Paper extends Screen {
    /** Листок поверх страницы: список, выбор звука, действия. */
    public interface Sheet {
        int w();
        int h();
        /** x, y — левый верхний угол листка. */
        void draw(Paper p, GuiGraphics g, int x, int y);
    }

    protected float k = 1;
    /** Размер экрана в точках окна. */
    public int W = 640, H = 360;
    public double mx, my;
    public boolean clicked;
    protected boolean right, held;
    private boolean pressed, pressedRight;
    private double wheel, wheelNow;
    private boolean live = true;
    private final Deque<int[]> clips = new ArrayDeque<>();
    private String tip;
    protected final List<Sheet> sheets = new ArrayList<>();
    private final List<Sheet> gone = new ArrayList<>();
    private final Map<String, Float> scroll = new HashMap<>();
    private String drag;

    protected Paper() { super(Component.empty()); }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float pt) {}

    protected abstract void paint(GuiGraphics g, float pt);

    public static String tr(String key, Object... a) { return I18n.get(key, a); }

    public static void sound(String s, float pitch) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NpcLive.sound(s), pitch, 0.5F)); }

    @Override
    public void render(GuiGraphics g, int x, int y, float pt) {
        var win = Minecraft.getInstance().getWindow();
        double pw = win.getWidth(), ph = win.getHeight(), s = Math.min(pw / 612, ph / 330);
        s = s >= 1 ? Math.floor(s) : s;
        k = (float) (s / win.getGuiScale());
        W = Mth.ceil(pw / s);
        H = Mth.ceil(ph / s);
        mx = minecraft.mouseHandler.xpos() * pw / win.getScreenWidth() / s;
        my = minecraft.mouseHandler.ypos() * ph / win.getScreenHeight() / s;
        clicked = pressed;
        right = pressedRight;
        pressed = pressedRight = false;
        wheelNow = wheel;
        wheel = 0;
        held = GLFW.glfwGetMouseButton(win.getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (!held) drag = null;
        tip = null;
        g.pose().pushPose();
        g.pose().scale(k, k, 1);
        live = sheets.isEmpty();
        paint(g, pt);
        for (int i = 0; i < sheets.size(); i++) {
            Sheet h = sheets.get(i);
            boolean top = i == sheets.size() - 1;
            g.pose().translate(0, 0, 400);
            g.fill(0, 0, W, H, 0x66201A20);
            live = top;
            int sx = (W - h.w()) / 2, sy = (H - h.h()) / 2, n = sheets.size();
            boolean out = clicked && (mx < sx || my < sy || mx > sx + h.w() || my > sy + h.h());
            g.fill(sx + 3, sy + 4, sx + h.w() + 3, sy + h.h() + 4, 0x55201A20);
            Ink.pic(g, "page", sx, sy, h.w(), h.h());
            Ink.pic(g, i % 2 == 0 ? "tape" : "tape_sky", sx + h.w() / 2F - 20, sy - 6, 40, 11);
            h.draw(this, g, sx, sy);
            if (top && out && sheets.size() == n) close();
        }
        if (!gone.isEmpty()) {
            sheets.removeIf(h -> gone.stream().anyMatch(q -> q == h));
            gone.clear();
        }
        if (tip != null) {
            List<String> l = Ink.wrap(tip, 190);
            int w = 0;
            for (String t : l) w = Math.max(w, Ink.width(t));
            int hh = l.size() * 13 + 7, tx = (int) Math.min(mx + 10, W - w - 16), ty = (int) Math.min(my + 8, H - hh - 4);
            g.pose().translate(0, 0, 600);
            Ink.pic(g, "btn_hot", tx, ty, w + 12, hh);
            for (int i = 0; i < l.size(); i++) Ink.text(g, l.get(i), tx + 6, ty + 5 + i * 13, Ink.INK, 0);
        }
        g.pose().popPose();
        if (!keys.isEmpty() && focus == null) keys.clear();
        if (clicked && !touched) focus = null;
        touched = false;
    }

    // ---------------------------------------------------------------- мышь
    public boolean over(double x, double y, double w, double h) {
        if (!live || mx < x || my < y || mx >= x + w || my >= y + h) return false;
        int[] c = clips.peek();
        return c == null || mx >= c[0] && my >= c[1] && mx < c[2] && my < c[3];
    }
    public boolean tap(double x, double y, double w, double h) { return clicked && over(x, y, w, h); }
    public boolean tap2(double x, double y, double w, double h) { return right && over(x, y, w, h); }
    /** Сколько прокрутили над этим местом; прокрутка съедается. */
    public double wheelOver(double x, double y, double w, double h) {
        if (!over(x, y, w, h)) return 0;
        double v = wheelNow;
        wheelNow = 0;
        return v;
    }
    public void tip(String s, double x, double y, double w, double h) { if (over(x, y, w, h)) tip = s; }

    @Override
    public boolean mouseClicked(double x, double y, int b) {
        if (b == 0) pressed = true;
        if (b == 1) pressedRight = true;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        wheel += dy;
        return true;
    }

    public void open(Sheet s) {
        sheets.add(s);
        clicked = right = false;                                             // этот щелчок уже потрачен: иначе листок тут же закроется
        focus = null;
        sound("page", 1.2F);
    }
    public void close() { if (!sheets.isEmpty()) gone.add(sheets.get(sheets.size() - 1)); }

    // ---------------------------------------------------------------- буквы
    private record Key(int code, int mods, String chars) {}
    private final List<Key> keys = new ArrayList<>();
    protected String focus;
    private int caret;
    private boolean all, touched;
    private long blink;

    public void focus(String id, int at) {
        focus = id;
        caret = at;
        all = false;
        blink = Util.getMillis();
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (focus != null && c >= 32 && c != 127) keys.add(new Key(0, mods, String.valueOf(c)));
        return focus != null;
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (code == GLFW.GLFW_KEY_ESCAPE) {
            if (focus != null) focus = null;
            else if (!sheets.isEmpty()) close();
            else onClose();
            return true;
        }
        if (focus != null) {
            keys.add(new Key(code, mods, null));
            return true;
        }
        return false;
    }

    private String type(String id, String v, int max, boolean lines) {
        if (!id.equals(focus)) return v;
        caret = Mth.clamp(caret, 0, v.length());
        for (Key q : keys) {
            blink = Util.getMillis();
            boolean ctrl = (q.mods & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
            String in = q.chars;
            if (in == null) {
                switch (q.code) {
                    case GLFW.GLFW_KEY_BACKSPACE -> {
                        if (all) {
                            v = "";
                            caret = 0;
                        } else if (caret > 0) {
                            int n = ctrl ? word(v, caret) : caret - 1;
                            v = v.substring(0, n) + v.substring(caret);
                            caret = n;
                        }
                        all = false;
                    }
                    case GLFW.GLFW_KEY_DELETE -> {
                        if (all) v = "";
                        else if (caret < v.length()) v = v.substring(0, caret) + v.substring(caret + 1);
                        all = false;
                    }
                    case GLFW.GLFW_KEY_LEFT -> {
                        caret = Math.max(0, ctrl ? word(v, caret) : caret - 1);
                        all = false;
                    }
                    case GLFW.GLFW_KEY_RIGHT -> {
                        caret = Math.min(v.length(), caret + 1);
                        all = false;
                    }
                    case GLFW.GLFW_KEY_HOME -> caret = 0;
                    case GLFW.GLFW_KEY_END -> caret = v.length();
                    case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_TAB -> {
                        if (lines && q.code != GLFW.GLFW_KEY_TAB) in = "\n";
                        else focus = null;
                    }
                    case GLFW.GLFW_KEY_A -> { if (ctrl) all = true; }
                    case GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_X -> {
                        if (ctrl) minecraft.keyboardHandler.setClipboard(v);
                        if (ctrl && q.code == GLFW.GLFW_KEY_X) {
                            v = "";
                            caret = 0;
                        }
                    }
                    case GLFW.GLFW_KEY_V -> { if (ctrl) in = minecraft.keyboardHandler.getClipboard().replace("\r", "").replace("\t", " "); }
                    default -> {}
                }
            }
            if (in == null) continue;
            if (!lines) in = in.replace('\n', ' ');
            if (all) {
                v = "";
                caret = 0;
                all = false;
            }
            in = in.substring(0, Math.min(in.length(), Math.max(0, max - v.length())));
            v = v.substring(0, caret) + in + v.substring(caret);
            caret += in.length();
        }
        keys.clear();
        caret = Mth.clamp(caret, 0, v.length());
        return v;
    }

    private static int word(String v, int c) {
        while (c > 0 && v.charAt(c - 1) == ' ') c--;
        while (c > 0 && v.charAt(c - 1) != ' ') c--;
        return c;
    }

    private boolean caretOn() { return (Util.getMillis() - blink) % 900 < 520; }

    /** Строка для записи: линейка вместо рамки. */
    public String field(GuiGraphics g, String id, String v, int x, int y, int w, int max, String hint) { return field(g, id, v, x, y, w, max, hint, false, Ink.INK); }

    public String field(GuiGraphics g, String id, String v, int x, int y, int w, int max, String hint, boolean big, int color) {
        boolean on = id.equals(focus);
        int h = big ? 19 : 16;
        Ink.pic(g, on ? "field_on" : "field", x, y, w, h);
        if (tap(x, y, w, h)) {
            touched = true;
            int c = v.length();
            while (c > 0 && (big ? Ink.wide(v.substring(0, c)) : Ink.width(v.substring(0, c))) > mx - x - 1) c--;
            focus(id, c);
        }
        tipEdit(x, y, w, h);
        v = type(id, v, max, false);
        on = id.equals(focus);
        String s = v;
        int from = 0;
        if (on) while (from < caret && (big ? Ink.wide(s.substring(from, caret)) : Ink.width(s.substring(from, caret))) > w - 8) from++;
        s = s.substring(from);
        while (!s.isEmpty() && (big ? Ink.wide(s) : Ink.width(s)) > w - 5) s = s.substring(0, s.length() - 1);
        if (on && all && !s.isEmpty()) g.fill(x + 2, y + 2, x + 4 + (big ? Ink.wide(s) : Ink.width(s)), y + h - 2, 0x66DDA05A);
        if (v.isEmpty() && !on) Ink.text(g, hint, x + 3, y + 5, 0xB5A48F, 0);
        else if (big) Ink.title(g, s, x + 3, y + 6, color, 0);
        else Ink.text(g, s, x + 3, y + 5, color, 0);
        if (on && caretOn()) {
            String c = v.substring(from, Math.max(from, caret));
            int cx = x + 3 + (big ? Ink.wide(c) : Ink.width(c));
            g.fill(cx, y + 2, cx + 1, y + h - 3, 0xFF000000 | Ink.RED);
        }
        return v;
    }

    private void tipEdit(int x, int y, int w, int h) {}

    /** Несколько строк на линованной бумаге; возвращает новый текст. */
    public String area(GuiGraphics g, String id, String v, int x, int y, int w, int rows, int max, String hint) {
        boolean on = id.equals(focus);
        int h = rows * 13 + 4;
        if (on) g.fill(x - 1, y, x + w + 1, y + h, 0x55FFF1C4);
        for (int i = 0; i < rows; i++) g.fill(x, y + 14 + i * 13, x + w, y + 15 + i * 13, 0xFF000000 | (on ? 0xE8B9A8 : Ink.LINE));
        v = type(id, v, max, true);
        List<int[]> l = lines(v, w - 2);
        int row = 0;
        for (int i = 0; i < l.size(); i++) if (caret >= l.get(i)[0]) row = i;
        int top = on ? Math.max(0, row - rows + 1) : 0;
        if (tap(x, y, w, h)) {
            touched = true;
            int r = Mth.clamp((int) ((my - y) / 13) + top, 0, l.size() - 1), a = l.get(r)[0], b = l.get(r)[1], c = b;
            while (c > a && Ink.width(v.substring(a, c)) > mx - x) c--;
            focus(id, c);
            on = true;
        }
        if (v.isEmpty() && !on) Ink.text(g, hint, x + 1, y + 4, 0xB5A48F, 0);
        for (int i = top; i < Math.min(l.size(), top + rows); i++) {
            String s = v.substring(l.get(i)[0], l.get(i)[1]);
            if (on && all) g.fill(x, y + 2 + (i - top) * 13, x + 2 + Ink.width(s), y + 14 + (i - top) * 13, 0x66DDA05A);
            Ink.text(g, s, x + 1, y + 4 + (i - top) * 13, Ink.INK, 0);
        }
        if (on && caretOn()) {
            int cx = x + 1 + Ink.width(v.substring(l.get(row)[0], Math.min(caret, l.get(row)[1])));
            g.fill(cx, y + 2 + (row - top) * 13, cx + 1, y + 14 + (row - top) * 13, 0xFF000000 | Ink.RED);
        }
        return v;
    }

    /** Начала и концы строк после переноса. */
    private static List<int[]> lines(String v, int w) {
        List<int[]> o = new ArrayList<>();
        int a = 0;
        while (true) {
            int nl = v.indexOf('\n', a), end = nl < 0 ? v.length() : nl;
            while (Ink.width(v.substring(a, end)) > w) {
                int b = end;
                while (b > a + 1 && Ink.width(v.substring(a, b)) > w) b--;
                int sp = v.lastIndexOf(' ', b);
                if (sp > a) b = sp + 1;
                o.add(new int[]{a, b});
                a = b;
            }
            o.add(new int[]{a, end});
            if (nl < 0) return o;
            a = nl + 1;
        }
    }

    // ---------------------------------------------------------------- кнопки
    public boolean btn(GuiGraphics g, String s, int x, int y, int w, int h, boolean on) {
        boolean o = over(x, y, w, h);
        Ink.pic(g, on ? "btn_on" : o ? "btn_hot" : "btn", x, y, w, h);
        Ink.text(g, Ink.fit(s, w - 4), x + w / 2F, y + h / 2F - 4, on || !o ? Ink.INK : Ink.RED, 1);
        if (!tap(x, y, w, h)) return false;
        sound("pen", 1.1F);
        return true;
    }

    /** Кнопка по длине слова; x уходит вправо, поэтому ширина возвращается отдельно. */
    public static int wide(String s) { return Ink.width(s) + 12; }

    public boolean icon(GuiGraphics g, String icon, int x, int y, int w, int h, String tip) {
        boolean o = over(x, y, w, h);
        Ink.pic(g, o ? "btn_hot" : "btn", x, y, w, h);
        Ink.icon(g, icon, x + w / 2F, y + h / 2F);
        if (tip != null) tip(tip, x, y, w, h);
        if (!tap(x, y, w, h)) return false;
        sound("pen", 1.1F);
        return true;
    }

    /** Значок без кнопки: крестик, стрелка. */
    public boolean bare(GuiGraphics g, String icon, int cx, int cy, String tip) {
        Art.Pic p = Art.get(icon);
        int w = p.w() + 4, h = p.h() + 4;
        boolean o = over(cx - w / 2F, cy - h / 2F, w, h);
        Ink.icon(g, icon, cx, cy, o ? -1 : 0xB0FFFFFF);
        if (tip != null) tip(tip, cx - w / 2F, cy - h / 2F, w, h);
        if (!o || !clicked) return false;
        sound("pen", 1.2F);
        return true;
    }

    public boolean check(GuiGraphics g, String s, int x, int y, boolean v) {
        int w = 17 + Ink.width(s);
        Ink.pic(g, v ? "box_on" : "box", x, y, 13, 13);
        Ink.text(g, s, x + 17, y + 4, over(x, y, w, 13) ? Ink.RED : Ink.INK, 0);
        if (!tap(x, y, w, 14)) return v;
        sound("tick", v ? 0.8F : 1.1F);
        return !v;
    }

    /** Число со стрелками; колесо тоже крутит. */
    public int step(GuiGraphics g, int x, int y, int w, int v, int min, int max, int by, IntFunction<String> name) {
        Ink.pic(g, "slot", x, y, w, 16);
        Ink.text(g, Ink.fit(name.apply(v), w - 24), x + w / 2F, y + 4, Ink.INK, 1);
        int n = v, m = hasShiftDown() ? by * 10 : by;
        if (bare(g, "i_left", x + 6, y + 8, null)) n -= m;
        if (bare(g, "i_right", x + w - 6, y + 8, null)) n += m;
        if (over(x, y, w, 16) && wheelNow != 0) {
            n += (int) Math.signum(wheelNow) * m;
            wheelNow = 0;
        }
        return Mth.clamp(n, min, max);
    }

    /** Кнопка, которая открывает список. */
    public void pick(GuiGraphics g, int x, int y, int w, int cur, List<String> names, IntConsumer to) {
        boolean o = over(x, y, w, 16);
        Ink.pic(g, o ? "btn_hot" : "btn", x, y, w, 16);
        Ink.text(g, Ink.fit(cur >= 0 && cur < names.size() ? names.get(cur) : "…", w - 20), x + 6, y + 4, o ? Ink.RED : Ink.INK, 0);
        Ink.icon(g, "i_down", x + w - 9, y + 8);
        if (tap(x, y, w, 16)) open(new ListSheet(names, cur, to));
    }

    /** Ползунок 0..1. */
    public float slide(GuiGraphics g, String id, int x, int y, int w, float v) {
        Ink.pic(g, "dash", x, y + 5, w, 3);
        g.fill(x, y + 6, x + w, y + 7, 0xFF000000 | Ink.SOFT);
        if (tap(x - 4, y, w + 8, 13)) drag = id;
        if (id.equals(drag)) v = (float) Mth.clamp((mx - x) / w, 0, 1);
        Ink.icon(g, "pin", x + w * v, y + 4);
        return v;
    }
    public boolean dragging(String id) { return id.equals(drag); }
    public void drag(String id) { drag = id; }

    /** Штамп: главная кнопка страницы. */
    public boolean stamp(GuiGraphics g, String s, int x, int y, int w, int h) {
        boolean o = over(x, y, w, h);
        Ink.pic(g, o ? "stamp_hot" : "stamp", x, y, w, h);
        Ink.title(g, s, x + w / 2F, y + h / 2F - 4, o ? 0xDE6858 : Ink.RED, 1);
        if (!tap(x, y, w, h)) return false;
        sound("stamp", 1);
        return true;
    }

    // ---------------------------------------------------------------- прокрутка
    /** Начать прокручиваемую часть; возвращает сдвиг, который надо вычесть из y. */
    public int begin(GuiGraphics g, String id, int x, int y, int w, int h, int content) {
        float max = Math.max(0, content - h), v = Mth.clamp(scroll.getOrDefault(id, 0F), 0, max);
        if (over(x, y, w + 8, h) && wheelNow != 0) {
            v = Mth.clamp(v - (float) wheelNow * 26, 0, max);
            wheelNow = 0;
        }
        if (max > 0) {
            int bar = Math.max(14, (int) ((float) h * h / content)), bx = x + w + 3;
            g.fill(bx, y, bx + 3, y + h, 0x40A08868);
            float by = y + (h - bar) * v / max;
            if (tap(bx - 3, y, 9, h)) drag = "bar" + id;
            if (dragging("bar" + id)) v = (float) Mth.clamp((my - y - bar / 2F) / (h - bar) * max, 0, max);
            g.fill(bx, (int) by, bx + 3, (int) by + bar, 0xFFA98F72);
        }
        scroll.put(id, v);
        clip(g, x - 2, y, x + w + 2, y + h);
        return Math.round(v);
    }

    public void scrollTo(String id, float v) { scroll.put(id, v); }

    public void end(GuiGraphics g) {
        g.flush();
        clips.pop();
        int[] c = clips.peek();
        if (c == null) RenderSystem.disableScissor();
        else scissor(c);
    }

    private void clip(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.flush();
        int[] c = clips.peek(), n = {x0, y0, x1, y1};
        if (c != null) n = new int[]{Math.max(x0, c[0]), Math.max(y0, c[1]), Math.min(x1, c[2]), Math.min(y1, c[3])};
        clips.push(n);
        scissor(n);
    }

    private void scissor(int[] c) {
        var win = Minecraft.getInstance().getWindow();
        double s = k * win.getGuiScale();
        RenderSystem.enableScissor((int) (c[0] * s), (int) (win.getHeight() - c[3] * s), Math.max(0, (int) ((c[2] - c[0]) * s)), Math.max(0, (int) ((c[3] - c[1]) * s)));
    }

    public boolean visible(int y, int h) {
        int[] c = clips.peek();
        return c == null || y + h > c[1] && y < c[3];
    }

    /** Простой список на листке. */
    public record ListSheet(List<String> names, int cur, IntConsumer to) implements Sheet {
        @Override public int w() {
            int w = 90;
            for (String s : names) w = Math.max(w, Ink.width(s) + 34);
            return Math.min(w, 300);
        }
        @Override public int h() { return Math.min(290, names.size() * 17 + 18); }

        @Override
        public void draw(Paper p, GuiGraphics g, int x, int y) {
            int o = p.begin(g, "list" + names.hashCode(), x + 8, y + 9, w() - 20, h() - 18, names.size() * 17);
            for (int i = 0; i < names.size(); i++) {
                int yy = y + 9 + i * 17 - o;
                if (!p.visible(yy, 17)) continue;
                boolean over = p.over(x + 8, yy, w() - 20, 17);
                if (over || i == cur) g.fill(x + 8, yy, x + w() - 12, yy + 16, over ? 0x55E8B878 : 0x33E8B878);
                Ink.text(g, Ink.fit(names.get(i), w() - 30), x + 13, yy + 5, i == cur ? Ink.RED : Ink.INK, 0);
                if (p.tap(x + 8, yy, w() - 20, 17)) {
                    sound("pen", 1.1F);
                    p.close();
                    to.accept(i);
                }
            }
            p.end(g);
        }
    }
}
