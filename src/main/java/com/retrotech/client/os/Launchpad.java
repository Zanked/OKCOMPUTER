package com.retrotech.client.os;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Launchpad: все приложения компьютера крупными иконками поверх затемнённого стола. Поиск набором с клавиатуры,
 * страницы (колесо), правая кнопка — то же меню, что в доке. Esc, щелчок мимо или F4 — закрыть.
 */
final class Launchpad {
    private static final int COLS = 6, ROWS = 3, CELL_W = 72, CELL_H = 64, TOP = 58, ICON = 40;

    private final OsScreen os;
    private boolean visible;
    private long openedAt, closedAt;
    private final StringBuilder query = new StringBuilder();
    private int page;
    private float pageF;
    private record Cell(OsApp app, int x, int y) {}
    private final List<Cell> cells = new ArrayList<>();

    Launchpad(OsScreen os) {
        this.os = os;
    }

    boolean visible() {
        return visible;
    }

    boolean fading() {
        return !visible && closedAt > 0 && System.nanoTime() - closedAt < 150_000_000L;
    }

    void open() {
        if (visible) return;
        visible = true;
        openedAt = System.nanoTime();
        query.setLength(0);
        page = 0;
        pageF = 0;
        os.shell.closePopover();
    }

    void close() {
        if (!visible) return;
        visible = false;
        closedAt = System.nanoTime();
    }

    void toggle() {
        if (visible) close();
        else open();
    }

    private List<OsApp> apps() {
        List<OsApp> all = os.allInstalled();
        String q = query.toString().strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return all;
        List<OsApp> out = new ArrayList<>();
        for (OsApp a : all) if (a.title().toLowerCase(Locale.ROOT).contains(q)) out.add(a);
        return out;
    }

    private int pages(int n) {
        return Math.max(1, (n + COLS * ROWS - 1) / (COLS * ROWS));
    }

    void render(GuiGraphics g, int mx, int my, float pt) {
        float a = visible ? Anim.easeOut((System.nanoTime() - openedAt) / 1.5e8F) : 1 - (System.nanoTime() - closedAt) / 1.5e8F;
        a = Math.max(0, Math.min(1, a));
        cells.clear();
        if (a <= 0) return;
        // затемнение с лёгким цветом — как размытый стол
        fill(g, 0, MENU_TOP, W, H - MENU_TOP, Theme.alpha(0xFF14141C, (int) (0xCC * a)));
        OsDraw.fade = a;
        try {
            // поиск
            int sw = 120, sx = (W - sw) / 2, sy = 24;
            rect(g, sx, sy, sw, 14, 4, 0x33FFFFFF);
            outline(g, sx, sy, sw, 14, 4, 0x40FFFFFF);
            glyph(g, OsAtlas.G_SEARCH, sx + 5, sy + 4, 0xCCFFFFFF);
            String q = query.toString();
            if (q.isEmpty()) text(g, tr("os.retrotech.lp.search"), sx + 15, sy + 4, 0x99FFFFFF, false, sw - 20);
            else {
                String shown = q;
                while (width(shown, false) > sw - 22 && shown.length() > 1) shown = shown.substring(1);
                int tw = text(g, shown, sx + 15, sy + 4, Theme.WHITE, false, sw - 20);
                if ((System.nanoTime() / 530_000_000L) % 2 == 0) fill(g, sx + 15 + tw + 1, sy + 3, 1, 9, Theme.WHITE);
            }
            List<OsApp> list = apps();
            int per = COLS * ROWS, pages = pages(list.size());
            page = Math.max(0, Math.min(pages - 1, page));
            pageF += (page - pageF) * 0.3F;
            if (Math.abs(page - pageF) < 0.01F) pageF = page;
            if (list.isEmpty()) {
                textCentered(g, tr("os.retrotech.lp.none"), W / 2, 120, 0xCCFFFFFF, false, 300);
                return;
            }
            // при открытии иконки «приезжают» из чуть большего масштаба
            float zoom = 1 + 0.12F * (1 - a);
            g.pose().pushPose();
            g.pose().translate(W / 2f, 150, 0);
            g.pose().scale(zoom, zoom, 1);
            g.pose().translate(-W / 2f, -150, 0);
            int gridW = COLS * CELL_W, gx0 = (W - gridW) / 2;
            for (int i = 0; i < list.size(); i++) {
                int pg = i / per, r = i % per / COLS, c = i % COLS;
                int rowX = list.size() < COLS ? gx0 + (COLS - list.size()) * CELL_W / 2 : gx0;
                int x = rowX + c * CELL_W + Math.round((pg - pageF) * W);
                int y = TOP + r * CELL_H;
                if (x + CELL_W < 0 || x > W) continue;
                OsApp app = list.get(i);
                boolean over = visible && in(x + 4, y, CELL_W - 8, CELL_H - 4, mx, my);
                float hv = Anim.to(Anim.key(x, y, 81), over, 1.5F);
                int ix = x + (CELL_W - ICON) / 2, iy = y + 2 - Math.round(2 * hv);
                shadow(g, ix + 3, iy + 4, ICON - 6, ICON - 6, 8, (int) (40 + 40 * hv));
                float dl = os.downloadProgress(app);
                if (dl >= 0) tint(0.55F, 0.55F, 0.55F, 0.9F);
                // иконка 28 px, увеличенная до 40: экран монитора рисуется подробнее холста, так что без «лесенки»
                g.pose().pushPose();
                g.pose().translate(ix, iy, 0);
                g.pose().scale(ICON / 28F, ICON / 28F, 1);
                sprite(g, os.iconOf(app), 0, 0);
                g.pose().popPose();
                if (dl >= 0) {
                    untint();
                    int hc = ICON / 2;
                    disc(g, ix + hc - 10, iy + hc - 10, 20, 0x99000000);
                    int steps = 48;
                    for (int s = 0; s < Math.round(steps * dl); s++) {
                        double ang = -Math.PI / 2 + s * 2 * Math.PI / steps;
                        fill(g, ix + hc + (int) Math.round(Math.cos(ang) * 7) - 1, iy + hc + (int) Math.round(Math.sin(ang) * 7) - 1, 2, 2, Theme.WHITE);
                    }
                }
                if (os.running(app)) disc(g, x + CELL_W / 2 - 1, y + ICON + 3, 3, 0xCCFFFFFF);
                textCentered(g, app.title(), x + CELL_W / 2, y + ICON + 8, Theme.WHITE, false, CELL_W - 4);
                cells.add(new Cell(app, x, y));
            }
            g.pose().popPose();
            // точки страниц
            if (pages > 1) {
                for (int p = 0; p < pages; p++) {
                    int dx = W / 2 - pages * 5 + p * 10 + 2;
                    disc(g, dx, TOP + ROWS * CELL_H + 2, 5, p == page ? Theme.WHITE : 0x60FFFFFF);
                }
            }
        } finally {
            OsDraw.fade = 1;
        }
    }

    private static final int MENU_TOP = 13;

    private OsApp at(int mx, int my) {
        for (Cell c : cells) if (in(c.x() + 4, c.y(), CELL_W - 8, CELL_H - 4, mx, my)) return c.app();
        return null;
    }

    void click(int mx, int my) {
        OsApp app = at(mx, my);
        if (app == null) {
            int pages = pages(apps().size());
            int dotsY = TOP + ROWS * CELL_H + 2;
            if (pages > 1 && my >= dotsY - 3 && my <= dotsY + 8) {
                page = Math.max(0, Math.min(pages - 1, (mx - (W / 2 - pages * 5)) / 10));
                return;
            }
            close();
            return;
        }
        if (os.downloadProgress(app) >= 0) {
            os.click();
            return;
        }
        close();
        os.open(app);
    }

    List<MenuItem> menu(int mx, int my) {
        OsApp app = at(mx, my);
        List<MenuItem> items = new ArrayList<>();
        if (app != null) os.shell.appMenu(items, app);
        else items.add(MenuItem.of(tr("os.retrotech.lp.close"), OsAtlas.G_X, this::close));
        return items;
    }

    void scroll(double delta) {
        int pages = pages(apps().size());
        page = Math.max(0, Math.min(pages - 1, page + (delta < 0 ? 1 : -1)));
    }

    void key(int key, int mods) {
        switch (key) {
            case InputConstants.KEY_BACKSPACE -> {
                if (query.length() > 0) query.setLength(query.length() - 1);
                page = 0;
            }
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                List<OsApp> l = apps();
                if (!l.isEmpty() && os.downloadProgress(l.get(0)) < 0) {
                    close();
                    os.open(l.get(0));
                }
            }
            case InputConstants.KEY_F4 -> close();
            case InputConstants.KEY_LEFT -> page = Math.max(0, page - 1);
            case InputConstants.KEY_RIGHT -> page = Math.min(pages(apps().size()) - 1, page + 1);
            default -> {}
        }
    }

    boolean typed(char c) {
        if (c < ' ' || c == 127 || c == '§' || query.length() >= 24) return true;
        query.append(c);
        page = 0;
        return true;
    }
}
