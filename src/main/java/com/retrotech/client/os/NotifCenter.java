package com.retrotech.client.os;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Notifs.Notif;
import com.retrotech.client.os.apps.Wrap;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Центр уведомлений (щелчок по часам в строке меню): панель выезжает справа, уведомления сгруппированы по
 * приложениям стопками, стопка раскрывается щелчком, крестик убирает одно или всю группу. Сверху — «Не беспокоить».
 */
final class NotifCenter {
    static final int PW = 178, PX = W - PW - 4, PY = Shell.MENU_H + 3, PH = H - PY - 4;
    private static final int CW = PW - 16;

    private final OsScreen os;
    private boolean open;
    private long at;
    private float scroll, scrollTarget;
    private int contentH;
    private Sprite expanded;

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();

    NotifCenter(OsScreen os) {
        this.os = os;
    }

    boolean open() {
        return open;
    }

    boolean visible() {
        return open || System.nanoTime() - at < 180_000_000L;
    }

    void toggle() {
        if (open) close();
        else {
            open = true;
            at = System.nanoTime();
            scroll = scrollTarget = 0;
            expanded = null;
            Notifs.PC.readAll();
        }
    }

    void close() {
        if (!open) return;
        open = false;
        at = System.nanoTime();
    }

    boolean contains(int x, int y) {
        return open && in(PX, PY, PW, PH, x, y);
    }

    // ------------------------------------------------------------------ отрисовка
    void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        float t = Math.min(1, (System.nanoTime() - at) / 1.8e8F);
        float k = open ? Anim.easeOut(t) : 1 - Anim.easeOut(t);
        if (k <= 0.01F) return;
        int off = Math.round((1 - k) * (PW + 8));
        g.pose().pushPose();
        g.pose().translate(off, 0, 400);
        OsDraw.fade = k;
        try {
            body(g, open ? mx : -999, my);
        } finally {
            OsDraw.fade = 1;
            g.pose().popPose();
        }
        if (!open) hits.clear();
    }

    private void body(GuiGraphics g, int mx, int my) {
        shadow(g, PX, PY, PW, PH, 6, Theme.dark ? 0x70 : 0x30);
        if (Glass.ON) Glass.frost(g, PX, PY, PW, PH, 6);
        else {
            rect(g, PX, PY, PW, PH, 6, Theme.dark ? 0xFA242428 : 0xFAF4F4F7);
            outline(g, PX, PY, PW, PH, 6, Theme.dark ? 0x30FFFFFF : 0x1A000000);
        }
        int x = PX + 8, y = PY + 8;
        // заголовок
        text(g, tr("os.retrotech.nc.title"), x, y, Theme.TEXT, true, CW - 50);
        boolean dnd = Notifs.PC.dnd();
        int bx = PX + PW - 22;
        boolean ob = in(bx, y - 3, 15, 13, mx, my);
        if (dnd || ob) rect(g, bx, y - 3, 15, 13, 3, dnd ? 0xFF5E5CE6 : Theme.HOVER);
        glyph(g, OsAtlas.G_MOON, bx + 4, y - 1, dnd ? Theme.WHITE : Theme.TEXT2);
        hits.add(new Hit(bx, y - 3, 15, 13, () -> {
            os.click();
            Notifs.PC.setDnd(Notifs.PC.dnd() ? 0 : 3);
        }));
        if (!Notifs.PC.all().isEmpty()) {
            String clr = tr("os.retrotech.nc.clear");
            int cw = width(clr, false);
            boolean oc = in(bx - cw - 8, y - 2, cw + 4, 11, mx, my);
            text(g, clr, bx - cw - 6, y, oc ? Theme.TEXT : Theme.TEXT2, false, cw + 2);
            hits.add(new Hit(bx - cw - 8, y - 2, cw + 4, 11, () -> {
                os.click();
                Notifs.PC.clear();
                expanded = null;
            }));
        }
        y += 15;
        if (dnd) {
            rect(g, x, y, CW, 18, 9, Theme.alpha(0xFF5E5CE6, Theme.dark ? 0x55 : 0x2A));
            disc(g, x + 3, y + 3, 12, 0xFF5E5CE6);
            glyph(g, OsAtlas.G_MOON, x + 6, y + 5, Theme.WHITE);
            String s = tr("os.retrotech.dnd.title") + " · " + Notifs.PC.dndLabel();
            text(g, s, x + 19, y + 5, Theme.TEXT, false, CW - 34);
            boolean ox = in(x + CW - 14, y + 3, 12, 12, mx, my);
            glyph(g, OsAtlas.G_X, x + CW - 11, y + 6, ox ? Theme.TEXT : Theme.TEXT3);
            hits.add(new Hit(x + CW - 14, y + 3, 12, 12, () -> {
                os.click();
                Notifs.PC.setDnd(0);
            }));
            y += 24;
        }
        int top = y, bottom = PY + PH - 6;
        List<Notif> all = Notifs.PC.all();
        if (all.isEmpty()) {
            glyph(g, OsAtlas.G_BELL, PX + PW / 2 - 7, top + 40, Theme.TEXT3, 2);
            textCentered(g, tr("os.retrotech.nc.empty"), PX + PW / 2, top + 62, Theme.TEXT3, false, CW);
            return;
        }
        // группы по приложению, по свежести
        Map<Sprite, List<Notif>> groups = new LinkedHashMap<>();
        for (Notif n : all) groups.computeIfAbsent(n.icon, s -> new ArrayList<>()).add(n);
        float max = Math.max(0, contentH - (bottom - top));
        scrollTarget = Math.max(0, Math.min(max, scrollTarget));
        scroll += (scrollTarget - scroll) * 0.35F;
        if (Math.abs(scroll - scrollTarget) < 0.5F) scroll = scrollTarget;
        int cy = top - Math.round(scroll);
        for (Map.Entry<Sprite, List<Notif>> e : groups.entrySet()) {
            List<Notif> list = e.getValue();
            Sprite icon = e.getKey();
            if (icon == expanded && list.size() > 1) {
                // раскрытая группа: заголовок с «Свернуть» и крестиком
                if (cy >= top - 2 && cy + 12 <= bottom) {
                    text(g, list.get(0).app, x + 2, cy + 2, Theme.TEXT, true, CW - 80);
                    String less = tr("os.retrotech.nc.less");
                    int lw = width(less, false) + 10;
                    boolean ol = in(x + CW - lw - 16, cy, lw, 11, mx, my);
                    pill(g, x + CW - lw - 16, cy, lw, 11, ol ? Theme.CONTROL2 : Theme.CONTROL);
                    text(g, less, x + CW - lw - 11, cy + 2, Theme.TEXT2, false, lw);
                    hits.add(new Hit(x + CW - lw - 16, cy, lw, 11, () -> {
                        os.click();
                        expanded = null;
                    }));
                    boolean ox = in(x + CW - 12, cy, 11, 11, mx, my);
                    disc(g, x + CW - 12, cy, 11, ox ? Theme.CONTROL2 : Theme.CONTROL);
                    glyph(g, OsAtlas.G_X, x + CW - 9, cy + 3, Theme.TEXT2);
                    hits.add(new Hit(x + CW - 12, cy, 11, 11, () -> {
                        os.click();
                        Notifs.PC.removeGroup(icon);
                        expanded = null;
                    }));
                }
                cy += 15;
                for (Notif n : list) cy += card(g, n, x, cy, top, bottom, 0, mx, my) + 5;
            } else {
                int extra = list.size() - 1;
                cy += card(g, list.get(0), x, cy, top, bottom, extra, mx, my) + 5 + Math.min(2, extra) * 3;
            }
        }
        contentH = cy + Math.round(scroll) - top;
        if (max > 0) {
            int vh = bottom - top, barH = Math.max(14, vh * vh / Math.max(1, contentH));
            pill(g, PX + PW - 4, top + Math.round((vh - barH) * (scroll / max)), 2, barH, Theme.dark ? 0x40FFFFFF : 0x30000000);
        }
    }

    private static int cardH(Notif n) {
        int lines = n.body.isEmpty() ? 0 : Wrap.clamp(n.body, CW - 34, false, 2).size();
        return 25 + lines * 9 + 4;
    }

    /** Карточка; extra — сколько ещё уведомлений в свёрнутой стопке под ней. */
    private int card(GuiGraphics g, Notif n, int x, int y, int top, int bottom, int extra, int mx, int my) {
        int h = cardH(n);
        if (y < top - 1 || y + h + Math.min(2, extra) * 3 > bottom) return h;
        int bg = Theme.dark ? 0xFF2E2E33 : 0xFFFFFFFF;
        // стопка: края следующих карточек выглядывают снизу
        for (int i = Math.min(2, extra); i >= 1; i--) {
            int inset = 5 * i;
            rect(g, x + inset, y + h - 6 + 3 * i, CW - 2 * inset, 8, 4, Theme.mix(bg, Theme.dark ? 0xFF000000 : 0xFFB0B0B8, 0.12F * i));
        }
        boolean over = in(x, y, CW, h, mx, my);
        shadow(g, x, y, CW, h, 4, Theme.dark ? 0x40 : 0x18);
        rect(g, x, y, CW, h, 5, over ? Theme.mix(bg, Theme.ACCENT, 0.06F) : bg);
        Glass.plainIcon(g, n.icon, x + 6, y + 6, 16 / 28F);
        String app = n.app.toUpperCase(java.util.Locale.ROOT) + (extra > 0 ? "  +" + extra : "");
        String ago = Notifs.ago(n.at);
        int aw = width(ago, false);
        text(g, app, x + 27, y + 6, Theme.TEXT3, false, CW - 36 - aw);
        text(g, ago, x + CW - 6 - aw, y + 6, Theme.TEXT3, false, aw + 2);
        text(g, n.title, x + 27, y + 15, Theme.TEXT, true, CW - 33);
        int ty = y + 25;
        if (!n.body.isEmpty()) {
            for (String l : Wrap.clamp(n.body, CW - 34, false, 2)) {
                text(g, l, x + 27, ty, Theme.TEXT2, false, CW - 33);
                ty += 9;
            }
        }
        if (!n.read) disc(g, x + 2, y + 2, 4, Theme.ACCENT);
        // наведение: крестик в углу — убрать (стопку — целиком)
        if (over) {
            boolean ox = in(x - 4, y - 4, 11, 11, mx, my);
            disc(g, x - 4, y - 4, 11, ox ? 0xFF8E8E93 : Theme.dark ? 0xFF48484E : 0xFFD8D8DE);
            glyph(g, OsAtlas.G_X, x - 1, y - 1, ox ? Theme.WHITE : Theme.TEXT2);
        }
        int extraF = extra;
        hits.add(new Hit(x, y, CW, h, () -> {
            os.click();
            if (extra > 0) {
                expanded = n.icon;
                return;
            }
            close();
            if (n.action != null) n.action.run();
            else os.openByIcon(n.icon);
            Notifs.PC.remove(n);
        }));
        if (over) hits.add(new Hit(x - 4, y - 4, 11, 11, () -> {
            os.click();
            if (extraF > 0) Notifs.PC.removeGroup(n.icon);
            else Notifs.PC.remove(n);
        }));
        return h;
    }

    // ------------------------------------------------------------------ ввод
    boolean click(int mx, int my) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (in(h.x(), h.y(), h.w(), h.h(), mx, my)) {
                h.action().run();
                return true;
            }
        }
        return in(PX, PY, PW, PH, mx, my);
    }

    void scroll(double delta) {
        scrollTarget -= (float) delta * 24;
    }
}
