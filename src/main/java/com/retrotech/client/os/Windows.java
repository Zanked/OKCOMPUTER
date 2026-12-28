package com.retrotech.client.os;

import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * Оконный менеджер ParanoidOS. Несколько окон друг над другом; каждое можно двигать за заголовок, тянуть за края
 * и углы (содержимое раскладывается под новый размер и обрезается по окну), разворачивать на весь экран
 * (зелёная кнопка или двойной щелчок по заголовку), сворачивать в док и закрывать. Каждое окно рисуется в свой слой
 * и накладывается со скруглёнными углами — поэтому открытие, закрытие, сворачивание и разворот анимированы.
 */
final class Windows {
    static final int TITLE = 22, EDGE = 3, CORNER = 7;
    /** Развёрнутое окно занимает всё под строкой меню; док прячется и выезжает, когда мышь у нижнего края. */
    static final int MAX_Y = Shell.MENU_H + 1;
    private static final float OPEN_S = 0.2F, CLOSE_S = 0.16F, MIN_S = 0.28F, MAX_S = 0.22F;
    private static final int NONE = 0, OPEN = 1, CLOSE = 2, MINIMIZE = 3, RESTORE = 4, ZOOM = 5;
    static final int CUR_ARROW = 0, CUR_H = 1, CUR_V = 2, CUR_D1 = 3, CUR_D2 = 4;
    /** Края при растягивании. */
    private static final int L = 1, R = 2, T = 4, B = 8;

    static final class Win {
        final OsApp app;
        final int index;
        int x, y, w, h;
        int[] normal;
        boolean maximized, minimized, snapped;
        int anim = NONE;
        long animAt;
        float[] from, to;

        Win(OsApp app, int index) {
            this.app = app;
            this.index = index;
        }

        int[] rect() {
            return new int[] {x, y, w, h};
        }
    }

    private final OsScreen os;
    private final GlLayer layer = new GlLayer(OsDraw.W, OsDraw.H, MonitorView.DETAIL);
    /** Снизу вверх: последнее окно — на переднем плане. */
    final List<Win> stack = new ArrayList<>();
    /** Последнее место окна каждого приложения (по названию — переживает перезапуск ОС). */
    private static final java.util.Map<String, int[]> LAST = new java.util.HashMap<>();

    // текущее действие мыши
    private Win dragWin;
    private int dragMode, edges, grabX, grabY;
    private int[] startRect;
    private int startMX, startMY;
    private long lastTitleClick;
    private Win lastTitleWin;
    private int lastTitleX, lastTitleY;
    /** Прилипание при переносе за заголовок: 0 — нет, 1 — левая половина, 2 — правая, 3 — весь экран. */
    private int snap;
    private final float[] snapRect = new float[4];
    private float snapA;

    Windows(OsScreen os) {
        this.os = os;
    }

    // ------------------------------------------------------------------ queries
    Win find(OsApp app) {
        for (Win w : stack) if (w.app == app) return w;
        return null;
    }

    boolean running(OsApp app) {
        Win w = find(app);
        return w != null && w.anim != CLOSE;
    }

    /** Окно на переднем плане (видимое, не закрывающееся), или null. */
    Win front() {
        for (int i = stack.size() - 1; i >= 0; i--) {
            Win w = stack.get(i);
            if (!w.minimized && w.anim != CLOSE && w.anim != MINIMIZE) return w;
        }
        return null;
    }

    OsApp frontApp() {
        Win w = front();
        return w != null ? w.app : null;
    }

    /** Развёрнуто ли окно на переднем плане (тогда док прячется). */
    boolean fullscreen() {
        Win w = front();
        return w != null && w.maximized && w.anim == NONE;
    }

    /** Какое-нибудь открытое окно заходит на место дока — док прячется, чтобы не лежать поверх приложения. */
    boolean overDock() {
        for (Win w : stack) {
            if (w.minimized || w.anim == CLOSE || w.anim == MINIMIZE) continue;
            if (w.x < Shell.DOCK_X + Shell.DOCK_W && w.x + w.w > Shell.DOCK_X && w.y + w.h > Shell.DOCK_Y) return true;
        }
        return false;
    }

    private static int[] maxRect() {
        return new int[] {0, MAX_Y, OsDraw.W, OsDraw.H - MAX_Y};
    }

    private int[] defaultRect(OsApp app, int index) {
        int[] last = LAST.get(app.getClass().getName() + app.title());
        if (last != null) return last.clone();
        int w = app.defaultWidth(), h = app.defaultHeight();
        int top = OsScreen.TOP, bottom = Shell.DOCK_Y - 4;
        return new int[] {(OsDraw.W - w) / 2, top + Math.max(0, (bottom - top - h) / 2), w, h};
    }

    // ------------------------------------------------------------------ actions
    void open(OsApp app, int index) {
        Win w = find(app);
        if (w == null || w.anim == CLOSE) {
            if (w != null) stack.remove(w);
            w = new Win(app, index);
            int[] r = defaultRect(app, index);
            set(w, r);
            r = w.rect();
            stack.add(w);
            start(w, OPEN, scaled(r, 0.9F), r);
            app.opened();
            os.shell.bounce(app);
            return;
        }
        raise(w);
        if (w.minimized) {
            w.minimized = false;
            start(w, RESTORE, os.shell.slotRect(os.index(app)), w.rect());
        }
        app.opened();
    }

    void raise(Win w) {
        stack.remove(w);
        stack.add(w);
    }

    void minimize(Win w) {
        if (w == null || w.minimized || w.anim == MINIMIZE) return;
        start(w, MINIMIZE, w.rect(), os.shell.slotRect(os.index(w.app)));
    }

    void close(Win w) {
        if (w == null || w.anim == CLOSE) return;
        remember(w);
        start(w, CLOSE, w.rect(), scaled(w.rect(), 0.94F));
    }

    boolean maximized(OsApp app) {
        Win w = find(app);
        return w != null && w.maximized;
    }

    void toggleMax(OsApp app) {
        toggleMax(find(app));
    }

    void toggleMax(Win w) {
        if (w == null) return;
        int[] from = w.rect();
        if (w.maximized || w.snapped) {
            w.maximized = false;
            w.snapped = false;
            int[] to = w.normal != null ? w.normal : defaultRect(w.app, w.index);
            start(w, ZOOM, from, to);
        } else {
            w.normal = from;
            w.maximized = true;
            start(w, ZOOM, from, maxRect());
        }
    }

    private void start(Win w, int kind, int[] from, int[] to) {
        w.anim = kind;
        w.animAt = System.nanoTime();
        w.from = toF(from);
        w.to = toF(to);
        if (kind == ZOOM) set(w, to);
    }

    private static float[] toF(int[] r) {
        return new float[] {r[0], r[1], r[2], r[3]};
    }

    private static int[] scaled(int[] r, float k) {
        int w = Math.round(r[2] * k), h = Math.round(r[3] * k);
        return new int[] {r[0] + (r[2] - w) / 2, r[1] + (r[3] - h) / 2, w, h};
    }

    private void set(Win w, int[] r) {
        w.x = r[0];
        w.y = r[1];
        w.w = Math.min(OsDraw.W, Math.max(w.app.minWidth(), r[2]));
        w.h = Math.min(OsDraw.H - MAX_Y, Math.max(w.app.minHeight(), r[3]));
        // окно целиком на экране: за рамку монитора не уезжает
        w.x = Mth.clamp(w.x, 0, OsDraw.W - w.w);
        w.y = Mth.clamp(w.y, MAX_Y, OsDraw.H - w.h);
        if (w.y <= MAX_Y + 2) w.y = MAX_Y;                             // почти под строкой меню — вплотную, без полоски обоев
        w.app.setSize(w.w, w.h);
    }

    private void remember(Win w) {
        if (!w.maximized && !w.snapped) LAST.put(w.app.getClass().getName() + w.app.title(), w.rect());
    }

    // ------------------------------------------------------------------ rendering
    void render(GuiGraphics g, int mx, int my, float pt) {
        Win front = front();
        snapA = Anim.value(Anim.key(77, 77, 77), snap != 0 ? 1 : 0, 1.6F);
        if (snap != 0) {                                  // рамка-подсказка плавно перетекает к цели
            int[] t = snapTarget(snap);
            for (int i = 0; i < 4; i++) snapRect[i] = snapA < 0.05F ? t[i] : snapRect[i] + (t[i] - snapRect[i]) * 0.35F;
        }
        for (Win w : List.copyOf(stack)) {
            if (w.minimized) continue;
            if (w == dragWin && snapA > 0.02F) snapPreview(g);
            float duration = switch (w.anim) {
                case OPEN -> OPEN_S;
                case CLOSE -> CLOSE_S;
                case MINIMIZE, RESTORE -> MIN_S;
                case ZOOM -> MAX_S;
                default -> 0;
            };
            float t = w.anim == NONE ? 1 : Math.min(1, (System.nanoTime() - w.animAt) / 1e9F / duration);
            float e = w.anim == MINIMIZE || w.anim == RESTORE || w.anim == ZOOM ? Anim.easeInOut(t) : Anim.easeOut(t);
            float alpha = switch (w.anim) {
                case OPEN -> e;
                case CLOSE -> 1 - e;
                case MINIMIZE -> 1 - e * 0.7F;
                case RESTORE -> 0.3F + 0.7F * e;
                default -> 1;
            };
            float[] r = w.anim == NONE || w.anim == ZOOM && t >= 1 ? toF(w.rect()) : lerp(w.from, w.to, e);
            if (w.anim == ZOOM) {                       // разворот: содержимое раскладывается на ходу
                w.app.setSize(Math.max(w.app.minWidth(), Math.round(r[2])), Math.max(w.app.minHeight(), Math.round(r[3])));
            }
            boolean interactive = w.anim == NONE && w == front;
            drawWindow(g, w, r, alpha, interactive ? mx : -999, interactive ? my : -999, pt, w == front);
            if (t >= 1 && w.anim != NONE) finish(w);
        }
    }

    private void snapPreview(GuiGraphics g) {
        int x = Math.round(snapRect[0]) + 4, y = Math.round(snapRect[1]) + 4, w = Math.round(snapRect[2]) - 8, h = Math.round(snapRect[3]) - 8;
        int a = (int) (snapA * 255);
        OsDraw.rect(g, x, y, w, h, 5, Theme.alpha(Theme.ACCENT, a * 0x30 / 255));
        OsDraw.outline(g, x, y, w, h, 5, Theme.alpha(Theme.ACCENT, a * 0xB0 / 255));
        OsDraw.outline(g, x + 1, y + 1, w - 2, h - 2, 4, Theme.alpha(0xFFFFFFFF, a * 0x40 / 255));
    }

    private static int[] snapTarget(int kind) {
        int top = MAX_Y, hh = OsDraw.H - MAX_Y;
        return switch (kind) {
            case 1 -> new int[] {0, top, OsDraw.W / 2, hh};
            case 2 -> new int[] {OsDraw.W / 2, top, OsDraw.W - OsDraw.W / 2, hh};
            default -> maxRect();
        };
    }

    private void finish(Win w) {
        switch (w.anim) {
            case CLOSE -> {
                stack.remove(w);
                w.app.release();
                w.app.closed();
            }
            case MINIMIZE -> w.minimized = true;
            case ZOOM -> w.app.setSize(w.w, w.h);
            default -> {}
        }
        w.anim = NONE;
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        float[] r = new float[4];
        for (int i = 0; i < 4; i++) r[i] = a[i] + (b[i] - a[i]) * t;
        return r;
    }

    private void drawWindow(GuiGraphics g, Win w, float[] r, float alpha, int mx, int my, float pt, boolean focused) {
        int cw = w.app.width(), ch = w.app.height();
        boolean square = w.maximized && w.anim == NONE;
        int radius = square ? 0 : 3;
        int rx = Math.round(r[0]), ry = Math.round(r[1]);
        // содержимое — в слой размером с окно
        layer.resize(OsDraw.W, OsDraw.H);
        GuiGraphics lg = layer.begin();
        Anim.scope = w.index + 1;
        OsDraw.winR = radius;
        try {
            lg.drawManaged(() -> {
                OsDraw.rect(lg, 0, 0, cw, ch, radius, Theme.BG);
                Glass.originX = rx;
                Glass.originY = ry;
                w.app.render(lg, mx - rx, my - ry, pt);
                Glass.originX = Glass.originY = 0;
                lights(lg, w, mx - rx, my - ry, focused);
                SpriteBatch.flush();
            });
            if (radius > 0) OsDraw.clipCorners(lg, cw, ch, radius);
        } finally {
            OsDraw.winR = 3;
            Anim.scope = 0;
        }
        layer.end(lg);

        boolean still = w.anim == NONE;
        int sx = Math.round(r[0]), sy = Math.round(r[1]), sw = Math.round(r[2]), sh = Math.round(r[3]);
        if (!square) OsDraw.shadow(g, sx, sy, sw, sh, 3, (int) ((Theme.dark ? 0x70 : 0x2C) * alpha));
        // в покое — пиксель в пиксель; в анимации — дробный прямоугольник (плавно, без рывков по пикселю)
        if (still) layer.draw(g, 0, 0, cw, ch, rx, ry, cw, ch, alpha);
        else layer.drawF(g, 0, 0, cw, ch, r[0], r[1], r[2], r[3], alpha);
        if (!square) {
            if (Theme.dark) OsDraw.outline(g, sx + 1, sy + 1, sw - 2, sh - 2, 2, Theme.alpha(0x18FFFFFF, (int) (0x18 * alpha)));
            OsDraw.outline(g, sx, sy, sw, sh, 3, Theme.alpha(Theme.BORDER, (int) ((Theme.BORDER >>> 24) * alpha)));
        }
    }

    /** Кнопки окна: закрыть, свернуть, развернуть. Значки проявляются при наведении; у окна не в фокусе — серые. */
    private void lights(GuiGraphics g, Win w, int mx, int my, boolean focused) {
        boolean over = OsDraw.in(5, 4, 34, 13, mx, my);
        float a = Anim.to(Anim.key(1, 1, 7), over, 1.4F);
        int[] colors = {Theme.RED, Theme.YELLOW, Theme.GREEN};
        Sprite[] marks = {OsAtlas.G_TL_X, OsAtlas.G_TL_MIN, w.maximized ? OsAtlas.G_TL_MIN : OsAtlas.G_TL_PLUS};
        for (int k = 0; k < 3; k++) {
            int x = 8 + 10 * k;
            int c = focused || over ? colors[k] : Theme.dark ? 0xFF55555A : 0xFFD3D3D8;
            OsDraw.disc(g, x, 7, 7, Theme.mix(c, 0xFF000000, 0.18F));
            OsDraw.disc(g, x + 1, 8, 5, c);
            OsDraw.fill(g, x + 2, 8, 3, 1, Theme.mix(c, 0xFFFFFFFF, 0.3F));
            if (a > 0.02F) OsDraw.glyph(g, marks[k], x + 2, 9, Theme.alpha(0x99000000, (int) (0x99 * a)));
        }
    }

    // ------------------------------------------------------------------ hit testing
    private Win topAt(int x, int y) {
        for (int i = stack.size() - 1; i >= 0; i--) {
            Win w = stack.get(i);
            if (w.minimized || w.anim == CLOSE || w.anim == MINIMIZE) continue;
            int m = w.maximized ? 0 : EDGE;
            if (OsDraw.in(w.x - m, w.y - m, w.w + 2 * m, w.h + 2 * m, x, y)) return w;
        }
        return null;
    }

    boolean covers(int x, int y) {
        return topAt(x, y) != null;
    }

    private static int edgesAt(Win w, int x, int y) {
        if (w.maximized) return 0;
        int e = 0;
        boolean nearTop = y < w.y + EDGE, nearBottom = y >= w.y + w.h - EDGE;
        boolean nearLeft = x < w.x + EDGE, nearRight = x >= w.x + w.w - EDGE;
        // углы ловятся чуть шире, чтобы их было легко взять
        if (x < w.x + CORNER && (y < w.y + CORNER || y >= w.y + w.h - CORNER)) nearLeft = true;
        if (x >= w.x + w.w - CORNER && (y < w.y + CORNER || y >= w.y + w.h - CORNER)) nearRight = true;
        if (y < w.y + CORNER && (x < w.x + CORNER || x >= w.x + w.w - CORNER)) nearTop = true;
        if (y >= w.y + w.h - CORNER && (x < w.x + CORNER || x >= w.x + w.w - CORNER)) nearBottom = true;
        if (nearLeft) e |= L;
        if (nearRight) e |= R;
        if (nearTop && !OsDraw.in(w.x + 5, w.y + 4, 34, 13, x, y)) e |= T;
        if (nearBottom) e |= B;
        boolean inside = OsDraw.in(w.x, w.y, w.w, w.h, x, y);
        // внутри окна — только тонкая полоса у края, чтобы не мешать кнопкам
        if (inside && !(x < w.x + EDGE || x >= w.x + w.w - EDGE || y < w.y + 2 || y >= w.y + w.h - EDGE)) {
            boolean corner = (x < w.x + CORNER || x >= w.x + w.w - CORNER) && (y >= w.y + w.h - CORNER);
            if (!corner) return 0;
        }
        return e;
    }

    /** Какой курсор показать над точкой. */
    int cursorAt(int x, int y) {
        int e = dragWin != null && dragMode == 2 ? edges : 0;
        if (e == 0) {
            Win w = topAt(x, y);
            if (w != null && w.anim == NONE) e = edgesAt(w, x, y);
        }
        if (e == 0) return CUR_ARROW;
        if ((e & (L | R)) != 0 && (e & (T | B)) != 0) return ((e & L) != 0) == ((e & T) != 0) ? CUR_D1 : CUR_D2;
        return (e & (L | R)) != 0 ? CUR_H : CUR_V;
    }

    // ------------------------------------------------------------------ input
    boolean click(int x, int y) {
        Win w = topAt(x, y);
        if (w == null) return false;
        if (w.anim != NONE && w.anim != ZOOM) return true;
        if (w != front()) raise(w);
        int e = edgesAt(w, x, y);
        if (e != 0) {
            begin(w, 2, x, y);
            edges = e;
            return true;
        }
        int lx = x - w.x, ly = y - w.y;
        if (OsDraw.in(5, 4, 34, 13, lx, ly)) {
            int k = Mth.clamp((lx - 5) / 10, 0, 2);
            os.click();
            if (k == 0) close(w);
            else if (k == 1) minimize(w);
            else toggleMax(w);
            return true;
        }
        boolean title = ly < TITLE;
        long now = System.currentTimeMillis();
        // двойной щелчок по заголовку — развернуть (у любого приложения, даже если оно само ловит щелчки сверху)
        if (title && lastTitleWin == w && now - lastTitleClick < 350 && Math.abs(x - lastTitleX) < 5 && Math.abs(y - lastTitleY) < 5) {
            lastTitleWin = null;
            os.click();
            toggleMax(w);
            return true;
        }
        int before = os.clicks;
        boolean handled = w.app.click(lx, ly);
        boolean pressed = os.clicks != before || handled && w.app.ownSounds();                       // приложение нажало кнопку
        if (title && !pressed && !w.app.grabbing()) {
            lastTitleClick = now;
            lastTitleWin = w;
            lastTitleX = x;
            lastTitleY = y;
        } else lastTitleWin = null;
        if (title && !pressed && !w.app.grabbing()) {                // пустое место заголовка — тащим окно
            begin(w, 1, x, y);
            grabX = lx;
            grabY = ly;
            return true;
        }
        dragWin = w;
        dragMode = 3;                                                // ползунки, перемотка и перетаскивание внутри приложения
        return true;
    }

    private void begin(Win w, int mode, int x, int y) {
        dragWin = w;
        dragMode = mode;
        startRect = w.rect();
        startMX = x;
        startMY = y;
    }

    void drag(int x, int y) {
        Win w = dragWin;
        if (w == null || !stack.contains(w)) return;
        switch (dragMode) {
            case 1 -> {                                             // перенос
                if (w.maximized || w.snapped) {                     // утащили развёрнутое — возвращаем размер
                    if (Math.abs(x - startMX) + Math.abs(y - startMY) < 4) return;
                    w.maximized = false;
                    w.snapped = false;
                    int[] n = w.normal != null ? w.normal : defaultRect(w.app, w.index);
                    grabX = Math.min(n[2] - 50, Math.max(44, grabX * n[2] / Math.max(1, w.w)));
                    set(w, new int[] {x - grabX, y - grabY, n[2], n[3]});
                }
                w.x = Mth.clamp(x - grabX, 0, OsDraw.W - w.w);
                w.y = Mth.clamp(y - grabY, MAX_Y, OsDraw.H - w.h);
                if (w.y <= MAX_Y + 2) w.y = MAX_Y;
                // как в Windows: к левому/правому краю — половина экрана, к строке меню — весь экран
                int was = snap;
                snap = x <= 2 ? 1 : x >= OsDraw.W - 3 ? 2 : y <= Shell.MENU_H ? 3 : 0;
                if (snap != 0 && was == 0) {
                    int[] from = w.rect();
                    for (int i = 0; i < 4; i++) snapRect[i] = from[i];
                }
            }
            case 2 -> {                                             // растягивание за край или угол
                int[] s = startRect;
                int dx = x - startMX, dy = y - startMY;
                int nx = s[0], ny = s[1], nw = s[2], nh = s[3];
                int minW = w.app.minWidth(), minH = w.app.minHeight();
                if ((edges & R) != 0) nw = Mth.clamp(s[2] + dx, minW, OsDraw.W - s[0]);
                if ((edges & B) != 0) nh = Mth.clamp(s[3] + dy, minH, OsDraw.H - s[1]);
                if ((edges & L) != 0) {
                    nw = Mth.clamp(s[2] - dx, minW, s[0] + s[2]);
                    nx = s[0] + s[2] - nw;
                }
                if ((edges & T) != 0) {
                    nh = Mth.clamp(s[3] - dy, minH, s[1] + s[3] - MAX_Y);
                    ny = s[1] + s[3] - nh;
                }
                set(w, new int[] {nx, ny, nw, nh});
            }
            case 3 -> w.app.drag(x - w.x, y - w.y);
            default -> {}
        }
    }

    void release() {
        if (dragWin != null) {
            if (dragMode == 1 && snap != 0) applySnap(dragWin);
            else if (dragMode == 1 || dragMode == 2) remember(dragWin);
            dragWin.app.release();
        }
        snap = 0;
        dragWin = null;
        dragMode = 0;
    }

    private void applySnap(Win w) {
        os.click();
        int[] from = w.rect();
        w.normal = startRect != null && !w.maximized && !w.snapped ? startRect : w.normal;
        if (snap == 3) {
            w.maximized = true;
            w.snapped = false;
        } else {
            w.maximized = false;
            w.snapped = true;
        }
        start(w, ZOOM, from, snapTarget(snap));
    }

    boolean scroll(int x, int y, double delta) {
        Win w = topAt(x, y);
        if (w == null || w.anim != NONE) return false;
        return w.app.scroll(x - w.x, y - w.y, delta) || true;
    }

    /** Правая кнопка по содержимому окна. */
    void rightClick(int x, int y) {
        Win w = topAt(x, y);
        if (w == null || w.anim != NONE) return;
        if (w != front()) raise(w);
        w.app.rightClick(x - w.x, y - w.y);
    }

    /** Esc: шаг назад в приложении, иначе свернуть окно. */
    boolean back() {
        Win w = front();
        if (w == null) return false;
        if (!w.app.back()) minimize(w);
        return true;
    }

    void releaseAll() {
        for (Win w : stack) w.app.release();
    }
}
