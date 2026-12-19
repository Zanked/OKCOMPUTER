package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.camera.PhotoDraw;
import com.retrotech.client.camera.PhotoInfo;
import com.retrotech.client.camera.Photos;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;

/**
 * «Фото» телефона в стиле iOS: медиатека сеткой (свежие снизу), «Лучшее» с воспоминаниями, альбомы. Просмотр
 * вырастает из миниатюры; листание пальцем, двойной тап — увеличить, смахнуть вниз — закрыть. Сведения с маршрутом,
 * фильтры (копией) и обои телефона из снимка. Медиатека та же, что на компьютере.
 */
final class PhonePhotos implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13, BAR = 18, COLS = 4, GAP = 1;
    private static final int ORANGE = 0xFFFF9F0A;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final String color;
    private final List<Hit> hits = new ArrayList<>();
    /** Вкладка: 0 фото, 1 лучшее, 2 альбомы; album — открытый альбом во вкладке «Альбомы». */
    private int tab;
    private Photos.Album album;
    private List<Photos.Item> items = List.of();
    private float scroll, target, max;
    private boolean toBottom = true;
    private long pageAt = System.nanoTime();
    /** Где лежали миниатюры в последнем кадре сетки — для анимации «из миниатюры». */
    private final Map<String, int[]> thumbAt = new HashMap<>();

    // просмотр
    private List<Photos.Item> viewList = List.of();
    private int index = -1;
    private long openAt, closeAt = -1;
    private int[] fromRect;
    private boolean chrome = true, info, edit, confirmPurge, saving;
    private int filterSel;
    private float swipeX, dragX, dragY, zoom = 1, zoomTarget = 1, panX, panY;
    private long lastTapAt;
    private int lastTapX, lastTapY;
    // слайд-шоу
    private boolean show;
    private long showAt;
    private List<Photos.Item> showList = List.of();
    // касание
    private boolean down, moved;
    private int downX, downY, lastX, lastY;
    private float scrollStart;
    private int gesture;   // 0 нет, 1 прокрутка, 2 листание, 3 смахивание вниз, 4 сдвиг увеличенного
    // тост
    private String toast;
    private long toastAt;

    PhonePhotos(String color) {
        this.color = color;
    }

    private boolean viewing() {
        return index >= 0;
    }

    @Override
    public boolean lightStatus() {
        return !viewing() && !show && !Theme.dark;
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        if (show) {
            slideshow(g);
            toast(g);
            return;
        }
        scroll += (target - scroll) * 0.35F;
        if (Math.abs(target - scroll) < 0.05F) scroll = target;
        float vt = viewT();
        if (vt < 1 || gesture == 3 && dragY > 0) {                          // под смахиваемым фото видна сетка
            fill(g, 0, 0, W, H, Theme.BG);
            float in = Anim.easeOut(Math.min(1, (System.nanoTime() - pageAt) / 2.2e8F));
            g.pose().pushPose();
            g.pose().translate(Math.round(14 * (1 - in)), 0, 0);
            try {
                switch (tab) {
                    case 1 -> forYou(g, mx, my);
                    case 2 -> {
                        if (album == null) albums(g, mx, my);
                        else grid(g, Photos.album(album), albumTitle(album), true, mx, my);
                    }
                    default -> grid(g, Photos.album(Photos.Album.ALL), tr("os.retrotech.photos.library"), false, mx, my);
                }
            } finally {
                g.pose().popPose();
            }
            fill(g, 0, 0, W, TOP, Theme.BG);                                  // под строкой состояния — фон, не снимки
            tabBar(g, mx, my);
            if (viewing()) hits.clear();                                       // во время анимации сетка не нажимается
        }
        if (viewing()) viewer(g, vt, mx, my);
        toast(g);
    }

    /** 0 — сетка, 1 — просмотр открыт полностью (с учётом анимаций открытия/закрытия и смахивания). */
    private float viewT() {
        if (!viewing()) return 0;
        long now = System.nanoTime();
        if (closeAt >= 0) {
            float k = 1 - Math.min(1, (now - closeAt) / 2.2e8F);
            if (k <= 0) {
                index = -1;
                closeAt = -1;
                return 0;
            }
            return Anim.easeOut(k);
        }
        return Anim.easeOut(Math.min(1, (now - openAt) / 2.4e8F));
    }

    // ------------------------------------------------------------------ сетка
    private static String albumTitle(Photos.Album a) {
        return switch (a) {
            case FAV -> tr("os.retrotech.photos.fav");
            case SHOTS -> tr("os.retrotech.photos.shots");
            case DELETED -> tr("os.retrotech.photos.deleted");
            default -> tr("os.retrotech.photos.all");
        };
    }

    private void grid(GuiGraphics g, List<Photos.Item> list, String title, boolean back, int mx, int my) {
        items = list;
        thumbAt.clear();
        int cell = (W - GAP * (COLS - 1)) / COLS, ox = (W - (cell * COLS + GAP * (COLS - 1))) / 2;
        int y0 = TOP + 1, y = y0 - Math.round(scroll), start = y;
        // заголовок
        int tx = 7;
        if (back) {
            boolean ob = in(2, y, 14, 14, mx, my);
            glyph(g, OsAtlas.G_CHEV_L, 5, y + 4, ob ? Theme.mix(ORANGE, 0xFFFFFFFF, 0.3F) : ORANGE);
            hits.add(new Hit(0, Math.max(y, TOP), 18, 16, () -> {
                PhoneOs.click(1.2F);
                album = null;
                pageAt = System.nanoTime();
                toBottom = false;
                scroll = target = 0;
            }));
            tx = 17;
        }
        text(g, title, tx, y + 3, Theme.TEXT, true, W - tx - 6);
        y += 17;
        if (list.isEmpty()) {
            sprite(g, OsAtlas.APP_PHOTOS, W / 2 - 14, y + 12);
            boolean lib = !back;
            textCentered(g, tr(lib ? "os.retrotech.photos.empty" : "os.retrotech.photos.empty_album"), W / 2, y + 46, Theme.TEXT, true, W - 8);
            if (lib) {
                textCentered(g, tr("os.retrotech.photos.empty1"), W / 2, y + 58, Theme.TEXT2, false, W - 8);
                textCentered(g, tr("os.retrotech.photos.empty2"), W / 2, y + 68, Theme.TEXT2, false, W - 8);
            }
            max = 0;
            target = scroll = 0;
            return;
        }
        // свежие — внизу, как на iPhone
        int n = list.size();
        for (int k = 0; k < n; k++) {
            int i = n - 1 - k;
            Photos.Item it = list.get(i);
            int x = ox + (k % COLS) * (cell + GAP), ty = y + (k / COLS) * (cell + GAP);
            if (ty + cell <= TOP || ty >= H - BAR) continue;
            Photos.Tex t = Photos.thumb(it);
            float a = PhotoDraw.appear(t);
            if (a < 1) fill(g, x, ty, cell, cell, Theme.dark ? 0xFF2A2A2E : 0xFFE5E5EA);
            PhotoDraw.cover(g, t, x, ty, cell, cell, 1, 0, 0, a);
            if (Photos.fav(it)) {
                glyph(g, OsAtlas.G_HEART, x + 2, ty + cell - 9, 0x66000000);
                glyph(g, OsAtlas.G_HEART, x + 1, ty + cell - 10, 0xFFFFFFFF);
            }
            thumbAt.put(it.key(), new int[] {x, ty, cell, cell});
            int idx = i;
            hits.add(new Hit(x, Math.max(ty, TOP), cell, cell, () -> open(list, idx)));
        }
        y += ((n + COLS - 1) / COLS) * (cell + GAP) + 6;
        textCentered(g, PhotoInfo.count(n), W / 2, y, Theme.TEXT, true, W - 10);
        String sy = tr("os.retrotech.photos.synced");
        int sw = width(sy, false) + 10;
        glyph(g, OsAtlas.G_CHECK, W / 2 - sw / 2, y + 11, Theme.OK);
        text(g, sy, W / 2 - sw / 2 + 10, y + 10, Theme.TEXT2, false, W - 20);
        y += 24;
        boolean atBottom = target >= max - 2;
        max = Math.max(0, y - start - (H - BAR - y0));
        if (toBottom || atBottom && !down) {
            target = max;
            if (toBottom) scroll = max;
            toBottom = false;
        }
        target = Math.max(0, Math.min(max, target));
        // заголовок, прилипший к верху
        if (scroll > 3) {
            fill(g, 0, 0, W, TOP + 12, Theme.alpha(Theme.BG, 0xF0));
            textCentered(g, title, W / 2, TOP + 2, Theme.TEXT, true, W - 34);
            fill(g, 0, TOP + 12, W, 1, Theme.SEP);
            if (back) {
                glyph(g, OsAtlas.G_CHEV_L, 5, TOP + 3, ORANGE);
                hits.add(new Hit(0, TOP, 18, 12, () -> {
                    PhoneOs.click(1.2F);
                    album = null;
                    pageAt = System.nanoTime();
                    scroll = target = 0;
                }));
            }
        }
    }

    // ------------------------------------------------------------------ лучшее
    private void forYou(GuiGraphics g, int mx, int my) {
        int y = TOP + 1;
        text(g, tr("os.retrotech.photos.memories"), 7, y + 3, Theme.TEXT, true, W - 14);
        y += 17;
        List<Photos.Item> mem = Photos.memories();
        int cw = W - 12, ch = 76;
        if (mem.size() < 2) {
            rect(g, 6, y, cw, ch, 6, Theme.CARD);
            glyphCentered(g, OsAtlas.G_IMAGE, W / 2, y + ch / 2 - 8, Theme.TEXT3);
            textCentered(g, tr("os.retrotech.photos.mem_empty"), W / 2, y + ch / 2 + 2, Theme.TEXT2, false, cw - 8);
            return;
        }
        kenBurns(g, mem, 6, y, cw, ch, 0);
        roundCorners(g, 6, y, cw, ch, Theme.BG);
        for (int i = 0; i < 26; i++) fill(g, 6, y + ch - 26 + i, cw, 1, (i * 6) << 24);
        text(g, tr("os.retrotech.photos.mem_title"), 12, y + ch - 22, 0xFFFFFFFF, true, cw - 12);
        text(g, tr("os.retrotech.photos.mem_sub"), 12, y + ch - 12, 0xDDFFFFFF, false, cw - 12);
        disc(g, 6 + cw - 18, y + 4, 14, 0xCCFFFFFF);                      // «смотреть» — в углу, подписи не мешает
        glyphCentered(g, OsAtlas.G_PLAY_S, 6 + cw - 11 + 1, y + 11, 0xFF1D1D1F);
        hits.add(new Hit(6, y, cw, ch, () -> {
            PhoneOs.click(1.3F);
            showList = new ArrayList<>(mem);
            show = true;
            showAt = System.nanoTime();
        }));
        y += ch + 8;
        text(g, tr("os.retrotech.photos.recent"), 7, y, Theme.TEXT, true, W - 14);
        y += 11;
        List<Photos.Item> all = Photos.album(Photos.Album.ALL);
        int c = 4, cell = (cw - 3 * 2) / c;
        for (int i = 0; i < Math.min(c, all.size()); i++) {
            int x = 6 + i * (cell + 2);
            Photos.Tex t = Photos.thumb(all.get(i));
            if (t.id == null) fill(g, x, y, cell, cell, Theme.dark ? 0xFF2A2A2E : 0xFFE5E5EA);
            PhotoDraw.cover(g, t, x, y, cell, cell, 1, 0, 0, PhotoDraw.appear(t));
            thumbAt.put(all.get(i).key(), new int[] {x, y, cell, cell});
            int idx = i;
            hits.add(new Hit(x, y, cell, cell, () -> open(all, idx)));
        }
    }

    private static void kenBurns(GuiGraphics g, List<Photos.Item> list, int x, int y, int w, int h, long since) {
        float sec = since > 0 ? (System.nanoTime() - since) / 1e9F : (System.nanoTime() % 3_600_000_000_000L) / 1e9F;
        float per = 4F;
        int k = (int) (sec / per);
        float f = (sec - k * per) / per;
        Photos.Tex tc = Photos.big(list.get(k % list.size())), tn = Photos.big(list.get((k + 1) % list.size()));
        fill(g, x, y, w, h, 0xFF000000);
        float dir = (k & 1) == 0 ? 1 : -1;
        PhotoDraw.cover(g, tc, x, y, w, h, 1.05F + f * 0.12F, dir * (f - 0.5F) * 0.8F, 0.1F * dir, 1);
        if (f > 0.8F) PhotoDraw.cover(g, tn, x, y, w, h, 1.05F, -dir * 0.4F, -0.1F * dir, (f - 0.8F) / 0.2F);
    }

    private void slideshow(GuiGraphics g) {
        if (showList.size() < 2) {
            show = false;
            return;
        }
        kenBurns(g, showList, 0, 0, W, H, showAt);
        float sec = (System.nanoTime() - showAt) / 1e9F;
        float a = sec < 0.6F ? sec / 0.6F : sec < 2.6F ? 1 : Math.max(0, 1 - (sec - 2.6F) / 0.8F);
        if (a > 0.02F) {
            int al = (int) (a * 255) << 24;
            for (int i = 0; i < 34; i++) fill(g, 0, H - 34 + i, W, 1, ((int) (a * i * 4)) << 24);
            text(g, tr("os.retrotech.photos.mem_title"), 8, H - 26, al | 0xFFFFFF, true, W - 16);
            text(g, tr("os.retrotech.photos.mem_sub"), 8, H - 15, al | 0xDDDDDD, false, W - 16);
        }
        hits.add(new Hit(0, 0, W, H, () -> {
            PhoneOs.click(1.2F);
            show = false;
        }));
    }

    // ------------------------------------------------------------------ альбомы
    private void albums(GuiGraphics g, int mx, int my) {
        int y = TOP + 1;
        text(g, tr("os.retrotech.photos.tab_albums"), 7, y + 3, Theme.TEXT, true, W - 14);
        y += 17;
        int cw = (W - 16) / 2;
        Photos.Album[] two = {Photos.Album.ALL, Photos.Album.FAV};
        for (int k = 0; k < 2; k++) {
            int x = 6 + k * (cw + 4);
            List<Photos.Item> l = Photos.album(two[k]);
            if (l.isEmpty()) {
                rect(g, x, y, cw, cw, 5, Theme.CARD);
                glyphCentered(g, k == 0 ? OsAtlas.G_IMAGE : OsAtlas.G_HEART, x + cw / 2, y + cw / 2, Theme.TEXT3);
            } else {
                Photos.Tex t = Photos.thumb(l.get(0));
                if (t.id == null) rect(g, x, y, cw, cw, 5, Theme.CARD);
                PhotoDraw.cover(g, t, x, y, cw, cw, 1, 0, 0, PhotoDraw.appear(t));
                roundCorners(g, x, y, cw, cw, Theme.BG);
            }
            text(g, albumTitle(two[k]), x, y + cw + 3, Theme.TEXT, false, cw);
            text(g, String.valueOf(l.size()), x, y + cw + 13, Theme.TEXT2, false, cw);
            Photos.Album a = two[k];
            hits.add(new Hit(x, y, cw, cw + 22, () -> openAlbum(a)));
        }
        y += cw + 28;
        Photos.Album[] rows = {Photos.Album.SHOTS, Photos.Album.DELETED};
        Sprite[] icons = {OsAtlas.G_MONITOR, OsAtlas.G_TRASH};
        int rh = 16;
        rect(g, 6, y, W - 12, rows.length * rh, 6, Theme.CARD);
        for (int k = 0; k < rows.length; k++) {
            int ry = y + k * rh;
            if (in(6, ry, W - 12, rh, mx, my)) rect(g, 6, ry, W - 12, rh, 6, Theme.HOVER, k == 0 ? TL | TR : BL | BR);
            glyph(g, icons[k], 11, ry + (rh - icons[k].h()) / 2, ORANGE);
            String n = String.valueOf(Photos.count(rows[k]));
            int nw = width(n, false);
            text(g, albumTitle(rows[k]), 23, ry + 4, Theme.TEXT, false, W - 23 - 20 - nw);
            text(g, n, W - 20 - nw, ry + 4, Theme.TEXT2, false, 30);
            glyph(g, OsAtlas.G_CHEV_R_S, W - 15, ry + 5, Theme.TEXT3);
            if (k == 0) fill(g, 23, ry + rh - 1, W - 29, 1, Theme.SEP);
            Photos.Album a = rows[k];
            hits.add(new Hit(6, ry, W - 12, rh, () -> openAlbum(a)));
        }
    }

    private void openAlbum(Photos.Album a) {
        PhoneOs.click(1.3F);
        album = a;
        pageAt = System.nanoTime();
        toBottom = true;
    }

    // ------------------------------------------------------------------ панель вкладок
    private void tabBar(GuiGraphics g, int mx, int my) {
        int y = H - BAR;
        fill(g, 0, y, W, BAR, Theme.alpha(Theme.BG2, 0xF5));
        fill(g, 0, y, W, 1, Theme.SEP);
        Sprite[] icons = {OsAtlas.G_IMAGE, OsAtlas.G_STAR, OsAtlas.G_FOLDER};
        String[] keys = {"tab_photos", "tab_for_you", "tab_albums"};
        // подписи разной длины — равные промежутки между ними, чтобы не слипались
        int[] lw = new int[3], cx = new int[3];
        int sum = 0;
        for (int k = 0; k < 3; k++) sum += lw[k] = Math.min(k == 2 ? 44 : 40, width(tr("os.retrotech.photos." + keys[k]), false));
        float gap = (W - sum) / 4F, at = gap;
        for (int k = 0; k < 3; k++) {
            cx[k] = Math.round(at + lw[k] / 2F);
            at += lw[k] + gap;
        }
        for (int k = 0; k < 3; k++) {
            boolean sel = tab == k;
            int c = sel ? ORANGE : Theme.TEXT3;
            glyphCentered(g, icons[k], cx[k], y + 5, c);
            textCentered(g, tr("os.retrotech.photos." + keys[k]), cx[k], y + 9, c, false, k == 2 ? 44 : 40);
            int kk = k;
            hits.add(new Hit(cx[k] - 20, y, 40, BAR, () -> {
                PhoneOs.click(1.2F);
                if (tab == kk) {
                    if (kk == 2) album = null;
                    toBottom = true;
                } else {
                    tab = kk;
                    album = null;
                    toBottom = true;
                    scroll = target = 0;
                }
                pageAt = System.nanoTime();
            }));
        }
    }

    // ------------------------------------------------------------------ просмотр
    private void open(List<Photos.Item> list, int i) {
        PhoneOs.click(1.3F);
        viewList = new ArrayList<>(list);
        index = i;
        openAt = System.nanoTime();
        closeAt = -1;
        int[] r = thumbAt.get(list.get(i).key());
        fromRect = r == null ? null : r.clone();
        chrome = true;
        info = edit = confirmPurge = false;
        zoom = zoomTarget = 1;
        panX = panY = swipeX = dragX = dragY = 0;
    }

    private void close() {
        if (closeAt >= 0) return;
        PhoneOs.click(1.2F);
        Photos.Item it = current();
        int[] r = it == null ? null : thumbAt.get(it.key());
        fromRect = r == null ? null : r.clone();
        closeAt = System.nanoTime();
        info = edit = false;
        zoom = zoomTarget = 1;
    }

    private Photos.Item current() {
        return index >= 0 && index < viewList.size() ? viewList.get(index) : null;
    }

    private void refreshView() {
        Photos.Item cur = current();
        List<Photos.Item> fresh = album != null ? Photos.album(album) : tab == 0 ? Photos.album(Photos.Album.ALL) : null;
        if (fresh == null) {
            List<Photos.Item> keep = new ArrayList<>();
            for (Photos.Item i : viewList) if (i.file().exists()) keep.add(i);
            fresh = keep;
        }
        viewList = fresh;
        if (viewList.isEmpty()) {
            index = -1;
            closeAt = -1;
            return;
        }
        int k = cur == null ? -1 : viewList.indexOf(cur);
        index = k >= 0 ? k : Math.min(Math.max(0, index), viewList.size() - 1);
    }

    private void step(int d) {
        int n = index + d;
        if (n < 0 || n >= viewList.size()) return;
        index = n;
        swipeX += d * (W + 6);
        zoom = zoomTarget = 1;
        panX = panY = 0;
        confirmPurge = false;
        info = false;
    }

    private void viewer(GuiGraphics g, float vt, int mx, int my) {
        Photos.Item it = current();
        if (it == null) {
            index = -1;
            return;
        }
        swipeX += (0 - swipeX) * 0.3F;
        if (Math.abs(swipeX) < 0.3F) swipeX = 0;
        zoom += (zoomTarget - zoom) * 0.3F;
        if (Math.abs(zoom - zoomTarget) < 0.005F) zoom = zoomTarget;
        if (zoomTarget == 1) {
            panX *= 0.7F;
            panY *= 0.7F;
        }
        float dismiss = gesture == 3 ? Math.max(0, dragY) : 0;
        float bgA = vt * (1 - Math.min(1, dismiss / 110F));
        fill(g, 0, 0, W, H, ((int) (bgA * 255)) << 24);
        if (index + 1 < viewList.size()) Photos.big(viewList.get(index + 1));
        if (index > 0) Photos.big(viewList.get(index - 1));
        int area = edit ? H - 46 : H;
        int ay = edit ? TOP + 16 : 0;
        float off = swipeX + (gesture == 2 ? dragX : 0);
        for (int d = -1; d <= 1; d++) {
            int k = index + d;
            if (k < 0 || k >= viewList.size()) continue;
            float ox = off + d * (W + 6);
            if (ox <= -W - 6 || ox >= W + 6) continue;
            Photos.Item pi = viewList.get(k);
            Photos.Tex t = d == 0 && edit ? Photos.filtered(pi, filterSel, false) : Photos.big(pi);
            if (t.id == null) t = d == 0 && edit ? Photos.big(pi) : t;
            if (t.id == null) t = Photos.thumb(pi);
            int[] r = PhotoDraw.fit(t, 0, ay, W, area);
            if (r == null) continue;
            if (d == 0) {
                // увеличение двойным тапом и смахивание вниз
                float z = zoom * (1 - Math.min(0.35F, dismiss / 300F));
                float cx = r[0] + r[2] / 2F + panX, cy = r[1] + r[3] / 2F + panY + dismiss;
                r = new int[] {Math.round(cx - r[2] * z / 2), Math.round(cy - r[3] * z / 2), Math.round(r[2] * z), Math.round(r[3] * z)};
                // вырастание из миниатюры
                if (vt < 1 && fromRect != null) {
                    int[] f = fromRect;
                    r = new int[] {lerp(vt, f[0], r[0]), lerp(vt, f[1], r[1]), lerp(vt, f[2], r[2]), lerp(vt, f[3], r[3])};
                }
            }
            r[0] += Math.round(ox);
            PhotoDraw.draw(g, t, r, vt < 1 && fromRect == null ? vt : 1);
        }
        if (vt < 0.98F || closeAt >= 0) return;
        if (edit) {
            editChrome(g, it, mx, my);
            return;
        }
        if (chrome && gesture != 3) {
            topBar(g, it, mx, my);
            bottomBar(g, it, mx, my);
        }
        if (info) infoSheet(g, it, mx, my);
        // касание по фото: скрыть/показать панели (двойной — увеличить) — разбирается в release
    }

    private static int lerp(float t, int a, int b) {
        return Math.round(a + (b - a) * t);
    }

    private void topBar(GuiGraphics g, Photos.Item it, int mx, int my) {
        fill(g, 0, 0, W, TOP + 18, 0xD9000000);
        boolean ob = in(0, TOP, 18, 18, mx, my);
        glyph(g, OsAtlas.G_CHEV_L, 5, TOP + 5, ob ? 0xFFFFC266 : ORANGE);
        hits.add(new Hit(0, TOP, 20, 18, this::close));
        textCentered(g, PhotoInfo.day(it.time()), W / 2, TOP + 1, 0xFFFFFFFF, true, W - 44);
        textCentered(g, PhotoInfo.time(it.time()), W / 2, TOP + 10, 0xFF98989F, false, W - 44);
        hits.add(new Hit(20, 0, W - 20, TOP + 18, () -> {}));
    }

    private void bottomBar(GuiGraphics g, Photos.Item it, int mx, int my) {
        int y = H - BAR;
        fill(g, 0, y, W, BAR, 0xD9000000);
        if (it.deleted()) {
            String rs = tr("os.retrotech.photos.restore");
            String del = tr(confirmPurge ? "os.retrotech.photos.confirm" : "os.retrotech.photos.delete_forever");
            text(g, rs, 7, y + 5, ORANGE, false, 74);
            hits.add(new Hit(0, y, W / 2, BAR, () -> {
                PhoneOs.click(1.3F);
                boolean ok = Photos.restore(it);
                say(ok ? "os.retrotech.photos.restored" : "os.retrotech.photos.failed");
                if (ok) afterRemove();
            }));
            textRight(g, del, W - 7, y + 5, 0xFFFF453A, confirmPurge, 50);
            hits.add(new Hit(W / 2, y, W / 2, BAR, () -> {
                PhoneOs.click(1.3F);
                if (!confirmPurge) {
                    confirmPurge = true;
                    return;
                }
                confirmPurge = false;
                Photos.purge(it);
                afterRemove();
            }));
            String d = tr("os.retrotech.photos.days_left", Photos.daysLeft(it));
            textCentered(g, d, W / 2, y - 10, 0xFF98989F, false, 40);
            return;
        }
        boolean fav = Photos.fav(it);
        Sprite[] icons = {fav ? OsAtlas.G_HEART : OsAtlas.G_HEART_O, OsAtlas.G_INFO, OsAtlas.G_WAND, OsAtlas.G_IMAGE, OsAtlas.G_TRASH};
        for (int k = 0; k < 5; k++) {
            int cx = 12 + k * 25;
            boolean on = k == 0 && fav || k == 1 && info;
            int c = k == 0 && fav ? 0xFFFF375F : on ? ORANGE : 0xFFE5E5EA;
            if (in(cx - 10, y, 20, BAR, mx, my)) disc(g, cx - 8, y + 1, 16, 0x33FFFFFF);
            glyphCentered(g, icons[k], cx, y + BAR / 2, c);
            int kk = k;
            hits.add(new Hit(cx - 12, y, 24, BAR, () -> action(kk, it)));
        }
    }

    private void action(int k, Photos.Item it) {
        PhoneOs.click(1.3F);
        switch (k) {
            case 0 -> Photos.toggleFav(it);
            case 1 -> info = !info;
            case 2 -> {
                edit = true;
                filterSel = 0;
                info = false;
                zoom = zoomTarget = 1;
            }
            case 3 -> {
                PhonePrefs.setPhotoWall(color, it.key());
                say("os.retrotech.photos.wall_set");
            }
            default -> {
                boolean ok = Photos.delete(it);
                say(ok ? "os.retrotech.photos.deleted_toast" : "os.retrotech.photos.failed");
                if (ok) afterRemove();
            }
        }
    }

    private void afterRemove() {
        refreshView();
        if (index < 0) return;
        swipeX = W / 3F;
    }

    private void infoSheet(GuiGraphics g, Photos.Item it, int mx, int my) {
        List<Object[]> rows = PhotoInfo.rows(it, W - 28);
        Photos.Meta m = Photos.meta(it);
        boolean route = PhotoInfo.canRoute(it);
        int sh = 16 + rows.size() * 10 + (route ? 18 : 0) + (m != null && m.selfie ? 13 : 0);
        int y = H - BAR - sh - 2;
        rect(g, 4, y, W - 8, sh, 6, 0xF21C1C1E);
        hits.add(new Hit(4, y, W - 8, sh, () -> {}));
        text(g, tr("os.retrotech.photos.info"), 10, y + 4, 0xFFFFFFFF, true, W - 20);
        int ry = y + 15;
        Sprite[] icons = {OsAtlas.G_CLOCK, OsAtlas.G_NAVI, OsAtlas.G_GLOBE, OsAtlas.G_SUN_S, OsAtlas.G_IMAGE};
        for (Object[] r : rows) {
            glyph(g, icons[(Integer) r[0]], 10, ry, 0xFF98989F);
            text(g, (String) r[1], 20, ry, 0xFFE5E5EA, false, W - 28);
            ry += 10;
        }
        if (m != null && m.selfie) {
            String s = tr("os.retrotech.photos.selfie");
            int sw = width(s, true) + 10;
            pill(g, 10, ry, sw, 11, 0xFFF29A3F);
            text(g, s, 15, ry + 2, 0xFFFFFFFF, true, sw - 8);
            ry += 13;
        }
        if (route) {
            boolean on = PhotoInfo.routeOn(it);
            String rl = tr(on ? "os.retrotech.photos.route_off" : "os.retrotech.photos.route");
            int bw = Math.min(W - 20, width(rl, true) + 22);
            boolean over = in(10, ry + 1, bw, 14, mx, my);
            pill(g, 10, ry + 1, bw, 14, on ? (over ? 0xFF4A4A4E : 0xFF3A3A3C) : (over ? 0xFF3D9BFF : 0xFF0A84FF));
            glyph(g, OsAtlas.G_NAVI, 15, ry + 4, 0xFFFFFFFF);
            text(g, rl, 26, ry + 4, 0xFFFFFFFF, true, bw - 28);
            hits.add(new Hit(10, ry + 1, bw, 14, () -> {
                PhoneOs.click(1.3F);
                String msg = PhotoInfo.toggleRoute(it);
                if (msg != null) say(msg);
            }));
        }
    }

    private void editChrome(GuiGraphics g, Photos.Item it, int mx, int my) {
        fill(g, 0, 0, W, TOP + 15, 0xFF000000);
        String cancel = tr("os.retrotech.photos.cancel"), done = tr("os.retrotech.photos.done");
        text(g, cancel, 6, TOP + 3, 0xFFE5E5EA, false, 44);
        hits.add(new Hit(0, TOP, 52, 15, () -> {
            PhoneOs.click(1.2F);
            edit = false;
        }));
        textRight(g, done, W - 6, TOP + 3, saving ? 0xFF8A6A30 : ORANGE, true, 44);
        hits.add(new Hit(W - 52, TOP, 52, 15, () -> saveEdit(it)));
        int y = H - 32;
        fill(g, 0, y - 12, W, 44, 0xFF000000);
        textCentered(g, PhotoInfo.filterName(filterSel), W / 2, y - 11, filterSel == 0 ? 0xFF98989F : ORANGE, true, W - 10);
        int n = Photos.FILTERS.length, cell = 16, gap = 1, sx = W / 2 - (n * cell + (n - 1) * gap) / 2;
        for (int f = 0; f < n; f++) {
            int x = sx + f * (cell + gap), cy = y + 2;
            Photos.Tex ft = Photos.filtered(it, f, true);
            if (ft.id == null) fill(g, x, cy, cell, cell, 0xFF2A2A2E);
            PhotoDraw.cover(g, ft, x, cy, cell, cell, 1, 0, 0, PhotoDraw.appear(ft));
            if (f == filterSel) outline(g, x - 1, cy - 1, cell + 2, cell + 2, 1, ORANGE);
            int k = f;
            hits.add(new Hit(x, cy - 2, cell + gap, cell + 4, () -> {
                PhoneOs.click(1.4F);
                filterSel = k;
            }));
        }
    }

    private void saveEdit(Photos.Item it) {
        PhoneOs.click(1.3F);
        if (saving) return;
        if (filterSel == 0) {
            edit = false;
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
            edit = false;
            refreshView();
            int k = viewList.indexOf(made);
            if (k >= 0) index = k;
            swipeX = -W / 3F;
        });
    }

    // ------------------------------------------------------------------ тост
    private void say(String key) {
        toast = tr(key);
        toastAt = System.nanoTime();
    }

    private void toast(GuiGraphics g) {
        if (toast == null) return;
        float s = (System.nanoTime() - toastAt) / 1e9F;
        if (s > 1.7F) {
            toast = null;
            return;
        }
        float a = s < 0.15F ? s / 0.15F : s > 1.4F ? (1.7F - s) / 0.3F : 1;
        int tw = Math.min(W - 6, width(toast, true) + 12), x = W / 2 - tw / 2, y = TOP + 22 - Math.round((1 - a) * 5);
        pill(g, x, y, tw, 14, ((int) (a * 0xEE)) << 24 | 0x2C2C2E);
        text(g, toast, x + 6, y + 3, ((int) (a * 255)) << 24 | 0xFFFFFF, true, tw - 10);
    }

    // ------------------------------------------------------------------ касания
    @Override
    public void press(int x, int y) {
        down = true;
        moved = false;
        downX = lastX = x;
        downY = lastY = y;
        scrollStart = target;
        gesture = 0;
        dragX = dragY = 0;
    }

    @Override
    public void drag(int x, int y) {
        if (!down) return;
        int dx = x - downX, dy = y - downY;
        if (!moved && Math.abs(dx) + Math.abs(dy) > 3) {
            moved = true;
            if (viewing() && closeAt < 0 && !edit && !info) {
                if (zoomTarget > 1) gesture = 4;
                else gesture = Math.abs(dx) > Math.abs(dy) ? 2 : dy > 0 ? 3 : 0;
            } else if (!viewing() && !show) gesture = 1;
        }
        switch (gesture) {
            case 1 -> target = Math.max(-20, Math.min(max + 20, scrollStart - dy));
            case 2 -> dragX = (index == 0 && dx > 0 || index == viewList.size() - 1 && dx < 0) ? dx * 0.35F : dx;
            case 3 -> dragY = dy;
            case 4 -> {
                panX += x - lastX;
                panY += y - lastY;
                float lim = W * (zoom - 1) / 2 + 4;
                panX = Math.max(-lim, Math.min(lim, panX));
                panY = Math.max(-H * (zoom - 1) / 2 - 4, Math.min(H * (zoom - 1) / 2 + 4, panY));
            }
            default -> {}
        }
        lastX = x;
        lastY = y;
    }

    @Override
    public void release(int x, int y) {
        if (!down) return;
        down = false;
        int g0 = gesture;
        gesture = 0;
        if (g0 == 1) {
            target = Math.max(0, Math.min(max, target));
            return;
        }
        if (g0 == 2) {
            float dx = dragX;
            dragX = 0;
            swipeX += dx;
            if (dx < -26) step(1);
            else if (dx > 26) step(-1);
            return;
        }
        if (g0 == 3) {
            float dy = dragY;
            dragY = 0;
            if (dy > 36) close();
            return;
        }
        if (moved) return;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (in(h.x(), h.y(), h.w(), h.h(), x, y)) {
                h.run().run();
                return;
            }
        }
        // тап по самому фото в просмотре: одиночный — панели, двойной — увеличение
        if (viewing() && closeAt < 0 && !edit) {
            long now = System.nanoTime();
            if (now - lastTapAt < 300_000_000L && Math.abs(x - lastTapX) < 10 && Math.abs(y - lastTapY) < 10) {
                if (zoomTarget > 1) {
                    zoomTarget = 1;
                } else {
                    zoomTarget = 2.2F;
                    panX = (W / 2F - x) * 1.2F;
                    panY = (H / 2F - y) * 1.2F;
                }
                chrome = !chrome;                                    // вернуть как было до первого тапа
                lastTapAt = 0;
                return;
            }
            lastTapAt = now;
            lastTapX = x;
            lastTapY = y;
            if (info) info = false;
            else chrome = !chrome;
        }
    }

    @Override
    public void scroll(double delta) {
        if (viewing()) {
            if (closeAt < 0 && !edit) step(delta > 0 ? -1 : 1);
            return;
        }
        target = Math.max(0, Math.min(max, target - (float) delta * 16));
    }

    @Override
    public boolean back() {
        if (show) {
            show = false;
            return true;
        }
        if (viewing()) {
            if (edit) edit = false;
            else if (info) info = false;
            else close();
            return true;
        }
        if (album != null) {
            album = null;
            pageAt = System.nanoTime();
            return true;
        }
        return false;
    }
}
