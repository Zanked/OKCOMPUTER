package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.camera.PhotoDraw;
import com.retrotech.client.camera.PhotoInfo;
import com.retrotech.client.camera.Photos;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/**
 * «Фото» на компьютере в духе macOS: боковая панель с альбомами, сетка по дням, просмотр с листанием стрелками,
 * «Сведения» с местом съёмки и маршрутом, фильтры (копией), обои рабочего стола из снимка, «Воспоминания»
 * со слайд-шоу. Медиатека та же, что на телефоне (папки photos и screenshots).
 */
public final class PhotosApp implements OsApp {
    private static final int TB = 22, SIDE = 114, GAP = 2, INFO_W = 128;
    private static final int ORANGE = 0xFFFF9F0A, VIEW_BG = 0xFF0E0E10;

    private enum Mode { GRID, VIEW, EDIT, SHOW }

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final OsScreen os;
    private int w = 410, h = 252;
    private final List<Hit> hits = new ArrayList<>();
    /** Раздел: 0 медиатека, 1 воспоминания, 2 избранное, 3 снимки экрана, 4 удалённые. */
    private int section;
    private Mode mode = Mode.GRID;
    private List<Photos.Item> items = List.of();
    private int listVersion = -1, listSection = -1;
    private int cols = 5;
    private float scroll, target, max;
    private int index;
    private long pageAt = System.nanoTime(), slideAt;
    private int slideDir;
    private boolean info;
    private int filter, filterSel;
    private boolean saving;
    private String toast;
    private long toastAt;
    private boolean confirmPurge;
    private String tipKey;
    private int tipX, tipY;
    /** Слайд-шоу «Воспоминаний»: начало и список кадров. */
    private long showAt;
    private List<Photos.Item> show = List.of();

    public PhotosApp(OsScreen os) {
        this.os = os;
    }

    @Override public String title() { return tr("os.retrotech.app.photos"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 410; }
    @Override public int defaultHeight() { return 252; }
    @Override public int minWidth() { return 280; }
    @Override public int minHeight() { return 180; }

    private Photos.Album album() {
        return switch (section) {
            case 2 -> Photos.Album.FAV;
            case 3 -> Photos.Album.SHOTS;
            case 4 -> Photos.Album.DELETED;
            default -> Photos.Album.ALL;
        };
    }

    private int sideW() {
        return w >= 340 && mode != Mode.SHOW ? SIDE : 0;
    }

    private void refresh() {
        List<Photos.Item> now = section == 1 ? Photos.memories() : Photos.album(album());
        if (!now.equals(items) || listVersion != Photos.version || listSection != section) {
            Photos.Item cur = mode != Mode.GRID && index < items.size() ? items.get(index) : null;
            items = now;
            listVersion = Photos.version;
            listSection = section;
            if (cur != null) {
                int k = items.indexOf(cur);
                if (k >= 0) index = k;
                else if (items.isEmpty()) mode = Mode.GRID;
                else index = Math.min(index, items.size() - 1);
            }
        }
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        tipKey = null;
        refresh();
        scroll += (target - scroll) * 0.35F;
        if (Math.abs(target - scroll) < 0.05F) scroll = target;
        if (mode == Mode.SHOW) {
            slideshow(g, mx, my);
            return;
        }
        int sw = sideW(), cx = sw, cw = w - sw;
        rect(g, 0, 0, w, h, OsDraw.winR, mode == Mode.GRID ? Theme.BG : VIEW_BG, ALL);
        if (sw > 0) {
            rect(g, 0, 0, sw, h, OsDraw.winR, Theme.SIDEBAR, TL | BL);
            fill(g, sw - 1, 0, 1, h, Theme.dark ? 0xFF000000 : 0x1A000000);
            sidebar(g, mx, my);
        }
        switch (mode) {
            case GRID -> {
                if (section == 1) memories(g, cx, cw, mx, my);
                else grid(g, cx, cw, mx, my);
                gridBar(g, cx, cw, mx, my);
            }
            case VIEW -> viewer(g, cx, cw, mx, my);
            case EDIT -> editor(g, cx, cw, mx, my);
            default -> {}
        }
        toast(g, cx, cw);
        if (tipKey != null) {                                            // подсказка целиком внутри окна
            int half = OsDraw.width(tr(tipKey), false) / 2 + 6;
            Ui.tooltip(g, tr(tipKey), Math.max(half + 2, Math.min(w - half - 2, tipX)), tipY);
        }
        Ui.fadeIn(g, cx, TB, cw, h - TB, pageAt, mode == Mode.GRID ? Theme.BG : VIEW_BG);
    }

    // ------------------------------------------------------------------ боковая панель
    private void sidebar(GuiGraphics g, int mx, int my) {
        int x = 5, sw = SIDE - 10, y = 24;
        Ui.sideHeader(g, tr("os.retrotech.photos.side_photos"), x + 2, y);
        y += 12;
        y = sideRow(g, x, y, sw, OsAtlas.G_IMAGE, tr("os.retrotech.photos.library"), 0, Photos.count(Photos.Album.ALL), mx, my);
        y = sideRow(g, x, y, sw, OsAtlas.G_PLAY_S, tr("os.retrotech.photos.memories"), 1, -1, mx, my);
        y = sideRow(g, x, y, sw, OsAtlas.G_HEART, tr("os.retrotech.photos.fav"), 2, Photos.count(Photos.Album.FAV), mx, my);
        Ui.sideHeader(g, tr("os.retrotech.photos.side_more"), x + 2, y + 4);
        y += 16;
        y = sideRow(g, x, y, sw, OsAtlas.G_MONITOR, tr("os.retrotech.photos.shots"), 3, Photos.count(Photos.Album.SHOTS), mx, my);
        sideRow(g, x, y, sw, OsAtlas.G_TRASH, tr("os.retrotech.photos.deleted"), 4, Photos.count(Photos.Album.DELETED), mx, my);
    }

    private int sideRow(GuiGraphics g, int x, int y, int sw, Sprite icon, String label, int sec, int n, int mx, int my) {
        boolean sel = section == sec, over = in(x, y, sw, 14, mx, my);
        if (sel) rect(g, x, y, sw, 14, 3, Theme.SIDE_SEL);
        else if (over) rect(g, x, y, sw, 14, 3, Theme.HOVER);
        glyph(g, icon, x + 4, y + (14 - icon.h()) / 2, sec == 4 ? Theme.TEXT2 : ORANGE);
        String c = n < 0 ? "" : String.valueOf(n);
        int cw = c.isEmpty() ? 0 : OsDraw.width(c, false);
        text(g, label, x + 16, y + 3, Theme.TEXT, false, sw - 21 - cw);
        if (!c.isEmpty()) text(g, c, x + sw - 3 - cw, y + 3, Theme.TEXT3, false, 30);
        hits.add(new Hit(x, y, sw, 14, () -> select(sec)));
        return y + 15;
    }

    private void select(int sec) {
        os.click();
        section = sec;
        mode = Mode.GRID;
        info = false;
        scroll = target = 0;
        pageAt = System.nanoTime();
        confirmPurge = false;
    }

    // ------------------------------------------------------------------ сетка
    private String sectionTitle() {
        return switch (section) {
            case 1 -> tr("os.retrotech.photos.memories");
            case 2 -> tr("os.retrotech.photos.fav");
            case 3 -> tr("os.retrotech.photos.shots");
            case 4 -> tr("os.retrotech.photos.deleted");
            default -> tr("os.retrotech.photos.library");
        };
    }

    private void gridBar(GuiGraphics g, int cx, int cw, int mx, int my) {
        fill(g, cx, 0, cw, TB, Theme.BG);
        fill(g, cx, TB - 1, cw, 1, Theme.SEP);
        int x = cx + (sideW() == 0 ? 50 : 8);
        String t = sectionTitle();
        int tw = text(g, t, x, 7, Theme.TEXT, true, cw - (x - cx) - 60);
        if (section != 1) text(g, PhotoInfo.count(items.size()), x + tw + 6, 7, Theme.TEXT3, false, Math.max(0, cw - (x - cx) - tw - 66));
        if (section == 1) return;
        // крупнее / мельче
        int bx = cx + cw - 38;
        iconBtn(g, OsAtlas.G_MINUS, bx, 4, mx, my, "os.retrotech.photos.tip_bigger", () -> cols = Math.max(2, cols - 1));
        iconBtn(g, OsAtlas.G_PLUS, bx + 17, 4, mx, my, "os.retrotech.photos.tip_smaller", () -> cols = Math.min(9, cols + 1));
    }

    private void iconBtn(GuiGraphics g, Sprite icon, int x, int y, int mx, int my, String tip, Runnable r) {
        boolean over = in(x, y, 15, 14, mx, my);
        Ui.iconButton(g, icon, x, y, 15, mode == Mode.GRID ? Theme.TEXT2 : 0xFFE5E5EA, over);
        if (over && tip != null) {
            tipKey = tip;
            tipX = x + 7;
            tipY = y + 30;
        }
        hits.add(new Hit(x, y, 15, 14, () -> {
            os.click();
            r.run();
        }));
    }

    private void grid(GuiGraphics g, int cx, int cw, int mx, int my) {
        int x0 = cx + 6, gw = cw - 12;
        int cell = Math.max(16, (gw - GAP * (cols - 1)) / cols);
        int y = TB + 4 - Math.round(scroll), start = y;
        if (items.isEmpty()) {
            empty(g, cx, cw);
            max = 0;
            return;
        }
        boolean byDay = section != 4;
        int col = 0;
        long lastDay = Long.MIN_VALUE;
        for (int i = 0; i < items.size(); i++) {
            Photos.Item it = items.get(i);
            if (byDay && (lastDay == Long.MIN_VALUE || !PhotoInfo.sameDay(lastDay, it.time()))) {
                if (col != 0) y += cell + GAP;
                col = 0;
                y += lastDay == Long.MIN_VALUE ? 2 : 8;
                if (y + 12 > TB && y < h) text(g, PhotoInfo.day(it.time()), x0 + 1, y, Theme.TEXT, true, gw);
                y += 13;
                lastDay = it.time();
            }
            int tx = x0 + col * (cell + GAP), ty = y;
            if (ty + cell > TB && ty < h) thumb(g, it, i, tx, ty, cell, mx, my);
            col++;
            if (col >= cols) {
                col = 0;
                y += cell + GAP;
            }
        }
        if (col != 0) y += cell + GAP;
        // итог внизу, как на iPhone
        y += 8;
        if (y > TB && y < h) {
            textCentered(g, PhotoInfo.count(items.size()), cx + cw / 2, y, Theme.TEXT, true, cw - 20);
            String sy = tr("os.retrotech.photos.synced");
            int sw2 = OsDraw.width(sy, false) + 11;
            glyph(g, OsAtlas.G_CHECK, cx + cw / 2 - sw2 / 2, y + 12, Theme.OK);
            text(g, sy, cx + cw / 2 - sw2 / 2 + 11, y + 11, Theme.TEXT3, false, cw - 30);
        }
        y += 26;
        max = Math.max(0, y - start - (h - TB - 4));
        target = Math.max(0, Math.min(max, target));
    }

    private void thumb(GuiGraphics g, Photos.Item it, int i, int x, int y, int cell, int mx, int my) {
        Photos.Tex t = Photos.thumb(it);
        float a = PhotoDraw.appear(t);
        if (a < 1) fill(g, x, y, cell, cell, Theme.dark ? 0xFF2A2A2E : 0xFFE5E5EA);
        PhotoDraw.cover(g, t, x, y, cell, cell, 1, 0, 0, a);
        boolean over = in(x, y, cell, cell, mx, my) && my > TB;
        if (over) fill(g, x, y, cell, cell, 0x26FFFFFF);
        if (Photos.fav(it) && cell >= 20) {
            glyph(g, OsAtlas.G_HEART, x + 3, y + cell - 10, 0x66000000);
            glyph(g, OsAtlas.G_HEART, x + 2, y + cell - 11, Theme.WHITE);
        }
        if (it.deleted() && cell >= 28) {
            String d = tr("os.retrotech.photos.days_left", Photos.daysLeft(it));
            text(g, d, x + 3, y + cell - 10, 0x66000000, false, cell - 4);
            text(g, d, x + 2, y + cell - 11, Theme.WHITE, false, cell - 4);
        }
        int top = Math.max(y, TB);
        if (y + cell > TB) hits.add(new Hit(x, top, cell, y + cell - top, () -> open(i)));
    }

    private void empty(GuiGraphics g, int cx, int cw) {
        int cy = TB + (h - TB) / 2 - 24;
        boolean lib = section == 0;
        sprite(g, OsAtlas.APP_PHOTOS, cx + cw / 2 - 14, cy - 8);
        textCentered(g, tr(lib ? "os.retrotech.photos.empty" : "os.retrotech.photos.empty_album"), cx + cw / 2, cy + 26, Theme.TEXT, true, cw - 16);
        if (lib) {
            textCentered(g, tr("os.retrotech.photos.empty1"), cx + cw / 2, cy + 38, Theme.TEXT2, false, cw - 16);
            textCentered(g, tr("os.retrotech.photos.empty2"), cx + cw / 2, cy + 48, Theme.TEXT2, false, cw - 16);
        }
    }

    private void open(int i) {
        os.click();
        index = i;
        mode = Mode.VIEW;
        pageAt = System.nanoTime();
        slideAt = 0;
        confirmPurge = false;
    }

    // ------------------------------------------------------------------ воспоминания
    private void memories(GuiGraphics g, int cx, int cw, int mx, int my) {
        List<Photos.Item> mem = items;
        int x = cx + 8, y = TB + 6 - Math.round(scroll), start = y, cardW = cw - 16;
        int cardH = Math.min(cardW * 9 / 16, h - TB - 40);
        if (mem.size() < 2) {
            rect(g, x, y, cardW, cardH, 6, Theme.CARD);
            textCentered(g, tr("os.retrotech.photos.mem_empty"), cx + cw / 2, y + cardH / 2 - 4, Theme.TEXT2, false, cardW - 16);
            max = 0;
            return;
        }
        kenBurns(g, mem, x, y, cardW, cardH, 0);
        roundCorners(g, x, y, cardW, cardH, Theme.BG);
        for (int i = 0; i < 18; i++) fill(g, x, y + cardH - 18 + i, cardW, 1, (i * 6) << 24);
        text(g, tr("os.retrotech.photos.mem_title"), x + 10, y + cardH - 30, Theme.WHITE, true, cardW - 90);
        text(g, tr("os.retrotech.photos.mem_sub"), x + 10, y + cardH - 19, 0xDDFFFFFF, false, cardW - 90);
        String play = tr("os.retrotech.photos.mem_play");
        int pw = OsDraw.width(play, true) + 22, px = x + cardW - pw - 8, py = y + cardH - 24;
        boolean over = in(px, py, pw, 15, mx, my);
        pill(g, px, py, pw, 15, over ? 0xFFFFFFFF : 0xE6FFFFFF);
        glyph(g, OsAtlas.G_PLAY_S, px + 6, py + 4, 0xFF1D1D1F);
        text(g, play, px + 16, py + 4, 0xFF1D1D1F, true, pw - 18);
        hits.add(new Hit(x, Math.max(y, TB), cardW, cardH, this::startShow));
        y += cardH + 10;
        text(g, tr("os.retrotech.photos.recent"), x, y, Theme.TEXT, true, cardW);
        y += 13;
        int c = 4, cell = (cardW - GAP * (c - 1)) / c;
        for (int i = 0; i < mem.size(); i++) {
            int tx = x + (i % c) * (cell + GAP), ty = y + (i / c) * (cell + GAP);
            if (ty + cell > TB && ty < h) thumb(g, mem.get(i), i, tx, ty, cell, mx, my);
        }
        y += ((mem.size() + c - 1) / c) * (cell + GAP) + 8;
        max = Math.max(0, y - start - (h - TB - 6));
        target = Math.max(0, Math.min(max, target));
    }

    /** Карточка-слайд-шоу: кадр медленно наезжает и плывёт, раз в 4 с мягко сменяется следующим. */
    private static void kenBurns(GuiGraphics g, List<Photos.Item> list, int x, int y, int w, int h, long since) {
        float sec = (System.nanoTime() % 3_600_000_000_000L) / 1e9F;
        if (since > 0) sec = (System.nanoTime() - since) / 1e9F;
        float per = 4F;
        int k = (int) (sec / per);
        float f = (sec - k * per) / per;
        Photos.Item cur = list.get(k % list.size()), next = list.get((k + 1) % list.size());
        Photos.Tex tc = Photos.big(cur), tn = Photos.big(next);
        fill(g, x, y, w, h, 0xFF000000);
        float dir = (k & 1) == 0 ? 1 : -1;
        PhotoDraw.cover(g, tc, x, y, w, h, 1.04F + f * 0.1F, dir * (f - 0.5F) * 0.8F, 0.1F * dir, 1);
        if (f > 0.8F) PhotoDraw.cover(g, tn, x, y, w, h, 1.04F, -dir * 0.4F, -0.1F * dir, (f - 0.8F) / 0.2F);
    }

    private void startShow() {
        os.click();
        show = new ArrayList<>(items);
        if (show.size() < 2) return;
        mode = Mode.SHOW;
        showAt = System.nanoTime();
    }

    private void slideshow(GuiGraphics g, int mx, int my) {
        rect(g, 0, 0, w, h, OsDraw.winR, 0xFF000000, ALL);
        kenBurns(g, show, 0, 0, w, h, showAt);
        float sec = (System.nanoTime() - showAt) / 1e9F;
        float a = sec < 0.6F ? sec / 0.6F : sec < 2.6F ? 1 : Math.max(0, 1 - (sec - 2.6F) / 0.8F);
        if (a > 0.02F) {
            int c = (int) (a * 255) << 24;
            for (int i = 0; i < 40; i++) fill(g, 0, h - 40 + i, w, 1, ((int) (a * i * 3.5F)) << 24);
            textBig(g, tr("os.retrotech.photos.mem_title"), 14, h - 34, c | 0xFFFFFF, 2, true, w - 28);
            text(g, tr("os.retrotech.photos.mem_sub"), 15, h - 14, c | 0xDDDDDD, false, w - 30);
        }
        roundCorners(g, 0, 0, w, h, 0xFF000000);
        hits.add(new Hit(0, 0, w, h, () -> {
            os.click();
            mode = Mode.GRID;
            pageAt = System.nanoTime();
        }));
    }

    // ------------------------------------------------------------------ просмотр
    private Photos.Item current() {
        return index >= 0 && index < items.size() ? items.get(index) : null;
    }

    private void step(int d) {
        if (items.isEmpty()) return;
        int n = Math.max(0, Math.min(items.size() - 1, index + d));
        if (n == index) return;
        index = n;
        slideDir = d;
        slideAt = System.nanoTime();
        confirmPurge = false;
        if (mode == Mode.EDIT) mode = Mode.VIEW;
    }

    private void viewer(GuiGraphics g, int cx, int cw, int mx, int my) {
        Photos.Item it = current();
        if (it == null) {
            mode = Mode.GRID;
            return;
        }
        int iw = cw - (info ? INFO_W : 0);
        int ax = cx + 6, ay = TB + 6, aw = iw - 12, ah = h - TB - 12;
        // соседние кадры — заранее, листание без ожидания
        if (index + 1 < items.size()) Photos.big(items.get(index + 1));
        if (index > 0) Photos.big(items.get(index - 1));
        Photos.Tex t = Photos.big(it);
        Photos.Tex low = Photos.thumb(it);
        Photos.Tex pic = t.id != null ? t : low;
        int[] r = PhotoDraw.fit(pic, ax, ay, aw, ah);
        if (r != null) {
            float s = slideAt == 0 ? 1 : Anim.easeOut(Math.min(1, (System.nanoTime() - slideAt) / 2.2e8F));
            r[0] += Math.round(slideDir * 24 * (1 - s));
            PhotoDraw.draw(g, pic, r, s, ax, ay, aw, ah);              // листание — внутри рамки, не поверх панели
        }
        // стрелки по краям при наведении
        boolean overL = index > 0 && in(cx, TB, 36, h - TB, mx, my), overR = index < items.size() - 1 && in(cx + iw - 36, TB, 36, h - TB, mx, my);
        arrow(g, cx + 8, TB + (h - TB) / 2 - 9, OsAtlas.G_CHEV_L, overL, index > 0, () -> step(-1));
        arrow(g, cx + iw - 26, TB + (h - TB) / 2 - 9, OsAtlas.G_CHEV_R, overR, index < items.size() - 1, () -> step(1));
        if (info) infoPanel(g, cx + iw, it, mx, my);
        viewBar(g, cx, cw, it, mx, my);
    }

    private void arrow(GuiGraphics g, int x, int y, Sprite icon, boolean over, boolean can, Runnable r) {
        if (!can) return;
        if (over) {
            disc(g, x, y, 18, 0x80000000);
            glyphCentered(g, icon, x + 9, y + 9, Theme.WHITE);
        }
        hits.add(new Hit(x - 6, y - 20, 30, 58, () -> {
            os.click();
            r.run();
        }));
    }

    private void viewBar(GuiGraphics g, int cx, int cw, Photos.Item it, int mx, int my) {
        fill(g, cx, 0, cw, TB, 0xFF1C1C1E);
        fill(g, cx, TB - 1, cw, 1, 0xFF000000);
        int x = cx + (sideW() == 0 ? 50 : 6);
        iconBtn(g, OsAtlas.G_CHEV_L, x, 4, mx, my, null, () -> {
            mode = Mode.GRID;
            info = false;
            pageAt = System.nanoTime();
        });
        int right = cx + cw - 6;
        // справа налево: удалить, обои, фильтры, сведения, избранное (у удалённых — вернуть / удалить совсем)
        if (it.deleted()) {
            String del = tr(confirmPurge ? "os.retrotech.photos.confirm" : "os.retrotech.photos.delete_forever");
            int dw = OsDraw.width(del, true) + 12;
            right -= dw;
            boolean od = in(right, 4, dw, 14, mx, my);
            pill(g, right, 4, dw, 14, od || confirmPurge ? 0xFFFF453A : 0xFF3A3A3C);
            text(g, del, right + 6, 7, Theme.WHITE, true, dw - 10);
            hits.add(new Hit(right, 4, dw, 14, () -> {
                os.click();
                if (!confirmPurge) {
                    confirmPurge = true;
                    return;
                }
                confirmPurge = false;
                Photos.purge(it);
                afterRemove();
            }));
            String rs = tr("os.retrotech.photos.restore");
            int rw = OsDraw.width(rs, true) + 12;
            right -= rw + 4;
            boolean orr = in(right, 4, rw, 14, mx, my);
            pill(g, right, 4, rw, 14, orr ? 0xFF4A4A4E : 0xFF3A3A3C);
            text(g, rs, right + 6, 7, ORANGE, true, rw - 10);
            hits.add(new Hit(right, 4, rw, 14, () -> {
                os.click();
                boolean ok = Photos.restore(it);
                say(ok ? "os.retrotech.photos.restored" : "os.retrotech.photos.failed");
                if (ok) afterRemove();
            }));
        } else {
            right -= 15;
            iconBtn(g, OsAtlas.G_TRASH, right, 4, mx, my, "os.retrotech.photos.tip_delete", () -> {
                boolean ok = Photos.delete(it);
                say(ok ? "os.retrotech.photos.deleted_toast" : "os.retrotech.photos.failed");
                if (ok) afterRemove();
            });
            right -= 17;
            iconBtn(g, OsAtlas.G_IMAGE, right, 4, mx, my, "os.retrotech.photos.tip_wall", () -> {
                os.setPhotoWallpaper(it.key());
                say("os.retrotech.photos.wall_set");
            });
            right -= 17;
            iconBtn(g, OsAtlas.G_WAND, right, 4, mx, my, "os.retrotech.photos.tip_edit", () -> {
                mode = Mode.EDIT;
                filter = 0;
                filterSel = 0;
                info = false;
            });
            right -= 17;
            boolean infoOn = info;
            if (infoOn) rect(g, right, 4, 15, 14, 3, 0xFF3A3A3C);
            iconBtn(g, OsAtlas.G_INFO, right, 4, mx, my, "os.retrotech.photos.tip_info", () -> info = !info);
            right -= 17;
            boolean fav = Photos.fav(it);
            boolean over = in(right, 4, 15, 14, mx, my);
            Ui.iconButton(g, fav ? OsAtlas.G_HEART : OsAtlas.G_HEART_O, right, 4, 15, fav ? 0xFFFF375F : 0xFFE5E5EA, over);
            if (over) {
                tipKey = "os.retrotech.photos.tip_fav";
                tipX = right + 7;
                tipY = 34;
            }
            int hx = right;
            hits.add(new Hit(hx, 4, 15, 14, () -> {
                os.click();
                Photos.toggleFav(it);
            }));
        }
        // по центру между кнопками — дата и время
        int lx = x + 20, avail = right - lx - 6;
        if (avail > 30) {
            String d = PhotoInfo.day(it.time());
            textCentered(g, d, lx + avail / 2, 2, Theme.WHITE, true, avail);
            textCentered(g, PhotoInfo.time(it.time()), lx + avail / 2, 12, 0xFF98989F, false, avail);
        }
    }

    private void afterRemove() {
        refresh();
        if (items.isEmpty()) {
            mode = Mode.GRID;
            return;
        }
        index = Math.min(index, items.size() - 1);
        slideAt = System.nanoTime();
        slideDir = 1;
    }

    private void infoPanel(GuiGraphics g, int x, Photos.Item it, int mx, int my) {
        fill(g, x, TB, INFO_W, h - TB, 0xFF1C1C1E);
        fill(g, x, TB, 1, h - TB, 0xFF000000);
        int y = TB + 8, tw = INFO_W - 16;
        text(g, tr("os.retrotech.photos.info"), x + 8, y, Theme.WHITE, true, tw);
        y += 14;
        Sprite[] icons = {OsAtlas.G_CLOCK, OsAtlas.G_NAVI, OsAtlas.G_GLOBE, OsAtlas.G_SUN_S, OsAtlas.G_IMAGE};
        for (Object[] row : PhotoInfo.rows(it, tw - 12)) {
            if (y > h - 30) break;
            glyph(g, icons[(Integer) row[0]], x + 8, y, 0xFF98989F);
            text(g, (String) row[1], x + 20, y, 0xFFE5E5EA, false, tw - 12);
            y += 12;
        }
        Photos.Meta m = Photos.meta(it);
        if (m != null && m.selfie && y < h - 30) {
            String s = tr("os.retrotech.photos.selfie");
            int sw = OsDraw.width(s, true) + 10;
            pill(g, x + 8, y, sw, 11, 0xFFF29A3F);
            text(g, s, x + 13, y + 2, Theme.WHITE, true, sw - 8);
            y += 15;
        }
        if (PhotoInfo.canRoute(it)) {
            boolean on = PhotoInfo.routeOn(it);
            String rl = tr(on ? "os.retrotech.photos.route_off" : "os.retrotech.photos.route");
            int bw = Math.min(tw, OsDraw.width(rl, true) + 22), by = Math.max(y + 4, h - 22);
            boolean over = in(x + 8, by, bw, 14, mx, my);
            pill(g, x + 8, by, bw, 14, on ? (over ? 0xFF4A4A4E : 0xFF3A3A3C) : (over ? 0xFF3D9BFF : 0xFF0A84FF));
            glyph(g, OsAtlas.G_NAVI, x + 13, by + 3, Theme.WHITE);
            text(g, rl, x + 24, by + 3, Theme.WHITE, true, bw - 28);
            hits.add(new Hit(x + 8, by, bw, 14, () -> {
                os.click();
                String msg = PhotoInfo.toggleRoute(it);
                if (msg != null) say(msg);
            }));
        }
    }

    // ------------------------------------------------------------------ фильтры
    private void editor(GuiGraphics g, int cx, int cw, int mx, int my) {
        Photos.Item it = current();
        if (it == null) {
            mode = Mode.GRID;
            return;
        }
        int strip = 44;
        int ax = cx + 8, ay = TB + 6, aw = cw - 16, ah = h - TB - strip - 14;
        Photos.Tex t = Photos.filtered(it, filterSel, false);
        Photos.Tex base = Photos.big(it);
        Photos.Tex shown = t.id != null ? t : base;
        int[] r = PhotoDraw.fit(shown, ax, ay, aw, ah);
        PhotoDraw.draw(g, shown, r, 1);
        // название фильтра и полоска превью
        int sy = h - strip - 4;
        textCentered(g, PhotoInfo.filterName(filterSel), cx + cw / 2, sy, filterSel == 0 ? 0xFF98989F : ORANGE, true, cw - 20);
        int n = Photos.FILTERS.length, cell = Math.min(30, (cw - 16 - (n - 1) * 4) / n), sx = cx + cw / 2 - (n * cell + (n - 1) * 4) / 2;
        for (int f = 0; f < n; f++) {
            int x = sx + f * (cell + 4), y = sy + 11;
            Photos.Tex ft = Photos.filtered(it, f, true);
            if (ft.id == null) fill(g, x, y, cell, cell, 0xFF2A2A2E);
            PhotoDraw.cover(g, ft, x, y, cell, cell, 1, 0, 0, PhotoDraw.appear(ft));
            if (f == filterSel) outline(g, x - 1, y - 1, cell + 2, cell + 2, 1, ORANGE);
            else if (in(x, y, cell, cell, mx, my)) fill(g, x, y, cell, cell, 0x30FFFFFF);
            int k = f;
            hits.add(new Hit(x, y, cell, cell, () -> {
                os.click();
                filterSel = k;
            }));
        }
        // верх: отмена и готово
        fill(g, cx, 0, cw, TB, 0xFF1C1C1E);
        fill(g, cx, TB - 1, cw, 1, 0xFF000000);
        int x = cx + (sideW() == 0 ? 50 : 8);
        String cancel = tr("os.retrotech.photos.cancel"), done = tr("os.retrotech.photos.done");
        int cwid = OsDraw.width(cancel, false) + 12;
        boolean oc = in(x, 4, cwid, 14, mx, my);
        pill(g, x, 4, cwid, 14, oc ? 0xFF4A4A4E : 0xFF3A3A3C);
        text(g, cancel, x + 6, 7, 0xFFE5E5EA, false, cwid - 10);
        hits.add(new Hit(x, 4, cwid, 14, () -> {
            os.click();
            mode = Mode.VIEW;
        }));
        int dwid = OsDraw.width(done, true) + 12, dx = cx + cw - 8 - dwid;
        boolean od = in(dx, 4, dwid, 14, mx, my);
        pill(g, dx, 4, dwid, 14, saving ? 0xFF6E5A30 : od ? 0xFFFFB340 : ORANGE);
        text(g, done, dx + 6, 7, 0xFF1D1D1F, true, dwid - 10);
        hits.add(new Hit(dx, 4, dwid, 14, this::saveEdit));
    }

    private void saveEdit() {
        os.click();
        Photos.Item it = current();
        if (it == null || saving) return;
        if (filterSel == 0) {
            mode = Mode.VIEW;
            return;
        }
        saving = true;
        Photos.saveFiltered(it, filterSel, made -> {
            saving = false;
            if (made == null) {
                say("os.retrotech.photos.failed");
                return;
            }
            say("os.retrotech.photos.saved_copy");
            mode = Mode.VIEW;
            refresh();
            int k = items.indexOf(made);
            if (k >= 0) index = k;
            slideAt = System.nanoTime();
            slideDir = -1;
        });
    }

    // ------------------------------------------------------------------ тосты
    private void say(String key) {
        toast = tr(key);
        toastAt = System.nanoTime();
    }

    private void toast(GuiGraphics g, int cx, int cw) {
        if (toast == null) return;
        float s = (System.nanoTime() - toastAt) / 1e9F;
        if (s > 1.8F) {
            toast = null;
            return;
        }
        float a = s < 0.15F ? s / 0.15F : s > 1.5F ? (1.8F - s) / 0.3F : 1;
        int tw = Math.min(cw - 16, OsDraw.width(toast, true) + 16), x = cx + cw / 2 - tw / 2, y = h - 26 + Math.round((1 - a) * 6);
        int al = (int) (a * 0xE6);
        pill(g, x, y, tw, 16, al << 24 | 0x2C2C2E);
        text(g, toast, x + 8, y + 4, ((int) (a * 255)) << 24 | 0xFFFFFF, true, tw - 14);
    }

    // ------------------------------------------------------------------ ввод
    @Override
    public boolean click(int mx, int my) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (in(hit.x(), hit.y(), hit.w(), hit.h(), mx, my)) {
                hit.run().run();
                return true;
            }
        }
        return mode == Mode.SHOW || my >= TB;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (mode == Mode.VIEW) {
            step(delta > 0 ? -1 : 1);
            return true;
        }
        if (mode != Mode.GRID) return false;
        target = Math.max(0, Math.min(max, target - (float) delta * 24));
        return true;
    }

    @Override
    public boolean key(int key, int mods) {
        if (mode == Mode.VIEW || mode == Mode.EDIT) {
            if (key == GLFW.GLFW_KEY_LEFT) {
                step(-1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_RIGHT) {
                step(1);
                return true;
            }
            if (mode == Mode.VIEW && key == GLFW.GLFW_KEY_SPACE && current() != null) {
                Photos.toggleFav(current());
                return true;
            }
            if (mode == Mode.EDIT && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
                saveEdit();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean back() {
        if (mode == Mode.SHOW || mode == Mode.EDIT) {
            mode = mode == Mode.SHOW ? Mode.GRID : Mode.VIEW;
            pageAt = System.nanoTime();
            return true;
        }
        if (mode == Mode.VIEW) {
            if (info) {
                info = false;
                return true;
            }
            mode = Mode.GRID;
            pageAt = System.nanoTime();
            return true;
        }
        return false;
    }

    @Override
    public void opened() {
        refresh();
    }
}
