package com.retrotech.client.os;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.apps.MusicApp;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Строка меню (фирменный глаз ParanoidOS слева, справа музыка, пункт управления и часы — без названий приложений),
 * док (подпрыгивающие иконки, подсказки, прячется под развёрнутым окном) и всплывающие меню, которые проявляются.
 */
final class Shell {
    static final int MENU_H = 12;
    /** Приложений в доке (до разделителя и папки). */
    static final int DOCK_H = 36, DOCK_Y = H - 4 - DOCK_H, SLOT = 32;
    /** Ширина дока зависит от числа приложений (их ставят и удаляют). */
    /** Слотов слева от разделителя: Launchpad + приложения. */
    static int APPS = 8, DOCK_W = 4 + APPS * SLOT + 9 + SLOT + 4, DOCK_X = (W - DOCK_W) / 2;

    static void layoutDock(int apps) {
        APPS = apps + 1;
        DOCK_W = 4 + APPS * SLOT + 9 + SLOT + 4;
        DOCK_X = (W - DOCK_W) / 2;
    }
    private static final int CC_W = 150, CC_X = W - CC_W - 4, CC_Y = 14, CC_H = 184;

    private enum Pop { NONE, LOGO, CC, CONTEXT }

    private final OsScreen os;
    private Pop pop = Pop.NONE;
    private OsApp bounceApp;
    private long bounceAt;
    /** Слайдер пункта управления, который сейчас тянут: 0 — яркость, 1 — громкость. */
    private int dragging = -1;
    private int ccIconX = W, noteX = W, clockX = W, clockW;
    /** Меню, которое сейчас гаснет (для плавного закрытия), и когда оно открылось / закрылось. */
    private Pop fading = Pop.NONE;
    private long popAt, fadeAt;
    /** Насколько спрятан док (0 — на месте, 1 — уехал вниз). */
    private float dockHide;

    private Sprite noteIcon;
    private String noteTitle, noteBody;
    private long noteAt = -1;
    /** Что делать по щелчку на уведомлении (null — ничего). */
    private Runnable noteAction;

    Shell(OsScreen os) {
        this.os = os;
    }

    boolean popoverOpen() {
        return pop != Pop.NONE;
    }

    void closePopover() {
        if (pop != Pop.NONE) {
            fading = pop;
            fadeAt = System.nanoTime();
        }
        pop = Pop.NONE;
    }

    private void openPopover(Pop p) {
        pop = p;
        popAt = System.nanoTime();
        fading = Pop.NONE;
    }

    /** Сдвиг дока вниз в пикселях. */
    int dockOffset() {
        return Math.round(dockOffsetF());
    }

    float dockOffsetF() {
        return DOCK_H * 1.25F * dockHide;
    }

    /** Куда сворачивается окно приложения k (иконка в доке; −1 — к Launchpad). */
    int[] slotRect(int k) {
        return new int[] {slotX(k + 1), DOCK_Y + 4 + dockOffset(), 28, 28};
    }

    // ------------------------------------------------------------------ контекстное меню
    private MenuItem[] ctxItems = new MenuItem[0];
    private int ctxX, ctxY;

    /** Открыть контекстное меню у точки (x, y): оно не вылезает за экран. */
    void context(int x, int y, java.util.List<MenuItem> items) {
        if (items.isEmpty()) return;
        ctxItems = items.toArray(new MenuItem[0]);
        int w = menuWidth(ctxItems), h = menuHeight(ctxItems);
        ctxX = Math.max(2, Math.min(W - w - 2, x));
        ctxY = y + h > H - 2 ? Math.max(MENU_H + 1, y - h) : y;
        openPopover(Pop.CONTEXT);
    }

    /** Уведомление в правом верхнем углу (как системные баннеры): значок приложения, заголовок, текст. */
    void notify(Sprite icon, String title, String body) {
        notify(icon, title, body, null);
    }

    void notify(Sprite icon, String title, String body, Runnable action) {
        Notifs.add(icon, os.appNameFor(icon), title, body, action);
        if (Notifs.dnd() || os.lock.locked()) return;            // тихо: только в центр уведомлений
        noteAction = action;
        noteIcon = icon;
        noteTitle = title;
        noteBody = body;
        noteAt = System.nanoTime();
    }

    private void notification(GuiGraphics g) {
        if (noteAt < 0) return;
        float age = (System.nanoTime() - noteAt) / 1e9F;
        float life = noteAction != null ? 4.2F : 2.8F;
        if (age > life) {
            noteAt = -1;
            return;
        }
        int w = 168, h = 32;
        float k = age < 0.2F ? 1 - age / 0.2F : age > life - 0.3F ? (age - life + 0.3F) / 0.3F : 0;
        float xf = W - w - 6 + (w + 12) * k * k;
        int x = (int) Math.floor(xf), y = MENU_H + 4;
        g.pose().pushPose();
        g.pose().translate(xf - x, 0, 0);
        notificationBody(g, x, y, w, h);
        g.pose().popPose();
    }

    private void notificationBody(GuiGraphics g, int x, int y, int w, int h) {
        panel(g, x, y, w, h);
        Glass.appIcon(g, noteIcon, x + 5, y + 4, 1);
        String now = tr("os.retrotech.shell.now");
        textRight(g, now, x + w - 7, y + 7, Theme.TEXT3, false, 40);
        text(g, noteTitle, x + 35, y + 7, Theme.TEXT, true, w - 48 - width(now, false));
        text(g, noteBody, x + 35, y + 17, Theme.TEXT2, false, w - 41);
    }

    void bounce(OsApp app) {
        bounceApp = app;
        bounceAt = System.nanoTime();
    }

    private boolean overNote(int x, int y) {
        return noteAt >= 0 && noteAction != null && in(W - 168 - 6, MENU_H + 4, 168, 32, x, y);
    }

    boolean overChrome(int x, int y) {
        return overNote(x, y) || os.nc.contains(x, y) || y < MENU_H + 1 || (dockHide < 0.5F && in(DOCK_X, DOCK_Y + dockOffset(), DOCK_W, DOCK_H, x, y)) || (pop != Pop.NONE && inR(popRect(pop), x, y));
    }

    private static boolean inR(int[] r, int x, int y) {
        return OsDraw.in(r[0], r[1], r[2], r[3], x, y);
    }

    // ------------------------------------------------------------------ render
    void render(GuiGraphics g, int mx, int my, float pt) {
        boolean reveal = my >= H - 8 || (dockHide < 0.5F && in(DOCK_X, DOCK_Y - 14, DOCK_W, DOCK_H + 18, mx, my)) || dragK >= 0;
        boolean hide = os.widgets.editing() || (os.windows.fullscreen() || os.windows.overDock()) && !os.launchpad.visible() && !reveal;
        dockHide = Anim.value(Anim.key(9, 9, 99), hide ? 1 : 0, 0.7F);
        menuBar(g, mx, my);
        dock(g, pop == Pop.NONE ? mx : -999, my);
        g.pose().pushPose();
        g.pose().translate(0, 0, 40);
        notification(g);
        g.pose().popPose();
        // меню проявляются и чуть съезжают вниз (120 мс), при закрытии — гаснут
        Pop shown = pop != Pop.NONE ? pop : fading;
        if (shown == Pop.NONE) return;
        float a;
        if (pop != Pop.NONE) a = Anim.easeOut((System.nanoTime() - popAt) / 1e9F / 0.12F);
        else {
            a = 1 - (System.nanoTime() - fadeAt) / 1e9F / 0.1F;
            if (a <= 0) {
                fading = Pop.NONE;
                return;
            }
        }
        // рисуем прямо на экран: общая прозрачность через OsDraw.fade, сдвиг — дробный (экран рисуется с запасом)
        g.pose().pushPose();
        g.pose().translate(0, -4 * (1 - a), 50);
        OsDraw.fade = Math.max(0, Math.min(1, a));
        try {
            switch (shown) {
                case LOGO -> menu(g, logoItems(), 4, MENU_H + 1, pop != Pop.NONE ? mx : -999, my);
                case CONTEXT -> menu(g, ctxItems, ctxX, ctxY, pop != Pop.NONE ? mx : -999, my);
                case CC -> controlCenter(g, pop != Pop.NONE ? mx : -999, my, pt);
                default -> {}
            }
        } finally {
            OsDraw.fade = 1;
        }
        g.pose().popPose();
    }

    /** Сила «сигнала» 1–3 по задержке до сервера; 0 — не в сети. */
    private static int wifiBars() {
        var mc = Minecraft.getInstance();
        var conn = mc.getConnection();
        if (conn == null || mc.player == null) return 0;
        var info = conn.getPlayerInfo(mc.player.getUUID());
        int ping = info != null ? info.getLatency() : 0;
        return ping < 150 ? 3 : ping < 400 ? 2 : 1;
    }

    private void menuBar(GuiGraphics g, int mx, int my) {
        if (Glass.ON) Glass.frost(g, 0, 0, W, MENU_H, new int[0], ALL);
        else fill(g, 0, 0, W, MENU_H, Theme.MENUBAR);
        fill(g, 0, MENU_H, W, 1, Theme.dark ? 0x66000000 : 0x14000000);
        int fg = Theme.MENUTEXT;
        boolean overLogo = in(2, 0, 19, MENU_H, mx, my);
        float h = Anim.to(Anim.key(2, 0, 50), pop == Pop.LOGO || overLogo && pop == Pop.NONE, 1.5F);
        if (h > 0.02F) rect(g, 2, 1, 19, MENU_H - 2, 2, Theme.alpha(Theme.dark ? 0x33FFFFFF : 0x1F000000, (int) ((Theme.dark ? 0x33 : 0x1F) * h)));
        glyph(g, OsAtlas.G_LOGO_S, 9, 1, fg);

        Level level = Minecraft.getInstance().level;
        int x = W - 8;
        if (level != null) {
            long[] t = WorldInfo.time(level);
            String clock = tr("os.retrotech.shell.day", t[2]) + "  " + WorldInfo.clock(level);
            int cw = width(clock, false);
            clockX = x - cw - 3;
            clockW = cw + 6;
            // часы — кнопка центра уведомлений
            boolean oc = in(clockX, 0, clockW, MENU_H, mx, my) && pop == Pop.NONE;
            if (oc || os.nc.open()) rect(g, clockX, 1, clockW, MENU_H - 2, 2, Theme.dark ? 0x33FFFFFF : 0x1F000000);
            textRight(g, clock, x, 2, fg, false, 160);
            x -= cw + 10;
            if (Notifs.unread() > 0 && !os.nc.open()) {
                disc(g, x + 2, 4, 5, 0xFFFF3B30);
                x -= 6;
            }
        } else clockW = 0;
        if (Notifs.dnd()) {
            glyph(g, OsAtlas.G_MOON, x - 7, 2, fg);
            x -= 12;
        }
        ccIconX = x - 9;
        float hc = Anim.to(Anim.key(3, 0, 50), pop == Pop.CC || in(ccIconX - 3, 0, 15, MENU_H, mx, my) && pop == Pop.NONE, 1.5F);
        if (hc > 0.02F) rect(g, ccIconX - 3, 1, 15, MENU_H - 2, 2, Theme.alpha(Theme.dark ? 0x33FFFFFF : 0x1F000000, (int) ((Theme.dark ? 0x33 : 0x1F) * hc)));
        glyph(g, OsAtlas.G_CC, ccIconX, 1, fg);
        x = ccIconX - 8;
        // Wi-Fi: дуги по пингу до сервера (в одиночной игре — всегда полный сигнал)
        int bars = wifiBars();
        if (bars > 0) {
            int wx = x - 11;
            glyph(g, OsAtlas.G_WIFI, wx, 3, Theme.alpha(fg, 0x40));
            glyph(g, bars >= 3 ? OsAtlas.G_WIFI : bars == 2 ? OsAtlas.G_WIFI2 : OsAtlas.G_WIFI1, wx, 3, fg);
            x -= 16;
        }
        if (MusicPlayer.current() != null) {
            noteX = x - 9;
            boolean over = in(noteX - 3, 0, 15, MENU_H, mx, my) && pop == Pop.NONE;
            if (over) rect(g, noteX - 3, 1, 15, MENU_H - 2, 2, Theme.dark ? 0x33FFFFFF : 0x1F000000);
            if (MusicPlayer.playing()) equalizer(g, noteX + 1, 2, fg);
            else glyph(g, OsAtlas.G_NOTE, noteX, 2, fg);
        } else noteX = W;
    }

    /** Пляшущие полоски «сейчас играет» 7x8. */
    static void equalizer(GuiGraphics g, int x, int y, int color) {
        double s = (System.nanoTime() % 1_000_000_000_000L) / 1e9;
        for (int k = 0; k < 3; k++) {
            int h = 2 + (int) Math.round(3 * (1 + Math.sin(s * (7 + 2.3 * k) + k * 1.7)));
            fill(g, x + 3 * k, y + 8 - h, 2, h, color);
        }
    }

    private void dock(GuiGraphics g, int mx, int my) {
        float offF = dockOffsetF();
        if (offF >= DOCK_H + 6) return;
        g.pose().pushPose();
        g.pose().translate(0, offF - (int) offF, 0);      // док выезжает плавно, по долям пикселя
        dockBody(g, mx, my, (int) offF);
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ dock: перетаскивание иконок
    /** Нажали на приложение k (ещё не ясно — щелчок или перенос); тащат приложение dragK. */
    private int pressK = -1, dragK = -1, pressX, pressY, dragX, dragY;
    private long poofAt;
    private int poofX, poofY;

    /** Вытащили из дока выше этой линии — отпустишь, и иконка уберётся. */
    private boolean outOfDock(int my) {
        return my < DOCK_Y - 22;
    }

    /** Куда встанет перетаскиваемая иконка среди остальных (0..n-1). */
    private int insertAt(int n) {
        int base = DOCK_X + 4 + SLOT + 2;
        return Math.max(0, Math.min(n - 1, Math.round((dragX - 14 - base) / (float) SLOT)));
    }

    private void dockBody(GuiGraphics g, int mx, int my, int off) {
        int dy = DOCK_Y + off;
        if (Glass.ON) Glass.clear(g, DOCK_X, dy, DOCK_W, DOCK_H, 6);
        else {
            rect(g, DOCK_X, dy, DOCK_W, DOCK_H, 5, Theme.DOCK);
            outline(g, DOCK_X, dy, DOCK_W, DOCK_H, 5, Theme.DOCK_EDGE);
        }
        String tip = null;
        int tipX = 0;
        float tipA = 0;
        int n = os.apps.length;
        boolean dragging = dragK >= 0 && dragK < n;
        boolean inside = dragging && !outOfDock(dragY);
        int gap = inside ? insertAt(n) : -1;
        // слот 0 — Launchpad, 1..n — приложения, n+1 — папка с музыкой
        for (int s = 0; s <= n + 1; s++) {
            int k = s - 1;
            OsApp app = k >= 0 && k < n ? os.apps[k] : null;
            if (dragging && k == dragK) continue;
            int target = slotX(s);
            if (app != null && inside) {
                int v = k < dragK ? k : k - 1;           // место среди оставшихся, с дыркой под перетаскиваемую
                target = slotX(v + (v >= gap ? 1 : 0) + 1);
            }
            int x = app != null ? Math.round(Anim.value(Anim.key(os.idOf(app).hashCode(), 7, 61), target, 1.4F)) : target;
            boolean over = dragK < 0 && in(slotX(s) - 2, dy, SLOT, DOCK_H, mx, my);
            float lift = Anim.to(Anim.key(s, 0, 60), over, 1.3F);
            float yf = dy + 4 - 4 * lift;
            if (app != null && app == bounceApp) {
                float age = (System.nanoTime() - bounceAt) / 1e9F;
                if (age < 0.7F) yf -= 7 * (float) Math.abs(Math.sin(age * Math.PI / 0.35F)) * (1 - age / 0.7F);
            }
            int y = (int) Math.floor(yf);
            g.pose().pushPose();
            g.pose().translate(0, yf - y, 0);
            float dl = app != null ? os.downloadProgress(app) : -1;
            if (dl >= 0) tint(0.55F, 0.55F, 0.55F, 0.85F);
            Sprite icon = s == 0 ? OsAtlas.APP_LAUNCHPAD : app != null ? os.icons[k] : OsAtlas.APP_FOLDER;
            Glass.appIcon(g, icon, x, y, 1);
            if (dl >= 0) {
                untint();
                disc(g, x + 6, y + 6, 16, 0x99000000);
                ring(g, x + 14, y + 14, 6, dl, Theme.WHITE);
            }
            g.pose().popPose();
            boolean on = app != null ? os.running(app) : s == 0 && os.launchpad.visible();
            if (on) fill(g, x + 13, dy + DOCK_H - 3, 2, 2, Theme.dark ? 0xE6FFFFFF : 0xCC1D1D1F);
            int badge = app == null ? 0 : os.idOf(app).equals("food") ? com.retrotech.client.ClientOrders.active(0)
                    : os.idOf(app).equals("tools") ? com.retrotech.client.ClientOrders.active(1)
                    : app == os.chat() ? com.retrotech.client.chat.ClientChat.unreadTotal()
                    : os.idOf(app).equals("mail") ? com.retrotech.client.apps.ClientApps.unreadMail() : 0;
            if (badge > 0) Ui.counter(g, x + 25, y - 2, badge, 0xFFFF3B30, Theme.WHITE);
            if (lift > tipA && pop == Pop.NONE) {
                tipA = lift;
                tip = s == 0 ? "Launchpad" : app != null ? app.title() : tr("os.retrotech.shell.folder");
                tipX = x + 14;
            }
        }
        int sx = DOCK_X + 4 + APPS * SLOT + 4;
        fill(g, sx, dy + 6, 1, DOCK_H - 12, Theme.dark ? 0x33FFFFFF : 0x26000000);
        if (tip != null && tipA > 0.35F) tooltip(g, tip, tipX, dy - 4 - Math.round(3 * (1 - tipA)));
        // перетаскиваемая иконка — под мышью; вытащили из дока — полупрозрачная с подписью «Убрать»
        if (dragging) {
            OsApp app = os.apps[dragK];
            boolean out = outOfDock(dragY);
            g.pose().pushPose();
            g.pose().translate(0, 0, 30);
            if (out) tint(1, 1, 1, 0.6F);
            Glass.appIcon(g, os.icons[dragK], dragX - 14, dragY - 14, 1);
            if (out) {
                untint();
                tooltip(g, tr("os.retrotech.dock.remove"), dragX, dragY - 16);
            }
            g.pose().popPose();
            if (app == null) dragK = -1;
        }
        // «пуф» на месте убранной иконки
        float pa = (System.nanoTime() - poofAt) / 1e9F;
        if (poofAt > 0 && pa < 0.35F) {
            float k = pa / 0.35F;
            for (int i = 0; i < 8; i++) {
                double ang = i * Math.PI / 4;
                int r = Math.round(4 + 12 * k);
                int px = poofX + (int) Math.round(Math.cos(ang) * r), py = poofY + (int) Math.round(Math.sin(ang) * r);
                int sz = Math.max(1, Math.round(4 * (1 - k)));
                fill(g, px - sz / 2, py - sz / 2, sz, sz, Theme.alpha(0xFFFFFFFF, (int) (230 * (1 - k))));
            }
        }
    }

    /** Нажатие в доке: Launchpad и папка — сразу, приложения — по отпусканию (их можно тащить). */
    private boolean pressDock(int mx, int my) {
        int dy = DOCK_Y + dockOffset();
        if (dockHide >= 0.5F || !in(DOCK_X, dy, DOCK_W, DOCK_H, mx, my)) return false;
        int n = os.apps.length;
        for (int s = 0; s <= n + 1; s++) {
            if (!in(slotX(s) - 2, dy, SLOT, DOCK_H, mx, my)) continue;
            if (s == 0) {
                os.click();
                os.launchpad.toggle();
            } else if (s == n + 1) {
                os.click();
                openFolder();
            } else {
                pressK = s - 1;
                pressX = dragX = mx;
                pressY = dragY = my;
            }
            return true;
        }
        return true;
    }

    private void dockAction(int k) {
        if (k < 0 || k >= os.apps.length) return;
        OsApp app = os.apps[k];
        if (os.downloadProgress(app) >= 0) {
            os.click();
            return;
        }
        os.launchpad.close();
        if (os.front() == app) os.minimize();
        else os.open(app);
    }

    private void dropDock() {
        int k = dragK;
        if (k < 0 || k >= os.apps.length) return;
        OsApp app = os.apps[k];
        String id = os.idOf(app);
        if (outOfDock(dragY)) {
            if (Desk.pinned(id)) {
                Desk.unpin(id);
                poofAt = System.nanoTime();
                poofX = dragX;
                poofY = dragY;
                Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.7F, 0.25F));
            }
            return;
        }
        int at = insertAt(os.apps.length);
        java.util.List<OsApp> order = new java.util.ArrayList<>(java.util.Arrays.asList(os.apps));
        order.remove(app);
        java.util.List<String> l = Desk.dock();
        l.remove(id);
        String before = at < order.size() ? os.idOf(order.get(at)) : null;
        int idx = before != null ? l.indexOf(before) : -1;
        if (idx < 0) idx = l.size();
        l.add(idx, id);
        Desk.changed();
        os.click();
    }

    /** Контекстное меню значка в доке (или null — щёлкнули мимо значков). */
    java.util.List<MenuItem> dockMenu(int mx, int my) {
        int dy = DOCK_Y + dockOffset();
        if (dockHide >= 0.5F || !in(DOCK_X, dy, DOCK_W, DOCK_H, mx, my)) return null;
        int n = os.apps.length;
        java.util.List<MenuItem> items = new java.util.ArrayList<>();
        for (int s = 0; s <= n + 1; s++) {
            if (!in(slotX(s) - 2, dy, SLOT, DOCK_H, mx, my)) continue;
            if (s == 0) {
                items.add(MenuItem.of(tr("os.retrotech.ctx.open"), OsAtlas.G_GRID, os.launchpad::toggle));
                items.add(MenuItem.of(tr("os.retrotech.ctx.edit_widgets"), OsAtlas.G_APPEARANCE, os.widgets::startEditing));
            } else if (s == n + 1) {
                items.add(MenuItem.of(tr("os.retrotech.ctx.open"), OsAtlas.G_FOLDER, Shell::openFolder));
            } else {
                appMenu(items, os.apps[s - 1]);
            }
            return items;
        }
        return items;
    }

    /** Пункты для приложения (в доке и в Launchpad). */
    void appMenu(java.util.List<MenuItem> items, OsApp app) {
        String id = os.idOf(app);
        boolean running = os.running(app), dl = os.downloadProgress(app) >= 0;
        if (dl) {
            items.add(MenuItem.danger(tr("os.retrotech.ctx.cancel_dl"), OsAtlas.G_X, () -> Installed.cancel(id)));
            return;
        }
        items.add(MenuItem.of(tr(running ? "os.retrotech.ctx.show" : "os.retrotech.ctx.open"), OsAtlas.G_CHEV_R, () -> {
            os.launchpad.close();
            os.open(app);
        }));
        if (running) items.add(MenuItem.of(tr("os.retrotech.ctx.quit"), OsAtlas.G_X, () -> os.close(app)));
        items.add(MenuItem.SEP);
        if (Desk.pinned(id)) items.add(MenuItem.of(tr("os.retrotech.ctx.unpin"), OsAtlas.G_MINUS, () -> Desk.unpin(id)));
        else items.add(MenuItem.of(tr("os.retrotech.ctx.pin"), OsAtlas.G_PIN, () -> Desk.pin(id)));
        items.add(MenuItem.of(tr("os.retrotech.ctx.in_store"), OsAtlas.G_STAR, () -> {
            os.launchpad.close();
            os.showInStore(id, false);
        }));
        if (os.removable(id)) {
            items.add(MenuItem.SEP);
            items.add(MenuItem.danger(tr("os.retrotech.ctx.uninstall"), OsAtlas.G_TRASH, () -> {
                os.launchpad.close();
                os.showInStore(id, true);
            }));
        }
    }

    private static void tooltip(GuiGraphics g, String s, int cx, int bottom) {
        Ui.tooltip(g, s, cx, bottom);
    }

    /** Дуга загрузки из пикселей: доля f по часовой от 12 часов. */
    private static void ring(GuiGraphics g, int cx, int cy, int r, float f, int color) {
        int steps = 48;
        for (int i = 0; i < Math.round(steps * f); i++) {
            double a = -Math.PI / 2 + i * 2 * Math.PI / steps;
            int px = cx + (int) Math.round(Math.cos(a) * r) - 1, py = cy + (int) Math.round(Math.sin(a) * r) - 1;
            fill(g, px, py, 2, 2, color);
        }
    }

    private static int slotX(int s) {
        return DOCK_X + 4 + s * SLOT + (s >= APPS ? 9 : 0) + 2;
    }

    // ------------------------------------------------------------------ menus
    private MenuItem[] logoItems() {
        return new MenuItem[] {
                MenuItem.of(tr("os.retrotech.shell.about"), null, () -> os.openSettings(4)),
                MenuItem.SEP,
                MenuItem.of(tr("os.retrotech.shell.settings"), null, () -> os.openSettings(0)),
                MenuItem.of("Launchpad", null, os.launchpad::open),
                MenuItem.of(tr("os.retrotech.ctx.edit_widgets"), null, os.widgets::startEditing),
                MenuItem.of(tr("os.retrotech.shell.folder_open"), null, Shell::openFolder),
                MenuItem.SEP,
                MenuItem.of(tr("os.retrotech.lock.lock"), null, os.lock::lock),
                MenuItem.of(tr("os.retrotech.shell.shutdown"), null, os::shutdown)};
    }

    static void openFolder() {
        Library.rescan();
        Util.getPlatform().openFile(Library.folder().toFile());
    }

    private static boolean hasIcons(MenuItem[] items) {
        for (MenuItem i : items) if (!i.separator() && (i.icon() != null || i.checked())) return true;
        return false;
    }

    private static int menuWidth(MenuItem[] items) {
        int w = 90, pad = hasIcons(items) ? 32 : 20;
        for (MenuItem i : items) if (!i.separator()) w = Math.max(w, width(i.label(), false) + pad);
        return Math.min(w, 200);
    }

    private static int menuHeight(MenuItem[] items) {
        int h = 6;
        for (MenuItem i : items) h += i.separator() ? 7 : 12;
        return h;
    }

    private int[] popRect(Pop p) {
        return switch (p) {
            case LOGO -> new int[] {4, MENU_H + 1, menuWidth(logoItems()), menuHeight(logoItems())};
            case CONTEXT -> new int[] {ctxX, ctxY, menuWidth(ctxItems), menuHeight(ctxItems)};
            case CC -> new int[] {CC_X, CC_Y, CC_W, CC_H};
            default -> new int[] {0, 0, 0, 0};
        };
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        shadow(g, x, y, w, h, 4, Theme.dark ? 0x60 : 0x26);
        if (Glass.ON) {
            Glass.frost(g, x, y, w, h, 4);
            return;
        }
        rect(g, x, y, w, h, 4, Theme.POPOVER);
        if (Theme.dark) outline(g, x + 1, y + 1, w - 2, h - 2, 3, 0x14FFFFFF);
        outline(g, x, y, w, h, 4, Theme.dark ? 0xCC000000 : 0x2A000000);
    }

    private void menu(GuiGraphics g, MenuItem[] items, int x, int y, int mx, int my) {
        int w = menuWidth(items), h = menuHeight(items);
        boolean icons = hasIcons(items);
        panel(g, x, y, w, h);
        int iy = y + 3;
        for (MenuItem i : items) {
            if (i.separator()) {
                fill(g, x + 6, iy + 3, w - 12, 1, Theme.SEP);
                iy += 7;
                continue;
            }
            boolean over = OsDraw.in(x + 3, iy, w - 6, 12, mx, my);
            int hl = i.danger() ? Theme.BAD : Theme.ACCENT;
            if (over) rect(g, x + 3, iy, w - 6, 12, 2, hl);
            int fg = over ? Theme.WHITE : i.danger() ? Theme.BAD : Theme.TEXT;
            int tx = x + 10;
            if (icons) {
                if (i.checked()) glyph(g, OsAtlas.G_CHECK, x + 8, iy + 3, fg);
                else if (i.icon() != null) glyph(g, i.icon(), x + 12 - i.icon().w() / 2, iy + 6 - i.icon().h() / 2, over ? Theme.WHITE : i.danger() ? Theme.BAD : Theme.TEXT2);
                tx = x + 22;
            }
            text(g, i.label(), tx, iy + 2, fg, false, w - (tx - x) - 6);
            iy += 12;
        }
    }

    private boolean clickMenu(MenuItem[] items, int x, int y, int mx, int my) {
        int w = menuWidth(items);
        int iy = y + 3;
        for (MenuItem i : items) {
            if (i.separator()) {
                iy += 7;
                continue;
            }
            if (OsDraw.in(x + 3, iy, w - 6, 12, mx, my)) {
                closePopover();
                os.click();
                i.action().run();
                return true;
            }
            iy += 12;
        }
        return false;
    }

    // ------------------------------------------------------------------ control center
    private void controlCenter(GuiGraphics g, int mx, int my, float pt) {
        int x = CC_X, y = CC_Y;
        panel(g, x, y, CC_W, CC_H);
        int tile = Theme.dark ? 0x14FFFFFF : 0x0F000000;
        // «Не беспокоить»: щелчок — по кругу (на час → до утра → всегда → выкл)
        boolean dnd = Notifs.dnd();
        boolean od = OsDraw.in(x + 6, y + 6, CC_W - 12, 26, mx, my);
        rect(g, x + 6, y + 6, CC_W - 12, 26, 3, od ? (Theme.dark ? 0x22FFFFFF : 0x18000000) : tile);
        disc(g, x + 11, y + 10, 18, dnd ? 0xFF5E5CE6 : Theme.dark ? 0x26FFFFFF : 0x1A000000);
        glyph(g, OsAtlas.G_MOON, x + 16, y + 14, dnd ? Theme.WHITE : Theme.TEXT2);
        text(g, tr("os.retrotech.dnd.title"), x + 34, y + 10, Theme.TEXT, true, CC_W - 46);
        text(g, Notifs.dndLabel(), x + 34, y + 20, dnd ? 0xFF7D7AFF : Theme.TEXT2, false, CC_W - 46);
        y += 32;
        // плитки: тема и эффект ЭЛТ
        int mode = OsConfig.APPEARANCE.get();
        Sprite themeIcon = mode == 1 ? OsAtlas.G_MOON : mode == 2 ? OsAtlas.G_APPEARANCE : OsAtlas.G_SUN;
        String themeState = tr("os.retrotech.set.appearance" + mode);
        ccTile(g, x + 6, y + 6, tile, themeIcon, tr("os.retrotech.cc.theme"), themeState, mode != 0, mx, my);
        boolean crt = OsConfig.CRT.get();
        ccTile(g, x + 77, y + 6, tile, OsAtlas.G_MONITOR, tr("os.retrotech.cc.crt"), tr(crt ? "os.retrotech.cc.on" : "os.retrotech.cc.off"), crt, mx, my);
        // слайдеры
        rect(g, x + 6, y + 38, CC_W - 12, 30, 3, tile);
        text(g, tr("os.retrotech.cc.display"), x + 12, y + 42, Theme.TEXT, true, 120);
        glyph(g, OsAtlas.G_SUN_S, x + 12, y + 55, Theme.TEXT2);
        Ui.slider(g, x + 24, y + 54, CC_W - 36, (OsConfig.BRIGHTNESS.get() - 40) / 60F);
        rect(g, x + 6, y + 72, CC_W - 12, 30, 3, tile);
        text(g, tr("os.retrotech.cc.sound"), x + 12, y + 76, Theme.TEXT, true, 120);
        glyph(g, OsAtlas.G_SPEAKER_S, x + 12, y + 88, Theme.TEXT2);
        Ui.slider(g, x + 24, y + 88, CC_W - 36, OsConfig.VOLUME.get() / 100F);
        // сейчас играет
        rect(g, x + 6, y + 106, CC_W - 12, 38, 3, tile);
        Library.Track cur = MusicPlayer.current();
        MusicApp.cover(g, cur != null ? cur.cover() : null, x + 11, y + 111, 16);
        int tx = x + 32;
        if (cur != null) {
            text(g, cur.title(), tx, y + 111, Theme.TEXT, true, CC_W - 46);
            text(g, cur.artist() != null ? cur.artist() : tr("os.retrotech.music.unknown"), tx, y + 120, Theme.TEXT2, false, CC_W - 46);
        } else {
            text(g, tr("os.retrotech.music.nothing"), tx, y + 115, Theme.TEXT2, false, CC_W - 46);
        }
        int by = y + 131;
        Ui.iconButton(g, OsAtlas.G_PREV, x + 40, by, 11, Theme.TEXT, OsDraw.in(x + 40, by, 11, 11, mx, my));
        Ui.iconButton(g, MusicPlayer.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, x + 69, by, 11, Theme.TEXT, OsDraw.in(x + 69, by, 11, 11, mx, my));
        Ui.iconButton(g, OsAtlas.G_NEXT, x + 98, by, 11, Theme.TEXT, OsDraw.in(x + 98, by, 11, 11, mx, my));
    }

    private static void ccTile(GuiGraphics g, int x, int y, int bg, Sprite icon, String title, String state, boolean on, int mx, int my) {
        rect(g, x, y, 67, 28, 3, OsDraw.in(x, y, 67, 28, mx, my) ? Theme.mix(bg, Theme.dark ? 0x30FFFFFF : 0x20000000, 0.5F) : bg);
        disc(g, x + 5, y + 6, 16, on ? Theme.ACCENT : Theme.CONTROL2);
        glyph(g, icon, x + 13 - icon.w() / 2, y + 14 - icon.h() / 2, on ? Theme.WHITE : Theme.TEXT);
        text(g, title, x + 25, y + 6, Theme.TEXT, true, 42);
        text(g, state, x + 25, y + 15, Theme.TEXT2, false, 42);
    }

    private boolean clickControlCenter(int mx, int my) {
        int x = CC_X, y = CC_Y;
        if (OsDraw.in(x + 6, y + 6, CC_W - 12, 26, mx, my)) {
            os.click();
            Notifs.cycleDnd();
            return true;
        }
        y += 32;
        if (OsDraw.in(x + 6, y + 6, 67, 28, mx, my)) {
            os.click();
            set(OsConfig.APPEARANCE, (OsConfig.APPEARANCE.get() + 1) % 3);
            return true;
        }
        if (OsDraw.in(x + 77, y + 6, 67, 28, mx, my)) {
            os.click();
            set(OsConfig.CRT, !OsConfig.CRT.get());
            return true;
        }
        if (OsDraw.in(x + 20, y + 50, CC_W - 28, 16, mx, my)) {
            dragging = 0;
            drag(mx, my);
            return true;
        }
        if (OsDraw.in(x + 20, y + 84, CC_W - 28, 16, mx, my)) {
            dragging = 1;
            drag(mx, my);
            return true;
        }
        int by = y + 131;
        if (OsDraw.in(x + 38, by - 2, 15, 15, mx, my)) { os.click(); MusicPlayer.prev(); return true; }
        if (OsDraw.in(x + 67, by - 2, 15, 15, mx, my)) { os.click(); MusicPlayer.toggle(); return true; }
        if (OsDraw.in(x + 96, by - 2, 15, 15, mx, my)) { os.click(); MusicPlayer.next(); return true; }
        if (OsDraw.in(x + 6, y + 106, CC_W - 12, 22, mx, my)) { closePopover(); os.open(os.music()); return true; }
        return true;
    }

    boolean drag(int mx, int my) {
        if (pressK >= 0) {
            if (dragK < 0 && (Math.abs(mx - pressX) > 3 || Math.abs(my - pressY) > 3)) dragK = pressK;
            dragX = mx;
            dragY = my;
            return true;
        }
        if (dragging < 0) return false;
        float f = Ui.sliderValue(CC_X + 24, CC_W - 36, mx);   // слайдеры сдвинуты плиткой «Не беспокоить», но по x — те же
        if (dragging == 0) OsConfig.BRIGHTNESS.set(Math.round(40 + f * 60));
        else OsConfig.VOLUME.set(Math.round(f * 100));
        return true;
    }

    void release(int mx, int my) {
        if (pressK >= 0) {
            if (dragK >= 0) dropDock();
            else dockAction(pressK);
            pressK = dragK = -1;
            return;
        }
        if (dragging >= 0) {
            dragging = -1;
            OsConfig.SPEC.save();
        }
    }

    static <T> void set(ModConfigSpec.ConfigValue<T> v, T value) {
        v.set(value);
        OsConfig.SPEC.save();
    }

    // ------------------------------------------------------------------ clicks
    boolean click(int mx, int my) {
        if (os.nc.open()) {
            if (os.nc.contains(mx, my)) {
                os.nc.click(mx, my);
                return true;
            }
            os.nc.close();
            if (!(my < MENU_H + 1 && in(clockX, 0, clockW, MENU_H, mx, my))) return true;   // щелчок мимо только закрывает
            return true;
        }
        if (overNote(mx, my)) {
            Runnable a = noteAction;
            noteAt = -1;
            noteAction = null;
            os.click();
            a.run();
            return true;
        }
        if (pop != Pop.NONE) {
            int[] r = popRect(pop);
            if (inR(r, mx, my)) {
                switch (pop) {
                    case LOGO -> clickMenu(logoItems(), r[0], r[1], mx, my);
                    case CONTEXT -> clickMenu(ctxItems, r[0], r[1], mx, my);
                    case CC -> clickControlCenter(mx, my);
                    default -> {}
                }
                return true;
            }
            Pop was = pop;
            closePopover();
            if (my >= MENU_H + 1) return true;       // клик мимо меню только закрывает его
            if (was == Pop.LOGO && in(2, 0, 19, MENU_H, mx, my)) return true;
            if (was == Pop.CC && in(ccIconX - 3, 0, 15, MENU_H, mx, my)) return true;
            if (was == Pop.CONTEXT) return true;
        }
        if (my < MENU_H + 1) {
            if (in(2, 0, 19, MENU_H, mx, my)) { os.click(); openPopover(Pop.LOGO); }
            else if (in(ccIconX - 3, 0, 15, MENU_H, mx, my)) { os.click(); openPopover(Pop.CC); }
            else if (in(noteX - 3, 0, 15, MENU_H, mx, my)) { os.click(); MusicPlayer.toggle(); }
            else if (clockW > 0 && in(clockX, 0, clockW, MENU_H, mx, my)) { os.click(); closePopover(); os.nc.toggle(); }
            return true;
        }
        return pressDock(mx, my);
    }
}
