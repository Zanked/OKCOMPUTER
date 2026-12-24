package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Installed;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.apps.StoreData.Info;
import com.retrotech.client.os.apps.StoreData.Review;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;

/**
 * PearStore — магазин приложений: витрина с меняющимися баннерами, подборки, категории, страница приложения со
 * «скриншотами», оценками и отзывами, загрузка (с кольцом прогресса и в доке) и удаление.
 */
public final class StoreApp implements OsApp {
    private static final int SIDE = 120, BLUE = 0xFF0A84FF, PAD = 14;
    private static final String[] REMOVABLE = {"food", "tools", "music", "tube", "chat", "mail", "notes", "calc", "calendar", "weather", "bank", "photos", "paint", "english", "jigsaw", "mines", "sudoku", "tiles", "sweets", "cards"};
    private static final String[] SOON = {"arcade", "camera", "maps"};
    private static final int[] SOON_COLORS = {0xFF8E44EC, 0xFF3A3A3F, 0xFF2FB36B};
    private static final Sprite[] SOON_ICONS = {OsAtlas.G_CREEPER, OsAtlas.G_IMAGE, OsAtlas.G_NAVI};

    private final OsScreen os;
    private int w = 456, h = 280;

    private int page;                                  // 0 главная, 1–3 категории, 4 мои
    private String detail;                             // открытая страница приложения
    private final TextField search = new TextField(30);
    private float scroll, scrollTarget;
    private int contentH;
    private long pageAt;
    private int hero;
    private long heroAt = System.nanoTime(), heroFrom;
    private int heroPrev = -1;
    private boolean descOpen;

    // диалоги
    private String confirmRemove;
    private String reviewFor;
    private int reviewStars, reviewHover;
    private final TextField reviewTitle = new TextField(40), reviewText = new TextField(160);
    private long dlgAt;
    private final Map<String, Long> installedAt = new HashMap<>();
    private final Map<String, Boolean> wasDownloading = new HashMap<>();

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>(), topHits = new ArrayList<>(), dots = new ArrayList<>();
    private int lastMx, lastMy;

    public StoreApp(OsScreen os) {
        this.os = os;
    }

    @Override public String title() { return tr("os.retrotech.app.store"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 456; }
    @Override public int defaultHeight() { return 280; }
    @Override public int minWidth() { return 330; }
    @Override public int minHeight() { return 210; }

    /** Открыть страницу приложения (например, из уведомления). */
    public void show(String id) {
        detail = id;
        scroll = scrollTarget = 0;
        descOpen = false;
        pageAt = System.nanoTime();
    }

    /** Открыть страницу приложения и сразу спросить об удалении (из дока или Launchpad). */
    public void askRemoveFromOutside(String id) {
        show(id);
        confirmRemove = id;
        dlgAt = System.nanoTime();
    }

    private static boolean removable(String id) {
        for (String r : REMOVABLE) if (r.equals(id)) return true;
        return false;
    }

    private static Sprite icon(String id) {
        for (int k = 0; k < OsScreen.IDS.length; k++) if (OsScreen.IDS[k].equals(id)) return OsScreen.ICONS[k];
        return OsAtlas.APP_STORE;
    }

    private String name(String id) {
        OsApp a = os.app(id);
        return a != null ? a.title() : id;
    }

    private static String sub(String id) {
        return tr("os.retrotech.store.sub." + id);
    }

    private static String rating(float r) {
        return String.format(Locale.ROOT, "%.1f", r).replace('.', StoreData.ru() ? ',' : '.');
    }

    private static String count(int n) {
        if (n < 1000) return String.valueOf(n);
        String k = String.format(Locale.ROOT, "%.1f", n / 1000f).replace('.', StoreData.ru() ? ',' : '.');
        if (k.endsWith(",0") || k.endsWith(".0")) k = k.substring(0, k.length() - 2);
        return tr("os.retrotech.store.k", k);
    }

    private static int[] dist(Info info) {
        int[] d = info.dist().clone();
        Installed.MyReview mine = Installed.review(info.id());
        if (mine != null) d[5 - mine.stars()]++;
        return d;
    }

    private static float ratingOf(int[] d) {
        int n = 0, s = 0;
        for (int i = 0; i < 5; i++) {
            n += d[i];
            s += d[i] * (5 - i);
        }
        return n == 0 ? 0 : s / (float) n;
    }

    private static int total(int[] d) {
        int n = 0;
        for (int v : d) n += v;
        return n;
    }

    private void go(int p) {
        os.click();
        page = p;
        detail = null;
        search.set("");
        search.focused = false;
        scroll = scrollTarget = 0;
        pageAt = System.nanoTime();
    }

    // ------------------------------------------------------------------ отрисовка
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        topHits.clear();
        trackInstalls();
        boolean modal = confirmRemove != null || reviewFor != null;
        int amx = modal ? -999 : mx, amy = modal ? -999 : my;
        rect(g, 0, 0, w, h, OsDraw.winR, Theme.BG, ALL);
        // содержимое
        scrollTarget = Math.max(0, Math.min(Math.max(0, contentH - h), scrollTarget));
        scroll += (scrollTarget - scroll) * 0.35F;
        if (Math.abs(scroll - scrollTarget) < 0.5F) scroll = scrollTarget;
        int x0 = SIDE + PAD, cw = w - SIDE - PAD * 2;
        int y = -Math.round(scroll);
        int end;
        if (detail != null) end = detailPage(g, StoreData.get(detail), x0, y + 26, cw, amx, amy);
        else if (!search.isEmpty()) end = searchPage(g, x0, y, cw, amx, amy);
        else end = switch (page) {
            case 0 -> discover(g, x0, y, cw, amx, amy);
            case 4 -> mine(g, x0, y, cw, amx, amy);
            default -> category(g, page - 1, x0, y, cw, amx, amy);
        };
        contentH = end + Math.round(scroll) + 10;
        topBar(g, amx, amy);
        if (contentH > h) {
            int barH = Math.max(16, h * h / contentH);
            int by = Math.round((h - barH - 4) * (scroll / Math.max(1, contentH - h))) + 2;
            pill(g, w - 4, by, 2, barH, Theme.dark ? 0x40FFFFFF : 0x30000000);
        }
        // боковая панель — поверх (содержимое под ней не видно)
        sidebar(g, amx, amy);
        Ui.fadeIn(g, SIDE, 0, w - SIDE, h, pageAt, Theme.BG);
        if (confirmRemove != null) confirmDialog(g, mx, my);
        if (reviewFor != null) reviewDialog(g, mx, my);
    }

    private void trackInstalls() {
        for (Info i : StoreData.APPS) {
            boolean dl = Installed.downloading(i.id());
            Boolean was = wasDownloading.get(i.id());
            if (was != null && was && !dl && Installed.has(i.id())) installedAt.put(i.id(), System.nanoTime());
            wasDownloading.put(i.id(), dl);
        }
    }

    private void topBar(GuiGraphics g, int mx, int my) {
        boolean scrolled = scroll > 4;
        if (detail == null && !scrolled) return;
        int a = detail != null ? 0xFF : (int) (0xFF * Math.min(1, scroll / 20f));          // непрозрачная: под ней не просвечивает большой заголовок
        fill(g, SIDE, 0, w - SIDE, 22, Theme.alpha(Theme.BG, a));
        if (scrolled) fill(g, SIDE, 22, w - SIDE, 1, Theme.SEP);
        if (detail != null) {
            String back = backLabel();
            int bw = OsDraw.width(back, false) + 14;
            boolean over = in(SIDE + 6, 4, bw, 14, mx, my);
            if (over) rect(g, SIDE + 6, 4, bw, 14, 3, Theme.HOVER);
            glyph(g, OsAtlas.G_CHEV_L, SIDE + 9, 8, BLUE);
            text(g, back, SIDE + 16, 7, BLUE, false, bw);
            topHits.add(new Hit(SIDE + 6, 4, bw, 14, () -> {
                os.click();
                detail = null;
                scroll = scrollTarget = 0;
                pageAt = System.nanoTime();
            }));
            if (scrolled) {
                Info info = StoreData.get(detail);
                int ix = SIDE + (w - SIDE) / 2;
                String n = name(info.id());
                int nw = Math.min(OsDraw.width(n, true), w - SIDE - 2 * bw - 60);
                text(g, n, ix - nw / 2, 7, Theme.TEXT, true, nw);
            }
        } else {
            // маленький заголовок появляется, только когда большой уехал под полосу — двух «Главных» сразу не видно
            float ta = Math.max(0, Math.min(1, (scroll - 36) / 14f));
            if (ta > 0.02F) textCentered(g, pageTitle(), SIDE + (w - SIDE) / 2, 7, Theme.alpha(Theme.TEXT, (int) (0xFF * ta)), true, w - SIDE - 20);
        }
    }

    private String backLabel() {
        if (!search.isEmpty()) return tr("os.retrotech.store.results");
        return pageTitle();
    }

    private String pageTitle() {
        return tr("os.retrotech.store.nav" + page);
    }

    // ---- боковая панель
    private void sidebar(GuiGraphics g, int mx, int my) {
        if (!com.retrotech.client.os.Glass.ON) rect(g, 0, 0, SIDE, h, OsDraw.winR, Theme.dark ? 0xFF252528 : 0xFFEDEDF0, TL | BL);
        fill(g, SIDE - 1, 0, 1, h, Theme.dark ? 0xFF000000 : 0x1A000000);
        int x = 6, sw = SIDE - 12;
        // поиск
        int sy = 24;
        rect(g, x, sy, sw, 13, 3, Theme.CONTROL);
        if (search.focused) outline(g, x, sy, sw, 13, 3, BLUE);
        glyph(g, OsAtlas.G_SEARCH, x + 4, sy + 3, Theme.TEXT3);
        search.render(g, x + 14, sy + 3, sw - 26, tr("os.retrotech.store.search"), BLUE);
        topHits.add(new Hit(x, sy, sw, 13, () -> {
            search.focused = true;
            search.clickAt(x + 14, lastMx);
        }));
        if (!search.isEmpty()) {
            boolean over = in(x + sw - 12, sy + 1, 11, 11, mx, my);
            glyph(g, OsAtlas.G_X, x + sw - 10, sy + 3, over ? Theme.TEXT : Theme.TEXT3);
            topHits.add(new Hit(x + sw - 12, sy + 1, 11, 11, () -> {
                search.set("");
                detail = null;
            }));
        }
        int y = sy + 20;
        Sprite[] icons = {OsAtlas.G_STAR, OsAtlas.G_CASE, OsAtlas.G_PLAY_S, OsAtlas.G_WRENCH, OsAtlas.G_DOWN};
        for (int k = 0; k < 5; k++) {
            boolean sel = k == page && search.isEmpty(), over = in(x, y, sw, 14, mx, my);
            float s = Anim.to(Anim.key(x, y, 71), sel, 1.4F);
            if (s > 0.02F) rect(g, x, y, sw, 14, 3, Theme.alpha(BLUE, (int) (255 * s)));
            else if (over) rect(g, x, y, sw, 14, 3, Theme.HOVER);
            glyph(g, icons[k], x + 4 + (9 - icons[k].w()) / 2, y + (14 - icons[k].h()) / 2, sel ? Theme.WHITE : BLUE);
            int dl = k == 4 ? Installed.downloadingIds().size() : 0;
            text(g, tr("os.retrotech.store.nav" + k), x + 17, y + 4, sel ? Theme.WHITE : Theme.TEXT, false, sw - 20 - (dl > 0 ? 13 : 0));
            if (k == 4) {
                int n = dl;
                if (n > 0) Ui.counter(g, x + sw - 8, y + 3, n, sel ? Theme.WHITE : BLUE, sel ? BLUE : Theme.WHITE);
            }
            int kk = k;
            topHits.add(new Hit(x, y, sw, 14, () -> go(kk)));
            y += 16;
        }
        // игрок
        var player = Minecraft.getInstance().player;
        if (player != null && h > 150) {
            fill(g, x, h - 30, sw, 1, Theme.SEP);
            OsDraw.playerFace(g, player.getSkin(), x + 2, h - 23, 14);
            text(g, player.getGameProfile().getName(), x + 21, h - 23, Theme.TEXT, true, sw - 23);
            int n = 0;
            for (Info i : StoreData.APPS) if (os.installed(i.id())) n++;
            text(g, tr("os.retrotech.store.apps_n", n), x + 21, h - 14, Theme.TEXT3, false, sw - 23);
        }
    }

    // ---- кнопка «Загрузить / Открыть / кольцо»
    private int actionWidth(String id) {
        if (Installed.downloading(id)) return 16;
        return Math.max(46, OsDraw.width(actionLabel(id), true) + 16);
    }

    private String actionLabel(String id) {
        return os.installed(id) ? tr("os.retrotech.store.open") : tr("os.retrotech.store.get");
    }

    private int action(GuiGraphics g, Info info, int x, int y, int bh, int mx, int my, boolean big) {
        String id = info.id();
        if (Installed.downloading(id)) {
            float f = Installed.progress(id);
            int d = bh + 2, cx = x + d / 2, cy = y + bh / 2;
            boolean over = in(x, y - 1, d, d, mx, my);
            disc(g, x, y - 1, d, Theme.CONTROL);
            ringPx(g, cx, cy, d / 2 - 1, 1, Theme.CONTROL2);
            ringPx(g, cx, cy, d / 2 - 1, f, BLUE);
            fill(g, cx - 2, cy - 2, 4, 4, over ? Theme.BAD : BLUE);
            hits.add(new Hit(x, y - 1, d, d, () -> {
                os.click();
                Installed.cancel(id);
            }));
            if (big) text(g, Math.round(f * 100) + "%", x + d + 5, cy - 3, Theme.TEXT2, false, 40);
            return d;
        }
        String label = actionLabel(id);
        boolean inst = os.installed(id);
        int bw = Math.max(big ? 60 : 46, OsDraw.width(label, true) + 16);
        boolean over = in(x, y, bw, bh, mx, my);
        Long at = installedAt.get(id);
        float pop = at == null ? 1 : Math.min(1, (System.nanoTime() - at) / 3.5e8F);
        int bg = big ? BLUE : Theme.CONTROL;
        int fg = big ? Theme.WHITE : BLUE;
        if (over) bg = Theme.mix(bg, big ? 0xFF000000 : Theme.dark ? 0xFFFFFFFF : 0xFF000000, 0.12F);
        if (pop < 1) {
            float s = Anim.easeOutBack(pop);
            int grow = Math.round((1 - s) * 3);
            pill(g, x - grow, y - grow, bw + grow * 2, bh + grow * 2, Theme.mix(bg, Theme.OK, 1 - pop));
        } else pill(g, x, y, bw, bh, bg);
        textCentered(g, label, x + bw / 2, y + (bh - 7) / 2, fg, true, bw - 6);
        hits.add(new Hit(x, y, bw, bh, () -> {
            os.click();
            if (inst) os.openId(id);
            else Installed.download(id, info.sizeMb());
        }));
        return bw;
    }

    /** Кольцо из пикселей: доля f по часовой от 12 часов. */
    private static void ringPx(GuiGraphics g, int cx, int cy, int r, float f, int color) {
        int steps = Math.max(16, r * 8);
        for (int i = 0; i < Math.round(steps * f); i++) {
            double a = -Math.PI / 2 + i * 2 * Math.PI / steps;
            fill(g, cx + (int) Math.round(Math.cos(a) * r) - 1, cy + (int) Math.round(Math.sin(a) * r) - 1, 2, 2, color);
        }
    }

    private static void appIcon(GuiGraphics g, String id, int x, int y, int scale) {
        sprite(g, icon(id), x, y, scale);
    }

    private static void stars(GuiGraphics g, float rating, int x, int y, int color) {
        for (int i = 0; i < 5; i++) {
            boolean full = rating >= i + 0.75F, half = !full && rating >= i + 0.25F;
            glyph(g, full || half ? OsAtlas.G_STAR_S : OsAtlas.G_STAR_S, x + i * 7, y, full ? color : half ? Theme.alpha(color, 0x99) : Theme.CONTROL2);
        }
    }

    // ---- строка приложения в списке
    private int appRow(GuiGraphics g, Info info, int x, int y, int rw, int mx, int my, boolean sep) {
        int rh = 34;
        if (y > h || y + rh < 0) return rh;
        boolean over = in(x, y, rw, rh, mx, my);
        if (over) rect(g, x - 4, y, rw + 8, rh, 4, Theme.HOVER);
        appIcon(g, info.id(), x, y + 3, 1);
        int aw = actionWidth(info.id());
        int tx = x + 34, tw = rw - 34 - aw - 8;
        text(g, name(info.id()), tx, y + 7, Theme.TEXT, true, tw);
        text(g, sub(info.id()), tx, y + 17, Theme.TEXT2, false, tw);
        action(g, info, x + rw - aw, y + 10, 13, mx, my, false);
        if (sep) fill(g, tx, y + rh - 1, rw - 34, 1, Theme.SEP);
        String id = info.id();
        hits.add(0, new Hit(x, y, rw - aw - 4, rh, () -> {
            os.click();
            show(id);
        }));
        return rh;
    }

    // ---- главная
    private int discover(GuiGraphics g, int x, int y, int cw, int mx, int my) {
        y += 24;
        text(g, tr("os.retrotech.store.date"), x, y, Theme.TEXT3, true, cw);
        y += 10;
        textBig(g, tr("os.retrotech.store.nav0"), x, y, Theme.TEXT, 2, true, cw);
        y += 22;
        y += banner(g, x, y, cw, 100, mx, my) + 12;
        // подборки-карточки
        int half = (cw - 8) / 2;
        if (cw >= 260) {
            editorial(g, 0, x, y, half, 78, mx, my);
            editorial(g, 1, x + half + 8, y, cw - half - 8, 78, mx, my);
            y += 78 + 14;
        }
        // новые игры
        y = sectionTitle(g, tr("os.retrotech.store.games"), x, y, cw);
        y = grid(g, new String[] {"jigsaw", "tiles", "sweets", "cards", "mines", "sudoku"}, x, y, cw, mx, my) + 8;
        // приложения, которые мы любим
        y = sectionTitle(g, tr("os.retrotech.store.love"), x, y, cw);
        String[] loved = {"english", "tube", "chat", "notes", "calendar", "calc", "music"};
        y = grid(g, loved, x, y, cw, mx, my) + 8;
        // скоро
        y = sectionTitle(g, tr("os.retrotech.store.soon"), x, y, cw);
        int cols = cw >= 300 ? 3 : 1;
        int tw = (cw - 8 * (cols - 1)) / cols;
        for (int i = 0; i < SOON.length; i++) {
            int tx = x + (i % cols) * (tw + 8), ty = y + (i / cols) * 62;
            soonCard(g, i, tx, ty, tw, mx, my);
        }
        y += ((SOON.length + cols - 1) / cols) * 62 + 6;
        // подвал
        text(g, tr("os.retrotech.store.footer"), x, y + 4, Theme.TEXT3, false, cw);
        return y + 16;
    }

    private int sectionTitle(GuiGraphics g, String t, int x, int y, int cw) {
        fill(g, x, y, cw, 1, Theme.SEP);
        text(g, t, x, y + 7, Theme.TEXT, true, cw);
        return y + 20;
    }

    private int grid(GuiGraphics g, String[] ids, int x, int y, int cw, int mx, int my) {
        int cols = cw >= 380 ? 2 : 1, gap = 14;
        int colW = (cw - gap * (cols - 1)) / cols;
        int rows = (ids.length + cols - 1) / cols;
        for (int i = 0; i < ids.length; i++) {
            int c = i % cols, r = i / cols;
            appRow(g, StoreData.get(ids[i]), x + c * (colW + gap), y + r * 34, colW, mx, my, r < rows - 1);
        }
        return y + rows * 34;
    }

    /** Баннер-герой: три сюжета, сменяются сами каждые 6 с плавным перетеканием; точки внизу. */
    private int banner(GuiGraphics g, int x, int y, int bw, int bh, int mx, int my) {
        boolean over = in(x, y, bw, bh, mx, my);
        long now = System.nanoTime();
        if (over) heroAt = Math.max(heroAt, now - 5_000_000_000L);         // под мышью не листается
        if (now - heroAt > 6_000_000_000L) switchHero((hero + 1) % 3);
        float t = Math.min(1, (now - heroFrom) / 4.5e8F);
        if (y > h || y + bh < 0) return bh;
        if (heroPrev >= 0 && t < 1) {
            heroArt(g, heroPrev, x, y, bw, bh, 1, -t);
        }
        heroArt(g, hero, x, y, bw, bh, heroPrev >= 0 && t < 1 ? Anim.easeOut(t) : 1, 1 - Anim.easeOut(t));
        roundCorners(g, x, y, bw, bh, Theme.BG);
        // точки
        for (int i = 0; i < 3; i++) {
            int dx = x + bw / 2 - 13 + i * 10, dy = y + bh - 8;
            boolean on = i == hero;
            pill(g, dx - (on ? 2 : 0), dy, on ? 8 : 4, 4, on ? 0xF0FFFFFF : 0x70FFFFFF);
            int ii = i;
            dots.add(new Hit(dx - 3, dy - 3, 10, 10, () -> switchHero(ii)));
        }
        if (over) {                                                       // стрелки рядом с точками: слева они закрывали бы текст
            int al = x + bw / 2 - 35, ar = x + bw / 2 + 18, ay = y + bh - 13;
            boolean ol = in(al, ay, 14, 13, mx, my), or = in(ar, ay, 14, 13, mx, my);
            rect(g, al, ay, 14, 11, 4, ol ? 0x66000000 : 0x33000000);
            rect(g, ar, ay, 14, 11, 4, or ? 0x66000000 : 0x33000000);
            glyph(g, OsAtlas.G_CHEV_L, al + 5, ay + 2, Theme.WHITE);
            glyph(g, OsAtlas.G_CHEV_R, ar + 5, ay + 2, Theme.WHITE);
            dots.add(new Hit(al, ay, 14, 13, () -> switchHero((hero + 2) % 3)));
            dots.add(new Hit(ar, ay, 14, 13, () -> switchHero((hero + 1) % 3)));
        }
        String id = heroApp(hero);
        hits.add(new Hit(x, y, bw, bh, () -> {
            os.click();
            show(id);
        }));
        hits.addAll(dots);
        dots.clear();
        return bh;
    }

    private void switchHero(int k) {
        if (k == hero) return;
        heroPrev = hero;
        hero = k;
        heroFrom = System.nanoTime();
        heroAt = heroFrom;
    }

    private static String heroApp(int k) {
        return switch (k) {
            case 0 -> "tube";
            case 1 -> "chat";
            default -> "notes";
        };
    }

    private static final int[][] HERO_COLORS = {{0xFF8E0E1E, 0xFFFF4B3E}, {0xFF0B4FA8, 0xFF38B6FF}, {0xFFD9740B, 0xFFFFD24A}};

    /** Сюжет баннера k; fade — непрозрачность, shift — сдвиг текста при смене (−1..1). */
    private void heroArt(GuiGraphics g, int k, int x, int y, int bw, int bh, float fade, float shift) {
        int a = (int) (255 * fade);
        if (a <= 4) return;
        int c1 = HERO_COLORS[k][0], c2 = HERO_COLORS[k][1];
        for (int i = 0; i < bw; i += 3) {
            int c = Theme.mix(c1, c2, i / (float) bw);
            fill(g, x + i, y, Math.min(3, bw - i), bh, Theme.alpha(c, a));
        }
        // световое пятно и пиксельные искры
        long tm = System.nanoTime() / 1_000_000L;
        for (int i = 0; i < 9; i++) {
            int sx = x + (int) ((i * 53 + tm / (40 + i * 7)) % bw), sy = y + 6 + (i * 37) % (bh - 12);
            fill(g, sx, sy, 1, 1, Theme.alpha(0xFFFFFFFF, a / (i % 3 == 0 ? 2 : 4)));
        }
        int tx = x + 12 + Math.round(shift * 10), artX = x + bw - 12;
        boolean wide = bw >= 260;
        int textW = wide ? bw - 130 : bw - 24;
        // картинка справа
        if (wide) {
            float bob = (float) Math.sin(tm / 600.0) * 2;
            switch (k) {
                case 0 -> {
                    int px = artX - 96, py = y + 18 + Math.round(bob);
                    rect(g, px, py, 70, 48, 6, Theme.alpha(0xFFFFFFFF, a));
                    rect(g, px + 3, py + 3, 64, 42, 4, Theme.alpha(0xFF1A1A1A, a));
                    // кнопка «плей»
                    for (int r = 0; r < 15; r++) {
                        int len = r < 8 ? r + 1 : 15 - r;
                        fill(g, px + 30, py + 17 + r, len, 1, Theme.alpha(0xFFFF3B30, a));
                    }
                    fill(g, px + 6, py + 39, 40, 2, Theme.alpha(0xFFFF3B30, a));
                    fill(g, px + 46, py + 39, 18, 2, Theme.alpha(0xFF555555, a));
                    if (fade > 0.9F) sprite(g, OsAtlas.APP_TUBE, px + 52, py + 30 - Math.round(bob * 2));
                }
                case 1 -> {
                    int px = artX - 100, py = y + 12;
                    pill(g, px, py + 6, 60, 13, Theme.alpha(0xFFFFFFFF, a));
                    pill(g, px + 30, py + 24, 62, 13, Theme.alpha(0xFF1DA1F2, a));
                    fill(g, px + 6, py + 11, 40, 2, Theme.alpha(0xFFB0B0B0, a));
                    fill(g, px + 36, py + 29, 48, 2, Theme.alpha(0xFFFFFFFF, a));
                    if (fade > 0.9F) {
                        sprite(g, OsAtlas.STICKER0, px + 4, py + 44 + Math.round(bob));
                        sprite(g, OsAtlas.STICKER2, px + 34, py + 42 - Math.round(bob));
                        sprite(g, OsAtlas.STICKER5, px + 64, py + 44 + Math.round(bob));
                    }
                }
                default -> {
                    if (fade > 0.9F) {
                        int px = artX - 104, py = y + 20;
                        String[] ids = {"notes", "calendar", "calc"};
                        for (int i = 0; i < 3; i++) {
                            int b = Math.round((float) Math.sin(tm / 500.0 + i * 1.3) * 2);
                            int ix = px + i * 34, iy = py + (i == 1 ? -4 : 6) + b;
                            shadow(g, ix, iy, 28, 28, 6, 2);
                            appIcon(g, ids[i], ix, iy, 1);
                        }
                        sprite(g, OsAtlas.G_STAR, px + 96, py - 6);
                    }
                }
            }
        }
        int ta = Theme.alpha(0xFFFFFFFF, a);
        text(g, tr("os.retrotech.store.hero" + k + ".eyebrow"), tx, y + 12, Theme.alpha(0xFFFFFFFF, a * 3 / 4), true, textW);
        String title = tr("os.retrotech.store.hero" + k + ".title");
        List<String> tl = Wrap.clamp(title, textW / 2, true, 2);
        int ty = y + 24;
        if (tl.size() <= 2 && OsDraw.width(tl.get(0), true) * 2 <= textW) {
            for (String l : tl) {
                textBig(g, l, tx, ty, ta, 2, true, textW);
                ty += 17;
            }
        } else {
            for (String l : Wrap.clamp(title, textW, true, 2)) {
                text(g, l, tx, ty, ta, true, textW);
                ty += 10;
            }
        }
        for (String l : Wrap.clamp(tr("os.retrotech.store.hero" + k + ".sub"), textW, false, 2)) {
            text(g, l, tx, ty + 2, Theme.alpha(0xFFFFFFFF, a * 4 / 5), false, textW);
            ty += 9;
        }
    }

    private void editorial(GuiGraphics g, int k, int x, int y, int cw, int ch, int mx, int my) {
        if (y > h || y + ch < 0) return;
        boolean over = in(x, y, cw, ch, mx, my);
        float hv = Anim.hover(x, y, 72, over);
        int lift = Math.round(hv);
        shadow(g, x, y - lift, cw, ch, 5, 1 + lift);
        rect(g, x, y - lift, cw, ch, 5, Theme.CARD);
        outline(g, x, y - lift, cw, ch, 5, Theme.dark ? 0x22FFFFFF : 0x14000000);
        int yy = y - lift;
        int accent = k == 0 ? 0xFF1DA1F2 : 0xFFE8A800;
        text(g, tr("os.retrotech.store.ed" + k + ".eyebrow"), x + 9, yy + 8, accent, true, cw - 18);
        List<String> lines = Wrap.clamp(tr("os.retrotech.store.ed" + k + ".title"), cw - 18, true, 2);
        int ty = yy + 19;
        for (String l : lines) {
            text(g, l, x + 9, ty, Theme.TEXT, true, cw - 18);
            ty += 10;
        }
        String[] ids = k == 0 ? new String[] {"chat"} : new String[] {"notes", "calendar", "calc"};
        int ix = x + 9;
        for (String id : ids) {
            sprite(g, icon(id), ix, yy + ch - 35, 1);
            ix += 32;
        }
        String id0 = ids[0];
        hits.add(new Hit(x, y, cw, ch, () -> {
            os.click();
            show(id0);
        }));
    }

    private void soonCard(GuiGraphics g, int i, int x, int y, int cw, int mx, int my) {
        if (y > h || y + 56 < 0) return;
        rect(g, x, y, cw, 56, 5, Theme.CARD);
        outline(g, x, y, cw, 56, 5, Theme.dark ? 0x22FFFFFF : 0x14000000);
        // иконка-плитка
        int c = SOON_COLORS[i];
        rect(g, x + 6, y + 6, 28, 28, 6, c);
        fill(g, x + 10, y + 6, 20, 1, Theme.mix(c, 0xFFFFFFFF, 0.3F));
        glyph(g, SOON_ICONS[i], x + 6 + (28 - SOON_ICONS[i].w() * 2) / 2, y + 6 + (28 - SOON_ICONS[i].h() * 2) / 2, Theme.WHITE, 2);
        int tx = x + 40, tw = cw - 46;
        text(g, tr("os.retrotech.store.soon." + SOON[i]), tx, y + 9, Theme.TEXT, true, tw);
        text(g, tr("os.retrotech.store.soon_s"), tx, y + 20, Theme.TEXT3, false, tw);
        boolean on = Installed.remind(SOON[i]);
        String lbl = tr(on ? "os.retrotech.store.reminded" : "os.retrotech.store.remind");
        int bx = x + 6, by = y + 39, bw = cw - 12;
        boolean over = in(bx, by, bw, 12, mx, my);
        pill(g, bx, by, bw, 12, on ? Theme.alpha(Theme.OK, 0x30) : over ? Theme.CONTROL2 : Theme.CONTROL);
        int lw = Math.min(bw - 16, OsDraw.width(lbl, false));
        int lx = bx + (bw - lw - 11) / 2;
        glyph(g, on ? OsAtlas.G_CHECK : OsAtlas.G_BELL, lx, by + 3, on ? Theme.OK : BLUE);
        text(g, lbl, lx + 11, by + 2, on ? Theme.OK : BLUE, false, bw - 16);
        String id = SOON[i];
        hits.add(new Hit(bx, by, bw, 12, () -> {
            os.click();
            Installed.toggleRemind(id);
        }));
    }

    // ---- категории
    private int category(GuiGraphics g, int cat, int x, int y, int cw, int mx, int my) {
        y += 24;
        int[][] cols = {{0xFF2C6BED, 0xFF6EA8FF}, {0xFFE0245E, 0xFFFF8A5C}, {0xFF2E8B57, 0xFF8BD17C}};
        int bh = 64;
        if (y + bh > 0) {
            for (int i = 0; i < cw; i += 3) fill(g, x + i, y, Math.min(3, cw - i), bh, Theme.mix(cols[cat][0], cols[cat][1], i / (float) cw));
            Sprite[] gl = {OsAtlas.G_CASE, OsAtlas.G_PLAY_S, OsAtlas.G_WRENCH};
            // крупный узор из глифа
            for (int i = 0; i < 4; i++) glyph(g, gl[cat], x + cw - 30 - i * 26, y + 8 + (i % 2) * 22, 0x30FFFFFF, 3);
            roundCorners(g, x, y, cw, bh, Theme.BG);
            textBig(g, tr("os.retrotech.store.nav" + (cat + 1)), x + 12, y + 14, Theme.WHITE, 2, true, cw - 24);
            text(g, tr("os.retrotech.store.cat" + cat), x + 12, y + 36, 0xE6FFFFFF, false, cw - 24);
        }
        y += bh + 12;
        List<String> ids = new ArrayList<>();
        for (Info i : StoreData.APPS) if (i.cat() == cat) ids.add(i.id());
        y = sectionTitle(g, tr("os.retrotech.store.top"), x, y, cw);
        for (int i = 0; i < ids.size(); i++) {
            Info info = StoreData.get(ids.get(i));
            // номер в чарте
            text(g, String.valueOf(i + 1), x, y + 13, Theme.TEXT3, true, 12);
            appRow(g, info, x + 12, y, cw - 12, mx, my, i < ids.size() - 1);
            y += 34;
        }
        return y + 6;
    }

    // ---- мои приложения
    private int mine(GuiGraphics g, int x, int y, int cw, int mx, int my) {
        y += 24;
        textBig(g, tr("os.retrotech.store.nav4"), x, y, Theme.TEXT, 2, true, cw);
        y += 24;
        // место на диске: цветные сегменты по приложениям
        int disk = 256, used = 0;
        List<Info> inst = new ArrayList<>();
        for (Info i : StoreData.APPS) {
            if (os.installed(i.id()) || Installed.downloading(i.id())) {
                inst.add(i);
                used += os.installed(i.id()) ? i.sizeMb() : Math.round(i.sizeMb() * Installed.progress(i.id()));
            }
        }
        Ui.group(g, x, y, cw, 44);
        text(g, tr("os.retrotech.store.disk"), x + 8, y + 7, Theme.TEXT, true, cw - 16);
        String us = tr("os.retrotech.store.disk_used", used, disk);
        text(g, us, x + cw - 8 - OsDraw.width(us, false), y + 7, Theme.TEXT2, false, cw / 2);
        int bx = x + 8, bw = cw - 16, by = y + 19;
        rect(g, bx, by, bw, 7, 3, Theme.CONTROL);
        int px = bx;
        for (Info i : inst) {
            int mb = os.installed(i.id()) ? i.sizeMb() : Math.round(i.sizeMb() * Installed.progress(i.id()));
            int sw = Math.max(mb > 0 ? 2 : 0, Math.round(bw * mb / (float) disk));
            if (sw > 0) fill(g, px, by, Math.min(sw, bx + bw - px), 7, i.accent());
            px += sw;
        }
        roundCorners(g, bx, by, bw, 7, Theme.CARD);
        // легенда
        int lx = bx;
        for (Info i : inst) {
            String n = name(i.id());
            int lw = OsDraw.width(n, false) + 11;
            if (lx + lw > bx + bw) break;
            disc(g, lx, by + 11, 5, i.accent());
            text(g, n, lx + 7, by + 11, Theme.TEXT2, false, lw);
            lx += lw + 6;
        }
        y += 54;
        y = sectionTitle(g, tr("os.retrotech.store.installed_list"), x, y, cw);
        for (int k = 0; k < inst.size(); k++) {
            Info info = inst.get(k);
            int rh = 34;
            String id = info.id();
            if (y < h && y + rh > 0) {
                boolean over = in(x, y, cw, rh, mx, my);
                if (over) rect(g, x - 4, y, cw + 8, rh, 4, Theme.HOVER);
                appIcon(g, id, x, y + 3, 1);
                int right = x + cw;
                // удалить
                if (removable(id) && os.installed(id)) {
                    boolean ot = in(right - 16, y + 9, 16, 16, mx, my);
                    Ui.iconButton(g, OsAtlas.G_TRASH, right - 16, y + 9, 16, ot ? Theme.BAD : Theme.TEXT3, ot);
                    hits.add(new Hit(right - 16, y + 9, 16, 16, () -> askRemove(id)));
                }
                right -= 20;                                    // место под корзину есть всегда — кнопки в одну колонку
                int aw = actionWidth(id);
                action(g, info, right - aw, y + 10, 13, mx, my, false);
                int tw = right - aw - 8 - (x + 34);
                text(g, name(id), x + 34, y + 7, Theme.TEXT, true, tw);
                String meta = (OsScreen.SYSTEM.contains(id) ? tr("os.retrotech.store.builtin") + " · " : "") + tr("os.retrotech.store.mb", info.sizeMb())
                        + " · " + tr("os.retrotech.store.ver", info.version());
                text(g, meta, x + 34, y + 17, Theme.TEXT2, false, tw);
                if (k < inst.size() - 1) fill(g, x + 34, y + rh - 1, cw - 34, 1, Theme.SEP);
                hits.add(0, new Hit(x, y, cw - 60, rh, () -> {
                    os.click();
                    show(id);
                }));
            }
            y += rh;
        }
        // ещё не установлено
        List<String> rest = new ArrayList<>();
        for (Info i : StoreData.APPS) if (!os.installed(i.id()) && !Installed.downloading(i.id())) rest.add(i.id());
        if (!rest.isEmpty()) {
            y += 8;
            y = sectionTitle(g, tr("os.retrotech.store.not_installed"), x, y, cw);
            y = grid(g, rest.toArray(new String[0]), x, y, cw, mx, my);
        }
        return y + 6;
    }

    // ---- поиск
    private int searchPage(GuiGraphics g, int x, int y, int cw, int mx, int my) {
        y += 24;
        String q = search.text().strip().toLowerCase(Locale.ROOT);
        text(g, tr("os.retrotech.store.results_for", search.text().strip()), x, y, Theme.TEXT, true, cw);
        y += 16;
        List<String> found = new ArrayList<>();
        for (Info i : StoreData.APPS) {
            String hay = (name(i.id()) + " " + sub(i.id()) + " " + i.maker() + " " + i.desc()).toLowerCase(Locale.ROOT);
            if (hay.contains(q)) found.add(i.id());
        }
        if (found.isEmpty()) {
            textCentered(g, tr("os.retrotech.store.none"), x + cw / 2, y + 40, Theme.TEXT3, false, cw);
            return y + 60;
        }
        for (int i = 0; i < found.size(); i++) {
            appRow(g, StoreData.get(found.get(i)), x, y, cw, mx, my, i < found.size() - 1);
            y += 34;
        }
        return y;
    }

    // ---- страница приложения
    private int detailPage(GuiGraphics g, Info info, int x, int y, int cw, int mx, int my) {
        String id = info.id();
        int[] d = dist(info);
        float rate = ratingOf(d);
        // шапка
        if (y + 60 > 0) {
            shadow(g, x, y, 56, 56, 12, 3);
            appIcon(g, id, x, y, 2);
            int tx = x + 68, tw = cw - 68;
            String n = name(id);
            if (OsDraw.width(n, true) * 2 <= tw) textBig(g, n, tx, y + 3, Theme.TEXT, 2, true, tw);
            else text(g, n, tx, y + 6, Theme.TEXT, true, tw);
            text(g, sub(id), tx, y + 21, Theme.TEXT2, false, tw);
            text(g, info.maker(), tx, y + 31, BLUE, false, tw);
            int ax = tx;
            int aw = action(g, info, ax, y + 42, 14, mx, my, true);
            if (removable(id) && os.installed(id)) {
                int rx = ax + aw + 6;
                boolean over = in(rx, y + 42, 14, 14, mx, my);
                rect(g, rx, y + 42, 14, 14, 7, over ? Theme.alpha(Theme.BAD, 0x30) : Theme.CONTROL);
                glyph(g, OsAtlas.G_TRASH, rx + 3, y + 45, Theme.BAD);
                hits.add(new Hit(rx, y + 42, 14, 14, () -> askRemove(id)));
            } else if (OsScreen.SYSTEM.contains(id)) {
                text(g, tr("os.retrotech.store.builtin"), ax + aw + 8, y + 46, Theme.TEXT3, false, cw);
            }
        }
        y += 66;
        // полоса фактов
        y = facts(g, info, d, rate, x, y, cw);
        // скриншоты
        int shotW = 132, shotH = 86, gap = 8;
        int n = Math.max(1, Math.min(3, (cw + gap) / (shotW + gap)));
        shotW = (cw - gap * (n - 1)) / n;
        shotH = shotW * 2 / 3;
        for (int i = 0; i < n; i++) shot(g, info, i, x + i * (shotW + gap), y, shotW, shotH);
        y += shotH + 12;
        // описание
        List<String> desc = Wrap.lines(info.desc(), cw, false);
        int show = descOpen ? desc.size() : Math.min(3, desc.size());
        boolean cut = desc.size() > 3 && !descOpen;
        int moreW = cut ? OsDraw.width(tr("os.retrotech.store.more"), false) + 8 : 0;
        for (int i = 0; i < show; i++) {
            if (y > -10 && y < h) text(g, desc.get(i), x, y, Theme.TEXT, false, cut && i == show - 1 ? cw - moreW : cw);
            y += 10;
        }
        if (desc.size() > 3 && !descOpen) {
            String more = tr("os.retrotech.store.more");
            int mw = OsDraw.width(more, false);
            text(g, more, x + cw - mw, y - 10, BLUE, false, mw);
            hits.add(new Hit(x, y - 30, cw, 30, () -> {
                os.click();
                descOpen = true;
            }));
        }
        y += 8;
        // что нового
        y = sectionTitle(g, tr("os.retrotech.store.whats_new"), x, y, cw);
        String ver = tr("os.retrotech.store.ver", info.version());
        textRight(g, ver, x + cw, y - 13, Theme.TEXT3, false, 80);
        for (String l : Wrap.lines(info.news(), cw, false)) {
            if (y > -10 && y < h) text(g, l, x, y, Theme.TEXT2, false, cw);
            y += 10;
        }
        y += 10;
        // оценки и отзывы
        y = sectionTitle(g, tr("os.retrotech.store.ratings"), x, y, cw);
        y = ratingSummary(g, info, d, rate, x, y, cw, mx, my);
        y = reviews(g, info, x, y, cw, mx, my);
        // информация
        y = sectionTitle(g, tr("os.retrotech.store.info"), x, y + 6, cw);
        String[][] rows = {
                {tr("os.retrotech.store.i.dev"), info.maker()},
                {tr("os.retrotech.store.i.size"), tr("os.retrotech.store.mb", info.sizeMb())},
                {tr("os.retrotech.store.i.cat"), tr("os.retrotech.store.nav" + (info.cat() + 1))},
                {tr("os.retrotech.store.i.age"), age(id)},
                {tr("os.retrotech.store.i.ver"), info.version()},
                {tr("os.retrotech.store.i.price"), tr("os.retrotech.store.free")}};
        for (String[] r : rows) {
            if (y > -10 && y < h) {
                text(g, r[0], x, y, Theme.TEXT2, false, cw / 2);
                textRight(g, r[1], x + cw, y, Theme.TEXT, false, cw / 2);
                fill(g, x, y + 12, cw, 1, Theme.SEP);
            }
            y += 16;
        }
        return y + 4;
    }

    private static String age(String id) {
        return switch (id) {
            case "tube" -> "12+";
            case "chat" -> "9+";
            default -> "4+";
        };
    }

    private int facts(GuiGraphics g, Info info, int[] d, float rate, int x, int y, int cw) {
        fill(g, x, y, cw, 1, Theme.SEP);
        String[] top = {tr("os.retrotech.store.f.ratings"), tr("os.retrotech.store.f.age"),
                tr("os.retrotech.store.f.cat"), tr("os.retrotech.store.f.size")};
        String[] mid = {rating(rate), age(info.id()), tr("os.retrotech.store.nav" + (info.cat() + 1)), String.valueOf(info.sizeMb())};
        String[] bot = {"", tr("os.retrotech.store.f.years"), "", tr("os.retrotech.store.f.mb")};
        int cols = cw >= 260 ? 4 : 2;
        int colW = cw / cols;
        for (int i = 0; i < cols; i++) {
            int cx = x + i * colW + colW / 2;
            if (i > 0) fill(g, x + i * colW, y + 8, 1, 30, Theme.SEP);
            textCentered(g, top[i], cx, y + 7, Theme.TEXT3, true, colW - 6);
            String m = mid[i];
            if (OsDraw.width(m, true) * 2 <= colW - 6) textBig(g, m, cx - OsDraw.width(m, true), y + 18, Theme.TEXT2, 2, true, colW);
            else textCentered(g, m, cx, y + 21, Theme.TEXT2, OsDraw.width(m, true) <= colW - 6, colW - 6);
            if (i == 0) stars(g, rate, cx - 17, y + 34, Theme.TEXT2);
            else textCentered(g, bot[i], cx, y + 34, Theme.TEXT3, false, colW - 6);
        }
        fill(g, x, y + 46, cw, 1, Theme.SEP);
        return y + 56;
    }

    private int ratingSummary(GuiGraphics g, Info info, int[] d, float rate, int x, int y, int cw, int mx, int my) {
        textBig(g, rating(rate), x, y, Theme.TEXT, 3, true, 80);
        text(g, tr("os.retrotech.store.of5"), x + 6, y + 26, Theme.TEXT2, true, 60);
        int bx = x + 76, bw = cw - 76;
        int tot = Math.max(1, total(d));
        for (int i = 0; i < 5; i++) {
            int ry = y + 1 + i * 6;
            int sw = (5 - i) * 4;
            for (int s = 0; s < 5 - i; s++) fill(g, bx + 20 - sw + s * 4, ry + 1, 3, 3, Theme.TEXT3);
            rect(g, bx + 24, ry + 1, bw - 24, 3, 1, Theme.CONTROL);
            int fw = Math.round((bw - 24) * d[i] / (float) tot);
            if (fw > 0) rect(g, bx + 24, ry + 1, Math.max(2, fw), 3, 1, Theme.TEXT2);
        }
        String c = tr("os.retrotech.store.n_ratings", count(total(d)));
        textRight(g, c, x + cw, y + 34, Theme.TEXT3, false, cw / 2);
        // написать отзыв
        boolean canReview = os.installed(info.id());
        Installed.MyReview mine = Installed.review(info.id());
        String lbl = tr(mine != null ? "os.retrotech.store.edit_review" : "os.retrotech.store.write");
        int lw = OsDraw.width(lbl, false) + 16;
        int ly = y + 32;
        boolean over = in(x, ly, lw, 13, mx, my);
        if (canReview) {
            glyph(g, OsAtlas.G_PEN, x, ly + 3, over ? Theme.mix(BLUE, 0xFF000000, 0.2F) : BLUE);
            text(g, lbl, x + 11, ly + 3, over ? Theme.mix(BLUE, 0xFF000000, 0.2F) : BLUE, false, lw);
            hits.add(new Hit(x, ly, lw, 13, () -> openReview(info.id())));
        } else text(g, tr("os.retrotech.store.install_first"), x, ly + 3, Theme.TEXT3, false, cw / 2);
        return y + 52;
    }

    private record RCard(String nick, int stars, String title, String text, String when, String reply, boolean mine) {}

    private int reviews(GuiGraphics g, Info info, int x, int y, int cw, int mx, int my) {
        List<RCard> cards = new ArrayList<>();
        Installed.MyReview mine = Installed.review(info.id());
        if (mine != null) {
            var p = Minecraft.getInstance().player;
            String nick = p != null ? p.getGameProfile().getName() : tr("os.retrotech.store.you");
            cards.add(new RCard(nick, mine.stars(), mine.title(), mine.text(), ago(mine.at()), null, true));
        }
        for (Review r : info.reviews()) {
            cards.add(new RCard(r.nick(), r.stars(), r.title(), r.text(),
                    agoDays(r.daysAgo()), r.reply(), false));
        }
        int cols = cw >= 300 ? 2 : 1, gap = 8;
        int colW = (cw - gap * (cols - 1)) / cols;
        int[] colY = new int[cols];
        for (int c = 0; c < cols; c++) colY[c] = y;
        for (RCard rc : cards) {
            int c = 0;
            for (int k = 1; k < cols; k++) if (colY[k] < colY[c]) c = k;
            int cx = x + c * (colW + gap);
            int ch = reviewCard(g, rc, cx, colY[c], colW, mx, my);
            colY[c] += ch + gap;
        }
        int maxY = y;
        for (int v : colY) maxY = Math.max(maxY, v);
        return maxY;
    }

    private int reviewHeight(RCard rc, int cw) {
        int tw = cw - 16;
        int hh = 8 + 10 + 10;
        if (!rc.title().isBlank()) hh += 0;
        hh += Wrap.clamp(rc.text(), tw, false, 6).size() * 9;
        if (rc.reply() != null) hh += 6 + 10 + Wrap.clamp(rc.reply(), tw - 6, false, 4).size() * 9;
        return hh + 6;
    }

    private int reviewCard(GuiGraphics g, RCard rc, int x, int y, int cw, int mx, int my) {
        int ch = reviewHeight(rc, cw);
        if (y > h || y + ch < 0) return ch;
        rect(g, x, y, cw, ch, 5, rc.mine() ? Theme.alpha(BLUE, Theme.dark ? 0x30 : 0x18) : Theme.dark ? 0xFF2C2C2F : 0xFFF2F2F6);
        int tx = x + 8, tw = cw - 16;
        // заголовок во всю ширину, ниже — звёзды, ник и дата
        String title = rc.title().isBlank() ? (rc.mine() ? tr("os.retrotech.store.your_review") : rc.nick()) : rc.title();
        text(g, title, tx, y + 7, Theme.TEXT, true, tw);
        stars(g, rc.stars(), tx, y + 18, 0xFFFF9F0A);
        String meta = rc.nick() + " · " + rc.when();
        int room = tw - 40;
        if (OsDraw.width(meta, false) > room) meta = rc.nick();
        int mw = Math.min(room, OsDraw.width(meta, false));
        text(g, meta, x + cw - 8 - mw, y + 18, rc.mine() ? BLUE : Theme.TEXT3, false, room);
        int ty = y + 29;
        for (String l : Wrap.clamp(rc.text(), tw, false, 6)) {
            text(g, l, tx, ty, Theme.TEXT, false, tw);
            ty += 9;
        }
        if (rc.reply() != null) {
            ty += 4;
            fill(g, tx, ty, 2, ch - (ty - y) - 7, Theme.alpha(BLUE, 0x80));
            text(g, tr("os.retrotech.store.dev_reply"), tx + 6, ty, Theme.TEXT2, true, tw - 6);
            ty += 10;
            for (String l : Wrap.clamp(rc.reply(), tw - 6, false, 4)) {
                text(g, l, tx + 6, ty, Theme.TEXT2, false, tw - 6);
                ty += 9;
            }
        }
        return ch;
    }

    private static String ago(long at) {
        long days = (System.currentTimeMillis() - at) / 86_400_000L;
        return days <= 0 ? tr("os.retrotech.store.today") : agoDays((int) days);
    }

    private static String agoDays(int d) {
        if (d == 0) return tr("os.retrotech.store.today");
        if (d == 1) return tr("os.retrotech.store.yesterday");
        if (d < 7) return tr("os.retrotech.store.days_ago", d);
        if (d < 30) return tr("os.retrotech.store.weeks_ago", d / 7);
        return tr("os.retrotech.store.month_ago");
    }

    // ---- «скриншоты» — миниатюры интерфейса, нарисованные кодом
    private void shot(GuiGraphics g, Info info, int v, int x, int y, int sw, int sh) {
        if (y > h || y + sh < 0) return;
        int acc = info.accent();
        boolean dark = info.shot() == 3 || v == 1 && info.shot() != 4;
        int bg = dark ? 0xFF1E1E21 : 0xFFF7F7F9, fg = dark ? 0xFF3A3A3F : 0xFFDADADF, card = dark ? 0xFF2C2C30 : 0xFFFFFFFF;
        // подложка-градиент как на витрине
        for (int i = 0; i < sw; i += 3) fill(g, x + i, y, Math.min(3, sw - i), sh, Theme.mix(Theme.mix(acc, 0xFFFFFFFF, 0.55F), acc, i / (float) sw * 0.6F));
        int px = x + 8, py = y + 8, pw = sw - 16, ph = sh - 12;      // окно целиком внутри плитки, не вылезает за рамку
        rect(g, px, py, pw, ph, 4, bg);
        // светофор окна
        for (int i = 0; i < 3; i++) disc(g, px + 4 + i * 5, py + 3, 3, new int[] {0xFFFF5F57, 0xFFFEBC2E, 0xFF28C840}[i]);
        int cx = px + 4, cy = py + 10, cw2 = pw - 8, chh = ph - 12;
        int seed = info.id().hashCode() * 31 + v * 7;
        switch (info.shot()) {
            case 1 -> {                                     // сетка видео
                int cols = 3, tw = (cw2 - 2 * 3) / cols, th = tw * 9 / 16;
                for (int i = 0; i < 6; i++) {
                    int tx = cx + (i % cols) * (tw + 3), ty = cy + (i / cols) * (th + 9);
                    if (ty + th + 6 > cy + chh) break;
                    int tc = Theme.mix(acc, new int[] {0xFF3B82F6, 0xFF10B981, 0xFFF59E0B, 0xFF8B5CF6, 0xFFEC4899, 0xFF14B8A6}[(i + seed & 0x7fffffff) % 6], 0.6F);
                    rect(g, tx, ty, tw, th, 2, tc);
                    fill(g, tx, ty + th + 2, tw * 2 / 3, 1, fg);
                    fill(g, tx, ty + th + 4, tw / 2, 1, fg);
                }
            }
            case 2 -> {                                     // переписка
                int by = cy;
                for (int i = 0; i < 5 && by + 8 < cy + chh; i++) {
                    boolean mineB = (i + v) % 2 == 1;
                    int bw = 20 + ((seed >>> (i * 3)) & 15) * 2;
                    bw = Math.min(bw, cw2 - 10);
                    int bx = mineB ? cx + cw2 - bw : cx;
                    pill(g, bx, by, bw, 7, mineB ? acc : fg);
                    by += 10;
                }
            }
            case 3 -> {                                     // калькулятор
                textRight(g, v == 0 ? "1 728" : v == 1 ? "27 ст." : "π", cx + cw2, cy, 0xFFFFFFFF, true, cw2);
                int kw = (cw2 - 9) / 4, kh = Math.max(3, (chh - 12 - 8) / 5);
                for (int r = 0; r < 5; r++) for (int c = 0; c < 4; c++) {
                    int col = c == 3 ? 0xFFFF9500 : r == 0 ? 0xFF5C5C62 : 0xFF3A3A3E;
                    rect(g, cx + c * (kw + 3), cy + 12 + r * (kh + 2), kw, kh, 2, col);
                }
            }
            case 4 -> {                                     // календарь
                int cw7 = cw2 / 7, chh5 = Math.max(4, (chh - 4) / 5);
                for (int r = 0; r < 5; r++) for (int c = 0; c < 7; c++) {
                    int dx = cx + c * cw7, dy = cy + r * chh5;
                    fill(g, dx, dy + chh5 - 1, cw7, 1, fg);
                    if (r == 2 && c == 3) disc(g, dx + cw7 - 6, dy + 1, 5, 0xFFFF3B30);
                    if (((seed >>> (r * 7 + c)) & 7) == 0) fill(g, dx + 1, dy + 3, cw7 - 2, 2, Events.COLORS[(r + c) % 3]);
                }
            }
            case 5 -> {                                     // плеер
                for (int i = 0; i < cw2; i += 2) fill(g, cx + i, cy, 2, chh, Theme.mix(0xFF2B1055, acc, (float) Math.sin(i / 14.0 + v) * 0.5F + 0.5F));
                int s = Math.min(chh - 14, cw2 / 3);
                rect(g, cx + 6, cy + 4, s, s, 3, 0xFFFFFFFF);
                rect(g, cx + 8, cy + 6, s - 4, s - 4, 2, Theme.mix(acc, 0xFF000000, 0.3F));
                fill(g, cx + s + 12, cy + 8, cw2 - s - 20, 2, 0xCCFFFFFF);
                fill(g, cx + s + 12, cy + 13, (cw2 - s - 20) / 2, 1, 0x99FFFFFF);
                fill(g, cx + 6, cy + chh - 5, cw2 - 12, 1, 0x55FFFFFF);
                fill(g, cx + 6, cy + chh - 5, (cw2 - 12) * (v + 1) / 4, 1, 0xFFFFFFFF);
            }
            case 6 -> {                                     // погода: небо, температура, плитки
                for (int i = 0; i < chh; i += 2) fill(g, cx - 4, cy - 2 + i, cw2 + 8, 2, Theme.mix(0xFF2F7DE1, 0xFF8CC6FF, i / (float) chh));
                pill(g, cx + 6 + v * 7, cy + 3, 22, 6, 0x40FFFFFF);
                textCentered(g, v == 1 ? "-4°" : "+18°", cx + cw2 / 2, cy + 6, 0xFFFFFFFF, true, cw2);
                int tw2 = (cw2 - 3) / 2;
                for (int i = 0; i < 4; i++) {
                    int tx = cx + (i % 2) * (tw2 + 3), ty = cy + 18 + (i / 2) * 12;
                    if (ty + 10 > cy + chh) break;
                    rect(g, tx, ty, tw2, 10, 2, 0x38102A55);
                    fill(g, tx + 2, ty + 4, tw2 / 2, 1, 0x99FFFFFF);
                }
            }
            case 8 -> {                                     // фото: сетка пастельных квадратиков
                int cols = 5, gap = 2, tw = (cw2 - gap * (cols - 1)) / cols;
                int[] pal = {0xFFFFB3C7, 0xFFB8E1FF, 0xFFFFE29A, 0xFFB9F0CF, 0xFFD9C7FF, 0xFFFFC9A8, 0xFF9ED8F0, 0xFFF7B5E0};
                for (int i = 0; i < 20; i++) {
                    int tx = cx + (i % cols) * (tw + gap), ty = cy + (i / cols) * (tw + gap);
                    if (ty + tw > cy + chh) break;
                    fill(g, tx, ty, tw, tw, pal[(i * 3 + seed + v) & 7]);
                    fill(g, tx, ty + tw * 2 / 3, tw, tw - tw * 2 / 3, Theme.mix(pal[(i * 3 + seed + v) & 7], 0xFF6CBF7A, 0.45F));
                }
            }
            case 10, 11 -> com.retrotech.client.puzzle.StoreShots.window(g, info.shot() == 10, v, px, py + 9, pw, ph - 9);
            case 15 -> com.retrotech.client.english.Showcase.window(g, v, px, py + 9, pw, ph - 9);
            case 16 -> com.retrotech.client.jigsaw.Showcase.window(g, v, px, py + 9, pw, ph - 9);
            case 12, 13, 14 -> com.retrotech.client.puzzle.StoreShots.play(g, info.shot() - 12, v, px, py + 9, pw, ph - 9);
            case 9 -> {                                     // рисовалка: холст, мазки и палитра
                int pw2 = Math.max(10, cw2 - 12);
                fill(g, cx, cy, pw2, chh, 0xFFFFFFFF);
                int[] pal = {0xFFFF004D, 0xFFFFA300, 0xFFFFEC27, 0xFF00E436, 0xFF29ADFF, 0xFF83769C};
                for (int i = 0; i < 6 && i * 3 + 4 < chh; i++) fill(g, cx + 2 + ((seed >>> i) & 7) * 3, cy + 2 + i * Math.max(3, chh / 7), Math.max(6, pw2 / 3 + i * 2), 3, pal[(i + v) % 6]);
                for (int i = 0; i < 6; i++) {
                    int sy2 = cy + 1 + i * Math.max(1, chh / 7);
                    if (sy2 + 4 < cy + chh) fill(g, cx + pw2 + 2, sy2, 7, 4, pal[i]);
                }
            }
            case 7 -> {                                     // банк: зелёная карта и операции
                int cwc = Math.min(cw2 / 2, 40);
                rect(g, cx, cy, cwc, Math.min(24, chh / 2), 3, 0xFF10B26C);
                fill(g, cx + 3, cy + Math.min(24, chh / 2) - 6, cwc / 2, 2, 0xCCFFFFFF);
                rect(g, cx + cwc + 4, cy, cw2 - cwc - 4, Math.min(24, chh / 2), 3, card);
                for (int i = 0; i < 4; i++) {
                    int ly = cy + Math.min(24, chh / 2) + 4 + i * 7;
                    if (ly + 5 > cy + chh) break;
                    disc(g, cx, ly, 5, fg);
                    fill(g, cx + 8, ly + 2, cw2 / 2, 1, fg);
                    fill(g, cx + cw2 - 10, ly + 2, 10, 1, i == v ? 0xFF10B26C : fg);
                }
            }
            default -> {                                    // список с боковой панелью
                int side = cw2 / 4;
                rect(g, cx - 4, cy - 2, side, chh + 6, 2, dark ? 0xFF26262A : 0xFFEDEDF0);
                for (int i = 0; i < 4; i++) fill(g, cx, cy + 3 + i * 6, side - 8, 2, i == v ? acc : fg);
                int lx = cx + side + 2, lw = cw2 - side - 2;
                for (int i = 0; i < 6; i++) {
                    int ly = cy + i * 8;
                    if (ly + 6 > cy + chh) break;
                    rect(g, lx, ly, lw, 6, 1, i == v ? Theme.mix(card, acc, 0.35F) : card);
                    fill(g, lx + 2, ly + 2, Math.max(4, lw / 2 - ((seed >>> i) & 7)), 2, i == v ? acc : fg);
                }
            }
        }
        roundCorners(g, x, y, sw, sh, Theme.BG);
        outline(g, x, y, sw, sh, 4, Theme.dark ? 0x22FFFFFF : 0x14000000);
    }

    // ------------------------------------------------------------------ диалоги
    private void askRemove(String id) {
        os.click();
        confirmRemove = id;
        dlgAt = System.nanoTime();
    }

    private void openReview(String id) {
        os.click();
        reviewFor = id;
        Installed.MyReview mine = Installed.review(id);
        reviewStars = mine != null ? mine.stars() : 0;
        reviewTitle.set(mine != null ? mine.title() : "");
        reviewText.set(mine != null ? mine.text() : "");
        reviewTitle.focused = mine == null;
        reviewText.focused = false;
        dlgAt = System.nanoTime();
    }

    private int[] dialogFrame(GuiGraphics g, int dw, int dh) {
        float t = Math.min(1, (System.nanoTime() - dlgAt) / 1.8e8F);
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        fill(g, 0, 0, w, h, Theme.alpha(0xFF000000, (int) (80 * t)));
        float s = 0.92F + 0.08F * Anim.easeOutBack(t);
        int x = (w - dw) / 2, y = (h - dh) / 2;
        g.pose().translate(w / 2f, h / 2f, 0);
        g.pose().scale(s, s, 1);
        g.pose().translate(-w / 2f, -h / 2f, 0);
        shadow(g, x, y, dw, dh, 6, 3);
        rect(g, x, y, dw, dh, 6, Theme.dark ? 0xFF2C2C2F : 0xFFFFFFFF);
        outline(g, x, y, dw, dh, 6, Theme.dark ? 0x30FFFFFF : 0x1A000000);
        topHits.add(new Hit(0, 0, w, h, () -> {}));
        return new int[] {x, y};
    }

    private void confirmDialog(GuiGraphics g, int mx, int my) {
        String id = confirmRemove;
        int dw = Math.min(220, w - 30), dh = 118;
        int[] p = dialogFrame(g, dw, dh);
        int x = p[0], y = p[1];
        appIcon(g, id, x + dw / 2 - 14, y + 10, 1);
        textCentered(g, tr("os.retrotech.store.remove_q", name(id)), x + dw / 2, y + 46, Theme.TEXT, true, dw - 20);
        int ty = y + 58;
        for (String l : Wrap.clamp(tr("os.retrotech.store.remove_hint"), dw - 24, false, 2)) {
            textCentered(g, l, x + dw / 2, ty, Theme.TEXT2, false, dw - 20);
            ty += 9;
        }
        int bw = (dw - 30) / 2, by = y + dh - 22;
        boolean oc = in(x + 10, by, bw, 14, mx, my), od = in(x + 20 + bw, by, bw, 14, mx, my);
        pill(g, x + 10, by, bw, 14, oc ? Theme.CONTROL2 : Theme.CONTROL);
        textCentered(g, tr("os.retrotech.cal.cancel"), x + 10 + bw / 2, by + 4, Theme.TEXT, false, bw - 4);
        pill(g, x + 20 + bw, by, bw, 14, od ? Theme.mix(Theme.BAD, 0xFF000000, 0.15F) : Theme.BAD);
        textCentered(g, tr("os.retrotech.store.remove"), x + 20 + bw + bw / 2, by + 4, Theme.WHITE, true, bw - 4);
        topHits.add(new Hit(x + 10, by, bw, 14, () -> {
            os.click();
            confirmRemove = null;
        }));
        topHits.add(new Hit(x + 20 + bw, by, bw, 14, () -> {
            os.click();
            Installed.cancel(id);
            Installed.remove(id);
            com.retrotech.client.os.Desk.toTrash(id);
            confirmRemove = null;
        }));
        g.pose().popPose();
    }

    private void reviewDialog(GuiGraphics g, int mx, int my) {
        String id = reviewFor;
        int dw = Math.min(250, w - 30), dh = 142;
        int[] p = dialogFrame(g, dw, dh);
        int x = p[0], y = p[1];
        text(g, tr("os.retrotech.store.write"), x + 12, y + 10, Theme.TEXT, true, dw - 24);
        text(g, name(id), x + 12, y + 20, Theme.TEXT3, false, dw - 24);
        // звёзды-кнопки
        reviewHover = 0;
        for (int i = 1; i <= 5; i++) if (in(x + 12 + (i - 1) * 16, y + 33, 15, 15, mx, my)) reviewHover = i;
        int shown = reviewHover > 0 ? reviewHover : reviewStars;
        for (int i = 1; i <= 5; i++) {
            int sx = x + 12 + (i - 1) * 16;
            Sprite st = i <= shown ? OsAtlas.G_STAR : OsAtlas.G_STAR_O;
            glyph(g, st, sx + (15 - st.w() * 2) / 2, y + 33 + (15 - st.h() * 2) / 2, i <= shown ? 0xFFFF9F0A : Theme.TEXT3, 2);
            int ii = i;
            topHits.add(new Hit(sx, y + 33, 15, 15, () -> {
                os.click();
                reviewStars = ii;
            }));
        }
        if (shown > 0) text(g, tr("os.retrotech.store.stars" + shown), x + 96, y + 37, Theme.TEXT2, false, dw - 108);
        // поля
        int fx = x + 12, fw = dw - 24;
        int fy = y + 54;
        field(g, reviewTitle, tr("os.retrotech.store.r_title"), fx, fy, fw, mx, my);
        fy += 19;
        field(g, reviewText, tr("os.retrotech.store.r_text"), fx, fy, fw, mx, my);
        fy += 17;
        // предпросмотр длинного текста — переносом
        int ty = fy;
        if (OsDraw.width(reviewText.text(), false) > fw - 10) {
            for (String l : Wrap.clamp(reviewText.text(), fw, false, 2)) {
                text(g, l, fx, ty, Theme.TEXT3, false, fw);
                ty += 9;
            }
        }
        String cnt = reviewText.text().length() + "/160";
        textRight(g, cnt, x + dw - 12, y + 10, Theme.TEXT3, false, 50);
        // кнопки
        int by = y + dh - 22;
        String sendL = tr("os.retrotech.store.send"), cancelL = tr("os.retrotech.cal.cancel");
        int sw = Ui.buttonWidth(sendL, null), cw = Ui.buttonWidth(cancelL, null);
        boolean ok = reviewStars > 0;
        int sx = x + dw - 12 - sw, cxb = sx - 6 - cw;
        Ui.button(g, sx, by, sendL, null, true, ok ? BLUE : Theme.alpha(BLUE, 0x60), ok && in(sx, by, sw, Ui.BTN_H, mx, my));
        Ui.button(g, cxb, by, cancelL, null, false, 0, in(cxb, by, cw, Ui.BTN_H, mx, my));
        topHits.add(new Hit(sx, by, sw, Ui.BTN_H, this::sendReview));
        topHits.add(new Hit(cxb, by, cw, Ui.BTN_H, () -> {
            os.click();
            reviewFor = null;
        }));
        if (Installed.review(id) != null) {
            String del = tr("os.retrotech.store.r_delete");
            int dw2 = OsDraw.width(del, false);
            if (x + 12 + dw2 < cxb - 6) {
                boolean od = in(x + 12, by, dw2, Ui.BTN_H, mx, my);
                text(g, del, x + 12, by + 3, od ? Theme.mix(Theme.BAD, 0xFFFFFFFF, 0.2F) : Theme.BAD, false, dw2 + 2);
                topHits.add(new Hit(x + 12, by, dw2, Ui.BTN_H, () -> {
                    os.click();
                    Installed.review(id, null);
                    reviewFor = null;
                }));
            }
        }
        g.pose().popPose();
    }

    private void field(GuiGraphics g, TextField f, String placeholder, int x, int y, int fw, int mx, int my) {
        rect(g, x, y, fw, 15, 3, Theme.CONTROL);
        if (f.focused) outline(g, x, y, fw, 15, 3, BLUE);
        f.render(g, x + 5, y + 4, fw - 10, placeholder, BLUE);
        topHits.add(new Hit(x, y, fw, 15, () -> {
            reviewTitle.focused = f == reviewTitle;
            reviewText.focused = f == reviewText;
            f.clickAt(x + 5, lastMx);
        }));
    }

    private void sendReview() {
        if (reviewStars == 0 || reviewFor == null) return;
        os.click();
        Installed.review(reviewFor, new Installed.MyReview(reviewStars, reviewTitle.text().strip(), reviewText.text().strip(), System.currentTimeMillis()));
        reviewFor = null;
    }

    // ------------------------------------------------------------------ ввод
    @Override
    public boolean click(int mx, int my) {
        lastMx = mx;
        lastMy = my;
        boolean modal = confirmRemove != null || reviewFor != null;
        if (!modal) search.focused = false;
        for (int i = topHits.size() - 1; i >= 0; i--) {
            Hit hh = topHits.get(i);
            if (in(hh.x(), hh.y(), hh.w(), hh.h(), mx, my)) {
                hh.action().run();
                return true;
            }
        }
        if (modal) return true;
        if (my < 22 && (detail != null || scroll > 4)) return true;          // под верхней панелью
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hh = hits.get(i);
            if (in(hh.x(), hh.y(), hh.w(), hh.h(), mx, my)) {
                hh.action().run();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (confirmRemove != null || reviewFor != null || mx < SIDE) return true;
        scrollTarget -= (float) delta * 28;
        return true;
    }

    @Override
    public boolean back() {
        if (confirmRemove != null) {
            confirmRemove = null;
            return true;
        }
        if (reviewFor != null) {
            reviewFor = null;
            return true;
        }
        if (search.focused) {
            search.focused = false;
            return true;
        }
        if (detail != null) {
            detail = null;
            scroll = scrollTarget = 0;
            pageAt = System.nanoTime();
            return true;
        }
        if (!search.isEmpty()) {
            search.set("");
            return true;
        }
        return false;
    }

    @Override
    public boolean key(int key, int mods) {
        if (reviewFor != null) {
            if (key == InputConstants.KEY_TAB) {
                boolean t = reviewTitle.focused;
                reviewTitle.focused = !t;
                reviewText.focused = t;
                return true;
            }
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                if (reviewTitle.focused) {
                    reviewTitle.focused = false;
                    reviewText.focused = true;
                } else sendReview();
                return true;
            }
            if (reviewTitle.key(key, mods) || reviewText.key(key, mods)) return true;
            return key != InputConstants.KEY_ESCAPE;
        }
        if (confirmRemove != null) {
            if (key == InputConstants.KEY_RETURN) {
                Installed.cancel(confirmRemove);
                Installed.remove(confirmRemove);
                com.retrotech.client.os.Desk.toTrash(confirmRemove);
                confirmRemove = null;
            }
            return key != InputConstants.KEY_ESCAPE;
        }
        if (search.focused) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                search.focused = false;
                return true;
            }
            detail = null;
            scroll = scrollTarget = 0;
            return search.key(key, mods);
        }
        boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
        if (ctrl && key == InputConstants.KEY_F) {
            search.focused = true;
            return true;
        }
        if (key == 266 || key == InputConstants.KEY_UP) {
            scrollTarget -= key == 266 ? h - 40 : 30;
            return true;
        }
        if (key == 267 || key == InputConstants.KEY_DOWN) {
            scrollTarget += key == 267 ? h - 40 : 30;
            return true;
        }
        return false;
    }

    @Override
    public boolean typed(char c) {
        if (reviewFor != null) return reviewTitle.typed(c) || reviewText.typed(c) || true;
        if (search.focused) {
            detail = null;
            scroll = scrollTarget = 0;
            return search.typed(c);
        }
        return false;
    }
}
