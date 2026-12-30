package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.apps.AppData;
import com.retrotech.client.apps.ClientApps;
import com.retrotech.client.music.Library;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Glass;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.WorldInfo;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.phone.PhonePrefs.Item;
import com.retrotech.client.phone.PhonePrefs.P;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Экран «Домой» телефона: сетка 4x4 с виджетами и значками и док на четыре приложения. Долгое нажатие — контекстное
 * меню; «Настроить» — режим правки, как в iOS: всё покачивается, у каждого «−», виджеты и значки перетаскиваются
 * по сетке и в док, «+» открывает лист со всем, что ещё не стоит на экране.
 */
final class PhoneHome {
    private static final int W = PhoneView.W, H = PhoneView.H;
    /** Список листа «Добавить» рисуется в свой слой и переносится только ниже шапки — прокрученные строки не вылезают над листом. */
    private static final com.retrotech.client.os.GlLayer GALLERY_LIST = new com.retrotech.client.os.GlLayer(W, H, PhoneView.DETAIL);
    static final int GX = 6, GY = 15, CELL = 28, DOCK_Y = 132, DOCK_H = 24;
    private static final int WHITE = 0xFFFFFFFF, SOFT = 0xD9FFFFFF;
    private static final int PINK = 0xFFFF6FAE, PURPLE = 0xFF8E6CF0, RED = 0xFFFF3B30;
    private static final int BANK = 0xFF1FB86A, BANK_DARK = 0xFF0B7A47;
    private static final ItemStack EMERALD = new ItemStack(Items.EMERALD);
    private static final long LONG_PRESS = 450_000_000L;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    /** Что под пальцем: 0 — пусто, 1 — на экране, 2 — в доке, 3 — из листа «Добавить» (id в dockId). */
    private record Target(int kind, Item item, String dockId, int x, int y, int w, int h) {
        String id() {
            return kind == 1 ? item.id : dockId;
        }

        /** Держим за центр (значок из дока или новое из листа). */
        boolean centered() {
            return kind >= 2;
        }
    }

    private record Row(String label, Sprite icon, boolean red, Runnable run) {}

    private final PhoneOs os;
    private final String color;
    private final List<Hit> hits = new ArrayList<>();

    boolean editing;
    private long editAt;
    private boolean down, moved, longFired;
    private int downX, downY;
    private long downAt;
    private Target downTarget;
    private Target drag;
    private int dragDX, dragDY, curX, curY;
    private Target menu;
    private long menuAt;
    private final List<Row> rows = new ArrayList<>();
    private boolean gallery;
    private long galleryAt, galleryCloseAt = -1;
    private float gScroll, gTarget, gMax, gStart;
    private String toast;
    private long toastAt;
    private static boolean bankAsked;
    /** Строки листа «Добавить» в этом кадре: id и прямоугольник — для перетаскивания на стол. */
    private final List<Object[]> galleryRows = new ArrayList<>();
    private String gDownId;
    /** Страницы: 0 — экран «Домой», 1 — библиотека приложений (смахивание влево, как в iOS). */
    private int page;
    private float pageX;
    private boolean swiping, listMode;
    private int lastHome;
    private float libDim;
    private int swipeDX;
    private final List<Object[]> libIcons = new ArrayList<>();
    private String libDownId;
    private float libScroll, libTarget, libMax, libStart;
    private boolean libScrolling;
    /** Недавно открытые приложения (для папки «Недавние»). */
    private final List<String> recent = new ArrayList<>();
    /** В этом кадре поверх открыто меню или лист — нижние кнопки не нажимаются. */
    private boolean overlayNow;

    PhoneHome(PhoneOs os, String color) {
        this.os = os;
        this.color = color;
    }

    private P prefs() {
        return PhonePrefs.get(color);
    }

    /** Сколько рабочих столов; библиотека — страница сразу за последним. */
    private int homes() {
        return Math.max(1, prefs().pages);
    }

    private int lib() {
        return homes();
    }

    /** Стол, который сейчас на экране (в библиотеке — последний открытый стол). */
    private int curHome() {
        return Math.min(page, homes() - 1);
    }

    /** Что-то поверх экрана (правка, меню, лист) — жесты телефона (пункт управления) не нужны. */
    boolean busy() {
        return editing || menu != null || gallery || galleryCloseAt >= 0;
    }

    void reset() {
        page = 0;
        pageX = 0;
        swiping = false;
        listMode = false;
        editing = false;
        menu = null;
        gallery = false;
        galleryCloseAt = -1;
        drag = null;
        down = false;
    }

    boolean back() {
        if (menu != null) {
            menu = null;
            return true;
        }
        if (gallery) {
            closeGallery();
            return true;
        }
        if (editing) {
            setEditing(false);
            return true;
        }
        if (page == lib()) {
            if (listMode) listMode = false;
            else page = Math.max(0, homes() - 1);
            PhoneOs.click(1.2F);
            return true;
        }
        if (page > 0) {
            page--;
            PhoneOs.click(1.2F);
            return true;
        }
        return false;
    }

    void setEditing(boolean on) {
        if (editing == on) return;
        editing = on;
        if (!on) {                                                      // пустые столы исчезают, как в iOS
            PhonePrefs.compactPages(prefs());
            page = Math.min(page, homes() - 1);
            PhonePrefs.save();
        }
        editAt = System.nanoTime();
        menu = null;
        PhoneOs.click(on ? 1.5F : 1.2F);
    }

    // ------------------------------------------------------------------ геометрия
    static int[] rectOf(String id, int c, int r) {
        int[] s = PhonePrefs.size(id);
        return new int[] {GX + c * CELL + 1, GY + r * CELL + 1, s[0] * CELL - 2, s[1] * CELL - 2};
    }

    private static int dockX0(int n) {
        int total = n * 20 + Math.max(0, n - 1) * 7;
        return W / 2 - total / 2;
    }

    private Target targetAt(int x, int y) {
        P p = prefs();
        if (y >= DOCK_Y && y < DOCK_Y + DOCK_H) {
            int x0 = dockX0(p.dock.size());
            for (int i = 0; i < p.dock.size(); i++) {
                int ix = x0 + i * 27;
                if (x >= ix - 2 && x < ix + 22) return new Target(2, null, p.dock.get(i), ix, DOCK_Y + 2, 20, 20);
            }
            return new Target(0, null, null, x, y, 0, 0);
        }
        for (int i = p.home.size() - 1; i >= 0; i--) {
            Item it = p.home.get(i);
            if (it.p != page) continue;
            int[] r = rectOf(it.id, it.c, it.r);
            if (in(r[0], r[1], r[2], r[3], x, y)) return new Target(1, it, null, r[0], r[1], r[2], r[3]);
        }
        return new Target(0, null, null, x, y, 0, 0);
    }

    // ------------------------------------------------------------------ кадр
    void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        P p = prefs();
        long now = System.nanoTime();
        boolean overlay = menu != null || gallery || galleryCloseAt >= 0;
        int imx = overlay ? -999 : mx, imy = overlay ? -999 : my;
        // долгое нажатие — меню
        if (down && !moved && !longFired && !overlay && !editing && downTarget != null && now - downAt > LONG_PRESS) {
            longFired = true;
            openMenu(downTarget);
            overlay = true;
            imx = imy = -999;
        }
        if (gallery && down && !moved && gDownId != null && drag == null && now - downAt > 350_000_000L) {
            String id = gDownId;
            gDownId = null;
            gallery = false;
            galleryCloseAt = now;
            if (!editing) {
                editing = true;
                editAt = now;
            }
            startDrag(new Target(3, null, id, curX, curY, 0, 0));
            overlay = menu != null;
            imx = overlay ? -999 : mx;
            imy = overlay ? -999 : my;
        }
        if (page == lib() && down && !libScrolling && !swiping && libDownId != null && drag == null && !overlay && now - downAt > LONG_PRESS
                && Math.abs(curX - downX) <= 6 && Math.abs(curY - downY) <= 6) {
            String id = libDownId;                                      // из библиотеки: меню, а если повёл палец — на рабочий стол
            libDownId = null;
            longFired = true;
            int[] b = libRect(id);
            openMenu(new Target(3, null, id, b[0], b[1], b[2], b[3]));
            overlay = true;
            imx = imy = -999;
        }
        if (!editing && drag == null && p.pages > 1) {                // пустые столы убираем сразу
            int before = p.pages;
            PhonePrefs.compactPages(p);
            if (p.pages != before) {
                page = page >= before ? homes() : Math.min(page, homes() - 1);
                PhonePrefs.save();
            }
        }
        // перетаскивание к краю — соседний стол (за последним — новый)
        edgeFlip(p, now);
        // листание страниц: палец ведёт, отпустил — доезжает
        float want = swiping ? Math.max(-0.12F, Math.min(lib() + 0.12F, page - swipeDX / (float) W)) : page;
        pageX += (want - pageX) * (swiping ? 1 : 0.3F);
        if (Math.abs(want - pageX) < 0.002F) pageX = want;
        boolean homeLive = page < lib() && Math.abs(pageX - page) < 0.01F && !swiping, libLive = Math.abs(pageX - lib()) < 0.01F && !swiping;
        if (page < lib()) lastHome = page;
        int off = Math.round((pageX - (homes() - 1)) * W);               // насколько въехала библиотека
        if (!homeLive) {
            imx = -999;
            imy = -999;
        }
        overlayNow = overlay || !homeLive;
        libDim = Math.max(0, Math.min(1, pageX - (homes() - 1)));
        if (off > 0) {                                                  // библиотека въезжает справа
            fill(g, 0, 0, W, H, Theme.alpha(0xFF000000, (int) (0x40 * libDim)));
            g.pose().pushPose();
            g.pose().translate(W - off, 0, 0);
            try {
                library(g, libLive && !overlay ? mx : -999, my, libLive && !overlay);
            } finally {
                g.pose().popPose();
            }
        }
        float e = editing ? Anim.easeOut(Math.min(1, (now - editAt) / 2.0e8F)) : 0;
        // столы: каждый сдвинут на свою страницу, рисуются только видимые
        for (int k = 0; k < homes(); k++) {
            int ox = Math.round((k - pageX) * W);
            if (ox <= -W || ox >= W) continue;
            g.pose().pushPose();
            g.pose().translate(ox, 0, 0);
            try {
                for (int i = 0; i < p.home.size(); i++) {
                    Item it = p.home.get(i);
                    if (it.p != k || drag != null && drag.kind == 1 && drag.item == it) continue;
                    int[] r = rectOf(it.id, it.c, it.r);
                    boolean live = !editing && !overlay && homeLive && k == page;
                    int fx = live ? imx : -999, fy = live ? imy : -999;
                    wiggled(g, i, () -> drawItem(g, it.id, r[0], r[1], r[2], r[3], fx, fy, live));
                    if (editing && k == page) badge(g, r[0] - 2, r[1] - 2, () -> {
                        if (it.id.startsWith("a:") && !PhonePrefs.BUILTIN.contains(it.id)) removeMenu(new Target(1, it, null, r[0], r[1], r[2], r[3]));
                        else {
                            p.home.remove(it);
                            changed();
                        }
                    });
                }
                if (drag != null && k == page) placeholder(g, p);
            } finally {
                g.pose().popPose();
            }
        }
        // док стоит на месте и уезжает только вместе с последним столом в библиотеку
        g.pose().pushPose();
        g.pose().translate(-Math.max(0, off), 0, 0);
        dock(g, p, imx, imy);
        if (!editing) dots(g, homeLive && !overlay);
        g.pose().popPose();
        // правка: «+» слева и «Готово» справа вверху
        if (editing) {
            float base = fade;
            fade = base * e;
            try {
                editButtons(g, imx, imy);
            } finally {
                fade = base;
            }
        }
        if (drag != null) {
            String id = drag.id();
            int w = drag.kind == 1 ? drag.w : 20, h = drag.kind == 1 ? drag.h : 20;
            boolean icon = drag.kind == 2 || drag.kind == 3 && id.startsWith("a:");
            if (drag.kind == 3 && !icon) {
                int[] sz = PhonePrefs.size(id);
                w = sz[0] * CELL - 2;
                h = sz[1] * CELL - 2;
            }
            int x = drag.centered() ? curX - w / 2 : curX - dragDX, y = drag.centered() ? curY - h / 2 : curY - dragDY;
            g.pose().pushPose();
            g.pose().translate(x + w / 2F, y + h / 2F, 0);
            g.pose().scale(1.06F, 1.06F, 1);
            g.pose().translate(-w / 2F, -h / 2F, 0);
            rect(g, 1, 3, w, h, 8, 0x33000000);
            if (icon) icon(g, id, 0, 0, 20 / 28F);
            else drawItem(g, id, 0, 0, w, h, -999, -999, false);
            g.pose().popPose();
        }
        if (menu != null) menu(g, mx, my, now);
        if (gallery || galleryCloseAt >= 0) gallery(g, mx, my, now);
        if (toast != null) toast(g, now);
    }

    private void wiggled(GuiGraphics g, int i, Runnable draw) {
        if (!editing) {
            draw.run();
            return;
        }
        double t = System.nanoTime() / 1e6;
        float ox = (float) Math.sin(t / 60.0 + i * 1.7) * 0.5F, oy = (float) Math.cos(t / 75.0 + i * 2.3) * 0.4F;
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        try {
            draw.run();
        } finally {
            g.pose().popPose();
        }
    }

    /** Серый кружок с «−» (как в iOS). */
    private void badge(GuiGraphics g, int x, int y, Runnable r) {
        disc(g, x, y + 1, 9, 0x40000000);
        disc(g, x, y, 9, 0xF28E8E93);
        fill(g, x + 2, y + 4, 5, 1, WHITE);
        if (!overlayNow) hits.add(new Hit(x - 2, y - 2, 13, 13, () -> {
            PhoneOs.click(1.0F);
            r.run();
        }));
    }

    private void editButtons(GuiGraphics g, int mx, int my) {
        boolean op = in(4, 1, 16, 11, mx, my);
        pill(g, 4, 1, 16, 11, op ? 0x80FFFFFF : 0x59FFFFFF);
        glyphCentered(g, OsAtlas.G_PLUS, 12, 7, WHITE);
        if (!overlayNow) hits.add(new Hit(2, 0, 22, 14, this::openGallery));
        String done = tr("os.retrotech.phone.edit.done");
        int dw = width(done, true) + 10, dx = W - 4 - dw;
        boolean od = in(dx, 1, dw, 11, mx, my);
        pill(g, dx, 1, dw, 11, od ? 0x80FFFFFF : 0x59FFFFFF);
        text(g, done, dx + 5, 3, WHITE, true, dw - 8);
        if (!overlayNow) hits.add(new Hit(dx - 2, 0, dw + 4, 14, () -> setEditing(false)));
    }

    private void dock(GuiGraphics g, P p, int mx, int my) {
        int y = DOCK_Y, h = DOCK_H;
        boolean hot = drag != null && drag.id().startsWith("a:") && curY >= DOCK_Y - 4;
        if (Glass.ON) Glass.clear(g, 5, y, W - 10, h, 9);
        else {
            rect(g, 5, y + 1, W - 10, h, 9, 0x1A000000);
            rect(g, 5, y, W - 10, h, 9, 0x40FFFFFF);
            outline(g, 5, y, W - 10, h, 9, 0x4DFFFFFF);
            fill(g, 14, y, W - 28, 1, 0x66FFFFFF);
        }
        if (hot) outline(g, 5, y, W - 10, h, 9, 0xB3FFFFFF);
        List<String> shown = new ArrayList<>(p.dock);
        if (drag != null && drag.kind == 2) shown.remove(drag.dockId);
        int x0 = dockX0(shown.size());
        for (int i = 0; i < shown.size(); i++) {
            String id = shown.get(i);
            int x = x0 + i * 27, iy = y + 2;
            boolean over = !editing && in(x, iy, 20, 20, mx, my);
            int k = 10 + i;
            wiggled(g, k, () -> icon(g, id, x, iy - (over ? 1 : 0), 20 / 28F));
            if (editing) badge(g, x - 3, iy - 3, () -> {
                if (!PhonePrefs.BUILTIN.contains(id)) removeMenu(new Target(2, null, id, x, iy, 20, 20));
                else {
                    p.dock.remove(id);
                    changed();
                }
            });
            else if (!overlayNow) hits.add(new Hit(x, iy, 20, 20, () -> open(id, x, iy, 20, 20)));
        }
    }

    /** Куда встанет перетаскиваемое: рамка на сетке (или подсветка дока). */
    private void placeholder(GuiGraphics g, P p) {
        int[] at = dropCell(p);
        if (at == null) return;
        int[] r = rectOf(drag.id(), at[0], at[1]);
        rect(g, r[0], r[1], r[2], r[3], 8, 0x26FFFFFF);
        outline(g, r[0], r[1], r[2], r[3], 8, 0x66FFFFFF);
    }

    /** Клетка, куда можно уронить (свободно или обмен с таким же по размеру), или null. */
    private int[] dropCell(P p) {
        String id = drag.id();
        if (id.startsWith("a:") && curY >= DOCK_Y - 4) return null;
        int[] s = PhonePrefs.size(id);
        int w = s[0] * CELL - 2, h = s[1] * CELL - 2;
        int px = curX - dragDX, py = curY - dragDY;
        if (drag.centered()) {                                          // из дока и из листа держим за центр
            px = curX - w / 2;
            py = curY - h / 2;
        }
        int c = Math.round((px - GX - 1) / (float) CELL), r = Math.round((py - GY - 1) / (float) CELL);
        c = Math.max(0, Math.min(PhonePrefs.COLS - s[0], c));
        r = Math.max(0, Math.min(PhonePrefs.ROWS - s[1], r));
        Item self = drag.kind == 1 ? drag.item : null;
        if (PhonePrefs.fits(PhonePrefs.used(p, self, page), id, c, r)) return new int[] {c, r};
        Item occ = occupant(p, self, c, r, s);
        if (occ != null && drag.kind != 3 && (self != null || occ.id.startsWith("a:"))) return new int[] {c, r};
        return null;
    }

    /** Ровно один предмет того же размера ровно на этом месте. */
    private Item occupant(P p, Item self, int c, int r, int[] s) {
        for (Item it : p.home) {
            if (it == self || it.p != page || it.c != c || it.r != r) continue;
            int[] o = PhonePrefs.size(it.id);
            if (o[0] == s[0] && o[1] == s[1]) return it;
        }
        return null;
    }

    private void drop() {
        P p = prefs();
        String id = drag.id();
        if (id.startsWith("a:") && curY >= DOCK_Y - 4) {                // в док
            List<String> others = new ArrayList<>(p.dock);
            others.remove(id);
            int x0 = dockX0(others.size()), idx = 0;
            for (int i = 0; i < others.size(); i++) if (curX > x0 + i * 27 + 10) idx = i + 1;
            if (drag.kind == 2) {
                others.add(idx, id);
                p.dock = others;
            } else if (drag.kind == 3) {                                // из листа — только если в доке есть место
                if (others.size() >= PhonePrefs.DOCK_MAX || PhonePrefs.placed(p, id)) {
                    showToast(tr("os.retrotech.phone.edit.full"));
                    PhoneOs.click(0.8F);
                    return;
                }
                others.add(idx, id);
                p.dock = others;
            } else if (others.size() < PhonePrefs.DOCK_MAX) {
                p.home.remove(drag.item);
                others.add(idx, id);
                p.dock = others;
            } else {                                                    // док полон — меняемся местами
                int k = Math.min(idx, others.size() - 1);
                String out = others.get(k);
                others.set(k, id);
                p.dock = others;
                drag.item.id = out;
            }
            changed();
            return;
        }
        int[] at = dropCell(p);
        if (at == null) {
            if (drag.kind == 3) showToast(tr("os.retrotech.phone.edit.full"));
            PhoneOs.click(0.8F);
            return;
        }
        if (drag.kind == 3 && PhonePrefs.placed(p, id)) return;
        Item self = drag.kind == 1 ? drag.item : null;
        int[] s = PhonePrefs.size(id);
        if (PhonePrefs.fits(PhonePrefs.used(p, self, page), id, at[0], at[1])) {
            if (self != null) {
                self.c = at[0];
                self.r = at[1];
                self.p = page;
            } else if (drag.kind == 3) {
                p.home.add(new Item(id, at[0], at[1], page));
            } else {
                p.dock.remove(id);
                p.home.add(new Item(id, at[0], at[1], page));
            }
        } else {
            Item occ = occupant(p, self, at[0], at[1], s);
            if (occ == null) return;
            if (self != null) {
                occ.c = self.c;
                occ.r = self.r;
                occ.p = self.p;
                self.c = at[0];
                self.r = at[1];
                self.p = page;
            } else {                                                    // из дока на место значка: значок — в док
                int k = p.dock.indexOf(id);
                if (k < 0) return;
                p.dock.set(k, occ.id);
                occ.id = id;
            }
        }
        changed();
    }

    private void changed() {
        PhonePrefs.save();
        PhoneOs.click(1.3F);
    }

    // ------------------------------------------------------------------ предметы
    static Sprite appIcon(String id) {
        return switch (id) {
            case "a:phone" -> OsAtlas.APP_PHONE;
            case "a:music" -> OsAtlas.APP_MUSIC;
            case "a:bank" -> OsAtlas.APP_BANK;
            case "a:taxi" -> OsAtlas.APP_TAXI;
            case "a:cars" -> com.retrotech.client.cars.CarLink.ICON;
            case "a:msgs" -> OsAtlas.APP_MSGS;
            case "a:notes" -> OsAtlas.APP_NOTES;
            case "a:store" -> OsAtlas.APP_STORE;
            case "a:cat" -> OsAtlas.APP_CAT;
            case "a:blocks" -> OsAtlas.APP_BLOCKS;
            case "a:bird" -> OsAtlas.APP_BIRD;
            case "a:snake" -> OsAtlas.APP_SNAKE;
            case "a:mines" -> OsAtlas.APP_MINES;
            case "a:sudoku" -> OsAtlas.APP_SUDOKU;
            case "a:english" -> OsAtlas.APP_ENGLISH;
            case "a:jigsaw" -> OsAtlas.APP_JIGSAW;
            case "a:tiles" -> OsAtlas.APP_TILES;
            case "a:sweets" -> OsAtlas.APP_SWEETS;
            case "a:cards" -> OsAtlas.APP_CARDS;
            case "a:photos" -> OsAtlas.APP_PHOTOS;
            default -> OsAtlas.APP_SETTINGS;
        };
    }

    /** Значок приложения (стекло — по настройкам) и красный кружок непрочитанных у «Сообщений». */
    static void icon(GuiGraphics g, String id, int x, int y, float scale) {
        Glass.appIcon(g, appIcon(id), x, y, scale);
        if (!id.equals("a:msgs")) return;
        int n = 0;
        for (var r : com.retrotech.client.chat.ClientChat.rooms()) if (r.conv.kind() != com.retrotech.chat.ChatData.K_GLOBAL) n += r.unread;
        if (n <= 0) return;
        int size = Math.round(28 * scale);
        String t = n > 9 ? "9+" : String.valueOf(n);
        int w = Math.max(9, width(t, false) + 4);
        pill(g, x + size - w + 3, y - 3, w, 9, 0xFFFF3B30);
        textCentered(g, t, x + size - w / 2 + 3, y - 2, WHITE, false, w);
    }

    static String name(String id) {
        return switch (id) {
            case "a:phone" -> tr("os.retrotech.phone.app.phone");
            case "a:music" -> tr("os.retrotech.phone.music");
            case "a:bank" -> tr("os.retrotech.bank.brand");
            case "a:taxi" -> tr("os.retrotech.phone.app.taxi");
            case "a:cars" -> tr("os.retrotech.phone.app.cars");
            case "a:settings" -> tr("os.retrotech.phone.settings");
            case "a:msgs" -> tr("os.retrotech.phone.app.msgs");
            case "a:notes" -> tr("os.retrotech.phone.app.notes");
            case "a:store" -> tr("os.retrotech.app.store");
            case "a:cat" -> tr("os.retrotech.phone.app.cat");
            case "a:blocks" -> tr("os.retrotech.phone.app.blocks");
            case "a:bird" -> tr("os.retrotech.phone.app.bird");
            case "a:snake" -> tr("os.retrotech.phone.app.snake");
            case "a:mines" -> tr("os.retrotech.phone.app.mines");
            case "a:sudoku" -> tr("os.retrotech.phone.app.sudoku");
            case "a:jigsaw" -> tr("os.retrotech.phone.app.jigsaw");
            case "a:english" -> tr("os.retrotech.phone.app.english");
            case "a:tiles" -> tr("os.retrotech.phone.app.tiles");
            case "a:sweets" -> tr("os.retrotech.phone.app.sweets");
            case "a:cards" -> tr("os.retrotech.phone.app.cards");
            case "a:photos" -> tr("os.retrotech.phone.app.photos");
            default -> tr("os.retrotech.phone.w." + id.substring(2));
        };
    }

    private void open(String id, int x, int y, int w, int h) {
        recent.remove(id);
        recent.add(0, id);
        os.openById(id, x, y, w, h);
    }

    private void drawItem(GuiGraphics g, String id, int x, int y, int w, int h, int mx, int my, boolean live) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        switch (id) {
            case "w:weather" -> weather(g, x, y, w, h, level);
            case "w:calendar" -> calendar(g, x, y, w, h, level);
            case "w:clock" -> clock(g, x, y, w, h, level);
            case "w:analog" -> analog(g, x, y, w, h, level);
            case "w:music" -> music(g, x, y, w, h, mx, my, live);
            case "w:bank" -> bank(g, x, y, w, h, live);
            default -> {
                int ix = x + (w - 20) / 2, iy = y + (h - 20) / 2;
                boolean over = live && in(ix, iy, 20, 20, mx, my);
                icon(g, id, ix, iy - (over ? 1 : 0), 20 / 28F);
                if (live) hits.add(new Hit(ix, iy, 20, 20, () -> open(id, ix, iy, 20, 20)));
            }
        }
    }

    private static void glassCard(GuiGraphics g, int x, int y, int w, int h) {
        if (Glass.ON) {
            Glass.clear(g, x, y, w, h, 8);
            return;
        }
        rect(g, x, y + 1, w, h, 8, 0x1A000000);
        rect(g, x, y, w, h, 8, 0x4DFFFFFF);
        outline(g, x, y, w, h, 8, 0x55FFFFFF);
        fill(g, x + 8, y, w - 16, 1, 0x80FFFFFF);
    }

    /** Цветная плитка (или стекло в режиме Liquid Glass). */
    private static void solid(GuiGraphics g, int x, int y, int w, int h, int top, int bottom) {
        if (Glass.ON) {
            Glass.clear(g, x, y, w, h, 8);
            return;
        }
        rect(g, x, y + 1, w, h, 8, 0x1A000000);
        rect(g, x, y, w, h, 8, top);
        if (bottom != top) rect(g, x, y + h / 2, w, h - h / 2, 8, bottom, BL | BR);
    }

    private static void weather(GuiGraphics g, int x, int y, int w, int h, net.minecraft.world.level.Level level) {
        var pl = Minecraft.getInstance().player;
        WorldInfo.Weather wx = WorldInfo.weather(level, pl != null ? pl.blockPosition() : BlockPos.ZERO);
        int top = switch (wx.sky()) {
            case NIGHT -> 0xFF26306B;
            case RAIN, THUNDER -> 0xFF4A5A78;
            case SNOW -> 0xFF7F9CC4;
            default -> 0xFF3E8DF0;
        };
        solid(g, x, y, w, h, top, Theme.mix(top, 0xFFFFFFFF, 0.12F));
        text(g, wx.biome(), x + 5, y + 5, WHITE, false, w - 9);
        textBig(g, WorldInfo.degrees(wx.temp()), x + 5, y + 17, WHITE, 2, false, w - 8);
        sprite(g, wx.icon(), x + w - 3 - wx.icon().w(), y + h - 3 - wx.icon().h());
        text(g, tr(wx.key()), x + 5, y + h - 11, SOFT, false, w - 10 - wx.icon().w());
    }

    private static void calendar(GuiGraphics g, int x, int y, int w, int h, net.minecraft.world.level.Level level) {
        solid(g, x, y, w, h, 0xF7FFFFFF, 0xF7FFFFFF);
        long[] t = WorldInfo.time(level);
        boolean gl = Glass.ON;
        text(g, tr("os.retrotech.phone.day").toUpperCase(java.util.Locale.ROOT), x + 6, y + 5, gl ? 0xFFFF8A80 : RED, true, w - 10);
        textBig(g, String.valueOf(t[2]), x + 6, y + 15, gl ? WHITE : 0xFF1D1D1F, 2, true, w - 10);
        moon(g, x + 6, y + h - 16, (int) Math.floorMod(t[2] - 1, 8L), gl);
    }

    /** Пиксельная луна в фазе мира (0 — полная, 4 — новая): освещённая часть по строкам, без заплаток фоном. */
    private static void moon(GuiGraphics g, int x, int y, int phase, boolean glass) {
        int d = 11;
        float rad = d / 2F;
        int k = phase <= 4 ? phase : 8 - phase;
        double cs = Math.cos(k * Math.PI / 4);
        int lit = 0xFFFFD66B, dark = glass ? 0x803A3A48 : 0xFF3A3A48;
        for (int j = 0; j < d; j++) {
            float ny = (j + 0.5F - rad) / rad;
            double rr = Math.sqrt(Math.max(0, 1 - ny * ny));
            int run = -1;
            int runColor = 0;
            for (int i = 0; i <= d; i++) {
                int c = 0;
                if (i < d) {
                    float nx = (i + 0.5F - rad) / rad;
                    if (nx * nx + ny * ny <= 1.02F) {
                        boolean on = phase <= 4 ? nx >= -rr * cs : nx <= rr * cs;
                        c = on ? lit : dark;
                    }
                }
                if (c != runColor) {
                    if (runColor != 0) fill(g, x + run, y + j, i - run, 1, runColor);
                    run = i;
                    runColor = c;
                }
            }
        }
    }

    private static void clock(GuiGraphics g, int x, int y, int w, int h, net.minecraft.world.level.Level level) {
        glassCard(g, x, y, w, h);
        long[] t = WorldInfo.time(level);
        int d = h - 8, cx = x + 4 + d / 2, cy = y + 4 + d / 2;
        dial(g, x + 4, y + 4, d, t, 4, 8);
        String time = WorldInfo.clock(level);
        textBig(g, time, x + d + 13, y + (h - 14) / 2 + 1, 0x66201038, 2, true, w - d - 16);         // тень: на светлых обоях белое терялось
        textBig(g, time, x + d + 12, y + (h - 14) / 2, WHITE, 2, true, w - d - 16);
    }

    private static void analog(GuiGraphics g, int x, int y, int w, int h, net.minecraft.world.level.Level level) {
        glassCard(g, x, y, w, h);
        long[] t = WorldInfo.time(level);
        int d = Math.min(w, h) - 8;
        dial(g, x + (w - d) / 2, y + (h - d) / 2, d, t, 6, 13);
        textCentered(g, tr("os.retrotech.shell.day", t[2]), x + w / 2, y + h / 2 + 7, 0xFF8E8E93, false, d - 14);
    }

    /** Белый циферблат с делениями и стрелками (minLen/hourLen — насколько стрелки короче радиуса). */
    private static void dial(GuiGraphics g, int x, int y, int d, long[] t, int minCut, int hourCut) {
        int cx = x + d / 2, cy = y + d / 2;
        disc(g, x, y, d, 0xF2FFFFFF);
        int ink = 0xFF2B2B33;
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI / 6;
            int r = d / 2 - 3;
            fill(g, cx + (int) Math.round(Math.sin(ang) * r), cy - (int) Math.round(Math.cos(ang) * r), 1, 1, i % 3 == 0 ? ink : 0x802B2B33);
        }
        double hm = (t[0] % 12 + t[1] / 60.0) * Math.PI / 6, mm = t[1] * Math.PI / 30;
        hand(g, cx, cy, hm, d / 2 - hourCut, ink);
        hand(g, cx, cy, mm, d / 2 - minCut, ink);
        fill(g, cx, cy, 1, 1, PINK);
    }

    private static void hand(GuiGraphics g, int cx, int cy, double ang, int len, int color) {
        for (int i = 0; i <= len; i++) fill(g, cx + (int) Math.round(Math.sin(ang) * i), cy - (int) Math.round(Math.cos(ang) * i), 1, 1, color);
    }

    private void music(GuiGraphics g, int x, int y, int w, int h, int mx, int my, boolean live) {
        glassCard(g, x, y, w, h);
        Library.Track tr = Tunes.current();
        int cs = h - 6;
        if (tr != null) com.retrotech.client.os.apps.MusicApp.cover(g, tr.cover(), x + 3, y + 3, cs);
        else {
            rect(g, x + 3, y + 3, cs, cs, 4, PINK);
            rect(g, x + 3, y + 3 + cs / 2, cs, cs - cs / 2, 4, PURPLE, BL | BR);
            glyphCentered(g, OsAtlas.G_NOTE, x + 3 + cs / 2, y + h / 2, WHITE);
        }
        int tx = x + cs + 7;
        if (live) hits.add(new Hit(x, y, w - 40, h, () -> open("a:music", x, y, w, h)));
        if (tr == null) {
            text(g, tr("os.retrotech.phone.music.none"), tx, y + h / 2 - 4, WHITE, true, w - cs - 12);
            return;
        }
        text(g, tr.title(), tx, y + h / 2 - 8, WHITE, true, w - cs - 46);
        text(g, tr.artist() != null ? tr.artist() : "", tx, y + h / 2 + 1, SOFT, false, w - cs - 46);
        int bx = x + w - 38, by = y + h / 2 - 6;
        button(g, OsAtlas.G_PREV, bx, by, mx, my, live, Tunes::prev);
        button(g, Tunes.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, bx + 12, by, mx, my, live, Tunes::toggle);
        button(g, OsAtlas.G_NEXT, bx + 24, by, mx, my, live, Tunes::next);
    }

    private void button(GuiGraphics g, Sprite s, int x, int y, int mx, int my, boolean live, Runnable r) {
        if (live && in(x, y, 12, 12, mx, my)) disc(g, x, y, 12, 0x33FFFFFF);
        glyphCentered(g, s, x + 6, y + 6, WHITE);
        if (live) hits.add(new Hit(x, y, 12, 12, () -> {
            PhoneOs.click(1.2F);
            r.run();
        }));
    }

    private void bank(GuiGraphics g, int x, int y, int w, int h, boolean live) {
        if (!bankAsked && !ClientApps.bankSynced()) {
            bankAsked = true;
            ClientApps.bankOp(AppData.B_SYNC, 0, null, "", BlockPos.ZERO);
        }
        if (Glass.ON) Glass.clear(g, x, y, w, h, 8);
        else {
            rect(g, x, y + 1, w, h, 8, 0x26000000);
            int[] p = corner(8);
            for (int i = 0; i < h; i++) {
                int cut = i < p.length ? p[i] : i >= h - p.length ? p[h - 1 - i] : 0;
                fill(g, x + cut, y + i, w - 2 * cut, 1, Theme.mix(BANK, BANK_DARK, i / (float) h));
            }
            for (int i = 0; i < 10; i++) fill(g, x + 22 + i, y + i * 2 + 3, 8, 2, 0x10FFFFFF);
        }
        if (com.retrotech.money.Dollars.on()) com.retrotech.client.os.Ui.coin(g, x + 7, y + 7);
        else item(g, EMERALD, x + 5, y + 5, 12);
        text(g, tr("os.retrotech.bank.ph.balance"), x + 5, y + 20, 0xCCFFFFFF, false, w - 10);
        AppData.Bank b = ClientApps.bank();
        String bal = !ClientApps.bankSynced() ? "…" : com.retrotech.money.Dollars.on() ? com.retrotech.money.Dollars.tight(b.balance()) : String.valueOf(b.balance());
        int scale = width(bal, true) * 2 <= w - 10 ? 2 : 1;
        textBig(g, bal, x + 5, y + (scale == 2 ? 30 : 33), WHITE, scale, true, w - 10);
        text(g, "•••• " + String.format(java.util.Locale.ROOT, "%04d", b.card() % 10000), x + 5, y + h - 11, 0xD9FFFFFF, false, w - 10);
        if (live) hits.add(new Hit(x, y, w, h, () -> open("a:bank", x, y, w, h)));
    }

    // ------------------------------------------------------------------ контекстное меню
    private void openMenu(Target t) {
        rows.clear();
        String id = t.kind == 0 ? null : t.id();
        if (t.kind == 3) {                                              // значок из библиотеки
            rows.add(new Row(tr("os.retrotech.phone.menu.open"), OsAtlas.G_CHEV_R, false, () -> open(id, t.x, t.y, t.w, t.h)));
            if (!PhonePrefs.placed(prefs(), id)) rows.add(new Row(tr("os.retrotech.phone.menu.tohome"), OsAtlas.G_GRID, false, () -> {
                P p = prefs();
                int[] at = PhonePrefs.freeSpotAny(p, id, lastHome);
                if (at != null) {
                    p.home.add(new Item(id, at[0], at[1], at[2]));
                    changed();
                } else if (p.dock.size() < PhonePrefs.DOCK_MAX) {
                    p.dock.add(id);
                    changed();
                } else showToast(tr("os.retrotech.phone.edit.full"));
            }));
            if (!PhonePrefs.BUILTIN.contains(id)) rows.add(uninstallRow(id));
            menu = t;
            menuAt = System.nanoTime();
            PhoneOs.click(1.6F);
            return;
        }
        if (id != null && id.startsWith("a:")) rows.add(new Row(tr("os.retrotech.phone.menu.open"), OsAtlas.G_CHEV_R, false, () -> open(id, t.x, t.y, t.w, t.h)));
        if (id != null && (id.equals("w:music") || id.equals("w:bank")))
            rows.add(new Row(tr("os.retrotech.phone.menu.open"), OsAtlas.G_CHEV_R, false, () -> open(id.equals("w:music") ? "a:music" : "a:bank", t.x, t.y, t.w, t.h)));
        rows.add(new Row(tr("os.retrotech.phone.menu.edit"), OsAtlas.G_GRID, false, () -> setEditing(true)));
        if (id == null) rows.add(new Row(tr("os.retrotech.phone.menu.wallpaper"), OsAtlas.G_IMAGE, false, os::openWallpapers));
        else rows.add(new Row(tr(id.startsWith("a:") ? "os.retrotech.phone.menu.hide" : "os.retrotech.phone.menu.remove"),
                id.startsWith("a:") ? OsAtlas.G_MINUS : OsAtlas.G_TRASH, true, () -> {
                    P p = prefs();
                    if (t.kind == 1) p.home.remove(t.item);
                    else p.dock.remove(id);
                    changed();
                }));
        if (id != null && id.startsWith("a:") && !PhonePrefs.BUILTIN.contains(id))
            rows.add(uninstallRow(id));
        menu = t;
        menuAt = System.nanoTime();
        PhoneOs.click(1.6F);
    }

    private Row uninstallRow(String id) {
        return new Row(tr("os.retrotech.phone.menu.uninstall"), OsAtlas.G_TRASH, true, () -> {
            PhonePrefs.uninstall(prefs(), id);
            recent.remove(id);
            PhoneOs.click(1.0F);
        });
    }

    /** Минус на значке в режиме правки: приложение можно убрать со стола или удалить совсем. */
    private void removeMenu(Target t) {
        String id = t.id();
        rows.clear();
        rows.add(new Row(tr("os.retrotech.phone.menu.hide"), OsAtlas.G_MINUS, false, () -> {
            P p = prefs();
            if (t.kind == 1) p.home.remove(t.item);
            else p.dock.remove(id);
            changed();
        }));
        rows.add(uninstallRow(id));
        menu = t;
        menuAt = System.nanoTime();
        PhoneOs.click(1.6F);
    }

    private void menu(GuiGraphics g, int mx, int my, long now) {
        float a = Anim.easeOut(Math.min(1, (now - menuAt) / 1.6e8F));
        fill(g, 0, 0, W, H, Theme.alpha(0xFF000000, (int) (0x66 * a)));
        Target t = menu;
        // поднятый предмет поверх затемнения
        if (t.kind == 1) {
            g.pose().pushPose();
            g.pose().translate(t.x + t.w / 2F, t.y + t.h / 2F, 0);
            float s = 1 + 0.05F * a;
            g.pose().scale(s, s, 1);
            g.pose().translate(-t.w / 2F, -t.h / 2F, 0);
            drawItem(g, t.item.id, 0, 0, t.w, t.h, -999, -999, false);
            g.pose().popPose();
        } else if (t.kind == 2) {
            icon(g, t.dockId, t.x, t.y - 1, 20 / 28F);
        }
        int mw = 80, rh = 13, mh = rows.size() * rh;
        int mxp = Math.max(4, Math.min(W - 4 - mw, t.x));
        int myp = t.y + t.h + 4;
        if (myp + mh > H - 6) myp = t.y - 4 - mh;
        myp = Math.max(15, Math.min(H - 6 - mh, myp));
        boolean dark = Theme.dark;
        int bg = dark ? 0xF5333338 : 0xF7F4F4F6, fg = dark ? 0xFFF5F5F7 : 0xFF1D1D1F, sep = dark ? 0xFF46464B : 0xFFDADADF;
        float base = fade;
        fade = base * a;
        g.pose().pushPose();
        float s = 0.85F + 0.15F * a;
        float ox = mxp + mw / 2F, oy = myp > t.y ? myp : myp + mh;
        g.pose().translate(ox, oy, 0);
        g.pose().scale(s, s, 1);
        g.pose().translate(-ox, -oy, 0);
        try {
            rect(g, mxp, myp + 2, mw, mh, 7, 0x33000000);
            rect(g, mxp, myp, mw, mh, 7, bg);
            for (int i = 0; i < rows.size(); i++) {
                Row r = rows.get(i);
                int ry = myp + i * rh;
                boolean over = a > 0.9F && in(mxp, ry, mw, rh, mx, my);
                if (over) rect(g, mxp, ry, mw, rh, 7, dark ? 0x1AFFFFFF : 0x12000000, i == 0 && rows.size() == 1 ? ALL : i == 0 ? TL | TR : i == rows.size() - 1 ? BL | BR : 0);
                int c = r.red ? RED : fg;
                text(g, r.label, mxp + 6, ry + 3, c, false, mw - 22);
                glyphCentered(g, r.icon, mxp + mw - 9, ry + rh / 2, c);
                if (i < rows.size() - 1) fill(g, mxp, ry + rh - 1, mw, 1, sep);
                Runnable run = r.run;
                hits.add(new Hit(mxp, ry, mw, rh, () -> {
                    menu = null;
                    PhoneOs.click(1.3F);
                    run.run();
                }));
            }
        } finally {
            g.pose().popPose();
            fade = base;
        }
    }

    // ------------------------------------------------------------------ лист «Добавить»
    private void openGallery() {
        gallery = true;
        galleryAt = System.nanoTime();
        galleryCloseAt = -1;
        gScroll = gTarget = 0;
        PhoneOs.click(1.5F);
    }

    private void closeGallery() {
        if (!gallery) return;
        gallery = false;
        galleryCloseAt = System.nanoTime();
        PhoneOs.click(1.2F);
    }

    private void gallery(GuiGraphics g, int mx, int my, long now) {
        float a;
        if (gallery) a = Anim.easeOut(Math.min(1, (now - galleryAt) / 2.6e8F));
        else {
            a = 1 - Anim.easeOut(Math.min(1, (now - galleryCloseAt) / 2.0e8F));
            if (a <= 0) {
                galleryCloseAt = -1;
                return;
            }
        }
        int live = gallery && a > 0.99F ? 1 : 0;
        int imx = live == 1 ? mx : -999, imy = live == 1 ? my : -999;
        fill(g, 0, 0, W, H, Theme.alpha(0xFF000000, (int) (0x59 * a)));
        int top = 20 + Math.round((H - 20) * (1 - a));
        rect(g, 0, top, W, H - top + 10, 10, Theme.BG2, TL | TR);
        int clipTop = top + 21;
        gScroll += (gTarget - gScroll) * 0.35F;
        if (Math.abs(gTarget - gScroll) < 0.05F) gScroll = gTarget;
        P p = prefs();
        List<String> ws = new ArrayList<>(), as = new ArrayList<>();
        for (String id : PhonePrefs.WIDGETS) if (!PhonePrefs.placed(p, id)) ws.add(id);
        for (String id : PhonePrefs.APPS) if (PhonePrefs.installed(p, id) && !PhonePrefs.placed(p, id)) as.add(id);
        int y = clipTop + 2 - Math.round(gScroll), start = y;
        galleryRows.clear();
        GuiGraphics sheet = g;
        g = GALLERY_LIST.begin();
        try {
            if (ws.isEmpty() && as.isEmpty()) {
                textCentered(g, tr("os.retrotech.phone.edit.all"), W / 2, clipTop + 24, Theme.TEXT2, false, W - 16);
            }
            if (!ws.isEmpty()) {
                text(g, tr("os.retrotech.phone.edit.widgets"), 9, y, Theme.TEXT2, false, W - 18);
                y += 10;
                rect(g, 6, y, W - 12, ws.size() * 28, 6, Theme.CARD);
                for (int i = 0; i < ws.size(); i++) y = galleryRow(g, ws.get(i), y, 28, i < ws.size() - 1, imx, imy, clipTop);
                y += 6;
            }
            if (!as.isEmpty()) {
                text(g, tr("os.retrotech.phone.edit.apps"), 9, y, Theme.TEXT2, false, W - 18);
                y += 10;
                rect(g, 6, y, W - 12, as.size() * 18, 6, Theme.CARD);
                for (int i = 0; i < as.size(); i++) y = galleryRow(g, as.get(i), y, 18, i < as.size() - 1, imx, imy, clipTop);
                y += 6;
            }
        } finally {
            GALLERY_LIST.end(g);
            g = sheet;
        }
        if (clipTop < H) GALLERY_LIST.draw(g, 0, clipTop, W, H - clipTop, 0, clipTop, W, H - clipTop, 1F);
        // шапка листа поверх прокрученного
        rect(g, 0, top, W, 21, 10, Theme.BG2, TL | TR);
        if (gScroll > 2) fill(g, 0, clipTop - 1, W, 1, Theme.SEP);
        pill(g, W / 2 - 10, top + 3, 20, 2, Theme.CONTROL2);
        textCentered(g, tr("os.retrotech.phone.edit.add"), W / 2, top + 8, Theme.TEXT, true, W - 40);
        boolean ox = in(W - 17, top + 6, 12, 12, imx, imy);
        disc(g, W - 17, top + 6, 12, ox ? Theme.CONTROL2 : Theme.CONTROL);
        glyphCentered(g, OsAtlas.G_X, W - 11, top + 12, Theme.TEXT2);
        hits.add(new Hit(W - 20, top + 3, 18, 18, this::closeGallery));
        gMax = Math.max(0, y - start - (H - clipTop - 6));
        gTarget = Math.max(0, Math.min(gMax, gTarget));
    }

    private int galleryRow(GuiGraphics g, String id, int y, int rh, boolean sep, int mx, int my, int clipTop) {
        boolean vis = y + rh > clipTop - 21 && y < H;
        if (vis) {
            if (id.startsWith("a:")) Glass.plainIcon(g, appIcon(id), 11, y + 2, 14 / 28F);
            else preview(g, id, 10, y + 3, 30, rh - 6);
            int tx = id.startsWith("a:") ? 31 : 45;
            int[] s = PhonePrefs.size(id);
            text(g, name(id), tx, id.startsWith("a:") ? y + 5 : y + 5, Theme.TEXT, false, W - tx - 26);
            if (!id.startsWith("a:")) text(g, s[0] + "×" + s[1], tx, y + 15, Theme.TEXT3, false, 30);
            int bx = W - 22, by = y + rh / 2 - 5;
            boolean over = in(6, y, W - 12, rh, mx, my) && my >= clipTop;
            disc(g, bx, by, 10, over ? Theme.mix(0xFF34C759, 0xFFFFFFFF, 0.2F) : 0xFF34C759);
            glyphCentered(g, OsAtlas.G_PLUS, bx + 5, by + 5, WHITE);
            if (sep) fill(g, tx, y + rh - 1, W - 6 - tx, 1, Theme.SEP);
            if (my >= clipTop) hits.add(new Hit(6, Math.max(y, clipTop), W - 12, y + rh - Math.max(y, clipTop), () -> add(id)));
            if (y + rh > clipTop) galleryRows.add(new Object[] {id, new int[] {6, Math.max(y, clipTop), W - 12, y + rh - Math.max(y, clipTop)}});
        }
        return y + rh;
    }

    /** Уменьшенный виджет (без стекла — в листе под ним нет обоев). */
    private void preview(GuiGraphics g, String id, int x, int y, int bw, int bh) {
        int[] s = PhonePrefs.size(id);
        int w = s[0] * CELL - 2, h = s[1] * CELL - 2;
        float k = Math.min(bw / (float) w, bh / (float) h);
        boolean was = Glass.ON;
        Glass.ON = false;
        g.pose().pushPose();
        g.pose().translate(x + (bw - w * k) / 2F, y + (bh - h * k) / 2F, 0);
        g.pose().scale(k, k, 1);
        try {
            if (id.equals("w:clock") || id.equals("w:music") || id.equals("w:analog")) rect(g, 0, 0, w, h, 8, 0xFF8E6CF0);
            drawItem(g, id, 0, 0, w, h, -999, -999, false);
        } finally {
            g.pose().popPose();
            Glass.ON = was;
        }
    }

    private void add(String id) {
        P p = prefs();
        if (PhonePrefs.placed(p, id)) return;
        int[] at = PhonePrefs.freeSpotAny(p, id, curHome());
        if (at != null) p.home.add(new Item(id, at[0], at[1], at[2]));
        else if (id.startsWith("a:") && p.dock.size() < PhonePrefs.DOCK_MAX) p.dock.add(id);
        else {
            showToast(tr("os.retrotech.phone.edit.full"));
            PhoneOs.click(0.8F);
            return;
        }
        changed();
        closeGallery();
    }

    private void showToast(String s) {
        toast = s;
        toastAt = System.nanoTime();
    }

    private void toast(GuiGraphics g, long now) {
        float t = (now - toastAt) / 1e9F;
        if (t > 1.8F) {
            toast = null;
            return;
        }
        float a = t < 0.15F ? t / 0.15F : t > 1.5F ? (1.8F - t) / 0.3F : 1;
        float base = fade;
        fade = base * a;
        try {
            int tw = Math.min(W - 16, width(toast, false) + 12);
            pill(g, W / 2 - tw / 2, 112, tw, 13, 0xD9000000);
            textCentered(g, toast, W / 2, 115, WHITE, false, tw - 8);
        } finally {
            fade = base;
        }
    }

    // ------------------------------------------------------------------ касания (тап — на отпускании)
    void press(int x, int y) {
        down = true;
        moved = false;
        longFired = false;
        downX = curX = x;
        downY = curY = y;
        downAt = System.nanoTime();
        boolean onLib = page == lib() && Math.abs(pageX - lib()) < 0.01F;
        downTarget = menu == null && !gallery && !onLib ? targetAt(x, y) : null;
        libDownId = null;
        if (onLib && menu == null) for (Object[] r : libIcons) {
            int[] b = (int[]) r[1];
            if (in(b[0], b[1], b[2], b[3], x, y)) libDownId = (String) r[0];
        }
        swipeDX = 0;
        libScrolling = false;
        gStart = gTarget;
        gDownId = null;
        if (gallery && galleryAt > 0 && System.nanoTime() - galleryAt > 2.6e8) {
            for (Object[] r : galleryRows) {
                int[] b = (int[]) r[1];
                if (in(b[0], b[1], b[2], b[3], x, y)) gDownId = (String) r[0];
            }
        }
    }

    void drag(int x, int y) {
        if (!down) return;
        curX = x;
        curY = y;
        if (Math.abs(x - downX) > 2 || Math.abs(y - downY) > 2) moved = true;
        if (drag != null && drag.kind == 3) return;                    // тащим из листа — просто следуем
        if (menu != null && menu.kind == 3 && longFired && (Math.abs(x - downX) > 5 || Math.abs(y - downY) > 5)) {
            Target t = menu;                                            // из библиотеки на стол
            if (PhonePrefs.placed(prefs(), t.dockId)) return;           // уже на столе — меню остаётся
            menu = null;
            page = Math.max(0, Math.min(lastHome, homes() - 1));
            editing = true;
            editAt = System.nanoTime();
            startDrag(new Target(3, null, t.dockId, curX, curY, 0, 0));
            return;
        }
        // библиотека: вести вверх-вниз — прокрутка папок
        if (page == lib() && !swiping && (libScrolling || Math.abs(y - downY) > 5 && Math.abs(y - downY) > Math.abs(x - downX))) {
            if (!libScrolling) {
                libScrolling = true;
                libStart = libTarget;
                libDownId = null;
            }
            libTarget = Math.max(-16, Math.min(libMax + 16, libStart - (y - downY)));
            return;
        }
        if (!editing && !gallery && menu == null && drag == null && (swiping || Math.abs(x - downX) > 8 && Math.abs(x - downX) > Math.abs(y - downY) * 1.2F)) {
            swiping = true;
            swipeDX = x - downX;
            return;
        }
        if (gallery) {
            if (moved) gTarget = Math.max(0, Math.min(gMax, gStart - (y - downY)));
            return;
        }
        // меню открыто долгим нажатием, палец повёл — сразу правка и перетаскивание (как в iOS)
        if (menu != null && longFired && (Math.abs(x - downX) > 5 || Math.abs(y - downY) > 5) && menu.kind != 0) {
            Target t = menu;
            menu = null;
            editing = true;
            editAt = System.nanoTime();
            startDrag(t);
            return;
        }
        if (editing && moved && drag == null && downTarget != null && downTarget.kind != 0 && !onBadge(downX, downY)) startDrag(downTarget);
    }

    private boolean onBadge(int x, int y) {
        if (downTarget == null) return false;
        int bx = downTarget.kind == 2 ? downTarget.x - 3 : downTarget.x - 2, by = downTarget.kind == 2 ? downTarget.y - 3 : downTarget.y - 2;
        return in(bx - 2, by - 2, 13, 13, x, y);
    }

    private void startDrag(Target t) {
        drag = t;
        if (t.kind == 2) {
            dragDX = 10;
            dragDY = 10;
        } else {
            dragDX = downX - t.x;
            dragDY = downY - t.y;
        }
        PhoneOs.click(1.4F);
    }

    void release(int x, int y) {
        curX = x;
        curY = y;
        if (libScrolling) {                                             // прокрутка библиотеки: доезжает в пределы
            libScrolling = false;
            libTarget = Math.max(0, Math.min(libMax, libTarget));
            down = false;
            longFired = false;
            return;
        }
        if (swiping) {
            swiping = false;
            if (swipeDX < -W / 5) setPage(Math.min(lib(), page + 1));
            else if (swipeDX > W / 5) setPage(Math.max(0, page - 1));
            down = false;
            longFired = false;
            return;
        }
        if (drag != null) {
            drop();
            drag = null;
            gDownId = null;
        } else if (!moved && !longFired) tap(x, y);
        else if (longFired && menu == null && !moved) tap(x, y);
        down = false;
        longFired = false;
    }

    private void tap(int x, int y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (in(h.x, h.y, h.w, h.h, x, y)) {
                h.run.run();
                return;
            }
        }
        if (menu != null) {                                             // мимо меню — закрыть
            menu = null;
            return;
        }
        if (gallery) {
            if (y < 20) closeGallery();
            return;
        }
        if (editing && targetAt(x, y).kind == 0) setEditing(false);    // тап по пустому месту — готово
    }

    void setPage(int p) {
        if (page != p) PhoneOs.click(1.25F);
        if (p == lib() && page != lib()) libScroll = libTarget = 0;
        page = p;
        if (p != lib()) listMode = false;
    }

    /** Точки столов над доком и значок библиотеки за ними. */
    private void dots(GuiGraphics g, boolean live) {
        int n = homes(), w = (n + 1) * 6 - 2, x0 = W / 2 - w / 2;
        for (int k = 0; k <= n; k++) {
            boolean on = Math.round(pageX) == k;
            int x = x0 + k * 6;
            if (k == n) {
                fill(g, x, 125, 3, 1, on ? WHITE : 0x80FFFFFF);          // библиотека — маленькая «сеточка»
                fill(g, x, 127, 3, 1, on ? WHITE : 0x80FFFFFF);
            } else disc(g, x, 125, 3, on ? WHITE : 0x80FFFFFF);
        }
        if (live) hits.add(new Hit(x0 - 4, 121, w + 8, 10, () -> setPage(Math.min(lib(), page + 1))));
    }

    /** Значок у края экрана полсекунды — листаем на соседний стол; у правого края последнего — новый стол. */
    private long edgeAt;

    private void edgeFlip(P p, long now) {
        if (drag == null || !editing || page >= lib() || curY >= DOCK_Y - 4) {
            edgeAt = 0;
            return;
        }
        int dir = curX <= 3 ? -1 : curX >= W - 4 ? 1 : 0;
        if (dir == 0) {
            edgeAt = 0;
            return;
        }
        if (edgeAt == 0) edgeAt = now;
        if (now - edgeAt < 500_000_000L) return;
        edgeAt = now;
        if (dir < 0 && page > 0) {
            page--;
            PhoneOs.click(1.2F);
        } else if (dir > 0) {
            if (page < homes() - 1) {
                page++;
                PhoneOs.click(1.2F);
            } else if (p.pages < PhonePrefs.MAX_PAGES) {
                boolean others = false;                                 // новый стол — только если на этом что-то осталось
                for (Item it : p.home) if (it.p == page && (drag.kind != 1 || it != drag.item)) others = true;
                if (others) {
                    p.pages++;
                    page++;
                    PhoneOs.click(1.4F);
                }
            }
        }
    }

    // ------------------------------------------------------------------ библиотека приложений
    private static final String[][] FOLDERS = {
            {"recent"}, {"social", "a:phone", "a:msgs"}, {"games", "a:cat", "a:blocks", "a:bird", "a:snake", "a:mines", "a:sudoku", "a:jigsaw", "a:tiles", "a:sweets", "a:cards"}, {"media", "a:music", "a:photos"},
            {"utils", "a:taxi", "a:cars", "a:notes", "a:english", "a:bank", "a:store", "a:settings"}};

    /** Прямоугольник значка в библиотеке (из кадра); запасной — под пальцем. */
    private int[] libRect(String id) {
        for (Object[] r : libIcons) if (id.equals(r[0])) return (int[]) r[1];
        return new int[] {downX - 9, downY - 9, 18, 18};
    }

    private void library(GuiGraphics g, int mx, int my, boolean live) {
        libIcons.clear();
        libScroll += (libTarget - libScroll) * 0.35F;
        if (Math.abs(libTarget - libScroll) < 0.05F) libScroll = libTarget;
        int top = 31, sy = Math.round(libScroll);
        boolean hitOk = live && my >= top;
        if (listMode) {
            // все приложения по алфавиту
            List<String> all = new ArrayList<>(List.of(PhonePrefs.APPS));
            all.removeIf(a -> !PhonePrefs.installed(prefs(), a));
            all.sort((a, b) -> name(a).compareToIgnoreCase(name(b)));
            int y = 34 - sy, rh = 20;
            glassCardS(g, 6, y, W - 12, all.size() * rh);
            for (int i = 0; i < all.size(); i++) {
                String id = all.get(i);
                int ry = y + i * rh;
                if (ry + rh < top || ry > H) continue;
                if (hitOk && in(6, ry, W - 12, rh, mx, my)) fill(g, 6, ry, W - 12, rh, 0x1AFFFFFF);
                icon(g, id, 11, ry + 3, 14 / 28F);
                text(g, name(id), 31, ry + 6, WHITE, false, W - 42);
                if (i < all.size() - 1) fill(g, 31, ry + rh - 1, W - 37, 1, 0x33FFFFFF);
                int vy = Math.max(ry, top), vh = ry + rh - vy;
                if (vh > 4) {
                    libIcons.add(new Object[] {id, new int[] {6, vy, W - 12, vh}});
                    if (live) hits.add(new Hit(6, vy, W - 12, vh, () -> open(id, 11, ry + 3, 14, 14)));
                }
            }
            libMax = Math.max(0, 34 + all.size() * rh + 6 - (H - 2));
        } else {
            // папки: «Недавние» и по типам; в папке больше четырёх — три крупных и «кучка» мелких (как в iOS)
            List<List<String>> folders = new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (int k = 0; k < FOLDERS.length; k++) {
                List<String> apps = new ArrayList<>();
                if (k == 0) {
                    apps.addAll(recent);
                    for (String a : PhonePrefs.APPS) if (!apps.contains(a)) apps.add(a);
                } else for (int i = 1; i < FOLDERS[k].length; i++) apps.add(FOLDERS[k][i]);
                apps.removeIf(a -> !PhonePrefs.installed(prefs(), a));
                if (apps.isEmpty()) continue;
                folders.add(apps);
                names.add(FOLDERS[k][0]);
            }
            int rows = (folders.size() + 1) / 2;
            libMax = Math.max(0, 33 + rows * 64 - (H - 2));
            for (int k = 0; k < folders.size(); k++) {
                int cx = 8 + (k % 2) * 58, cy = 33 + (k / 2) * 64 - sy;
                if (cy + 62 < top || cy > H) continue;
                List<String> apps = folders.get(k);
                glassCardS(g, cx, cy, 50, 50);
                int big = apps.size() > 4 ? 3 : apps.size();
                for (int i = 0; i < big; i++) {
                    String id = apps.get(i);
                    int ix = cx + 5 + (i % 2) * 22, iy = cy + 5 + (i / 2) * 22;
                    boolean over = hitOk && in(ix, iy, 18, 18, mx, my);
                    icon(g, id, ix, iy - (over ? 1 : 0), 18 / 28F);
                    if (iy + 18 > top) {
                        int vy = Math.max(iy, top);
                        libIcons.add(new Object[] {id, new int[] {ix, vy, 18, iy + 18 - vy}});
                        if (live) hits.add(new Hit(ix - 1, vy, 20, iy + 19 - vy, () -> open(id, ix, iy, 18, 18)));
                    }
                }
                if (apps.size() > 4) {                                  // остальные — мелко, тап — список «А–Я»
                    int bx = cx + 27, by = cy + 27;
                    for (int i = 0; i < Math.min(4, apps.size() - 3); i++) icon(g, apps.get(3 + i), bx + (i % 2) * 9, by + (i / 2) * 9, 8 / 28F);
                    if (live && by + 18 > top) hits.add(new Hit(bx - 1, Math.max(by, top), 20, by + 19 - Math.max(by, top), () -> {
                        listMode = true;
                        libScroll = libTarget = 0;
                        PhoneOs.click(1.3F);
                    }));
                }
                textCentered(g, tr("os.retrotech.phone.lib." + names.get(k)), cx + 25, cy + 53, WHITE, false, 56);
            }
        }
        if (!libScrolling) libTarget = Math.max(0, Math.min(libMax, libTarget));
        // верх — обои заново (так прокрученное уходит под поиск, а не наезжает на него)
        os.wallpaperStrip(g, 0, top);
        if (libDim > 0) fill(g, 0, 0, W, top, Theme.alpha(0xFF000000, (int) (0x40 * libDim)));
        int sw = listMode ? W - 12 - 40 : W - 12;
        boolean os2 = live && in(6, 15, sw, 13, mx, my);
        glassPill(g, 6, 15, sw, 13, os2);
        glyph(g, OsAtlas.G_SEARCH, 11, 17, 0xCCFFFFFF);
        text(g, tr(listMode ? "os.retrotech.phone.lib.az" : "os.retrotech.phone.lib.search"), 22, 18, 0xCCFFFFFF, false, sw - 20);
        if (live) hits.add(new Hit(6, 15, sw, 13, () -> {
            listMode = true;
            libScroll = libTarget = 0;
            PhoneOs.click(1.3F);
        }));
        if (listMode) {
            String cancel = tr("os.retrotech.phone.lib.cancel");
            text(g, cancel, W - 6 - Math.min(36, width(cancel, false)), 18, WHITE, false, 36);
            if (live) hits.add(new Hit(W - 46, 13, 46, 17, () -> {
                listMode = false;
                libScroll = libTarget = 0;
                PhoneOs.click(1.2F);
            }));
        }
    }

    private static void glassPill(GuiGraphics g, int x, int y, int w, int h, boolean over) {
        if (Glass.ON) Glass.clear(g, x, y, w, h, 6);
        else rect(g, x, y, w, h, 6, over ? 0x59FFFFFF : 0x40FFFFFF);
    }

    private static void glassCardS(GuiGraphics g, int x, int y, int w, int h) {
        if (Glass.ON) {
            Glass.clear(g, x, y, w, h, 9);
            return;
        }
        rect(g, x, y + 1, w, h, 9, 0x1A000000);
        rect(g, x, y, w, h, 9, 0x40FFFFFF);
        outline(g, x, y, w, h, 9, 0x4DFFFFFF);
    }

    void scroll(double delta) {
        if (gallery) gTarget = Math.max(0, Math.min(gMax, gTarget - (float) delta * 14));
        else libTarget = Math.max(0, Math.min(libMax, libTarget - (float) delta * 16));
    }
}
