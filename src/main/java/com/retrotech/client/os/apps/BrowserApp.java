package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.tube.Thumbs;
import com.retrotech.client.web.WebImages;
import com.retrotech.client.web.WebStore;
import com.retrotech.tube.Tube;
import com.retrotech.web.Web;
import com.retrotech.web.WebPage;
import com.retrotech.web.WebPage.Run;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;

/**
 * «Компас» — лёгкий браузер ParanoidOS. Страницы скачиваются без скриптов и рисуются шрифтом ОС: заголовки, абзацы,
 * списки, картинки, таблицы, код. Вкладки, история назад/вперёд, закладки, поиск по странице, оглавление,
 * поиск в интернете с подсказками; ссылки на YouTube открываются в PearTube, страницей можно поделиться в «Чирике».
 */
public final class BrowserApp implements OsApp {
    static final int BLUE = 0xFF1F7AE0, GREEN = 0xFF1E8E3E;
    private static final int TABS_H = 16, BAR_H = 19, MARKS_H = 12, STATUS_H = 11, MAX_TABS = 8;
    private static final int KEY_PAGE_UP = 266, KEY_PAGE_DOWN = 267, KEY_F5 = 294;

    private final OsScreen os;
    private int w = 420, h = 260;

    private record Entry(String url, float scroll) {}

    private final class Tab {
        String url;
        WebPage page;
        CompletableFuture<WebPage> loading;
        String loadingUrl, error;
        long loadStart;
        float scroll, target, restore = -1;
        String anchor;
        final Deque<Entry> back = new ArrayDeque<>(), fwd = new ArrayDeque<>();
        PageLayout layout;
        int layoutW = -1, layoutImg = -1;
        long layoutAt;
        float tocScroll;
    }

    private final List<Tab> tabs = new ArrayList<>();
    private int active;
    private final Map<String, WebPage> cache = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, WebPage> e) {
            return size() > 12;
        }
    };

    private final TextField address = new TextField(2000);
    private final TextField startField = new TextField(200);
    private final TextField findField = new TextField(100);
    private boolean findOpen, menuOpen;
    private final List<int[]> matches = new ArrayList<>();       // элемент, кусок, начало, длина
    private int matchIdx;
    private String matchesFor = "";
    private PageLayout matchesLayout;

    // подсказки
    private List<String[]> sugg = List.of();                   // {текст, адрес или null}
    private int suggSel = -1;
    private CompletableFuture<List<String>> suggLoad;
    private long typedAt;
    private String suggFor = "";

    private String hoverHref;
    private boolean dragBar;
    private int lastMx, lastMy;
    private long lastFrame = System.nanoTime();

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>(), topHits = new ArrayList<>();

    public BrowserApp(OsScreen os) {
        this.os = os;
        tabs.add(new Tab());
        startField.focused = true;
    }

    @Override public String title() { return tr("os.retrotech.app.web"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }

    @Override
    public void setSize(int w, int h) {
        this.w = w;
        this.h = h;
    }

    @Override public int defaultWidth() { return 420; }
    @Override public int defaultHeight() { return 262; }
    @Override public int minWidth() { return 250; }
    @Override public int minHeight() { return 170; }

    @Override
    public void closed() {
        WebStore.flush(true);
        menuOpen = false;
    }

    private Tab tab() {
        if (tabs.isEmpty()) tabs.add(new Tab());
        active = Math.max(0, Math.min(active, tabs.size() - 1));
        return tabs.get(active);
    }

    /** Открыть адрес (из «Чирика» и т. п.) в новой вкладке. */
    public void openUrl(String url) {
        Tab t = tab();
        if (t.url != null || t.loading != null) newTab();
        navigate(tab(), url, true);
    }

    // ------------------------------------------------------------------ навигация
    private void navigate(Tab t, String url, boolean push) {
        if (url == null || url.isBlank()) return;
        String yt = WebPage.youtubeId(url);
        if (yt != null) {                                     // видео — в PearTube
            os.click();
            os.tube().openShared(new Tube.Vid(yt, "https://www.youtube.com/watch?v=" + yt, "YouTube", "", null, 0, -1, null,
                    "https://i.ytimg.com/vi/" + yt + "/mqdefault.jpg", false, null, false), 0);
            return;
        }
        // якорь на этой же странице — просто прокрутка
        if (t.page != null && url.contains("#")) {
            String base = url.substring(0, url.indexOf('#')), frag = url.substring(url.indexOf('#') + 1);
            String cur = t.url != null && t.url.contains("#") ? t.url.substring(0, t.url.indexOf('#')) : t.url;
            if (base.equals(cur) || base.isEmpty()) {
                Integer y = t.layout != null ? t.layout.anchors.get(java.net.URLDecoder.decode(frag, java.nio.charset.StandardCharsets.UTF_8)) : null;
                if (y != null) t.target = Math.max(0, y - 4);
                return;
            }
        }
        if (push && t.url != null) {
            t.back.push(new Entry(t.url, t.target));
            while (t.back.size() > 50) t.back.removeLast();
            t.fwd.clear();
        }
        startLoad(t, url, -1);
    }

    private void startLoad(Tab t, String url, float restore) {
        t.error = null;
        t.loadingUrl = url;
        t.loadStart = System.nanoTime();
        t.restore = restore;
        t.anchor = url.contains("#") ? url.substring(url.indexOf('#') + 1) : null;
        findOpen = false;
        menuOpen = false;
        address.focused = false;
        startField.focused = false;
        sugg = List.of();
        String key = url.contains("#") ? url.substring(0, url.indexOf('#')) : url;
        WebPage cached = cache.get(key);
        if (cached != null && restore >= 0) {                 // назад/вперёд — мгновенно из памяти
            t.loading = null;
            show(t, cached);
            return;
        }
        t.loading = Web.load(key);
    }

    private void show(Tab t, WebPage p) {
        t.page = p;
        t.url = p.url;
        t.loadingUrl = null;
        t.layout = null;
        t.layoutW = -1;
        t.scroll = t.target = Math.max(0, t.restore);
        t.tocScroll = 0;
        cache.put(p.url, p);
        WebStore.visited(p.results ? Web.searchUrl(p.title) : p.url, p.results ? tr("os.retrotech.web.search_title", p.title) : p.title);
    }

    private void poll(Tab t) {
        if (t.loading == null || !t.loading.isDone()) return;
        CompletableFuture<WebPage> f = t.loading;
        t.loading = null;
        try {
            show(t, f.join());
        } catch (Exception e) {
            Throwable c = e.getCause() != null ? e.getCause() : e;
            t.error = c instanceof Web.WebError we ? we.reason : "net";
            t.url = t.loadingUrl;
            t.page = null;
            t.layout = null;
        }
    }

    private void goBack(Tab t) {
        if (t.back.isEmpty()) return;
        os.click();
        Entry e = t.back.pop();
        if (t.url != null) t.fwd.push(new Entry(t.url, t.target));
        startLoad(t, e.url(), e.scroll());
    }

    private void goForward(Tab t) {
        if (t.fwd.isEmpty()) return;
        os.click();
        Entry e = t.fwd.pop();
        if (t.url != null) t.back.push(new Entry(t.url, t.target));
        startLoad(t, e.url(), e.scroll());
    }

    private void reload(Tab t) {
        if (t.loading != null) {                            // стоп
            t.loading.cancel(true);
            t.loading = null;
            t.loadingUrl = null;
            return;
        }
        String u = t.url;
        if (u == null) return;
        cache.remove(u.contains("#") ? u.substring(0, u.indexOf('#')) : u);
        startLoad(t, u, t.target);
    }

    private void newTab() {
        if (tabs.size() >= MAX_TABS) return;
        tabs.add(new Tab());
        active = tabs.size() - 1;
        startField.set("");
        startField.focused = true;
        address.focused = false;
        findOpen = false;
    }

    private void closeTab(int i) {
        if (i < 0 || i >= tabs.size()) return;
        Tab t = tabs.remove(i);
        if (t.loading != null) t.loading.cancel(true);
        if (tabs.isEmpty()) {
            tabs.add(new Tab());
            startField.focused = true;
        }
        if (active >= tabs.size()) active = tabs.size() - 1;
        else if (i < active) active--;
        findOpen = false;
    }

    // ------------------------------------------------------------------ отрисовка
    private int contentTop() {
        return TABS_H + BAR_H + (marksBar() ? MARKS_H : 0);
    }

    private boolean marksBar() {
        return w >= 300 && h >= 200;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        topHits.clear();
        lastMx = mx;
        lastMy = my;
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - lastFrame) / 1e9F);
        lastFrame = now;
        Tab t = tab();
        for (Tab x : tabs) poll(x);
        hoverHref = null;
        t.scroll += (t.target - t.scroll) * (1 - (float) Math.exp(-dt * 16));
        if (Math.abs(t.target - t.scroll) < 0.3F) t.scroll = t.target;
        pollSuggestions();
        WebStore.flush(false);

        fill(g, 0, 0, w, h, Theme.BG);
        int top = contentTop(), bottom = h - STATUS_H;
        if (t.page != null && t.error == null) page(g, t, top, bottom, mx, my);
        else if (t.error != null) errorPage(g, t, top, bottom, mx, my);
        else if (t.loading == null) startPage(g, top, bottom, mx, my);
        if (t.loading != null && t.page == null) TubeApp.spinner(g, w / 2, (top + bottom) / 2, Theme.alpha(Theme.TEXT2, 0xE6));
        chrome(g, t, mx, my);
        status(g, t, mx, my);
        if (findOpen) findBar(g, t, mx, my);
        if (address.focused && !sugg.isEmpty()) suggestions(g, 50, TABS_H + 16, w - 108, mx, my);
        if (menuOpen) menu(g, mx, my);
    }

    // ---- вкладки и панель
    private void chrome(GuiGraphics g, Tab t, int mx, int my) {
        // вкладки
        fill(g, 0, 0, w, TABS_H, Theme.dark ? 0xFF1C1C1F : 0xFFE4E4EA);
        int x = 52, n = tabs.size();
        int tw = Math.max(36, Math.min(112, (w - x - 20) / Math.max(1, n)));
        for (int i = 0; i < n; i++) {
            Tab tb = tabs.get(i);
            int tx = x + i * tw;
            boolean act = i == active;
            boolean over = in(tx, 2, tw - 1, TABS_H - 2, mx, my);
            if (act) rect(g, tx, 2, tw - 1, TABS_H, 4, Theme.BG2);
            else if (over) rect(g, tx, 2, tw - 1, TABS_H - 2, 4, Theme.dark ? 0x14FFFFFF : 0x12000000);
            boolean loading = tb.loading != null;
            if (loading) TubeApp.spinnerSmall(g, tx + 7, 9, Theme.TEXT3);
            else disc(g, tx + 4, 6, 5, siteColor(tb));
            String title = tb.page != null ? tb.page.title : tb.loadingUrl != null ? WebPage.host(tb.loadingUrl) : tr("os.retrotech.web.newtab");
            if (tb.error != null) title = tr("os.retrotech.web.err_short");
            boolean showX = (act || over) && tw >= 50;
            text(g, title, tx + 12, 5, act ? Theme.TEXT : Theme.TEXT2, act, tw - 14 - (showX ? 10 : 0));
            int ii = i;
            if (showX) {
                boolean overX = in(tx + tw - 11, 3, 10, 11, mx, my);
                glyph(g, OsAtlas.G_X, tx + tw - 9, 6, overX ? Theme.TEXT : Theme.TEXT3);
                hit(tx + tw - 11, 3, 10, 11, () -> {
                    os.click();
                    closeTab(ii);
                });
            }
            hit(tx, 2, tw - 1, TABS_H - 2, () -> {
                active = ii;
                findOpen = false;
                address.focused = false;
            });
        }
        int px = x + n * tw + 2;
        if (n < MAX_TABS && px + 12 < w) {
            boolean over = in(px, 3, 12, 12, mx, my);
            if (over) rect(g, px, 3, 12, 12, 3, Theme.HOVER);
            glyph(g, OsAtlas.G_PLUS, px + 3, 6, Theme.TEXT2);
            hit(px, 3, 12, 12, () -> {
                os.click();
                newTab();
            });
        }
        // панель адреса
        int by = TABS_H;
        fill(g, 0, by, w, BAR_H, Theme.BG2);
        int bx = 5;
        bx = navButton(g, OsAtlas.G_CHEV_L, bx, by + 3, !t.back.isEmpty(), mx, my, () -> goBack(t));
        bx = navButton(g, OsAtlas.G_CHEV_R, bx, by + 3, !t.fwd.isEmpty(), mx, my, () -> goForward(t));
        bx = navButton(g, t.loading != null ? OsAtlas.G_X : OsAtlas.G_RELOAD, bx, by + 3, t.url != null || t.loading != null, mx, my, () -> reload(t));
        int right = w - 6;
        // меню, «в Чирик», закладка
        right = toolButton(g, OsAtlas.G_LIST, right, by + 3, Theme.TEXT2, mx, my, () -> {
            os.click();
            menuOpen = !menuOpen;
        });
        boolean has = t.page != null && !t.page.results;
        if (has) {
            right = toolButton(g, OsAtlas.G_BIRD, right, by + 3, 0xFF1F8FEA, mx, my, () -> {
                os.click();
                os.chat().share(t.page.url);
            });
            boolean marked = WebStore.bookmarked(t.page.url);
            right = toolButton(g, marked ? OsAtlas.G_STAR : OsAtlas.G_STAR_O, right, by + 3, marked ? 0xFFF5B800 : Theme.TEXT2, mx, my, () -> {
                os.click();
                WebStore.toggleBookmark(t.page.url, t.page.title);
            });
        }
        int ax = bx + 4, aw = right - 4 - ax;
        pill(g, ax, by + 3, aw, 13, Theme.dark ? 0xFF2C2C30 : Theme.WHITE);
        outline(g, ax - 1, by + 2, aw + 2, 15, 7, address.focused ? Theme.alpha(BLUE, 0xB0) : (Theme.dark ? 0x26FFFFFF : 0x1F000000));
        if (address.focused) {
            address.render(g, ax + 7, by + 6, aw - 14, tr("os.retrotech.web.address"), BLUE);
        } else {
            String u = t.loadingUrl != null ? t.loadingUrl : t.url;
            String q = Web.searchQuery(u);
            if (u == null) text(g, tr("os.retrotech.web.address"), ax + 7, by + 6, Theme.TEXT3, false, aw - 14);
            else if (q != null) {
                glyph(g, OsAtlas.G_SEARCH, ax + 6, by + 6, Theme.TEXT3);
                text(g, q, ax + 17, by + 6, Theme.TEXT, false, aw - 24);
            } else {
                int cx = ax + 6;
                if (u.startsWith("https://")) {
                    glyph(g, OsAtlas.G_LOCK, cx, by + 6, GREEN);
                    cx += 9;
                }
                String host = WebPage.host(u), shown = Web.shown(u);
                String path = shown.length() > host.length() && shown.startsWith(host) ? shown.substring(host.length()) : "";
                int hw = text(g, host, cx, by + 6, Theme.TEXT, true, ax + aw - 7 - cx);
                if (!path.isEmpty()) text(g, path, cx + hw, by + 6, Theme.TEXT3, false, ax + aw - 7 - cx - hw);
            }
        }
        hit(ax, by + 3, aw, 13, () -> {
            if (!address.focused) {
                address.set(t.loadingUrl != null ? t.loadingUrl : t.url != null ? (Web.searchQuery(t.url) != null ? Web.searchQuery(t.url) : t.url) : "");
                address.focused = true;
                startField.focused = false;
                findField.focused = false;
                suggFor = "";
            } else address.clickAt(ax + 7, lastMx);
        });
        // загрузка: полоска под панелью
        if (t.loading != null) {
            float s = (System.nanoTime() - t.loadStart) / 1e9F;
            float f = 0.85F * (1 - (float) Math.exp(-s * 1.6F));
            fill(g, 0, by + BAR_H - 2, Math.round(w * f), 2, BLUE);
        } else fill(g, 0, by + BAR_H - 1, w, 1, Theme.SEP);
        // закладки
        if (marksBar()) {
            int my0 = by + BAR_H;
            fill(g, 0, my0, w, MARKS_H, Theme.BG2);
            fill(g, 0, my0 + MARKS_H - 1, w, 1, Theme.SEP);
            int cx = 8;
            for (WebStore.Link l : WebStore.bookmarks()) {
                String label = OsDraw.fit(l.title(), 70, false);
                int lw = OsDraw.width(label, false) + 10;
                if (cx + lw > w - 6) break;
                boolean over = in(cx - 2, my0 + 1, lw, MARKS_H - 2, mx, my);
                if (over) rect(g, cx - 2, my0 + 1, lw, MARKS_H - 2, 3, Theme.HOVER);
                fill(g, cx, my0 + 4, 3, 3, hashColor(WebPage.host(l.url())));
                text(g, label, cx + 6, my0 + 2, Theme.TEXT2, false, 72);
                hit(cx - 2, my0 + 1, lw, MARKS_H - 2, () -> open(l.url()));
                cx += lw + 4;
            }
        }
    }

    private int navButton(GuiGraphics g, com.retrotech.client.os.Sprite icon, int x, int y, boolean enabled, int mx, int my, Runnable r) {
        boolean over = enabled && in(x, y, 13, 13, mx, my);
        if (over) rect(g, x, y, 13, 13, 3, Theme.HOVER);
        glyphCentered(g, icon, x + 6, y + 6, enabled ? Theme.TEXT2 : Theme.alpha(Theme.TEXT3, 0x70));
        if (enabled) hit(x, y, 13, 13, r);
        return x + 14;
    }

    private int toolButton(GuiGraphics g, com.retrotech.client.os.Sprite icon, int right, int y, int color, int mx, int my, Runnable r) {
        int x = right - 13;
        boolean over = in(x, y, 13, 13, mx, my);
        if (over) rect(g, x, y, 13, 13, 3, Theme.HOVER);
        glyphCentered(g, icon, x + 6, y + 6, color);
        hit(x, y, 13, 13, r);
        return x - 2;
    }

    private void open(String url) {
        os.click();
        Tab t = tab();
        if (Screen.hasControlDown() && tabs.size() < MAX_TABS) {
            Tab nt = new Tab();
            tabs.add(nt);
            navigate(nt, url, false);
            return;
        }
        navigate(t, url, true);
    }

    private static int hashColor(String s) {
        int[] pal = {0xFF5DBB3F, 0xFF1F8FEA, 0xFFE5283A, 0xFFF08A24, 0xFF8E5BD8, 0xFF1AA6A0, 0xFFD6457F, 0xFF6C7A89};
        return pal[Math.floorMod(s.hashCode(), pal.length)];
    }

    private static int siteColor(Tab t) {
        String u = t.page != null ? t.page.url : t.loadingUrl;
        if (u == null) return Theme.TEXT3;
        if (Web.searchQuery(u) != null) return 0xFFF08A24;
        return hashColor(WebPage.host(u));
    }

    // ---- страница
    /** Оглавление слева — в широком окне и если у страницы хотя бы 3 раздела. */
    private int tocW(Tab t) {
        if (w < 380 || t.page == null || t.page.results) return 0;
        int n = 0;
        for (WebPage.Block b : t.page.blocks) if ((b.kind == WebPage.Kind.H2 || b.kind == WebPage.Kind.H3) && ++n >= 3) return 88;
        return 0;
    }

    private void page(GuiGraphics g, Tab t, int top, int bottom, int mx, int my) {
        int toc = tocW(t);
        int avail = w - toc - 20;
        int colW = Math.min(avail, 380);
        int cx = toc + Math.max(10, (w - toc - 6 - colW) / 2);
        long now = System.currentTimeMillis();
        // раскладка: при смене ширины и когда подгрузились картинки (не чаще 4 раз в секунду)
        if (t.layout == null || t.layoutW != colW || (WebImages.version != t.layoutImg && now - t.layoutAt > 250)) {
            t.layout = new PageLayout(t.page, colW);
            t.layoutW = colW;
            t.layoutImg = WebImages.version;
            t.layoutAt = now;
            matchesLayout = null;
            if (t.anchor != null) {
                Integer y = t.layout.anchors.get(java.net.URLDecoder.decode(t.anchor, java.nio.charset.StandardCharsets.UTF_8));
                if (y != null) t.scroll = t.target = y - 4;
                t.anchor = null;
            }
        }
        PageLayout L = t.layout;
        int viewH = bottom - top;
        float max = Math.max(0, L.height - viewH + 10);
        t.target = Math.max(0, Math.min(max, t.target));
        t.scroll = Math.max(0, Math.min(max, t.scroll));
        int sy = Math.round(t.scroll);
        if (findOpen) updateMatches(t);
        // элементы
        int from = L.firstVisible(sy);
        for (int i = from; i < L.els.size(); i++) {
            PageLayout.El e = L.els.get(i);
            int y = top + e.y - sy;
            if (y > bottom) break;
            if (y + e.h < top) continue;
            switch (e.type) {
                case PageLayout.T_RECT -> {
                    if (e.radius > 0) rect(g, cx + e.x, y, e.w, e.h, e.radius, e.color);
                    else fill(g, cx + e.x, y, e.w, e.h, e.color);
                }
                case PageLayout.T_BULLET -> fill(g, cx + e.x, y, 2, 2, Theme.TEXT2);
                case PageLayout.T_TEXT -> textEl(g, L, i, e, cx, y, top, bottom, mx, my);
                case PageLayout.T_IMG -> imageEl(g, e, cx + e.x, y, top, bottom, mx, my);
                case PageLayout.T_VIDEO -> videoEl(g, e, cx + e.x, y, top, bottom, mx, my);
                default -> {}
            }
        }
        // оглавление
        if (toc > 0) tocPanel(g, t, L, toc, top, bottom, sy, mx, my);
        // полоса прокрутки
        if (max > 0) {
            int barH = Math.max(14, Math.round(viewH * (float) viewH / L.height));
            int by = top + 2 + Math.round((viewH - 4 - barH) * (t.scroll / max));
            boolean over = in(w - 6, top, 6, viewH, mx, my) || dragBar;
            pill(g, w - (over ? 5 : 4), by, over ? 4 : 2, barH, Theme.dark ? 0x50FFFFFF : 0x38000000);
            hit(w - 6, top, 6, viewH, () -> {
                dragBar = true;
                scrollToBar(t, lastMy);
            });
        }
    }

    private void scrollToBar(Tab t, int my) {
        if (t.layout == null) return;
        int top = contentTop(), viewH = h - STATUS_H - top;
        float max = Math.max(0, t.layout.height - viewH + 10);
        float f = Math.max(0, Math.min(1, (my - top) / (float) viewH));
        t.target = t.scroll = f * max;
    }

    private int roleColor(int role) {
        return switch (role) {
            case PageLayout.R_MUTED -> Theme.TEXT3;
            case PageLayout.R_URL -> GREEN;
            case PageLayout.R_QUOTE -> Theme.TEXT2;
            default -> Theme.TEXT;
        };
    }

    private void textEl(GuiGraphics g, PageLayout L, int idx, PageLayout.El e, int cx, int y, int top, int bottom, int mx, int my) {
        int sc = e.scale;
        // подсветка найденного
        if (findOpen && !matches.isEmpty()) {
            for (int k = 0; k < matches.size(); k++) {
                int[] m = matches.get(k);
                if (m[0] != idx) continue;
                PageLayout.Seg s = e.segs.get(m[1]);
                boolean bold = (s.style & Run.BOLD) != 0;
                int x0 = PageLayout.width(s.text.substring(0, m[2]), bold) * sc;
                int mw = PageLayout.width(s.text.substring(m[2], m[2] + m[3]), bold) * sc;
                fill(g, cx + s.x * sc + x0 - 1, y - 1, mw + 2, 9 * sc + 1, k == matchIdx ? 0xFFFF9A1F : 0x80FFE04A);
            }
        }
        for (PageLayout.Seg s : e.segs) {
            int sx = cx + s.x * sc;
            boolean link = s.href != null;
            boolean over = link && in(sx, y - 1, s.w * sc, 10 * sc, mx, my) && my >= top && my < bottom && !menuOpen;
            if (over) hoverHref = s.href;
            boolean url = e.role == PageLayout.R_URL;
            int color = link && !url ? (over ? 0xFF0A4FA0 : BLUE) : roleColor(e.role);
            if ((s.style & Run.CODE) != 0 && e.role != PageLayout.R_CODE) rect(g, sx - 1, y - 1, s.w * sc + 2, 9 * sc + 1, 2, 0x14000000);
            boolean bold = (s.style & Run.BOLD) != 0, italic = (s.style & Run.ITALIC) != 0;
            if (sc == 1) textRaw(g, s.text, sx, y, color, bold, italic);
            else {
                g.pose().pushPose();
                g.pose().translate(sx, y, 0);
                g.pose().scale(sc, sc, 1);
                textRaw(g, s.text, 0, 0, color, bold, italic);
                g.pose().popPose();
            }
            if (link) {
                // ссылки в тексте подчёркнуты; заголовки результатов и адреса — только при наведении
                boolean always = !url && (s.style & Run.BOLD) == 0 && sc == 1;
                if (over || always) fill(g, sx, y + 8 * sc, s.w * sc, 1, Theme.alpha(color, over ? 0xFF : 0x66));
                int hy = Math.max(top, y - 1), hb = Math.min(bottom, y + 10 * sc);
                String href = s.href;
                if (hb > hy) hit(sx, hy, s.w * sc, hb - hy, () -> open(href));
            }
        }
    }

    private void imageEl(GuiGraphics g, PageLayout.El e, int x, int y, int top, int bottom, int mx, int my) {
        WebImages.Img img = WebImages.get(e.src);
        if (img == null) {
            rect(g, x, y, e.w, e.h, 4, Theme.CONTROL);
            if (e.h > 20) TubeApp.spinnerSmall(g, x + e.w / 2, y + e.h / 2, Theme.TEXT3);
            return;
        }
        float a = Math.min(1, (System.nanoTime() - img.readyAt()) / 2.5e8F);
        if (a < 1) {
            rect(g, x, y, e.w, e.h, 4, Theme.CONTROL);
            tint(1, 1, 1, a);
        }
        blit(g, img.id(), x, y, e.w, e.h, 0, 0, img.w(), img.h(), img.w(), img.h());
        if (a < 1) untint();
        boolean over = in(x, y, e.w, e.h, mx, my) && my >= top && my < bottom && !menuOpen;
        if (over) {
            outline(g, x - 1, y - 1, e.w + 2, e.h + 2, 3, Theme.alpha(BLUE, 0x90));
            hoverHref = e.src;
        }
        int hy = Math.max(top, y), hb = Math.min(bottom, y + e.h);
        String src = e.src;
        if (hb > hy) hit(x, hy, e.w, hb - hy, () -> open(src));       // картинка целиком — в этой же вкладке
    }

    private void videoEl(GuiGraphics g, PageLayout.El e, int x, int y, int top, int bottom, int mx, int my) {
        boolean over = in(x, y, e.w, e.h, mx, my) && my >= top && my < bottom && !menuOpen;
        rect(g, x, y, e.w, e.h, 5, over ? Theme.CONTROL2 : Theme.CONTROL);
        fill(g, x + 3, y + 3, 60, 34, 0xFF000000);
        ResourceLocation th = Thumbs.get("https://i.ytimg.com/vi/" + e.src + "/mqdefault.jpg", false);
        if (th != null) blit(g, th, x + 3, y + 3, 60, 34, 0, 0, 320, 180, 320, 180);
        disc(g, x + 3 + 30 - 7, y + 3 + 17 - 7, 14, 0xE6E5283A);
        glyph(g, OsAtlas.G_PLAY, x + 31, y + 16, Theme.WHITE);
        String title = e.alt != null && !e.alt.isBlank() ? e.alt : tr("os.retrotech.web.video");
        text(g, title, x + 69, y + 9, Theme.TEXT, true, e.w - 75);
        text(g, tr("os.retrotech.web.video_open"), x + 69, y + 21, 0xFFE5283A, false, e.w - 75);
        int hy = Math.max(top, y), hb = Math.min(bottom, y + e.h);
        String id = e.src;
        if (hb > hy) hit(x, hy, e.w, hb - hy, () -> navigate(tab(), "https://www.youtube.com/watch?v=" + id, false));
    }

    private void tocPanel(GuiGraphics g, Tab t, PageLayout L, int tw, int top, int bottom, int sy, int mx, int my) {
        fill(g, 0, top, tw, bottom - top, Theme.BG);
        fill(g, tw - 1, top + 6, 1, bottom - top - 12, Theme.SEP);
        text(g, tr("os.retrotech.web.toc"), 8, top + 7, Theme.TEXT3, true, tw - 12);
        int current = -1;
        for (int i = 0; i < L.toc.size(); i++) if (L.toc.get(i).y() <= sy + 24) current = i;
        int y0 = top + 20, rowH = 11;
        int rows = Math.max(1, (bottom - y0 - 4) / rowH);
        float maxS = Math.max(0, L.toc.size() - rows);
        t.tocScroll = Math.max(0, Math.min(maxS, t.tocScroll));
        int first = Math.round(t.tocScroll);
        for (int i = first; i < L.toc.size() && i - first < rows; i++) {
            PageLayout.Toc it = L.toc.get(i);
            int y = y0 + (i - first) * rowH;
            int ind = it.level() == 3 ? 6 : 0;
            boolean cur = i == current;
            boolean over = in(2, y - 1, tw - 6, rowH, mx, my);
            if (cur) fill(g, 2, y - 1, 2, 9, BLUE);
            text(g, it.title(), 8 + ind, y, cur ? BLUE : over ? Theme.TEXT : Theme.TEXT2, cur, tw - 12 - ind);
            int ty = it.y();
            hit(2, y - 1, tw - 6, rowH, () -> t.target = Math.max(0, ty - 4));
        }
    }

    // ---- поиск по странице
    private void updateMatches(Tab t) {
        String q = findField.text().trim().toLowerCase(Locale.ROOT);
        if (q.equals(matchesFor) && matchesLayout == t.layout) return;
        matchesFor = q;
        matchesLayout = t.layout;
        matches.clear();
        matchIdx = 0;
        if (q.isEmpty() || t.layout == null) return;
        List<PageLayout.El> els = t.layout.els;
        for (int i = 0; i < els.size() && matches.size() < 999; i++) {
            PageLayout.El e = els.get(i);
            if (e.type != PageLayout.T_TEXT) continue;
            for (int s = 0; s < e.segs.size(); s++) {
                String low = e.segs.get(s).text.toLowerCase(Locale.ROOT);
                int from = 0;
                while ((from = low.indexOf(q, from)) >= 0) {
                    matches.add(new int[] {i, s, from, q.length()});
                    from += q.length();
                }
            }
        }
        if (!matches.isEmpty()) jumpTo(t, 0);
    }

    private void jumpTo(Tab t, int k) {
        if (matches.isEmpty() || t.layout == null) return;
        matchIdx = Math.floorMod(k, matches.size());
        PageLayout.El e = t.layout.els.get(matches.get(matchIdx)[0]);
        int viewH = h - STATUS_H - contentTop();
        if (e.y < t.target + 10 || e.y > t.target + viewH - 30) t.target = Math.max(0, e.y - viewH / 3F);
    }

    private void findBar(GuiGraphics g, Tab t, int mx, int my) {
        int fw = Math.min(190, w - 20), fh = 15, x = w - fw - 10, y = contentTop() + 5;
        shadow(g, x, y, fw, fh, 7, Theme.dark ? 0x60 : 0x28);
        pill(g, x, y, fw, fh, Theme.POPOVER);
        outline(g, x - 1, y - 1, fw + 2, fh + 2, 8, Theme.alpha(BLUE, findField.focused ? 0xA0 : 0x40));
        glyph(g, OsAtlas.G_SEARCH, x + 6, y + 4, Theme.TEXT3);
        String count = findField.isEmpty() ? "" : matches.isEmpty() ? "0/0" : (matchIdx + 1) + "/" + matches.size();
        int cw = OsDraw.width(count, false);
        int fieldW = fw - 17 - cw - 44;
        findField.render(g, x + 17, y + 4, fieldW, tr("os.retrotech.web.find"), BLUE);
        text(g, count, x + 17 + fieldW + 4, y + 4, matches.isEmpty() && !findField.isEmpty() ? 0xFFE5283A : Theme.TEXT3, false, cw + 2);
        int bx = x + fw - 40;
        Runnable prev = () -> jumpTo(t, matchIdx - 1), next = () -> jumpTo(t, matchIdx + 1);
        for (int k = 0; k < 3; k++) {
            int ix = bx + k * 12;
            boolean over = in(ix, y + 1, 12, 13, mx, my);
            if (over) rect(g, ix, y + 1, 12, 13, 3, Theme.HOVER);
            glyphCentered(g, k == 0 ? OsAtlas.G_CHEV_U : k == 1 ? OsAtlas.G_CHEV_D : OsAtlas.G_X, ix + 6, y + 7, Theme.TEXT2);
        }
        topHits.add(new Hit(x, y, fw, fh, () -> findField.focused = true));
        topHits.add(new Hit(bx, y + 1, 12, 13, prev));
        topHits.add(new Hit(bx + 12, y + 1, 12, 13, next));
        topHits.add(new Hit(bx + 24, y + 1, 12, 13, () -> {
            findOpen = false;
            findField.focused = false;
        }));
    }

    // ---- строка состояния
    private void status(GuiGraphics g, Tab t, int mx, int my) {
        int y = h - STATUS_H;
        fill(g, 0, y, w, STATUS_H, Theme.BG2);
        fill(g, 0, y, w, 1, Theme.SEP);
        String s;
        int color = Theme.TEXT3;
        if (hoverHref != null) {
            s = Web.shown(hoverHref);
            color = Theme.TEXT2;
        } else if (t.loading != null) {
            s = tr("os.retrotech.web.loading", WebPage.host(t.loadingUrl != null ? t.loadingUrl : ""));
        } else if (t.page != null) {
            s = t.page.results ? tr("os.retrotech.web.results_n", t.page.blocks.size())
                    : tr("os.retrotech.web.loaded", String.format(Locale.ROOT, "%.1f", t.page.loadMs / 1000.0).replace('.', ','), Math.max(1, t.page.bytes / 1024));
        } else s = "";
        if (t.page != null && t.loading == null && hoverHref == null) disc(g, 6, y + 4, 4, GREEN);
        text(g, s, t.page != null && hoverHref == null && t.loading == null ? 13 : 6, y + 2, color, false, w - 20);
    }

    // ---- стартовая страница
    private void startPage(GuiGraphics g, int top, int bottom, int mx, int my) {
        int cx = w / 2;
        int y = top + Math.max(8, (bottom - top - 190) / 3);
        sprite(g, OsAtlas.APP_WEB, cx - 14, y);
        textCentered(g, tr("os.retrotech.app.web"), cx, y + 32, Theme.TEXT, true, w - 20);
        int fw = Math.min(260, w - 40), fx = cx - fw / 2, fy = y + 46;
        pill(g, fx, fy, fw, 17, Theme.dark ? 0xFF2C2C30 : Theme.WHITE);
        outline(g, fx - 1, fy - 1, fw + 2, 19, 9, startField.focused ? Theme.alpha(BLUE, 0xC0) : (Theme.dark ? 0x26FFFFFF : 0x1F000000));
        glyph(g, OsAtlas.G_SEARCH, fx + 8, fy + 5, Theme.TEXT3);
        startField.render(g, fx + 20, fy + 5, fw - 28, tr("os.retrotech.web.start_hint"), BLUE);
        hit(fx, fy, fw, 17, () -> {
            startField.focused = true;
            address.focused = false;
            startField.clickAt(fx + 20, lastMx);
        });
        // избранное
        int ty = fy + 30;
        List<WebStore.Link> marks = WebStore.bookmarks();
        int tile = 34, gap = 10, n = Math.min(marks.size(), Math.max(1, (w - 30) / (tile + gap)));
        n = Math.min(n, 7);
        int tx = cx - (n * (tile + gap) - gap) / 2;
        for (int i = 0; i < n && ty + tile + 12 < bottom; i++) {
            WebStore.Link l = marks.get(i);
            int x = tx + i * (tile + gap);
            boolean over = in(x - 3, ty - 2, tile + 6, tile + 15, mx, my);
            float lift = Anim.hover(x, ty, 61, over);
            int yy = ty - Math.round(lift * 2);
            rect(g, x, yy, tile, tile, 8, hashColor(WebPage.host(l.url())));
            String letter = l.title().isEmpty() ? "?" : l.title().substring(0, l.title().offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
            textBig(g, letter, x + tile / 2 - OsDraw.width(letter, true), yy + tile / 2 - 7, Theme.WHITE, 2, true, tile);
            textCentered(g, l.title(), x + tile / 2, ty + tile + 4, Theme.TEXT2, false, tile + gap - 2);
            hit(x - 3, ty - 2, tile + 6, tile + 15, () -> open(l.url()));
        }
        // недавние
        int ry = ty + tile + 20;
        List<WebStore.Visit> hist = WebStore.history();
        if (!hist.isEmpty() && ry + 24 < bottom) {
            int lw = Math.min(260, w - 40), lx = cx - lw / 2;
            text(g, tr("os.retrotech.web.recent"), lx, ry, Theme.TEXT3, true, lw);
            ry += 12;
            for (int i = 0; i < Math.min(5, hist.size()) && ry + 12 <= bottom; i++) {
                WebStore.Visit v = hist.get(i);
                boolean over = in(lx - 3, ry - 2, lw + 6, 12, mx, my);
                if (over) rect(g, lx - 3, ry - 2, lw + 6, 12, 3, Theme.HOVER);
                glyph(g, OsAtlas.G_CLOCK, lx, ry, Theme.TEXT3);
                int tw2 = text(g, v.title(), lx + 11, ry, Theme.TEXT, false, lw - 80);
                text(g, Web.shown(v.url()), lx + 15 + tw2, ry, Theme.TEXT3, false, lw - 15 - tw2);
                hit(lx - 3, ry - 2, lw + 6, 12, () -> open(v.url()));
                ry += 12;
            }
        }
        if (startField.focused && !sugg.isEmpty()) suggestions(g, fx, fy + 18, fw, mx, my);
    }

    private void errorPage(GuiGraphics g, Tab t, int top, int bottom, int mx, int my) {
        int cx = w / 2, cy = (top + bottom) / 2 - 18;
        glyph(g, OsAtlas.G_GLOBE, cx - 4, cy - 14, Theme.TEXT3);
        textCentered(g, tr("os.retrotech.web.err." + t.error), cx, cy, Theme.TEXT, true, w - 30);
        textCentered(g, t.loadingUrl != null ? Web.shown(t.loadingUrl) : t.url != null ? Web.shown(t.url) : "", cx, cy + 12, Theme.TEXT3, false, w - 40);
        String r = tr("os.retrotech.web.retry");
        int bw = Ui.buttonWidth(r, null), bx = cx - bw / 2, by = cy + 26;
        Ui.button(g, bx, by, r, null, true, BLUE, in(bx, by, bw, Ui.BTN_H, mx, my));
        hit(bx, by, bw, Ui.BTN_H, () -> {
            os.click();
            String u = t.url != null ? t.url : t.loadingUrl;
            if (u != null) startLoad(t, u, -1);
        });
    }

    // ---- подсказки
    private TextField editing() {
        return address.focused ? address : startField.focused ? startField : null;
    }

    private void pollSuggestions() {
        TextField f = editing();
        if (f == null) {
            sugg = List.of();
            return;
        }
        String q = f.text().trim();
        if (f.changed) {
            f.changed = false;
            typedAt = System.nanoTime();
            suggSel = -1;
        }
        if (q.isEmpty()) {
            sugg = List.of();
            suggFor = "";
            return;
        }
        if (!q.equals(suggFor) && System.nanoTime() - typedAt > 220_000_000L) {
            suggFor = q;
            List<String[]> local = new ArrayList<>();
            String low = q.toLowerCase(Locale.ROOT);
            for (WebStore.Visit v : WebStore.history()) {
                if (local.size() >= 3) break;
                if (v.title().toLowerCase(Locale.ROOT).contains(low) || v.url().toLowerCase(Locale.ROOT).contains(low)) local.add(new String[] {v.title(), v.url()});
            }
            sugg = local;
            if (Web.resolveInput(q) != null && !Web.resolveInput(q).startsWith("compass:")) return;   // ввели адрес — без подсказок поиска
            suggLoad = Web.suggest(q);
        }
        if (suggLoad != null && suggLoad.isDone()) {
            List<String[]> merged = new ArrayList<>();
            for (String[] s : sugg) if (s[1] != null) merged.add(s);
            try {
                for (String s : suggLoad.join()) if (merged.size() < 8) merged.add(new String[] {s, null});
            } catch (Exception ignored) {
            }
            suggLoad = null;
            if (editing() != null) sugg = merged;
        }
    }

    private void suggestions(GuiGraphics g, int x, int y, int sw, int mx, int my) {
        int n = sugg.size(), rh = 13, hh = n * rh + 4;
        g.pose().pushPose();
        g.pose().translate(0, 0, 150);
        shadow(g, x, y, sw, hh, 4, Theme.dark ? 0x60 : 0x2A);
        rect(g, x, y, sw, hh, 4, Theme.POPOVER);
        outline(g, x, y, sw, hh, 4, Theme.dark ? 0x26FFFFFF : 0x1A000000);
        for (int i = 0; i < n; i++) {
            String[] s = sugg.get(i);
            int ry = y + 2 + i * rh;
            boolean over = in(x + 2, ry, sw - 4, rh, mx, my) || i == suggSel;
            if (over) rect(g, x + 2, ry, sw - 4, rh, 3, Theme.alpha(BLUE, 0x26));
            glyph(g, s[1] != null ? OsAtlas.G_CLOCK : OsAtlas.G_SEARCH, x + 7, ry + 3, Theme.TEXT3);
            int tw2 = text(g, s[0], x + 19, ry + 3, Theme.TEXT, false, sw - 26);
            if (s[1] != null && tw2 < sw - 70) text(g, Web.shown(s[1]), x + 23 + tw2, ry + 3, Theme.TEXT3, false, sw - 30 - tw2);
            topHits.add(new Hit(x + 2, ry, sw - 4, rh, () -> go(s[1] != null ? s[1] : Web.searchUrl(s[0]))));
        }
        g.pose().popPose();
    }

    private void go(String url) {
        if (url == null) return;
        os.click();
        address.focused = false;
        startField.focused = false;
        sugg = List.of();
        navigate(tab(), url, true);
    }

    // ---- меню (закладки и история)
    private void menu(GuiGraphics g, int mx, int my) {
        int mw = Math.min(200, w - 16), x = w - mw - 6, y = TABS_H + BAR_H - 1;
        List<WebStore.Link> marks = WebStore.bookmarks();
        List<WebStore.Visit> hist = WebStore.history();
        int nm = Math.min(6, marks.size()), nh = Math.min(6, hist.size());
        int mh = 12 + Math.max(1, nm) * 12 + 14 + Math.max(1, nh) * 12 + 16;
        mh = Math.min(mh, h - y - 4);
        g.pose().pushPose();
        g.pose().translate(0, 0, 150);
        shadow(g, x, y, mw, mh, 5, Theme.dark ? 0x60 : 0x2A);
        rect(g, x, y, mw, mh, 5, Theme.POPOVER);
        outline(g, x, y, mw, mh, 5, Theme.dark ? 0x26FFFFFF : 0x1A000000);
        topHits.add(new Hit(x, y, mw, mh, () -> {}));
        int ry = y + 5;
        text(g, tr("os.retrotech.web.bookmarks"), x + 8, ry, Theme.TEXT3, true, mw - 16);
        ry += 12;
        if (nm == 0) {
            text(g, tr("os.retrotech.web.no_bookmarks"), x + 8, ry, Theme.TEXT3, false, mw - 16);
            ry += 12;
        }
        for (int i = 0; i < nm && ry + 12 < y + mh; i++) {
            WebStore.Link l = marks.get(i);
            boolean over = in(x + 3, ry - 2, mw - 6, 12, mx, my);
            if (over) rect(g, x + 3, ry - 2, mw - 6, 12, 3, Theme.alpha(BLUE, 0x22));
            glyph(g, OsAtlas.G_STAR, x + 7, ry, 0xFFF5B800);
            text(g, l.title(), x + 18, ry, Theme.TEXT, false, mw - 34);
            topHits.add(new Hit(x + 3, ry - 2, mw - 18, 12, () -> {
                menuOpen = false;
                open(l.url());
            }));
            if (over) {
                glyph(g, OsAtlas.G_X, x + mw - 12, ry + 1, Theme.TEXT3);
                topHits.add(new Hit(x + mw - 15, ry - 2, 12, 12, () -> WebStore.removeBookmark(l.url())));
            }
            ry += 12;
        }
        ry += 2;
        text(g, tr("os.retrotech.web.history"), x + 8, ry, Theme.TEXT3, true, mw - 16);
        ry += 12;
        if (nh == 0) {
            text(g, tr("os.retrotech.web.no_history"), x + 8, ry, Theme.TEXT3, false, mw - 16);
            ry += 12;
        }
        for (int i = 0; i < nh && ry + 12 < y + mh - 12; i++) {
            WebStore.Visit v = hist.get(i);
            boolean over = in(x + 3, ry - 2, mw - 6, 12, mx, my);
            if (over) rect(g, x + 3, ry - 2, mw - 6, 12, 3, Theme.alpha(BLUE, 0x22));
            glyph(g, OsAtlas.G_CLOCK, x + 7, ry, Theme.TEXT3);
            text(g, v.title(), x + 18, ry, Theme.TEXT, false, mw - 24);
            topHits.add(new Hit(x + 3, ry - 2, mw - 6, 12, () -> {
                menuOpen = false;
                open(v.url());
            }));
            ry += 12;
        }
        if (!hist.isEmpty()) {
            String c = tr("os.retrotech.web.clear_history");
            int cy = y + mh - 13;
            boolean over = in(x + 3, cy - 1, mw - 6, 12, mx, my);
            text(g, c, x + 8, cy + 1, over ? 0xFFFF4252 : 0xFFE5283A, false, mw - 16);
            topHits.add(new Hit(x + 3, cy - 1, mw - 6, 12, () -> {
                os.click();
                WebStore.clearHistory();
            }));
        }
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ ввод
    private void hit(int x, int y, int w, int h, Runnable r) {
        hits.add(new Hit(x, y, w, h, r));
    }

    @Override
    public boolean click(int mx, int my) {
        lastMx = mx;
        lastMy = my;
        List<Hit> top = List.copyOf(topHits);
        for (int i = top.size() - 1; i >= 0; i--) {
            Hit hh = top.get(i);
            if (in(hh.x, hh.y, hh.w, hh.h, mx, my)) {
                hh.action.run();
                return true;
            }
        }
        if (menuOpen) {
            menuOpen = false;
            return true;
        }
        address.focused = false;
        startField.focused = false;
        findField.focused = false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hh = hits.get(i);
            if (in(hh.x, hh.y, hh.w, hh.h, mx, my)) {
                hh.action.run();
                return true;
            }
        }
        return true;
    }

    @Override
    public void drag(int mx, int my) {
        lastMx = mx;
        lastMy = my;
        if (dragBar) scrollToBar(tab(), my);
    }

    @Override
    public void release() {
        dragBar = false;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        Tab t = tab();
        if (menuOpen) return true;
        if (t.layout != null && t.page != null && mx < tocW(t) && my > contentTop()) {
            t.tocScroll -= (float) delta * 2;
            return true;
        }
        t.target = Math.max(0, t.target - (float) delta * 34);
        return true;
    }

    @Override
    public boolean back() {
        if (menuOpen) {
            menuOpen = false;
            return true;
        }
        if (address.focused) {
            address.focused = false;
            sugg = List.of();
            return true;
        }
        if (findOpen) {
            findOpen = false;
            findField.focused = false;
            return true;
        }
        if (!tab().back.isEmpty()) {
            goBack(tab());
            return true;
        }
        return false;
    }

    @Override
    public boolean key(int key, int mods) {
        boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0, alt = (mods & 4) != 0, shift = (mods & 1) != 0;
        Tab t = tab();
        TextField f = editing();
        if (f != null) {
            switch (key) {
                case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                    if (suggSel >= 0 && suggSel < sugg.size()) {
                        String[] s = sugg.get(suggSel);
                        go(s[1] != null ? s[1] : Web.searchUrl(s[0]));
                    } else go(Web.resolveInput(f.text()));
                    return true;
                }
                case InputConstants.KEY_DOWN -> {
                    suggSel = Math.min(sugg.size() - 1, suggSel + 1);
                    return true;
                }
                case InputConstants.KEY_UP -> {
                    suggSel = Math.max(-1, suggSel - 1);
                    return true;
                }
                default -> {
                    if (!(ctrl && (key == InputConstants.KEY_T || key == InputConstants.KEY_W))) return f.key(key, mods) || true;
                }
            }
        }
        if (findOpen && findField.focused) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                jumpTo(t, matchIdx + (shift ? -1 : 1));
                return true;
            }
            if (!(ctrl && key == InputConstants.KEY_F)) return findField.key(key, mods) || true;
        }
        if (ctrl) {
            switch (key) {
                case InputConstants.KEY_L -> {
                    address.set(t.url != null ? t.url : "");
                    address.focused = true;
                    startField.focused = false;
                    suggFor = address.text();
                    return true;
                }
                case InputConstants.KEY_T -> {
                    os.click();
                    newTab();
                    return true;
                }
                case InputConstants.KEY_W -> {
                    os.click();
                    closeTab(active);
                    return true;
                }
                case InputConstants.KEY_TAB -> {
                    active = Math.floorMod(active + (shift ? -1 : 1), tabs.size());
                    return true;
                }
                case InputConstants.KEY_F -> {
                    if (t.page != null) {
                        findOpen = true;
                        findField.focused = true;
                        matchesFor = "\u0000";
                    }
                    return true;
                }
                case InputConstants.KEY_D -> {
                    if (t.page != null && !t.page.results) WebStore.toggleBookmark(t.page.url, t.page.title);
                    return true;
                }
                case InputConstants.KEY_R -> {
                    reload(t);
                    return true;
                }
                case InputConstants.KEY_C -> {
                    if (t.url != null) Minecraft.getInstance().keyboardHandler.setClipboard(t.url);
                    return true;
                }
                default -> {}
            }
        }
        if (alt && key == InputConstants.KEY_LEFT) {
            goBack(t);
            return true;
        }
        if (alt && key == InputConstants.KEY_RIGHT) {
            goForward(t);
            return true;
        }
        if (key == KEY_F5) {
            reload(t);
            return true;
        }
        if (t.page == null) return false;
        int view = h - STATUS_H - contentTop();
        switch (key) {
            case InputConstants.KEY_DOWN -> t.target += 24;
            case InputConstants.KEY_UP -> t.target = Math.max(0, t.target - 24);
            case InputConstants.KEY_SPACE, KEY_PAGE_DOWN -> t.target += shift ? -(view - 30) : view - 30;
            case KEY_PAGE_UP -> t.target = Math.max(0, t.target - (view - 30));
            case InputConstants.KEY_HOME -> t.target = 0;
            case InputConstants.KEY_END -> t.target = t.layout != null ? t.layout.height : 0;
            default -> {
                return false;
            }
        }
        t.target = Math.max(0, t.target);
        return true;
    }

    @Override
    public boolean typed(char c) {
        TextField f = editing();
        if (f != null) return f.typed(c);
        if (findOpen && findField.focused) return findField.typed(c);
        Tab t = tab();
        if (t.page == null && t.loading == null && t.error == null && c > ' ') {      // стартовая: печать сразу в поиск
            startField.focused = true;
            return startField.typed(c);
        }
        return false;
    }
}
