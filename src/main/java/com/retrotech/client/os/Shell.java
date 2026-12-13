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

/** Строка меню (логотип, приложение, часы, пункт управления), док и всплывающие меню. */
final class Shell {
    static final int MENU_H = 12;
    static final int DOCK_Y = 284, DOCK_H = 32, SLOT = 28, DOCK_W = 4 + 4 * SLOT + 9 + SLOT + 4, DOCK_X = (W - DOCK_W) / 2;
    private static final int CC_W = 150, CC_X = W - CC_W - 4, CC_Y = 14, CC_H = 150;

    private enum Pop { NONE, LOGO, APP, CC }

    private final OsScreen os;
    private Pop pop = Pop.NONE;
    private OsApp bounceApp;
    private long bounceAt;
    /** Слайдер пункта управления, который сейчас тянут: 0 — яркость, 1 — громкость. */
    private int dragging = -1;
    private int ccIconX = W, noteX = W, appX, appW;

    private Sprite noteIcon;
    private String noteTitle, noteBody;
    private long noteAt = -1;

    Shell(OsScreen os) {
        this.os = os;
    }

    boolean popoverOpen() {
        return pop != Pop.NONE;
    }

    void closePopover() {
        pop = Pop.NONE;
    }

    /** Уведомление в правом верхнем углу (как системные баннеры): значок приложения, заголовок, текст. */
    void notify(Sprite icon, String title, String body) {
        noteIcon = icon;
        noteTitle = title;
        noteBody = body;
        noteAt = System.nanoTime();
    }

    private void notification(GuiGraphics g) {
        if (noteAt < 0) return;
        float age = (System.nanoTime() - noteAt) / 1e9F;
        if (age > 2.8F) {
            noteAt = -1;
            return;
        }
        int w = 168, h = 32;
        float k = age < 0.2F ? 1 - age / 0.2F : age > 2.5F ? (age - 2.5F) / 0.3F : 0;
        int x = W - w - 6 + Math.round((w + 12) * k * k), y = MENU_H + 4;
        panel(g, x, y, w, h);
        sprite(g, noteIcon, x + 5, y + 4);
        String now = tr("os.retrotech.shell.now");
        textRight(g, now, x + w - 7, y + 7, Theme.TEXT3, false, 40);
        text(g, noteTitle, x + 35, y + 7, Theme.TEXT, true, w - 48 - width(now, false));
        text(g, noteBody, x + 35, y + 17, Theme.TEXT2, false, w - 41);
    }

    void bounce(OsApp app) {
        bounceApp = app;
        bounceAt = System.nanoTime();
    }

    boolean overChrome(int x, int y) {
        return y < MENU_H + 1 || in(DOCK_X, DOCK_Y, DOCK_W, DOCK_H, x, y) || (pop != Pop.NONE && inR(popRect(), x, y));
    }

    private static boolean inR(int[] r, int x, int y) {
        return OsDraw.in(r[0], r[1], r[2], r[3], x, y);
    }

    // ------------------------------------------------------------------ render
    void render(GuiGraphics g, int mx, int my, float pt) {
        menuBar(g, mx, my);
        dock(g, pop == Pop.NONE ? mx : -999, my);
        g.pose().pushPose();
        g.pose().translate(0, 0, 40);
        notification(g);
        g.pose().popPose();
        if (pop != Pop.NONE) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 50);
            switch (pop) {
                case LOGO -> menu(g, logoItems(), 4, MENU_H + 1, mx, my);
                case APP -> menu(g, appItems(), appX - 4, MENU_H + 1, mx, my);
                case CC -> controlCenter(g, mx, my, pt);
                default -> {}
            }
            g.pose().popPose();
        }
    }

    private void menuBar(GuiGraphics g, int mx, int my) {
        fill(g, 0, 0, W, MENU_H, Theme.MENUBAR);
        fill(g, 0, MENU_H, W, 1, Theme.dark ? 0x66000000 : 0x14000000);
        int fg = Theme.MENUTEXT;
        boolean overLogo = in(3, 0, 15, MENU_H, mx, my);
        if (pop == Pop.LOGO || overLogo && pop == Pop.NONE) rect(g, 3, 1, 15, MENU_H - 2, 2, Theme.dark ? 0x33FFFFFF : 0x1F000000);
        glyph(g, OsAtlas.G_LOGO, 7, 1, fg);
        String name = os.front != null ? os.front.title() : tr("os.retrotech.shell.desktop");
        appX = 24;
        appW = width(name, true);
        if (os.front != null && (pop == Pop.APP || in(appX - 4, 0, appW + 8, MENU_H, mx, my) && pop == Pop.NONE)) {
            rect(g, appX - 4, 1, appW + 8, MENU_H - 2, 2, Theme.dark ? 0x33FFFFFF : 0x1F000000);
        }
        text(g, name, appX, 2, fg, true, 200);

        Level level = Minecraft.getInstance().level;
        int x = W - 8;
        if (level != null) {
            long[] t = WorldInfo.time(level);
            String clock = tr("os.retrotech.shell.day", t[2]) + "  " + WorldInfo.clock(level);
            textRight(g, clock, x, 2, fg, false, 160);
            x -= width(clock, false) + 10;
        }
        ccIconX = x - 9;
        if (pop == Pop.CC || in(ccIconX - 3, 0, 15, MENU_H, mx, my) && pop == Pop.NONE) rect(g, ccIconX - 3, 1, 15, MENU_H - 2, 2, Theme.dark ? 0x33FFFFFF : 0x1F000000);
        glyph(g, OsAtlas.G_CC, ccIconX, 1, fg);
        x = ccIconX - 8;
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
        rect(g, DOCK_X, DOCK_Y, DOCK_W, DOCK_H, 4, Theme.DOCK);
        outline(g, DOCK_X, DOCK_Y, DOCK_W, DOCK_H, 4, Theme.DOCK_EDGE);
        String tip = null;
        int tipX = 0;
        for (int k = 0; k <= os.apps.length; k++) {
            int x = slotX(k), y = DOCK_Y + 4;
            boolean over = in(x - 2, DOCK_Y, SLOT, DOCK_H, mx, my);
            OsApp app = k < os.apps.length ? os.apps[k] : null;
            if (over) y -= 2;
            if (app != null && app == bounceApp) {
                float age = (System.nanoTime() - bounceAt) / 1e9F;
                if (age < 0.62F) y -= Math.round(6 * Math.abs(Math.sin(age * Math.PI / 0.31F)) * (1 - age / 0.62F));
            }
            sprite(g, app != null ? os.icons[k] : OsAtlas.APP_FOLDER, x, y);
            if (app != null && os.running.contains(app)) fill(g, x + 11, DOCK_Y + DOCK_H - 3, 2, 2, Theme.dark ? 0xE6FFFFFF : 0xCC1D1D1F);
            int orders = k < 2 ? com.retrotech.client.ClientOrders.active(k) : 0;
            if (orders > 0) Ui.counter(g, x + 21, y - 2, orders, 0xFFFF3B30, Theme.WHITE);   // активные заказы
            if (over) {
                tip = app != null ? app.title() : tr("os.retrotech.shell.folder");
                tipX = x + 12;
            }
        }
        int sx = DOCK_X + 4 + 4 * SLOT + 4;
        fill(g, sx, DOCK_Y + 5, 1, DOCK_H - 10, Theme.dark ? 0x33FFFFFF : 0x26000000);
        if (tip != null) tooltip(g, tip, tipX, DOCK_Y - 4);
    }

    private static void tooltip(GuiGraphics g, String s, int cx, int bottom) {
        Ui.tooltip(g, s, cx, bottom);
    }

    private static int slotX(int k) {
        return DOCK_X + 4 + k * SLOT + (k >= 4 ? 9 : 0) + 2;
    }

    // ------------------------------------------------------------------ menus
    private record Item(String label, Runnable action) {}

    private Item[] logoItems() {
        return new Item[] {
                new Item(tr("os.retrotech.shell.about"), () -> os.openSettings(4)),
                null,
                new Item(tr("os.retrotech.shell.settings"), () -> os.openSettings(0)),
                new Item(tr("os.retrotech.shell.folder_open"), Shell::openFolder),
                null,
                new Item(tr("os.retrotech.shell.shutdown"), os::shutdown)};
    }

    private Item[] appItems() {
        OsApp app = os.front;
        if (app == null) return new Item[0];
        return new Item[] {
                new Item(tr("os.retrotech.shell.minimize"), os::minimize),
                new Item(tr("os.retrotech.shell.quit", app.title()), () -> os.close(app))};
    }

    static void openFolder() {
        Library.rescan();
        Util.getPlatform().openFile(Library.folder().toFile());
    }

    private static int menuWidth(Item[] items) {
        int w = 90;
        for (Item i : items) if (i != null) w = Math.max(w, width(i.label, false) + 20);
        return w;
    }

    private static int menuHeight(Item[] items) {
        int h = 6;
        for (Item i : items) h += i == null ? 7 : 12;
        return h;
    }

    private int[] popRect() {
        return switch (pop) {
            case LOGO -> new int[] {4, MENU_H + 1, menuWidth(logoItems()), menuHeight(logoItems())};
            case APP -> new int[] {appX - 4, MENU_H + 1, menuWidth(appItems()), menuHeight(appItems())};
            case CC -> new int[] {CC_X, CC_Y, CC_W, CC_H};
            default -> new int[] {0, 0, 0, 0};
        };
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        shadow(g, x, y, w, h, 4, Theme.dark ? 0x60 : 0x26);
        rect(g, x, y, w, h, 4, Theme.POPOVER);
        if (Theme.dark) outline(g, x + 1, y + 1, w - 2, h - 2, 3, 0x14FFFFFF);
        outline(g, x, y, w, h, 4, Theme.dark ? 0xCC000000 : 0x2A000000);
    }

    private void menu(GuiGraphics g, Item[] items, int x, int y, int mx, int my) {
        int w = menuWidth(items), h = menuHeight(items);
        panel(g, x, y, w, h);
        int iy = y + 3;
        for (Item i : items) {
            if (i == null) {
                fill(g, x + 6, iy + 3, w - 12, 1, Theme.SEP);
                iy += 7;
                continue;
            }
            boolean over = OsDraw.in(x + 3, iy, w - 6, 12, mx, my);
            if (over) rect(g, x + 3, iy, w - 6, 12, 2, Theme.ACCENT);
            text(g, i.label, x + 10, iy + 2, over ? Theme.WHITE : Theme.TEXT, false, w - 14);
            iy += 12;
        }
    }

    private boolean clickMenu(Item[] items, int x, int y, int mx, int my) {
        int w = menuWidth(items);
        int iy = y + 3;
        for (Item i : items) {
            if (i == null) {
                iy += 7;
                continue;
            }
            if (OsDraw.in(x + 3, iy, w - 6, 12, mx, my)) {
                pop = Pop.NONE;
                i.action.run();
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
        if (OsDraw.in(x + 6, y + 106, CC_W - 12, 22, mx, my)) { pop = Pop.NONE; os.openApp(2); return true; }
        return true;
    }

    boolean drag(int mx, int my) {
        if (dragging < 0) return false;
        float f = Ui.sliderValue(CC_X + 24, CC_W - 36, mx);
        if (dragging == 0) OsConfig.BRIGHTNESS.set(Math.round(40 + f * 60));
        else OsConfig.VOLUME.set(Math.round(f * 100));
        return true;
    }

    void release() {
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
        if (pop != Pop.NONE) {
            int[] r = popRect();
            if (inR(r, mx, my)) {
                switch (pop) {
                    case LOGO -> clickMenu(logoItems(), r[0], r[1], mx, my);
                    case APP -> clickMenu(appItems(), r[0], r[1], mx, my);
                    case CC -> clickControlCenter(mx, my);
                    default -> {}
                }
                return true;
            }
            Pop was = pop;
            pop = Pop.NONE;
            if (my >= MENU_H + 1) return true;       // клик мимо меню только закрывает его
            if (was == Pop.LOGO && in(3, 0, 15, MENU_H, mx, my)) return true;
            if (was == Pop.CC && in(ccIconX - 3, 0, 15, MENU_H, mx, my)) return true;
            if (was == Pop.APP && in(appX - 4, 0, appW + 8, MENU_H, mx, my)) return true;
        }
        if (my < MENU_H + 1) {
            if (in(3, 0, 15, MENU_H, mx, my)) { os.click(); pop = Pop.LOGO; }
            else if (os.front != null && in(appX - 4, 0, appW + 8, MENU_H, mx, my)) { os.click(); pop = Pop.APP; }
            else if (in(ccIconX - 3, 0, 15, MENU_H, mx, my)) { os.click(); pop = Pop.CC; }
            else if (in(noteX - 3, 0, 15, MENU_H, mx, my)) { os.click(); MusicPlayer.toggle(); }
            return true;
        }
        if (in(DOCK_X, DOCK_Y, DOCK_W, DOCK_H, mx, my)) {
            for (int k = 0; k <= os.apps.length; k++) {
                if (!in(slotX(k) - 2, DOCK_Y, SLOT, DOCK_H, mx, my)) continue;
                if (k == os.apps.length) {
                    os.click();
                    openFolder();
                } else if (os.front == os.apps[k]) os.minimize();
                else os.openApp(k);
                return true;
            }
            return true;
        }
        return false;
    }
}
