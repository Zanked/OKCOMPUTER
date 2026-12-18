package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.tube.Thumbs;
import com.retrotech.client.tube.TubeImport;
import com.retrotech.client.tube.TubeTitles;
import com.retrotech.client.tube.TubeSession;
import com.retrotech.tube.VideoLib;
import com.retrotech.client.tube.TubeStore;
import com.retrotech.tube.Tube;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * PearTube — YouTube в пиксельном интерфейсе ParanoidOS: главная с подборками, поиск с подсказками, страница
 * видео с проигрывателем, каналы, подписки, «Смотреть позже» и история (свои, без аккаунта).
 * Раскладка подстраивается под размер окна; во весь экран — только видео.
 */
public final class TubeApp implements OsApp {
    static final int RED = 0xFFE5283A, RED_DARK = 0xFFB81D2C;
    private static final int TOP = 24, GAP = 8, MIN_CARD = 96;

    private final OsScreen os;
    private int w = 440, h = 268;
    private final TubeSession session = new TubeSession();
    private final VideoLibPanel noLib = new VideoLibPanel(RED);

    private enum View { HOME, SEARCH, WATCH, CHANNEL, SUBS, LATER, HISTORY, SHORTS, PLAYLISTS, PLAYLIST, ACCOUNT }

    private View view = View.HOME;
    private long viewAt;
    private final ArrayDeque<Object[]> back = new ArrayDeque<>();   // {View, query/channel url, scroll}

    // ленты
    private static final String[] CHIPS = {"all", "minecraft", "music", "games", "fun", "science", "news"};
    private static final String[] CHIP_QUERY = {"", "minecraft", "музыка клипы", "игры летсплей", "юмор скетчи", "наука научпоп", "новости"};
    private int chip;
    private final Map<String, Feed> feeds = new HashMap<>();
    private String query = "";
    private String channelUrl;
    private CompletableFuture<Tube.Channel> channelLoad;
    private Tube.Channel channel;
    private String channelError;
    private Feed subsFeed;

    // поиск
    private boolean focused;
    private final StringBuilder input = new StringBuilder();
    private List<String> suggestions = List.of();
    private CompletableFuture<List<String>> suggestLoad;
    private long typedAt;
    private int suggestSel = -1;

    // прокрутка
    private float scroll, scrollTarget, maxScroll;
    private long lastFrame = System.nanoTime();

    // проигрыватель
    private boolean full, wasMaxBeforeFull;
    private boolean qualityMenu;
    private boolean descOpen;
    private long lastMove = System.nanoTime();
    private int lastMx, lastMy;
    private long lastPlayerClick;
    private int dragging;              // 1 — перемотка, 2 — громкость, 3 — мини-плеер
    private int[] volBar = {0, 1};
    /** Где ползунок громкости (для колеса мыши). */
    private int[] volArea = {0, 0, 0, 0};
    private long volOsdAt;
    private float volOpen;
    // мини-плеер: угол (0 — правый нижний, 1 — левый нижний, 2 — правый верхний, 3 — левый верхний), позиция с анимацией
    private int miniCorner;
    private float miniX = Float.NaN, miniY;
    private int miniPressX, miniPressY, miniGrabX, miniGrabY;
    private boolean miniMoved;
    private int[] miniRect = {0, 0, 0, 0};
    private float seekFrac;
    private long endedAt;
    private boolean autoplayCancelled;

    /** Кликабельные области этого кадра (строятся при отрисовке). */
    private final List<Hit> hits = new ArrayList<>();

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    /** Лента с подгрузкой. */
    private static final class Feed {
        final String query;
        final boolean channels;
        final List<Tube.Vid> vids = new ArrayList<>();
        final List<Tube.Chan> chans = new ArrayList<>();
        final List<Tube.Plist> lists = new ArrayList<>();
        boolean shorts;
        Object more;
        CompletableFuture<Tube.Feed> pending;
        String error, suggestion;
        boolean loaded;

        Feed(String query, boolean channels) {
            this.query = query;
            this.channels = channels;
        }

        void load() {
            if (pending != null || (loaded && more == null)) return;
            error = null;
            pending = shorts ? Tube.shorts(query, loaded ? more : null) : Tube.search(query, channels && !loaded, loaded ? more : null);
        }

        void poll() {
            if (pending == null || !pending.isDone()) return;
            try {
                Tube.Feed f = pending.join();
                for (Tube.Vid v : f.vids()) if (vids.stream().noneMatch(x -> x.id().equals(v.id()))) vids.add(v);
                chans.addAll(f.chans());
                lists.addAll(f.lists());
                more = f.more();
                if (!loaded) suggestion = f.suggestion();
                loaded = true;
            } catch (Exception e) {
                error = TubeSessionErrors.reason(e);
            }
            pending = null;
        }
    }

    public TubeApp(OsScreen os) {
        this.os = os;
        // включили музыку — видео встаёт на паузу (и наоборот: видео ставит музыку на паузу само)
        com.retrotech.client.music.MusicPlayer.onStart = () -> {
            if (session.phase() != TubeSession.Phase.IDLE && !session.paused()) session.setPaused(true);
        };
    }

    @Override
    public String title() {
        return tr("os.retrotech.app.tube");
    }

    @Override
    public int width() {
        return w;
    }

    @Override
    public int height() {
        return h;
    }

    @Override
    public void setSize(int w, int h) {
        this.w = w;
        this.h = h;
    }

    @Override
    public int defaultWidth() {
        return 440;
    }

    @Override
    public int defaultHeight() {
        return 268;
    }

    @Override
    public int minWidth() {
        return 300;
    }

    @Override
    public int minHeight() {
        return 190;
    }

    @Override
    public void opened() {
        if (!VideoLib.ok()) return;
        try {
            TubeTitles.fill(tr("os.retrotech.tube.unavailable"));
            if (view == View.HOME) feed(homeQuery()).load();
        } catch (Throwable t) {
            crash(t);
        }
    }

    /** ОС закрывается или окно закрыли — видео останавливается. */
    public void dispose() {
        try {
            session.stop();
            TubeStore.flush(true);
        } catch (Throwable t) {
            com.mojang.logging.LogUtils.getLogger().error("PearTube stop failed", t);
        }
    }

    @Override
    public void closed() {
        full = false;
        dispose();
        crashed = null;
    }

    // ------------------------------------------------------------------ раскладка
    private boolean side() {
        return w >= 380 && !full;
    }

    private int side0() {
        return side() ? 112 : 0;
    }

    private int cx0() {
        return side0() + GAP + (side() ? 2 : 4);
    }

    private int cw() {
        return w - cx0() - GAP - 2;
    }

    private String homeQuery() {
        return chip == 0 ? "minecraft" : CHIP_QUERY[chip];
    }

    private Feed feed(String q) {
        return feeds.computeIfAbsent("v:" + q, k -> new Feed(q, false));
    }

    private Feed searchFeed(String q) {
        return feeds.computeIfAbsent("s:" + q, k -> new Feed(q, true));
    }

    // ------------------------------------------------------------------ отрисовка
    /** Если что-то внутри PearTube сломалось — показываем ошибку в окне, а не роняем игру. */
    private Throwable crashed;

    private void crash(Throwable t) {
        if (crashed == null) com.mojang.logging.LogUtils.getLogger().error("PearTube failed", t);
        crashed = t;
        try {
            session.stop();
        } catch (Throwable ignored) {
            // останавливаем как получится
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        if (!VideoLib.ok()) {
            hits.clear();
            topHits.clear();
            rect(g, 0, 0, w, h, 0, Theme.BG);
            noLib.render(g, 0, 0, w, h, mx, my);
            return;
        }
        if (crashed != null) {
            hits.clear();
            topHits.clear();
            renderCrashed(g, mx, my);
            return;
        }
        try {
            renderSafe(g, mx, my, pt);
        } catch (Throwable t) {
            crash(t);
        } finally {
            fade = 1;
            untint();
        }
    }

    private void renderCrashed(GuiGraphics g, int mx, int my) {
        lastMx = mx;
        lastMy = my;
        errorBox(g, 0, h / 2 - 60, w, "video", () -> {
            crashed = null;
            feeds.clear();
            enter(View.HOME, null, 0);
        });
        String msg = crashed.getClass().getSimpleName() + (crashed.getMessage() != null ? ": " + crashed.getMessage() : "");
        textCentered(g, msg, w / 2, h - 16, Theme.TEXT3, false, w - 16);
    }

    private void renderSafe(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        topHits.clear();
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - lastFrame) / 1e9F);
        lastFrame = now;
        scroll += (scrollTarget - scroll) * (1 - (float) Math.exp(-dt * 16));
        if (Math.abs(scrollTarget - scroll) < 0.3F) scroll = scrollTarget;
        if (mx != lastMx || my != lastMy) {
            lastMove = now;
            lastMx = mx;
            lastMy = my;
        }
        session.tick();
        TubeTitles.apply();
        TubeStore.flush(false);
        pollSuggestions();

        if (full) {
            fill(g, 0, 0, w, h, 0xFF000000);
            player(g, 0, 0, w, h, mx, my, true);
            return;
        }

        int y0 = TOP + 2 - Math.round(scroll);
        int contentH = switch (view) {
            case HOME -> home(g, y0, mx, my);
            case SEARCH -> search(g, y0, mx, my);
            case WATCH -> watch(g, y0, mx, my);
            case CHANNEL -> channel(g, y0, mx, my);
            case SUBS -> subs(g, y0, mx, my);
            case LATER -> later(g, y0, mx, my);
            case HISTORY -> history(g, y0, mx, my);
            case SHORTS -> shorts(g, mx, my);
            case PLAYLISTS -> playlists(g, y0, mx, my);
            case PLAYLIST -> playlist(g, y0, mx, my);
            case ACCOUNT -> account(g, y0, mx, my);
        };
        maxScroll = Math.max(0, contentH - (h - TOP - 2));
        if (scrollTarget > maxScroll) scrollTarget = maxScroll;
        scrollbar(g);
        Ui.fadeIn(g, side0(), TOP, w - side0(), h - TOP, viewAt, Theme.BG);
        if (miniVisible()) miniPlayer(g, mx, my, dt);
        else miniX = Float.NaN;
        topBar(g, mx, my);
        if (side()) sidebar(g, mx, my);
        if (focused && !suggestions.isEmpty()) suggestionsList(g, mx, my);
        if (savePopover) savePopover(g, mx, my);
        if (dialog != 0) dialog(g, mx, my);
    }

    private void scrollbar(GuiGraphics g) {
        if (maxScroll <= 0) return;
        int trackH = h - TOP - 8;
        int barH = Math.max(18, Math.round(trackH * trackH / (float) (trackH + maxScroll)));
        int by = TOP + 4 + Math.round((trackH - barH) * (scroll / maxScroll));
        pill(g, w - 5, by, 3, barH, Theme.dark ? 0x40FFFFFF : 0x30000000);
    }

    // ------------------------------------------------------------------ боковая панель
    private void sidebar(GuiGraphics g, int mx, int my) {
        int sw = side0();
        rect(g, 0, 0, sw, h, winR, Theme.SIDEBAR, TL | BL);
        fill(g, sw - 1, 0, 1, h, Theme.SEP);
        glyph(g, OsAtlas.G_TV, 10, 25, RED);
        text(g, "PearTube", 22, 26, Theme.TEXT, true, sw - 26);
        String[] labels = {"os.retrotech.tube.home", "os.retrotech.tube.shorts", "os.retrotech.tube.subs", "os.retrotech.tube.playlists",
                "os.retrotech.tube.later", "os.retrotech.tube.history"};
        Sprite[] icons = {OsAtlas.G_HOME, OsAtlas.G_SHORTS, OsAtlas.G_PERSON, OsAtlas.G_LINES, OsAtlas.G_CLOCK, OsAtlas.G_HISTORY};
        View[] views = {View.HOME, View.SHORTS, View.SUBS, View.PLAYLISTS, View.LATER, View.HISTORY};
        for (int i = 0; i < views.length; i++) {
            int y = 40 + i * 15;
            boolean sel = view == views[i] || views[i] == View.PLAYLISTS && view == View.PLAYLIST;
            boolean over = in(5, y, sw - 10, 14, mx, my);
            sideItem(g, 5, y, sw - 10, icons[i], tr(labels[i]), sel, over);
            View v = views[i];
            hit(5, y, sw - 10, 14, () -> go(v, null, true));
        }
        List<TubeStore.Sub> subs = TubeStore.subs();
        if (!subs.isEmpty()) {
            int y = 40 + views.length * 15 + 8;
            Ui.sideHeader(g, tr("os.retrotech.tube.subs").toUpperCase(), 10, y);
            y += 12;
            for (int i = 0; i < subs.size() && y + 13 < h - 4; i++, y += 14) {
                TubeStore.Sub s = subs.get(i);
                boolean over = in(5, y, sw - 10, 13, mx, my);
                float hv = Anim.hover(5, y, 61, over);
                if (hv > 0.02F) rect(g, 5, y, sw - 10, 13, 2, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
                avatar(g, s.avatar(), s.name(), 9, y + 2, 9);
                text(g, s.name(), 22, Ui.ty(y, 13), Theme.TEXT, false, sw - 30);
                String url = s.url();
                hit(5, y, sw - 10, 13, () -> openChannel(url));
            }
        }
    }

    private static void sideItem(GuiGraphics g, int x, int y, int w, Sprite icon, String label, boolean selected, boolean hover) {
        float hv = Anim.hover(x, y, 60, hover && !selected), s = Anim.to(Anim.key(x, y, 62), selected, 1.4F);
        if (s > 0.02F) rect(g, x, y, w, 14, 2, Theme.alpha(Theme.SIDE_SEL, (int) ((Theme.SIDE_SEL >>> 24) * s)));
        if (hv > 0.02F) rect(g, x, y, w, 14, 2, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
        glyph(g, icon, x + 4 + (9 - icon.w()) / 2, y + (14 - icon.h()) / 2, selected ? RED : Theme.TEXT2);
        text(g, label, x + 17, Ui.ty(y, 14), Theme.TEXT, selected, w - 20);
    }

    // ------------------------------------------------------------------ верхняя строка: назад + поиск
    private void topBar(GuiGraphics g, int mx, int my) {
        int x0 = side() ? side0() : 0;
        fill(g, x0, 0, w - x0, TOP, Theme.BG);
        if (scroll > 1) fill(g, x0, TOP - 1, w - x0, 1, Theme.SEP);
        int x = side() ? cx0() : 46;
        if (!back.isEmpty()) {
            boolean over = in(x, 5, 15, 15, mx, my);
            Ui.iconButton(g, OsAtlas.G_CHEV_L, x, 5, 15, Theme.TEXT2, over);
            hit(x, 5, 15, 15, this::goBack);
            x += 19;
        }
        int ax = w - GAP - 2 - 15;
        accountButton(g, ax, 5, mx, my);
        int sw = Math.min(260, ax - 6 - x);
        float f = Anim.to(Anim.key(x, 5, 63), focused, 1.4F);
        pill(g, x, 5, sw, 15, Theme.mix(Theme.CONTROL, Theme.CARD, f));
        if (f > 0.02F) {
            outline(g, x - 1, 4, sw + 2, 17, 7, Theme.alpha(RED, (int) (0xB0 * f)));
        }
        glyph(g, OsAtlas.G_SEARCH, x + 6, 9, Theme.TEXT3);
        String shown = input.toString();
        int tx = x + 18, maxPx = sw - 24;
        if (shown.isEmpty()) {
            text(g, tr(focused ? "os.retrotech.tube.paste" : "os.retrotech.tube.search"), tx, 9, Theme.TEXT3, false, maxPx);
        } else {
            // длинный текст прокручивается: видно хвост с курсором
            String vis = shown;
            while (OsDraw.width(vis, false) > maxPx - 3 && vis.length() > 1) vis = vis.substring(1);
            int end = text(g, vis, tx, 9, Theme.TEXT, false, maxPx);
            if (focused && (System.nanoTime() / 500_000_000L) % 2 == 0) fill(g, tx + end + 1, 8, 1, 9, RED);
            if (!focused) {
                boolean overX = in(x + sw - 14, 6, 12, 13, mx, my);
                glyph(g, OsAtlas.G_X, x + sw - 11, 9, overX ? Theme.TEXT : Theme.TEXT3);
                hit(x + sw - 14, 6, 12, 13, () -> input.setLength(0));
            }
        }
        if (focused && shown.isEmpty() && (System.nanoTime() / 500_000_000L) % 2 == 0) fill(g, tx, 8, 1, 9, RED);
        int fx = x;
        hit(x, 5, sw, 15, () -> {
            focused = true;
            suggestSel = -1;
            typedAt = System.nanoTime();
        });
        searchBox = new int[] {fx, 5, sw, 15};
    }

    private int[] searchBox = {0, 0, 0, 0};

    private void suggestionsList(GuiGraphics g, int mx, int my) {
        int x = searchBox[0], y = searchBox[1] + searchBox[3] + 2, sw = searchBox[2];
        int n = suggestions.size(), hh = n * 13 + 4;
        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        shadow(g, x, y, sw, hh, 3, Theme.dark ? 0x60 : 0x24);
        rect(g, x, y, sw, hh, 3, Theme.POPOVER);
        outline(g, x, y, sw, hh, 3, Theme.dark ? 0x26FFFFFF : 0x1A000000);
        for (int i = 0; i < n; i++) {
            int ry = y + 2 + i * 13;
            boolean over = in(x + 2, ry, sw - 4, 13, mx, my) || i == suggestSel;
            if (over) rect(g, x + 2, ry, sw - 4, 13, 2, Theme.alpha(RED, 0x22));
            glyph(g, OsAtlas.G_SEARCH, x + 7, ry + 3, Theme.TEXT3);
            String s = suggestions.get(i);
            text(g, s, x + 19, Ui.ty(ry, 13), Theme.TEXT, false, sw - 26);
            hitTop(x + 2, ry, sw - 4, 13, () -> submit(s));
        }
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ главная
    private int home(GuiGraphics g, int y0, int mx, int my) {
        int x0 = cx0(), cw = cw();
        int y = y0 + 4;
        // подборки-«чипсы»
        int cx = x0;
        for (int i = 0; i < CHIPS.length; i++) {
            String label = tr("os.retrotech.tube.chip." + CHIPS[i]);
            int cwid = OsDraw.width(label, true) + 14;
            if (cx + cwid > x0 + cw) break;
            boolean sel = chip == i, over = in(cx, y, cwid, 14, mx, my);
            float s = Anim.to(Anim.key(i, 7, 64), sel, 1.6F), hv = Anim.hover(cx, y, 65, over && !sel);
            int bg = Theme.mix(Theme.mix(Theme.CONTROL, Theme.CONTROL2, hv * 0.6F), Theme.TEXT, s);
            pill(g, cx, y, cwid, 14, bg);
            textCentered(g, label, cx + cwid / 2, Ui.ty(y, 14), Theme.mix(Theme.TEXT, Theme.BG, s), true, cwid);
            int k = i;
            hitIn(cx, y, cwid, 14, () -> {
                if (chip == k) return;
                chip = k;
                viewAt = System.nanoTime();
                scrollTarget = scroll = 0;
                feed(homeQuery()).load();
            });
            cx += cwid + 5;
        }
        y += 22;
        // продолжить просмотр
        TubeStore.Seen cont = continueItem();
        if (cont != null && chip == 0) {
            y = continueCard(g, cont, x0, y, cw, mx, my) + 10;
        }
        if (chip == 0) y = forYou(g, x0, y, cw, mx, my);
        if (chip == 0) y = shortsShelf(g, x0, y, cw, mx, my);
        Feed f = feed(homeQuery());
        if (!f.loaded && f.pending == null && f.error == null) f.load();
        return grid(g, f, x0, y, cw, mx, my) - y0;
    }

    private TubeStore.Seen continueItem() {
        for (TubeStore.Seen s : TubeStore.history()) {
            long total = s.vid().seconds() * 1000;
            if (total > 60_000 && s.posMs() > 10_000 && s.posMs() < total - 15_000) return s;
            break;
        }
        return null;
    }

    private int continueCard(GuiGraphics g, TubeStore.Seen s, int x, int y, int cw, int mx, int my) {
        int ch = 58;
        boolean over = in(x, y, cw, ch, mx, my);
        hoverPrefetch(s.vid(), over);
        float hv = Anim.hover(x, y, 66, over);
        rect(g, x, y, cw, ch, 4, Theme.mix(0xFF1C1B2A, 0xFF2A2840, hv));
        int tw = 88, th = 50;
        thumb(g, s.vid(), x + 4, y + 4, tw, th, 0xFF1C1B2A);
        text(g, tr("os.retrotech.tube.continue"), x + tw + 12, y + 7, 0xB3FFFFFF, true, cw - tw - 20);
        List<String> lines = wrap(title(s.vid()), cw - tw - 40, 2, true);
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), x + tw + 12, y + 18 + i * 10, Theme.WHITE, true, cw - tw - 40);
        float k = Math.min(1, s.posMs() / (s.vid().seconds() * 1000F));
        int bw = cw - tw - 40;
        pill(g, x + tw + 12, y + ch - 10, bw, 3, 0x40FFFFFF);
        pill(g, x + tw + 12, y + ch - 10, Math.max(3, Math.round(bw * k)), 3, RED);
        disc(g, x + cw - 24, y + ch / 2 - 9, 18, Theme.mix(RED, RED_DARK, hv));
        glyph(g, OsAtlas.G_PLAY, x + cw - 24 + 6, y + ch / 2 - 9 + 6, Theme.WHITE);
        Tube.Vid v = s.vid();
        hitIn(x, y, cw, ch, () -> openVideo(v, -1));
        return y + ch;
    }

    // ------------------------------------------------------------------ сетка карточек
    private int grid(GuiGraphics g, Feed f, int x0, int y, int cw, int mx, int my) {
        f.poll();
        if (f.vids.isEmpty()) {
            if (f.error != null) return errorBox(g, x0, y, cw, f.error, () -> f.load());
            if (f.loaded) return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.no_results"));
            return skeletonGrid(g, x0, y, cw);
        }
        return cards(g, f.vids, x0, y, cw, mx, my, f.pending != null, () -> f.load(), f.more != null);
    }

    /** Сетка видео; если до конца близко и есть продолжение — подгружаем. */
    private int cards(GuiGraphics g, List<Tube.Vid> vids, int x0, int y, int cw, int mx, int my, boolean loadingMore,
                      Runnable more, boolean hasMore) {
        int cols = Math.max(1, (cw + GAP) / (MIN_CARD + GAP));
        int cardW = (cw - (cols - 1) * GAP) / cols;
        int th = cardW * 9 / 16;
        int cardH = th + 46;
        for (int i = 0; i < vids.size(); i++) {
            int col = i % cols, row = i / cols;
            int x = x0 + col * (cardW + GAP), cy = y + row * (cardH + 6);
            if (cy > h || cy + cardH < TOP) continue;
            card(g, vids.get(i), x, cy, cardW, th, mx, my, i);
        }
        int rows = (vids.size() + cols - 1) / cols;
        int end = y + rows * (cardH + 6);
        if (hasMore && end - h < 220 && !loadingMore) more.run();
        if (loadingMore) {
            spinner(g, x0 + cw / 2, end + 10, Theme.TEXT3);
            end += 24;
        }
        return end + 4;
    }

    private void card(GuiGraphics g, Tube.Vid v, int x, int y, int cw, int th, int mx, int my, int salt) {
        boolean over = in(x, y, cw, th + 42, mx, my) && my >= TOP;
        if (!v.shorts()) hoverPrefetch(v, over);
        float hv = Anim.hover(x, y, 67, over);
        if (hv > 0.02F) rect(g, x - 3, y - 3, cw + 6, th + 46, 4, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
        thumb(g, v, x, y, cw, th, Theme.mix(Theme.BG, Theme.HOVER | 0xFF000000, (Theme.HOVER >>> 24) / 255F * hv));
        int ty = y + th + 4;
        List<String> lines = wrap(title(v), cw, 2, false);
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), x, ty + i * 10, Theme.TEXT, false, cw);
        ty += 21;
        text(g, v.channel() != null ? v.channel() : "", x, ty, Theme.TEXT2, false, cw);
        text(g, meta(v), x, ty + 10, Theme.TEXT3, false, cw);
        hitIn(x, y, cw, th + 42, () -> {
            if (v.shorts()) openShorts(List.of(v), 0);
            else openVideo(v, -1);
        });
    }

    // ------------------------------------------------------------------ предзагрузка при наведении
    private String hoverId;
    private long hoverSince;

    /** Курсор задержался на видео ~0,3 с — страница видео грузится заранее, клик открывает почти сразу. */
    private void hoverPrefetch(Tube.Vid v, boolean over) {
        if (!over || v == null || v.id() == null || v.live()) return;
        long now = System.nanoTime();
        if (!v.id().equals(hoverId)) {
            hoverId = v.id();
            hoverSince = now;
        } else if (now - hoverSince > 300_000_000L) {
            hoverSince = Long.MAX_VALUE / 2;      // один раз за наведение
            Tube.prefetch(v.url());
        }
    }

    /** Название; у импортированных из Takeout оно подгружается не сразу. */
    static String title(Tube.Vid v) {
        String t = v != null ? v.title() : null;
        return t == null || t.isEmpty() ? tr("os.retrotech.tube.untitled") : t;
    }

    private static String meta(Tube.Vid v) {
        StringBuilder sb = new StringBuilder();
        if (v.views() >= 0) sb.append(tr(v.live() ? "os.retrotech.tube.watching" : "os.retrotech.tube.views", count(v.views())));
        if (v.ago() != null && !v.ago().isEmpty() && !v.live()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(v.ago());
        }
        return sb.toString();
    }

    /** Обложка: пока грузится — мерцающая заглушка, потом плавно проявляется; длительность и прогресс просмотра. */
    private void thumb(GuiGraphics g, Tube.Vid v, int x, int y, int tw, int th, int bg) {
        ResourceLocation tex = Thumbs.get(v.thumb(), false);
        if (tex == null) {
            skeleton(g, x, y, tw, th, 3);
        } else {
            float a = Math.min(1, (System.nanoTime() - Thumbs.readyAt(v.thumb())) / 1e9F / 0.25F);
            if (a < 1) skeleton(g, x, y, tw, th, 3);
            tint(1, 1, 1, a);
            blit(g, tex, x, y, tw, th, 0, 0, 320, 180, 320, 180);
            untint();
            roundCorners(g, x, y, tw, th, bg);
        }
        String badge = v.live() ? tr("os.retrotech.tube.live") : v.seconds() > 0 ? time(v.seconds()) : null;
        if (badge != null) {
            int bw = OsDraw.width(badge, v.live()) + 6;
            rect(g, x + tw - bw - 3, y + th - 12, bw, 10, 2, v.live() ? RED : 0xCC000000);
            text(g, badge, x + tw - bw, y + th - 11, Theme.WHITE, v.live(), bw);
        }
        long pos = watchedMs(v.id());
        if (pos > 0 && v.seconds() > 0) {
            float k = Math.min(1, pos / (v.seconds() * 1000F));
            fill(g, x, y + th - 2, tw, 2, 0x66FFFFFF);
            fill(g, x, y + th - 2, Math.max(2, Math.round(tw * k)), 2, RED);
        }
    }

    private static long watchedMs(String id) {
        for (TubeStore.Seen s : TubeStore.history()) if (s.vid().id().equals(id)) return s.posMs();
        return 0;
    }

    private static void skeleton(GuiGraphics g, int x, int y, int w, int h, int r) {
        rect(g, x, y, w, h, r, Theme.CONTROL);
        // блик пробегает слева направо
        float t = (System.nanoTime() / 1e9F) % 1.4F / 1.4F;
        int sx = x - 30 + Math.round((w + 60) * t);
        for (int i = 0; i < 24; i++) {
            int px = sx + i;
            if (px < x + 1 || px >= x + w - 1) continue;
            int a = (int) (0x18 * Math.sin(Math.PI * i / 24));
            fill(g, px, y + 1, 1, h - 2, Theme.alpha(Theme.WHITE, a));
        }
    }

    private int skeletonGrid(GuiGraphics g, int x0, int y, int cw) {
        int cols = Math.max(1, (cw + GAP) / (MIN_CARD + GAP));
        int cardW = (cw - (cols - 1) * GAP) / cols, th = cardW * 9 / 16;
        for (int i = 0; i < cols * 2; i++) {
            int x = x0 + (i % cols) * (cardW + GAP), cy = y + (i / cols) * (th + 52);
            skeleton(g, x, cy, cardW, th, 3);
            skeleton(g, x, cy + th + 5, cardW - 10, 7, 2);
            skeleton(g, x, cy + th + 16, cardW / 2, 7, 2);
        }
        return y + 2 * (th + 52);
    }

    private int emptyBox(GuiGraphics g, int x0, int y, int cw, String msg) {
        glyph(g, OsAtlas.G_TV, x0 + cw / 2 - 4, y + 20, Theme.TEXT3, 2);
        textCentered(g, msg, x0 + cw / 2, y + 44, Theme.TEXT2, false, cw - 10);
        return y + 70;
    }

    private int errorBox(GuiGraphics g, int x0, int y, int cw, String reason, Runnable retry) {
        int cx = x0 + cw / 2;
        glyph(g, OsAtlas.G_TV, cx - 9, y + 18, Theme.TEXT3, 2);
        textCentered(g, tr("os.retrotech.tube.err.title"), cx, y + 42, Theme.TEXT, true, cw - 10);
        textCentered(g, tr(whyKey(reason)), cx, y + 54, Theme.TEXT2, false, cw - 10);
        if (reason.equals("bot")) textCentered(g, tr("os.retrotech.tube.err.later"), cx, y + 64, Theme.TEXT3, false, cw - 10);
        String label = tr("os.retrotech.tube.retry");
        int bw = Ui.buttonWidth(label, null);
        int by = y + 78;
        Ui.button(g, cx - bw / 2, by, label, null, true, RED, in(cx - bw / 2, by, bw, Ui.BTN_H, lastMx, lastMy));
        hitIn(cx - bw / 2, by, bw, Ui.BTN_H, retry);
        return by + 24;
    }

    // ------------------------------------------------------------------ поиск
    private int search(GuiGraphics g, int y0, int mx, int my) {
        int x0 = cx0(), cw = cw();
        Feed f = searchFeed(query);
        if (!f.loaded && f.pending == null && f.error == null) f.load();
        f.poll();
        int y = y0 + 4;
        if (f.suggestion != null && !f.suggestion.isEmpty()) {
            String s = tr("os.retrotech.tube.did_you_mean", f.suggestion);
            boolean over = in(x0, y, OsDraw.width(s, false), 10, mx, my);
            text(g, s, x0, y, over ? RED : Theme.TEXT2, false, cw);
            String sug = f.suggestion;
            hitIn(x0, y, cw, 10, () -> submit(sug));
            y += 14;
        }
        if (!f.chans.isEmpty()) {
            text(g, tr("os.retrotech.tube.channels"), x0, y, Theme.TEXT, true, cw);
            y += 13;
            int cardW = 84, n = Math.max(1, Math.min(f.chans.size(), (cw + 6) / (cardW + 6)));
            for (int i = 0; i < n; i++) {
                Tube.Chan c = f.chans.get(i);
                int x = x0 + i * (cardW + 6);
                boolean over = in(x, y, cardW, 66, mx, my);
                float hv = Anim.hover(x, y, 68, over);
                rect(g, x, y, cardW, 66, 4, Theme.mix(Theme.BG2, Theme.CONTROL, hv));
                avatar(g, c.avatar(), c.name(), x + cardW / 2 - 14, y + 6, 28);
                textCentered(g, c.name(), x + cardW / 2, y + 38, Theme.TEXT, true, cardW - 6);
                if (c.subs() >= 0) textCentered(g, tr("os.retrotech.tube.subs_count", count(c.subs())), x + cardW / 2, y + 50, Theme.TEXT3, false, cardW - 6);
                String url = c.url();
                hitIn(x, y, cardW, 66, () -> openChannel(url));
            }
            y += 76;
        }
        if (!f.lists.isEmpty()) {
            text(g, tr("os.retrotech.tube.playlists"), x0, y, Theme.TEXT, true, cw);
            y += 13;
            y = plistRow(g, f.lists, x0, y, cw, mx, my) + 8;
        }
        if (!f.chans.isEmpty() || !f.lists.isEmpty()) {
            text(g, tr("os.retrotech.tube.videos"), x0, y, Theme.TEXT, true, cw);
            y += 13;
        }
        return grid(g, f, x0, y, cw, mx, my) - y0;
    }

    // ------------------------------------------------------------------ страница видео
    private int watch(GuiGraphics g, int y0, int mx, int my) {
        int x0 = cx0(), cw = cw();
        boolean wide = cw >= 290;
        int relW = wide ? Math.max(118, Math.min(170, cw * 34 / 100)) : 0;
        int pw = wide ? cw - relW - 10 : cw;
        int ph = pw * 9 / 16;
        int y = y0 + 4;
        player(g, x0, y, pw, ph, mx, my, false);
        int iy = y + ph + 6;
        Tube.Vid v = session.vid();
        Tube.Video video = session.video();
        if (v != null) iy = info(g, v, video, x0, iy, pw, mx, my);
        if (video != null && wide) iy = commentsSection(g, video.vid().url(), x0, iy + 4, pw, mx, my);
        int bottom = iy;
        if (video != null) {
            int ry = wide ? y : iy + 6;
            int rx = wide ? x0 + pw + 10 : x0;
            int rw = wide ? relW : cw;
            if (queue != null) ry = queuePanel(g, rx, ry, rw, mx, my) + 8;
            text(g, tr("os.retrotech.tube.up_next"), rx, ry, Theme.TEXT, true, rw);
            ry += 13;
            int rowH = wide ? 42 : 46;
            for (int i = 0; i < video.related().size() && i < 20; i++) {
                if (ry > h + 40) {
                    ry += rowH;
                    continue;
                }
                ry = relatedRow(g, video.related().get(i), rx, ry, rw, mx, my) + 4;
            }
            bottom = Math.max(bottom, ry);
            if (!wide) bottom = commentsSection(g, video.vid().url(), x0, bottom + 6, cw, mx, my);
        } else if (session.phase() == TubeSession.Phase.LOADING && v != null) {
            bottom = Math.max(bottom, y + ph + 60);
        }
        return bottom + 6 - y0;
    }

    private int relatedRow(GuiGraphics g, Tube.Vid v, int x, int y, int rw, int mx, int my) {
        int tw = rw >= 220 ? 96 : 64, th = tw * 9 / 16;
        boolean over = in(x, y, rw, th, mx, my) && my >= TOP;
        hoverPrefetch(v, over);
        float hv = Anim.hover(x, y, 69, over);
        if (hv > 0.02F) rect(g, x - 2, y - 2, rw + 4, th + 4, 3, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
        thumb(g, v, x, y, tw, th, Theme.BG);
        int tx = x + tw + 5, tw2 = rw - tw - 5;
        List<String> lines = wrap(title(v), tw2, 2, false);
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), tx, y + i * 10, Theme.TEXT, false, tw2);
        text(g, v.channel() != null ? v.channel() : "", tx, y + 21, Theme.TEXT2, false, tw2);
        if (th >= 40) text(g, meta(v), tx, y + 31, Theme.TEXT3, false, tw2);
        hitIn(x, y, rw, th, () -> openVideo(v, -1));
        return y + Math.max(th, 30);
    }

    /** Название, канал с подпиской, «Позже», лайки, описание. */
    private int info(GuiGraphics g, Tube.Vid v, Tube.Video video, int x, int y, int pw, int mx, int my) {
        List<String> title = wrap(title(v), pw, 2, true);
        for (int i = 0; i < title.size(); i++) text(g, title.get(i), x, y + i * 10, Theme.TEXT, true, pw);
        y += title.size() * 10 + 2;
        text(g, meta(v), x, y, Theme.TEXT3, false, pw);
        y += 13;
        // канал
        avatar(g, v.avatar(), v.channel(), x, y, 18);
        int nx = x + 23;
        boolean overName = in(x, y, Math.min(pw / 2, OsDraw.width(v.channel() != null ? v.channel() : "", true) + 24), 18, mx, my);
        text(g, v.channel() != null ? v.channel() : "", nx, y + 1, overName ? RED : Theme.TEXT, true, pw / 2 - 26);
        if (video != null && video.subs() >= 0) text(g, tr("os.retrotech.tube.subs_count", count(video.subs())), nx, y + 10, Theme.TEXT3, false, pw / 2 - 26);
        String curl = v.channelUrl();
        hitIn(x, y, Math.min(pw / 2, OsDraw.width(v.channel() != null ? v.channel() : "", true) + 24), 18, () -> openChannel(curl));
        // кнопки справа: лайки, позже, подписка
        int bx = x + pw;
        boolean subd = TubeStore.subscribed(curl);
        String subL = tr(subd ? "os.retrotech.tube.subscribed" : "os.retrotech.tube.subscribe");
        int sw = Ui.buttonWidth(subL, null);
        bx -= sw;
        boolean overSub = in(bx, y + 2, sw, Ui.BTN_H, mx, my);
        Ui.button(g, bx, y + 2, subL, null, !subd, subd ? Theme.CONTROL : RED, overSub);
        hitIn(bx, y + 2, sw, Ui.BTN_H, () -> {
            os.click();
            TubeStore.toggleSub(curl, v.channel(), v.avatar());
        });
        y += 22;
        // второй ряд: лайки, «Сохранить в…», «Позже»
        int bx2 = x;
        if (video != null && video.likes() > 0) {
            String likes = count(video.likes());
            int kw = Ui.buttonWidth(likes, OsAtlas.G_THUMB);
            Ui.button(g, bx2, y, likes, OsAtlas.G_THUMB, false, 0, false);
            bx2 += kw + 4;
        }
        boolean saved = inAnyPlaylist(v.id());
        String saveL = tr(saved ? "os.retrotech.tube.later_added" : "os.retrotech.tube.save");
        int lw = Ui.buttonWidth(saveL, OsAtlas.G_PLUS);
        if (bx2 + lw <= x + pw) {
            Ui.button(g, bx2, y, saveL, saved ? OsAtlas.G_CHECK : OsAtlas.G_PLUS, false, 0, in(bx2, y, lw, Ui.BTN_H, mx, my) || savePopover);
            int sx = bx2, sy = y;
            hitIn(bx2, y, lw, Ui.BTN_H, () -> {
                os.click();
                savePopover = !savePopover;
                saveAnchor = new int[] {sx, sy + Ui.BTN_H + 2};
                saveVid = v;
            });
            bx2 += lw + 4;
        }
        boolean later = TubeStore.inLater(v.id());
        String laterL = tr("os.retrotech.tube.later_add");
        int tw3 = Ui.buttonWidth(laterL, later ? OsAtlas.G_CHECK : OsAtlas.G_CLOCK);
        if (bx2 + tw3 <= x + pw) {
            Ui.button(g, bx2, y, laterL, later ? OsAtlas.G_CHECK : OsAtlas.G_CLOCK, false, 0, in(bx2, y, tw3, Ui.BTN_H, mx, my));
            hitIn(bx2, y, tw3, Ui.BTN_H, () -> {
                os.click();
                TubeStore.toggleLater(v);
            });
        }
        y += 20;
        // описание
        if (video != null && video.description() != null && !video.description().isBlank()) {
            List<String> lines = wrapText(video.description(), pw - 12, descOpen ? 40 : 3);
            int dh = lines.size() * 10 + 10 + 11;
            boolean over = in(x, y, pw, dh, mx, my) && my >= TOP;
            rect(g, x, y, pw, dh, 4, over ? Theme.CONTROL : Theme.BG2);
            hitIn(x, y, pw, dh, () -> descOpen = !descOpen);
            for (int i = 0; i < lines.size(); i++) richLine(g, lines.get(i), x + 6, y + 6 + i * 10, Theme.TEXT, mx, my);   // таймкоды кликабельны
            text(g, tr(descOpen ? "os.retrotech.tube.less" : "os.retrotech.tube.more"), x + 6, y + dh - 13, Theme.TEXT, true, pw - 12);
            y += dh + 4;
        }
        return y;
    }

    // ------------------------------------------------------------------ проигрыватель
    private void player(GuiGraphics g, int px, int py, int pw, int ph, int mx, int my, boolean fullscreen) {
        int r = fullscreen ? 0 : 4;
        rect(g, px, py, pw, ph, r, 0xFF000000);
        boolean over = in(px, py, pw, ph, mx, my) && (fullscreen || my >= TOP);
        Tube.Vid v = session.vid();
        ResourceLocation tex = session.frame();
        if (tex != null) {
            int fw = session.frameW(), fh = session.frameH();
            float k = Math.min(pw / (float) fw, ph / (float) fh);
            int dw = Math.round(fw * k), dh = Math.round(fh * k);
            blit(g, tex, px + (pw - dw) / 2, py + (ph - dh) / 2, dw, dh, 0, 0, fw, fh, fw, fh);
        } else if (v != null) {                           // пока нет кадра — обложка, притемнённая
            ResourceLocation t = Thumbs.get(v.thumb(), false);
            if (t != null) {
                tint(0.45F, 0.45F, 0.45F, 1);
                blit(g, t, px, py, pw, ph, 0, 0, 320, 180, 320, 180);
                untint();
            }
        }
        if (!fullscreen) roundCorners(g, px, py, pw, ph, Theme.BG);

        if (session.phase() == TubeSession.Phase.ERROR) {
            fill(g, px, py, pw, ph, 0xB0000000);
            errorOverlay(g, px, py, pw, ph);
            return;
        }
        boolean idle = (System.nanoTime() - lastMove) / 1e9F > 2.2F;
        boolean show = session.paused() || session.ended() || dragging == 1 || qualityMenu || ccMenu || (over && !(fullscreen && idle));
        float a = Anim.value(Anim.key(px, py, 70), show ? 1 : 0, show ? 1.4F : 0.6F);
        if (session.buffering()) spinner(g, px + pw / 2, py + ph / 2, 0xE6FFFFFF);
        else if (session.paused() && !session.ended()) {
            disc(g, px + pw / 2 - 15, py + ph / 2 - 15, 30, 0x99000000);
            glyph(g, OsAtlas.G_PLAY, px + pw / 2 - 5, py + ph / 2 - 7, Theme.WHITE, 2);
        }
        captions(g, px, py, pw, ph, a);
        volumeOsd(g, px, py, pw);
        if (session.ended()) endScreen(g, px, py, pw, ph, mx, my);

        // клик по видео — пауза, двойной — во весь экран
        hitIn0(px, py, pw, ph - (a > 0.3F ? 22 : 0), () -> {
            long now = System.nanoTime();
            if (now - lastPlayerClick < 350_000_000L) {
                toggleFull();
                lastPlayerClick = 0;
                return;
            }
            lastPlayerClick = now;
            session.toggle();
        }, fullscreen);
        if (a < 0.02F) return;
        controls(g, px, py, pw, ph, mx, my, a, fullscreen);
    }

    private void controls(GuiGraphics g, int px, int py, int pw, int ph, int mx, int my, float a, boolean fullscreen) {
        fade = a;
        try {
            for (int i = 0; i < 22; i++) fill(g, px, py + ph - 22 + i, pw, 1, (int) (i * 7.5F) << 24);   // затемнение снизу
            long dur = session.durationMs(), pos = session.positionMs();
            int bx = px + 8, bw = pw - 16, by = py + ph - 19;
            boolean overBar = in(bx - 2, by - 4, bw + 4, 9, mx, my) || dragging == 1;
            float hb = Anim.hover(bx, by, 71, overBar);
            float played = dragging == 1 ? seekFrac : dur > 0 ? Math.min(1, pos / (float) dur) : 0;
            int barH = 2 + Math.round(hb);
            fill(g, bx, by - (barH - 2), bw, barH, 0x50FFFFFF);
            fill(g, bx, by - (barH - 2), Math.round(bw * Math.max(played, session.buffered())), barH, 0x60FFFFFF);
            fill(g, bx, by - (barH - 2), Math.round(bw * played), barH, RED);
            if (hb > 0.05F) disc(g, bx + Math.round(bw * played) - 3, by - 3, 7, Theme.alpha(RED, (int) (255 * hb)));
            if (overBar && dur > 0 && dragging != 1) {                 // время под мышью
                float f = Math.max(0, Math.min(1, (mx - bx) / (float) bw));
                String t = time(Math.round(dur * f / 1000F));
                int tw = OsDraw.width(t, false) + 6, tx = Math.max(px + 2, Math.min(px + pw - tw - 2, mx - tw / 2));
                rect(g, tx, by - 15, tw, 10, 2, 0xCC000000);
                text(g, t, tx + 3, by - 14, Theme.WHITE, false, tw);
            }
            hitIn0(bx - 2, by - 4, bw + 4, 9, () -> {
                dragging = 1;
                seekFrac = Math.max(0, Math.min(1, (lastMx - bx) / (float) bw));
                seekBar = new int[] {bx, bw};
            }, fullscreen);
            int ry = py + ph - 12;
            boolean overPlay = in(px + 5, ry - 2, 12, 11, mx, my);
            glyph(g, session.paused() || session.ended() ? OsAtlas.G_PLAY : OsAtlas.G_PAUSE, px + 8, ry, overPlay ? Theme.WHITE : 0xE6FFFFFF);
            hitIn0(px + 5, ry - 2, 12, 11, session::toggle, fullscreen);
            int tx = volume(g, px + 21, ry, px, py, mx, my, fullscreen, pw >= 160);
            String t = time(Math.round(pos / 1000F)) + " / " + (dur > 0 ? time(Math.round(dur / 1000F)) : "--:--");
            int room = px + pw - (session.captions().isEmpty() ? 64 : 88) - tx;      // справа — CC, качество, экран
            if (OsDraw.width(t, false) > room) t = time(Math.round(pos / 1000F));
            if (OsDraw.width(t, false) <= room) text(g, t, tx, ry, 0xE6FFFFFF, false, room);
            // справа: во весь экран, качество
            int ex = px + pw - 17;
            boolean overFull = in(ex - 2, ry - 2, 13, 12, mx, my);
            glyph(g, fullscreen ? OsAtlas.G_SHRINK : OsAtlas.G_EXPAND, ex, ry - 1, overFull ? Theme.WHITE : 0xD9FFFFFF);
            hitIn0(ex - 2, ry - 2, 13, 12, this::toggleFull, fullscreen);
            String q = session.currentQuality() + "p";
            int qw = OsDraw.width(q, true) + 6, qx = ex - qw - 6;
            boolean overQ = in(qx, ry - 2, qw, 11, mx, my);
            rect(g, qx, ry - 2, qw, 11, 2, overQ || qualityMenu ? 0x40FFFFFF : 0x26FFFFFF);
            text(g, q, qx + 3, ry, Theme.WHITE, true, qw);
            hitIn0(qx, ry - 2, qw, 11, () -> {
                qualityMenu = !qualityMenu;
                ccMenu = false;
            }, fullscreen);
            if (!session.captions().isEmpty()) {
                int cw2 = OsDraw.width("CC", true) + 6, ccx = qx - cw2 - 5;
                boolean on = session.caption() != null, overCC = in(ccx, ry - 2, cw2, 11, mx, my);
                rect(g, ccx, ry - 2, cw2, 11, 2, overCC || ccMenu ? 0x40FFFFFF : 0x26FFFFFF);
                text(g, "CC", ccx + 3, ry, Theme.WHITE, true, cw2);
                if (on) fill(g, ccx + 2, ry + 8, cw2 - 4, 1, RED);
                hitIn0(ccx, ry - 2, cw2, 11, () -> {
                    ccMenu = !ccMenu;
                    qualityMenu = false;
                }, fullscreen);
                if (ccMenu) ccPopup(g, ccx + cw2, ry - 6, mx, my, fullscreen);
            }
            if (qualityMenu) qualityPopup(g, qx + qw, ry - 6, mx, my, fullscreen);
        } finally {
            fade = 1;
        }
    }

    // ------------------------------------------------------------------ громкость
    private static com.retrotech.client.os.Sprite speakerIcon() {
        if (TubeStore.muted()) return OsAtlas.G_SPEAKER_X;
        return TubeStore.volume() < 50 ? OsAtlas.G_SPEAKER_1 : OsAtlas.G_SPEAKER;
    }

    private void toggleMute() {
        os.click();
        TubeStore.muted(!TubeStore.muted());
        volOsdAt = System.nanoTime();
    }

    private void nudgeVolume(int d) {
        int v = TubeStore.muted() ? 0 : TubeStore.volume();
        TubeStore.volume(v + d);
        if (TubeStore.volume() == 0) TubeStore.muted(true);
        volOsdAt = System.nanoTime();
    }

    /**
     * Значок звука и ползунок, который выезжает при наведении (как на YouTube). Возвращает x, где продолжать
     * (время). wide — места хватает, чтобы ползунок не прятать.
     */
    private int volume(GuiGraphics g, int x, int ry, int px, int py, int mx, int my, boolean fullscreen, boolean wide) {
        final int maxW = 40;
        boolean overArea = in(x - 2, ry - 3, 15 + Math.round((maxW + 6) * volOpen), 13, mx, my);
        float open = wide ? Anim.to(Anim.key(px, py, 72), overArea || dragging == 2, 1.6F) : 0;
        volOpen = open;
        boolean overIcon = in(x - 2, ry - 3, 13, 13, mx, my);
        glyph(g, speakerIcon(), x, ry, overIcon ? Theme.WHITE : 0xE6FFFFFF);
        hitIn0(x - 2, ry - 3, 13, 13, this::toggleMute, fullscreen);
        int sw = Math.round(maxW * open);
        volArea = new int[] {x - 2, ry - 3, 15 + (wide ? maxW + 6 : 0), 13};
        if (sw <= 1) return x + 14;
        int sx = x + 13, sy = ry + 3;
        float v = TubeStore.muted() ? 0 : TubeStore.volume() / 100F;
        int fadeA = (int) (255 * Math.min(1, open * 1.5F));
        fill(g, sx, sy, sw, 2, Theme.alpha(0x50FFFFFF, Math.min(0x50, fadeA)));
        fill(g, sx, sy, Math.round(sw * v), 2, Theme.alpha(Theme.WHITE, fadeA));
        if (open > 0.6F) disc(g, sx + Math.round(sw * v) - 3, sy - 2, 6, Theme.alpha(Theme.WHITE, fadeA));
        hitIn0(sx - 2, ry - 3, maxW + 4, 13, () -> {
            dragging = 2;
            volBar = new int[] {sx, maxW};
            TubeStore.volume(Math.round(Math.max(0, Math.min(1, (lastMx - sx) / (float) maxW)) * 100));
        }, fullscreen);
        return sx + sw + 6;
    }

    /** Подсказка с громкостью поверх видео (после клавиш, колеса, кнопки). */
    private void volumeOsd(GuiGraphics g, int px, int py, int pw) {
        float t = (System.nanoTime() - volOsdAt) / 1e9F;
        if (volOsdAt == 0 || t > 1.1F) return;
        float a = t < 0.8F ? 1 : 1 - (t - 0.8F) / 0.3F;
        String label = TubeStore.muted() ? "0%" : TubeStore.volume() + "%";
        int bw = OsDraw.width(label, true) + 26, bx = px + (pw - bw) / 2, by = py + 10;
        rect(g, bx, by, bw, 15, 4, Theme.alpha(0xB0000000, (int) (0xB0 * a)));
        glyph(g, speakerIcon(), bx + 6, by + 4, Theme.alpha(Theme.WHITE, (int) (255 * a)));
        text(g, label, bx + 19, by + 4, Theme.alpha(Theme.WHITE, (int) (255 * a)), true, bw);
    }

    // ------------------------------------------------------------------ мини-плеер
    /** Видео идёт, а мы ушли со страницы видео: оно продолжается в окошке в углу. */
    private boolean miniVisible() {
        return !full && view != View.WATCH && view != View.SHORTS && shortsPlaying == null && dialog == 0
                && session.phase() != TubeSession.Phase.IDLE && session.vid() != null;
    }

    private void expandMini() {
        if (session.vid() == null) return;
        os.click();
        pushBack();
        enter(View.WATCH, null, 0);
    }

    private void miniPlayer(GuiGraphics g, int mx, int my, float dt) {
        int areaX = side0() + 6, areaY = TOP + 6, areaW = w - areaX - 8, areaH = h - areaY - 8;
        int vw = Math.max(112, Math.min(168, areaW * 2 / 5)), vh = vw * 9 / 16;
        int cw = vw + 6, ch = vh + 6 + 20;
        if (areaW < cw || areaH < ch) return;
        float tx = (miniCorner & 1) == 1 ? areaX : areaX + areaW - cw;
        float ty = (miniCorner & 2) == 2 ? areaY : areaY + areaH - ch;
        if (Float.isNaN(miniX)) {                             // появляется — выезжает снизу
            miniX = tx;
            miniY = ty + 30;
        }
        if (!(dragging == 3 && miniMoved)) {
            float k = 1 - (float) Math.exp(-dt * 14);
            miniX += (tx - miniX) * k;
            miniY += (ty - miniY) * k;
            if (Math.abs(tx - miniX) < 0.3F && Math.abs(ty - miniY) < 0.3F) {
                miniX = tx;
                miniY = ty;
            }
        }
        int x = Math.round(Math.max(areaX - 4, Math.min(areaX + areaW - cw + 4, miniX)));
        int y = Math.round(Math.max(areaY - 4, Math.min(areaY + areaH - ch + 4, miniY)));
        miniRect = new int[] {x, y, cw, ch};
        boolean over = in(x, y, cw, ch, mx, my) || dragging == 3;
        g.pose().pushPose();
        g.pose().translate(0, 0, 40);
        shadow(g, x, y, cw, ch, 5, Theme.dark ? 0x70 : 0x30);
        rect(g, x, y, cw, ch, 5, Theme.dark ? 0xFF232326 : Theme.CARD);
        outline(g, x, y, cw, ch, 5, Theme.dark ? 0x1FFFFFFF : 0x14000000);
        int vx = x + 3, vy = y + 3;
        fill(g, vx, vy, vw, vh, 0xFF000000);
        Tube.Vid v = session.vid();
        ResourceLocation tex = session.frame();
        if (tex != null) {
            int fw = session.frameW(), fh = session.frameH();
            float k = Math.min(vw / (float) fw, vh / (float) fh);
            int dw = Math.round(fw * k), dh = Math.round(fh * k);
            blit(g, tex, vx + (vw - dw) / 2, vy + (vh - dh) / 2, dw, dh, 0, 0, fw, fh, fw, fh);
        } else {
            ResourceLocation t = Thumbs.get(v.thumb(), false);
            if (t != null) {
                tint(0.45F, 0.45F, 0.45F, 1);
                blit(g, t, vx, vy, vw, vh, 0, 0, 320, 180, 320, 180);
                untint();
            }
        }
        // прогресс по нижнему краю картинки
        long dur = session.durationMs(), pos = session.positionMs();
        float f = dur > 0 ? Math.min(1, pos / (float) dur) : 0;
        fill(g, vx, vy + vh - 2, vw, 2, 0x50FFFFFF);
        fill(g, vx, vy + vh - 2, Math.round(vw * f), 2, RED);
        // управление при наведении
        float a = Anim.to(Anim.key(9, 9, 76), over, 1.6F);
        boolean err = session.phase() == TubeSession.Phase.ERROR;
        if (session.buffering() && !err) spinner(g, vx + vw / 2, vy + vh / 2, 0xE6FFFFFF);
        List<Hit> local = new ArrayList<>();
        if (a > 0.02F || session.paused() || err) {
            float sa = Math.max(a, session.paused() || err ? 0.85F : 0);
            fill(g, vx, vy, vw, vh - 2, Theme.alpha(0x70000000, (int) (0x70 * sa)));
            int ca = (int) (255 * sa);
            if (err) textCentered(g, tr(whyKey(session.error() != null ? session.error() : "video")), vx + vw / 2, vy + vh / 2 - 4, Theme.alpha(Theme.WHITE, ca), false, vw - 8);
            else if (!session.buffering()) {
                int cx = vx + vw / 2, cy = vy + vh / 2;
                boolean overPlay = in(cx - 11, cy - 11, 22, 22, mx, my);
                disc(g, cx - 11, cy - 11, 22, Theme.alpha(overPlay ? 0x60FFFFFF : 0x33FFFFFF, (int) ((overPlay ? 0x60 : 0x33) * sa)));
                boolean play = session.paused() || session.ended();
                glyph(g, play ? OsAtlas.G_PLAY : OsAtlas.G_PAUSE, cx - (play ? 3 : 4), cy - 4, Theme.alpha(Theme.WHITE, ca));
                local.add(new Hit(cx - 11, cy - 11, 22, 22, session::toggle));
            }
            if (a > 0.02F) {
                int ia = (int) (255 * a);
                boolean overX = in(vx + vw - 15, vy + 2, 13, 13, mx, my);
                if (overX) rect(g, vx + vw - 15, vy + 2, 13, 13, 3, 0x40FFFFFF);
                glyph(g, OsAtlas.G_X, vx + vw - 12, vy + 5, Theme.alpha(Theme.WHITE, ia));
                local.add(new Hit(vx + vw - 15, vy + 2, 13, 13, () -> {
                    os.click();
                    session.stop();
                }));
                boolean overE = in(vx + 2, vy + 2, 14, 13, mx, my);
                if (overE) rect(g, vx + 2, vy + 2, 14, 13, 3, 0x40FFFFFF);
                glyph(g, OsAtlas.G_EXPAND, vx + 5, vy + 5, Theme.alpha(Theme.WHITE, ia));
                local.add(new Hit(vx + 2, vy + 2, 14, 13, this::expandMini));
                boolean overM = in(vx + vw - 17, vy + vh - 17, 15, 13, mx, my);
                if (overM) rect(g, vx + vw - 17, vy + vh - 17, 15, 13, 3, 0x40FFFFFF);
                glyph(g, speakerIcon(), vx + vw - 14, vy + vh - 14, Theme.alpha(Theme.WHITE, ia));
                local.add(new Hit(vx + vw - 17, vy + vh - 17, 15, 13, this::toggleMute));
            }
        }
        volumeOsd(g, vx, vy - 6, vw);
        // подпись: название и канал
        int ly = vy + vh + 3;
        text(g, title(v), x + 5, ly, Theme.TEXT, true, cw - 10);
        text(g, v.channel() != null ? v.channel() : "", x + 5, ly + 9, Theme.TEXT2, false, cw - 10);
        g.pose().popPose();
        // клики: кнопки, затем всё окошко (тянуть — переносит, щелчок — развернуть)
        for (Hit hh : local) topHits.add(hh);
        topHits.add(new Hit(x, y, cw, ch, () -> {
            dragging = 3;
            miniMoved = false;
            miniPressX = lastMx;
            miniPressY = lastMy;
            miniGrabX = lastMx - x;
            miniGrabY = lastMy - y;
            miniX = x;
            miniY = y;
        }));
    }

    private int[] seekBar = {0, 1};

    private void qualityPopup(GuiGraphics g, int right, int bottom, int mx, int my, boolean fullscreen) {
        List<Integer> qs = new ArrayList<>();
        for (int q : session.qualities()) if (q >= 144 && q <= 1080) qs.add(q);
        if (qs.isEmpty()) qs.add(session.currentQuality());
        int n = qs.size(), pw = 62, ph = n * 12 + 16, x = right - pw, y = bottom - ph;
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        rect(g, x, y, pw, ph, 3, 0xEE1C1C1E);
        text(g, tr("os.retrotech.tube.quality"), x + 6, y + 4, 0x99FFFFFF, true, pw - 8);
        for (int i = 0; i < n; i++) {
            int q = qs.get(n - 1 - i), ry = y + 14 + i * 12;
            boolean sel = q == session.currentQuality(), over = in(x + 2, ry, pw - 4, 12, mx, my);
            if (over) rect(g, x + 2, ry, pw - 4, 12, 2, 0x30FFFFFF);
            if (sel) glyph(g, OsAtlas.G_CHECK, x + 6, ry + 3, RED);
            text(g, q + "p" + (q >= 720 ? " HD" : ""), x + 16, ry + 2, Theme.WHITE, sel, pw - 18);
            hitTop0(x + 2, ry, pw - 4, 12, () -> {
                qualityMenu = false;
                if (q != session.currentQuality()) session.quality(q);
            }, fullscreen);
        }
        g.pose().popPose();
    }

    /** Досмотрели: «Далее через N», через 5 секунд — следующее видео. */
    private void endScreen(GuiGraphics g, int px, int py, int pw, int ph, int mx, int my) {
        Tube.Video video = session.video();
        Tube.Vid next = nextInQueue();
        if (next == null && (video == null || video.related().isEmpty())) return;
        if (endedAt == 0) endedAt = System.nanoTime();
        if (next == null) next = video.related().get(0);
        fill(g, px, py, pw, ph, 0xB0000000);
        float t = (System.nanoTime() - endedAt) / 1e9F;
        int left = Math.max(0, 5 - (int) t);
        int cx = px + pw / 2, cy = py + ph / 2;
        if (!autoplayCancelled) {
            textCentered(g, tr("os.retrotech.tube.next_in", left), cx, cy - 30, 0xCCFFFFFF, true, pw - 10);
            if (t >= 5) {
                playNext(next);
                return;
            }
        } else textCentered(g, tr("os.retrotech.tube.up_next"), cx, cy - 30, 0xCCFFFFFF, true, pw - 10);
        int tw = Math.min(120, pw / 2), th = tw * 9 / 16;
        thumb(g, next, cx - tw / 2, cy - 18, tw, th, 0xFF000000);
        textCentered(g, fit(title(next), pw - 20, true), cx, cy - 18 + th + 4, Theme.WHITE, true, pw - 20);
        // кольцо обратного отсчёта вокруг кнопки
        if (!autoplayCancelled) {
            float k = Math.min(1, t / 5);
            int segs = 24;
            for (int i = 0; i < Math.round(segs * k); i++) {
                double ang = -Math.PI / 2 + i * 2 * Math.PI / segs;
                fill(g, cx + (int) Math.round(Math.cos(ang) * 14) - 1, cy - 18 + th / 2 + (int) Math.round(Math.sin(ang) * 14) - 1, 2, 2, RED);
            }
            String cancel = tr("os.retrotech.tube.cancel");
            int bw = Ui.buttonWidth(cancel, null), by = cy - 18 + th + 16;
            if (by + Ui.BTN_H < py + ph - 4) {
                Ui.button(g, cx - bw / 2, by, cancel, null, false, 0, in(cx - bw / 2, by, bw, Ui.BTN_H, mx, my));
                hitIn0(cx - bw / 2, by, bw, Ui.BTN_H, () -> autoplayCancelled = true, full);
            }
        }
        Tube.Vid n = next;
        hitIn0(cx - tw / 2, cy - 18, tw, th, () -> playNext(n), full);
    }

    private static String whyKey(String reason) {
        return switch (reason) {
            case "bot" -> "os.retrotech.tube.err.bot";
            case "net" -> "os.retrotech.tube.err.net";
            case "locked" -> "os.retrotech.tube.err.locked";
            case "age" -> "os.retrotech.tube.err.age";
            default -> "os.retrotech.tube.err.video";
        };
    }

    /** Видео, которое YouTube не отдаёт без аккаунта (детское, 18+): предлагаем открыть его в обычном браузере. */
    private static boolean browserOnly(String reason) {
        return reason.equals("locked") || reason.equals("age");
    }

    private static void openInBrowser(Tube.Vid v) {
        if (v == null) return;
        try {
            net.minecraft.Util.getPlatform().openUri(v.url());
        } catch (Exception ignored) {
        }
    }

    private void errorOverlay(GuiGraphics g, int px, int py, int pw, int ph) {
        int cx = px + pw / 2, cy = py + ph / 2;
        String reason = session.error() != null ? session.error() : "video";
        String title = tr(browserOnly(reason) ? "os.retrotech.tube.err.locked_title" : "os.retrotech.tube.err.title");
        textCentered(g, title, cx, cy - 20, Theme.WHITE, true, pw - 10);
        textCentered(g, tr(whyKey(reason)), cx, cy - 8, 0xCCFFFFFF, false, pw - 10);
        Tube.Vid v = session.vid();
        String retry = tr("os.retrotech.tube.retry"), open = tr("os.retrotech.tube.open_browser");
        int rw = Ui.buttonWidth(retry, null), ow = Ui.buttonWidth(open, OsAtlas.G_GLOBE);
        int by = cy + 6;
        if (browserOnly(reason)) {
            boolean both = ow + rw + 6 <= pw - 12;
            int x = both ? cx - (ow + rw + 6) / 2 : cx - ow / 2;
            Ui.button(g, x, by, open, OsAtlas.G_GLOBE, true, RED, in(x, by, ow, Ui.BTN_H, lastMx, lastMy));
            hitIn0(x, by, ow, Ui.BTN_H, () -> openInBrowser(v), full);
            if (both) {
                int rx = x + ow + 6;
                Ui.button(g, rx, by, retry, null, false, 0, in(rx, by, rw, Ui.BTN_H, lastMx, lastMy));
                hitIn0(rx, by, rw, Ui.BTN_H, () -> {
                    if (v != null) session.open(v, session.positionMs());
                }, full);
            }
            return;
        }
        Ui.button(g, cx - rw / 2, by, retry, null, true, RED, in(cx - rw / 2, by, rw, Ui.BTN_H, lastMx, lastMy));
        hitIn0(cx - rw / 2, by, rw, Ui.BTN_H, () -> {
            if (v != null) session.open(v, session.positionMs());
        }, full);
    }

    /** Маленький (для строк списков). */
    static void spinnerSmall(GuiGraphics g, int cx, int cy, int color) {
        double t = System.nanoTime() / 1e9;
        for (int i = 0; i < 6; i++) {
            double ang = i * Math.PI / 3 + t * 5;
            int a = (int) (((i + (int) (t * 6)) % 6) / 6F * ((color >>> 24)));
            int x = cx + (int) Math.round(Math.cos(ang) * 4) - 1, y = cy + (int) Math.round(Math.sin(ang) * 4) - 1;
            fill(g, x, y, 2, 2, Theme.alpha(color, Math.max(0x30, a)));
        }
    }

    static void spinner(GuiGraphics g, int cx, int cy, int color) {
        double t = System.nanoTime() / 1e9;
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4 + t * 5;
            int a = (int) (((i + (int) (t * 8)) % 8) / 8F * ((color >>> 24))) ;
            int x = cx + (int) Math.round(Math.cos(ang) * 7) - 1, y = cy + (int) Math.round(Math.sin(ang) * 7) - 1;
            disc(g, x, y, 3, Theme.alpha(color, Math.max(0x30, a)));
        }
    }

    // ------------------------------------------------------------------ канал
    private int channel(GuiGraphics g, int y0, int mx, int my) {
        int x0 = cx0(), cw = cw();
        if (channelLoad != null && channelLoad.isDone()) {
            try {
                Tube.Channel more = channelLoad.join();
                if (channel != null && channel.url().equals(more.url()) && channelMore) {
                    List<Tube.Vid> all = new ArrayList<>(channel.vids());
                    all.addAll(more.vids());
                    channel = new Tube.Channel(channel.url(), channel.name(), channel.avatar(), channel.banner(), channel.subs(),
                            channel.description(), all, more.more(), channel.tabs());
                } else channel = more;
                TubeStore.refreshSub(channel.url(), channel.name(), channel.avatar());   // у импортированных подписок не было аватарки
            } catch (Exception e) {
                channelError = TubeSessionErrors.reason(e);
            }
            channelLoad = null;
            channelMore = false;
        }
        int y = y0 + 4;
        if (channel == null) {
            if (channelError != null) return errorBox(g, x0, y, cw, channelError, () -> openChannel(channelUrl)) - y0;
            skeleton(g, x0, y, 40, 40, 20);
            skeleton(g, x0 + 48, y + 8, 120, 9, 2);
            skeleton(g, x0 + 48, y + 22, 70, 7, 2);
            return skeletonGrid(g, x0, y + 56, cw) - y0;
        }
        Tube.Channel c = channel;
        avatar(g, c.avatar(), c.name(), x0, y, 40);
        textBig(g, c.name(), x0 + 48, y + 4, Theme.TEXT, 1, true, cw - 150);
        if (c.subs() >= 0) text(g, tr("os.retrotech.tube.subs_count", count(c.subs())), x0 + 48, y + 16, Theme.TEXT3, false, cw - 150);
        boolean subd = TubeStore.subscribed(c.url());
        String subL = tr(subd ? "os.retrotech.tube.subscribed" : "os.retrotech.tube.subscribe");
        int sw = Ui.buttonWidth(subL, null);
        int sx = x0 + 48;
        Ui.button(g, sx, y + 27, subL, null, !subd, subd ? Theme.CONTROL : RED, in(sx, y + 27, sw, Ui.BTN_H, mx, my));
        hitIn(sx, y + 27, sw, Ui.BTN_H, () -> {
            os.click();
            TubeStore.toggleSub(c.url(), c.name(), c.avatar());
        });
        y += 48;
        return channelTabs(g, c, x0, y, cw, mx, my) - y0;
    }

    private boolean channelMore;

    // ------------------------------------------------------------------ подписки, позже, история
    private int subs(GuiGraphics g, int y0, int mx, int my) {
        int x0 = cx0(), cw = cw();
        int y = y0 + 4;
        List<TubeStore.Sub> subs = TubeStore.subs();
        if (subs.isEmpty()) return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.empty.subs")) - y0;
        // круглые аватарки каналов
        int ax = x0;
        for (TubeStore.Sub s : subs) {
            if (ax + 34 > x0 + cw) break;
            boolean over = in(ax, y, 34, 44, mx, my);
            float hv = Anim.hover(ax, y, 72, over);
            if (hv > 0.02F) rect(g, ax, y, 34, 44, 3, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
            avatar(g, s.avatar(), s.name(), ax + 5, y + 3, 24);
            textCentered(g, s.name(), ax + 17, y + 31, Theme.TEXT2, false, 32);
            String url = s.url();
            hitIn(ax, y, 34, 44, () -> openChannel(url));
            ax += 38;
        }
        y += 52;
        if (subsFeed == null) {
            // новые видео подписок: первые страницы каналов, вперемешку
            subsFeed = new Feed("", false);
            subsFeed.loaded = false;
            List<CompletableFuture<Tube.Channel>> loads = new ArrayList<>();
            for (int i = 0; i < Math.min(8, subs.size()); i++) loads.add(Tube.channel(subs.get(i).url(), null));
            subsLoads = loads;
        }
        if (subsLoads != null && subsLoads.stream().allMatch(CompletableFuture::isDone)) {
            List<List<Tube.Vid>> lists = new ArrayList<>();
            for (CompletableFuture<Tube.Channel> f : subsLoads) {
                try {
                    lists.add(f.join().vids());
                } catch (Exception e) {
                    subsFeed.error = TubeSessionErrors.reason(e);
                }
            }
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (int i = 0; i < 30; i++) {
                for (List<Tube.Vid> l : lists) if (i < l.size() && seen.add(l.get(i).id())) subsFeed.vids.add(l.get(i));
            }
            subsFeed.loaded = true;
            subsLoads = null;
        }
        if (subsFeed.vids.isEmpty()) {
            if (subsFeed.loaded && subsFeed.error != null) return errorBox(g, x0, y, cw, subsFeed.error, () -> subsFeed = null) - y0;
            if (subsFeed.loaded) return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.no_results")) - y0;
            return skeletonGrid(g, x0, y, cw) - y0;
        }
        return cards(g, subsFeed.vids, x0, y, cw, mx, my, false, () -> {}, false) - y0;
    }

    private List<CompletableFuture<Tube.Channel>> subsLoads;

    private int later(GuiGraphics g, int y0, int mx, int my) {
        int x0 = cx0(), cw = cw();
        List<Tube.Vid> list = TubeStore.later();
        int y = y0 + 4;
        text(g, tr("os.retrotech.tube.later"), x0, y, Theme.TEXT, true, cw);
        y += 14;
        if (list.isEmpty()) return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.empty.later")) - y0;
        for (int i = 0; i < list.size(); i++) {
            Tube.Vid v = list.get(i);
            y = listRow(g, v, x0, y, cw, mx, my, () -> TubeStore.toggleLater(v)) + 6;
            if (i >= list.size()) break;
        }
        return y - y0;
    }

    private int history(GuiGraphics g, int y0, int mx, int my) {
        int x0 = cx0(), cw = cw();
        List<TubeStore.Seen> list = TubeStore.history();
        int y = y0 + 4;
        text(g, tr("os.retrotech.tube.history"), x0, y, Theme.TEXT, true, cw);
        if (!list.isEmpty()) {
            String clear = tr("os.retrotech.tube.clear");
            int bw = Ui.buttonWidth(clear, OsAtlas.G_TRASH);
            Ui.button(g, x0 + cw - bw, y - 2, clear, OsAtlas.G_TRASH, false, 0, in(x0 + cw - bw, y - 2, bw, Ui.BTN_H, mx, my));
            hitIn(x0 + cw - bw, y - 2, bw, Ui.BTN_H, TubeStore::clearHistory);
        }
        y += 16;
        if (list.isEmpty()) return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.empty.history")) - y0;
        for (TubeStore.Seen s : List.copyOf(list)) {
            Tube.Vid v = s.vid();
            y = listRow(g, v, x0, y, cw, mx, my, () -> TubeStore.forget(v.id())) + 6;
        }
        return y - y0;
    }

    private int listRow(GuiGraphics g, Tube.Vid v, int x, int y, int cw, int mx, int my, Runnable remove) {
        int tw = cw >= 300 ? 112 : 80, th = tw * 9 / 16;
        if (y > h || y + th < TOP) return y + th;
        boolean over = in(x, y, cw, th, mx, my) && my >= TOP;
        hoverPrefetch(v, over);
        float hv = Anim.hover(x, y, 73, over);
        if (hv > 0.02F) rect(g, x - 3, y - 3, cw + 6, th + 6, 4, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
        thumb(g, v, x, y, tw, th, Theme.BG);
        int tx = x + tw + 8, tw2 = cw - tw - 30;
        List<String> lines = wrap(title(v), tw2, 2, true);
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), tx, y + 2 + i * 10, Theme.TEXT, true, tw2);
        text(g, v.channel() != null ? v.channel() : "", tx, y + 24, Theme.TEXT2, false, tw2);
        text(g, meta(v), tx, y + 34, Theme.TEXT3, false, tw2);
        if (hv > 0.3F) {
            boolean overX = in(x + cw - 14, y + 2, 13, 13, mx, my);
            Ui.iconButton(g, OsAtlas.G_X, x + cw - 14, y + 2, 13, Theme.TEXT2, overX);
            hitIn(x + cw - 14, y + 2, 13, 13, () -> {
                os.click();
                remove.run();
            });
        }
        hitIn(x, y, cw, th, () -> openVideo(v, -1));
        return y + th;
    }


    // ================================================================== таймкоды в тексте
    private static final java.util.regex.Pattern STAMP = java.util.regex.Pattern.compile("(?<![\\d:])(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})(?![\\d:])");

    /** Строка текста, в которой таймкоды («12:30», «1:02:03») красные и перематывают видео. */
    private void richLine(GuiGraphics g, String line, int x, int y, int color, int mx, int my) {
        java.util.regex.Matcher m = STAMP.matcher(line);
        int cx = x, last = 0;
        boolean seekable = session.video() != null && view == View.WATCH;
        while (m.find()) {
            if (!seekable) break;
            String before = line.substring(last, m.start());
            if (!before.isEmpty()) cx += text(g, before, cx, y, color, false, 9999);
            String stamp = m.group();
            long ms = ((m.group(1) != null ? Long.parseLong(m.group(1)) : 0) * 3600 + Long.parseLong(m.group(2)) * 60 + Long.parseLong(m.group(3))) * 1000;
            int sw = OsDraw.width(stamp, false);
            boolean over = in(cx, y - 1, sw, 10, mx, my);
            text(g, stamp, cx, y, over ? RED_DARK : RED, false, 9999);
            if (over) fill(g, cx, y + 8, sw, 1, RED);
            hitIn(cx, y - 1, sw, 10, () -> {
                os.click();
                session.seek(ms);
                if (session.paused()) session.setPaused(false);
                scrollTarget = 0;                         // к видео
            });
            cx += sw;
            last = m.end();
        }
        if (last < line.length()) text(g, line.substring(last), cx, y, color, false, 9999);
    }

    // ================================================================== субтитры
    private boolean ccMenu;

    private void captions(GuiGraphics g, int px, int py, int pw, int ph, float controls) {
        String cue = session.cueText();
        if (cue == null) return;
        List<String> lines = new ArrayList<>();
        for (String part : cue.split("\n")) lines.addAll(wrap(part, Math.max(60, pw * 86 / 100), 2, false));
        while (lines.size() > 3) lines.remove(0);
        int lift = Math.round(18 * controls);
        int y = py + ph - 8 - lift - lines.size() * 10;
        for (String l : lines) {
            int lw = OsDraw.width(l, false) + 8, lx = px + (pw - lw) / 2;
            fill(g, lx, y - 1, lw, 10, 0xB8000000);
            text(g, l, lx + 4, y, Theme.WHITE, false, lw);
            y += 10;
        }
    }

    private void ccPopup(GuiGraphics g, int right, int bottom, int mx, int my, boolean fullscreen) {
        List<Tube.Caption> caps = session.captions();
        int n = Math.min(10, caps.size()) + 1, pw = 120, ph = n * 12 + 16, x = right - pw, y = bottom - ph;
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        rect(g, x, y, pw, ph, 3, 0xEE1C1C1E);
        text(g, tr("os.retrotech.tube.cc"), x + 6, y + 4, 0x99FFFFFF, true, pw - 8);
        for (int i = 0; i < n; i++) {
            Tube.Caption c = i == 0 ? null : caps.get(i - 1);
            int ry = y + 14 + i * 12;
            boolean sel = c == null ? session.caption() == null : c.equals(session.caption());
            if (in(x + 2, ry, pw - 4, 12, mx, my)) rect(g, x + 2, ry, pw - 4, 12, 2, 0x30FFFFFF);
            if (sel) glyph(g, OsAtlas.G_CHECK, x + 6, ry + 3, RED);
            String label = c == null ? tr("os.retrotech.tube.cc_off") : c.name() + (c.auto() ? " · " + tr("os.retrotech.tube.auto") : "");
            text(g, label, x + 16, ry + 2, Theme.WHITE, sel, pw - 20);
            hitTop0(x + 2, ry, pw - 4, 12, () -> {
                ccMenu = false;
                session.caption(c);
            }, fullscreen);
        }
        g.pose().popPose();
    }

    // ================================================================== комментарии
    private static final class Thread_ {
        final List<Tube.Comment> items = new ArrayList<>();
        Object more;
        CompletableFuture<Tube.Comments> load;
        boolean open, loaded;
    }

    private String commentsFor;
    private CompletableFuture<Tube.Comments> commentsLoad;
    private final List<Tube.Comment> comments = new ArrayList<>();
    private Object commentsMore;
    private int commentsCount = -1;
    private boolean commentsOff, commentsLoaded;
    private String commentsError;
    private final Map<Tube.Comment, Thread_> threads = new HashMap<>();
    private final java.util.Set<Tube.Comment> expanded = new java.util.HashSet<>();

    private void resetComments(String url) {
        commentsFor = url;
        commentsLoad = null;
        comments.clear();
        commentsMore = null;
        commentsCount = -1;
        commentsOff = false;
        commentsLoaded = false;
        commentsError = null;
        threads.clear();
        expanded.clear();
    }

    private void pollComments() {
        if (commentsLoad != null && commentsLoad.isDone()) {
            try {
                Tube.Comments c = commentsLoad.join();
                comments.addAll(c.items());
                commentsMore = c.more();
                if (!commentsLoaded) {
                    commentsCount = c.count();
                    commentsOff = c.disabled();
                }
                commentsLoaded = true;
            } catch (Exception e) {
                commentsError = TubeSessionErrors.reason(e);
            }
            commentsLoad = null;
        }
        for (Thread_ t : threads.values()) {
            if (t.load == null || !t.load.isDone()) continue;
            try {
                Tube.Comments c = t.load.join();
                t.items.addAll(c.items());
                t.more = c.more();
            } catch (Exception ignored) {
                // ответы не загрузились — кнопка останется
            }
            t.loaded = true;
            t.load = null;
        }
    }

    /** Блок комментариев: грузится, когда до него докрутили; подгружается дальше по мере прокрутки. */
    private int commentsSection(GuiGraphics g, String videoUrl, int x, int y, int w, int mx, int my) {
        if (videoUrl == null) return y;
        if (!videoUrl.equals(commentsFor)) resetComments(videoUrl);
        pollComments();
        if (!commentsLoaded && commentsLoad == null && commentsError == null && y < h + 80) commentsLoad = Tube.comments(videoUrl, null);
        String head = tr("os.retrotech.tube.comments") + (commentsCount > 0 ? " · " + count(commentsCount) : "");
        glyph(g, OsAtlas.G_COMMENT, x, y + 1, Theme.TEXT2);
        text(g, head, x + 13, y, Theme.TEXT, true, w - 14);
        y += 15;
        if (commentsError != null && comments.isEmpty()) {
            text(g, tr("os.retrotech.tube.err.title"), x, y, Theme.TEXT3, false, w);
            String retry = tr("os.retrotech.tube.retry");
            int rx = x + OsDraw.width(tr("os.retrotech.tube.err.title"), false) + 8;
            text(g, retry, rx, y, RED, true, w);
            hitIn(rx, y - 1, OsDraw.width(retry, true), 10, () -> commentsError = null);
            return y + 16;
        }
        if (commentsOff) {
            text(g, tr("os.retrotech.tube.comments_off"), x, y, Theme.TEXT3, false, w);
            return y + 16;
        }
        if (!commentsLoaded) {
            for (int i = 0; i < 3; i++) {
                skeleton(g, x, y, 16, 16, 8);
                skeleton(g, x + 22, y + 1, 60, 6, 2);
                skeleton(g, x + 22, y + 11, w - 40, 6, 2);
                y += 30;
            }
            return y;
        }
        for (Tube.Comment c : comments) {
            if (y > h + 30) {                       // ниже экрана — только высота (без отрисовки)
                y += commentHeight(c, w);
                continue;
            }
            y = commentRow(g, c, x, y, w, mx, my, false);
        }
        if (commentsMore != null) {
            if (commentsLoad == null && y < h + 160) commentsLoad = Tube.comments(videoUrl, commentsMore);
            if (commentsLoad != null) {
                spinner(g, x + w / 2, y + 8, Theme.TEXT3);
                y += 20;
            }
        }
        return y + 6;
    }

    private int commentLines(Tube.Comment c, int w, boolean reply) {
        int tw = w - (reply ? 12 : 16) - 6;
        return wrapText(c.text(), tw, expanded.contains(c) ? 60 : 4).size();
    }

    private int commentHeight(Tube.Comment c, int w) {
        int hgt = (c.pinned() ? 10 : 0) + 11 + commentLines(c, w, false) * 10 + 2 + 12 + 6;
        if (wrapText(c.text(), w - 22, 61).size() > 4) hgt += 10;
        if (c.replies() > 0) hgt += 12;
        return hgt;
    }

    private int commentRow(GuiGraphics g, Tube.Comment c, int x, int y, int w, int mx, int my, boolean reply) {
        int ad = reply ? 12 : 16;
        avatar(g, c.avatar(), c.author(), x, y, ad);
        int tx = x + ad + 6, tw = w - ad - 6;
        String curl = c.authorUrl();
        hitIn(x, y, ad, ad, () -> openChannel(curl));
        if (c.pinned()) {
            text(g, tr("os.retrotech.tube.pinned"), tx, y, Theme.TEXT3, false, tw);
            y += 10;
        }
        String author = c.author() != null ? c.author() : "";
        int aw = Math.min(tw - 60, OsDraw.width(author, true));
        if (c.owner()) pill(g, tx - 2, y - 1, aw + 4, 10, Theme.CONTROL2);
        text(g, author, tx, y, Theme.TEXT, true, tw - 60);
        if (c.ago() != null) text(g, c.ago(), tx + aw + 5, y, Theme.TEXT3, false, tw - aw - 5);
        y += 11;
        List<String> all = wrapText(c.text(), tw, 61);
        boolean open = expanded.contains(c);
        List<String> lines = open ? all : all.subList(0, Math.min(4, all.size()));
        for (String l : lines) {
            richLine(g, l, tx, y, Theme.TEXT, mx, my);
            y += 10;
        }
        if (all.size() > 4) {
            String more = tr(open ? "os.retrotech.tube.less" : "os.retrotech.tube.more");
            text(g, more, tx, y, Theme.TEXT2, true, tw);
            hitIn(tx, y - 1, OsDraw.width(more, true), 10, () -> {
                if (!expanded.remove(c)) expanded.add(c);
            });
            y += 10;
        }
        y += 2;
        glyph(g, OsAtlas.G_THUMB, tx, y, Theme.TEXT3);
        int lx = tx + 11;
        if (c.likes() > 0) lx += text(g, count(c.likes()), lx, y, Theme.TEXT3, false, 60) + 8;
        if (c.hearted()) glyph(g, OsAtlas.G_HEART, lx, y + 1, RED);
        y += 12;
        if (!reply && c.replies() > 0) {
            Thread_ t = threads.computeIfAbsent(c, k -> new Thread_());
            String label = t.open ? tr("os.retrotech.tube.hide_replies") : tr("os.retrotech.tube.replies", c.replies());
            glyph(g, t.open ? OsAtlas.G_CHEV_U : OsAtlas.G_CHEV_D, tx, y + 2, RED);
            int lw = text(g, label, tx + 10, y, RED, true, tw - 10);
            hitIn(tx - 2, y - 2, lw + 14, 12, () -> {
                t.open = !t.open;
                if (t.open && !t.loaded && t.load == null && c.repliesPage() != null) t.load = Tube.comments(commentsFor, c.repliesPage());
            });
            y += 12;
            if (t.open) {
                y += 2;
                for (Tube.Comment r : t.items) y = commentRow(g, r, tx, y, tw, mx, my, true);
                if (t.load != null) {
                    spinner(g, tx + 20, y + 6, Theme.TEXT3);
                    y += 16;
                } else if (t.more != null) {
                    String more = tr("os.retrotech.tube.more");
                    text(g, more, tx, y, RED, true, tw);
                    hitIn(tx, y - 1, OsDraw.width(more, true), 10, () -> t.load = Tube.comments(commentsFor, t.more));
                    y += 12;
                }
            }
        }
        return y + 6;
    }

    // ================================================================== очередь (плейлист)
    private List<Tube.Vid> queue;
    private int queueIdx;
    private String queueName;

    private void playQueue(List<Tube.Vid> list, int idx, String name) {
        if (list.isEmpty()) return;
        List<Tube.Vid> q = new ArrayList<>(list);
        idx = Math.max(0, Math.min(q.size() - 1, idx));
        openVideo0(q.get(idx), 0);
        queue = q;
        queueIdx = idx;
        queueName = name;
    }

    private Tube.Vid nextInQueue() {
        return queue != null && queueIdx + 1 < queue.size() ? queue.get(queueIdx + 1) : null;
    }

    private void playNext(Tube.Vid next) {
        if (queue != null && queueIdx + 1 < queue.size() && queue.get(queueIdx + 1) == next) {
            List<Tube.Vid> q = queue;
            int i = queueIdx + 1;
            String n = queueName;
            openVideo0(next, 0);
            queue = q;
            queueIdx = i;
            queueName = n;
        } else openVideo(next, 0);
    }

    private int queuePanel(GuiGraphics g, int x, int y, int w, int mx, int my) {
        int rows = Math.min(6, queue.size());
        int start = Math.max(0, Math.min(queueIdx - 1, queue.size() - rows));
        int ph = 24 + rows * 26;
        rect(g, x, y, w, ph, 4, Theme.BG2);
        text(g, queueName != null ? queueName : tr("os.retrotech.tube.playlists"), x + 6, y + 5, Theme.TEXT, true, w - 50);
        textRight(g, tr("os.retrotech.tube.queue", queueIdx + 1, queue.size()), x + w - 6, y + 5, Theme.TEXT3, false, 44);
        int ry = y + 18;
        for (int i = start; i < start + rows; i++) {
            Tube.Vid v = queue.get(i);
            boolean cur = i == queueIdx, over = in(x + 2, ry, w - 4, 24, mx, my) && my >= TOP;
            if (cur) rect(g, x + 2, ry, w - 4, 24, 3, Theme.alpha(RED, 0x22));
            else if (over) rect(g, x + 2, ry, w - 4, 24, 3, Theme.HOVER);
            textCentered(g, cur ? ">" : String.valueOf(i + 1), x + 9, ry + 8, cur ? RED : Theme.TEXT3, cur, 12);
            thumbSmall(g, v, x + 16, ry + 2, 36, 20);
            text(g, title(v), x + 56, ry + 3, Theme.TEXT, cur, w - 62);
            text(g, v.channel() != null ? v.channel() : "", x + 56, ry + 13, Theme.TEXT3, false, w - 62);
            int k = i;
            if (!cur) hitIn(x + 2, ry, w - 4, 24, () -> {
                List<Tube.Vid> q = queue;
                String n = queueName;
                openVideo0(q.get(k), 0);
                queue = q;
                queueIdx = k;
                queueName = n;
            });
            ry += 26;
        }
        return y + ph;
    }

    private void thumbSmall(GuiGraphics g, Tube.Vid v, int x, int y, int w, int h) {
        ResourceLocation t = Thumbs.get(v.thumb(), false);
        if (t == null) skeleton(g, x, y, w, h, 2);
        else blit(g, t, x, y, w, h, 0, 0, 320, 180, 320, 180);
    }

    // ================================================================== «Сохранить в…» и окно ввода названия
    private boolean savePopover;
    private int[] saveAnchor = {0, 0};
    private Tube.Vid saveVid;
    /** 0 — нет, 1 — новый плейлист, 2 — переименовать. */
    private int dialog;
    private final StringBuilder dialogText = new StringBuilder();
    private String dialogTarget;

    private boolean inAnyPlaylist(String id) {
        for (TubeStore.Own o : TubeStore.playlists()) if (TubeStore.inPlaylist(o.id, id)) return true;
        return false;
    }

    private void savePopover(GuiGraphics g, int mx, int my) {
        if (saveVid == null) return;
        List<TubeStore.Own> lists = TubeStore.playlists();
        int n = 1 + Math.min(8, lists.size()), pw = 150, ph = 16 + n * 13 + 16;
        int x = Math.min(w - pw - 4, saveAnchor[0]), y = Math.min(h - ph - 4, saveAnchor[1]);
        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        shadow(g, x, y, pw, ph, 3, Theme.dark ? 0x60 : 0x24);
        rect(g, x, y, pw, ph, 4, Theme.POPOVER);
        outline(g, x, y, pw, ph, 4, Theme.dark ? 0x26FFFFFF : 0x1A000000);
        text(g, tr("os.retrotech.tube.save_to"), x + 7, y + 5, Theme.TEXT, true, pw - 14);
        int ry = y + 17;
        for (int i = 0; i < n; i++) {
            boolean later = i == 0;
            TubeStore.Own o = later ? null : lists.get(i - 1);
            boolean on = later ? TubeStore.inLater(saveVid.id()) : TubeStore.inPlaylist(o.id, saveVid.id());
            boolean over = in(x + 3, ry, pw - 6, 13, mx, my);
            if (over) rect(g, x + 3, ry, pw - 6, 13, 2, Theme.HOVER);
            rect(g, x + 7, ry + 2, 9, 9, 2, on ? RED : Theme.CONTROL2);
            if (on) glyph(g, OsAtlas.G_CHECK, x + 8, ry + 3, Theme.WHITE);
            text(g, later ? tr("os.retrotech.tube.later") : o.name, x + 21, Ui.ty(ry, 13), Theme.TEXT, false, pw - 28);
            Tube.Vid v = saveVid;
            hitTop(x + 3, ry, pw - 6, 13, () -> {
                os.click();
                if (later) TubeStore.toggleLater(v);
                else TubeStore.togglePlaylist(o.id, v);
            });
            ry += 13;
        }
        fill(g, x + 6, ry + 1, pw - 12, 1, Theme.SEP);
        boolean overNew = in(x + 3, ry + 3, pw - 6, 13, mx, my);
        if (overNew) rect(g, x + 3, ry + 3, pw - 6, 13, 2, Theme.HOVER);
        glyph(g, OsAtlas.G_PLUS, x + 8, ry + 6, RED);
        text(g, tr("os.retrotech.tube.new_playlist"), x + 21, Ui.ty(ry + 3, 13), RED, true, pw - 28);
        hitTop(x + 3, ry + 3, pw - 6, 13, () -> openDialog(1, null));
        g.pose().popPose();
    }

    private void openDialog(int kind, String target) {
        savePopover = false;
        dialog = kind;
        dialogTarget = target;
        dialogText.setLength(0);
        if (kind == 1) dialogText.append(tr("os.retrotech.tube.my_playlist", TubeStore.playlists().size() + 1));
        if (kind == 2) {
            TubeStore.Own o = TubeStore.playlist(target);
            if (o != null) dialogText.append(o.name);
        }
    }

    private void confirmDialog() {
        String name = dialogText.toString().trim();
        if (name.isEmpty()) return;
        os.click();
        if (dialog == 1) {
            TubeStore.Own o = TubeStore.createPlaylist(name);
            if (saveVid != null && view == View.WATCH) TubeStore.togglePlaylist(o.id, saveVid);
        } else if (dialog == 2 && dialogTarget != null) {
            TubeStore.renamePlaylist(dialogTarget, name);
        }
        dialog = 0;
    }

    private void dialog(GuiGraphics g, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 150);
        fill(g, 0, 0, w, h, 0x66000000);
        int dw = Math.min(220, w - 20), dh = 74, x = (w - dw) / 2, y = (h - dh) / 2;
        shadow(g, x, y, dw, dh, 4, 0x50);
        rect(g, x, y, dw, dh, 5, Theme.POPOVER);
        text(g, tr(dialog == 1 ? "os.retrotech.tube.new_playlist" : "os.retrotech.tube.rename"), x + 10, y + 8, Theme.TEXT, true, dw - 20);
        int fx = x + 10, fy = y + 22, fw = dw - 20;
        pill(g, fx, fy, fw, 15, Theme.CARD);
        outline(g, fx - 1, fy - 1, fw + 2, 17, 7, Theme.alpha(RED, 0xB0));
        String t = dialogText.toString();
        if (t.isEmpty()) text(g, tr("os.retrotech.tube.playlist_name"), fx + 6, fy + 4, Theme.TEXT3, false, fw - 12);
        String vis = t;
        while (OsDraw.width(vis, false) > fw - 16 && vis.length() > 1) vis = vis.substring(1);
        int end = text(g, vis, fx + 6, fy + 4, Theme.TEXT, false, fw - 12);
        if ((System.nanoTime() / 500_000_000L) % 2 == 0) fill(g, fx + 7 + end, fy + 3, 1, 9, RED);
        String ok = tr(dialog == 1 ? "os.retrotech.tube.create" : "os.retrotech.tube.rename");
        String cancel = tr("os.retrotech.tube.cancel");
        int okW = Ui.buttonWidth(ok, null), cW = Ui.buttonWidth(cancel, null);
        int by = y + dh - 19, okX = x + dw - 10 - okW, cX = okX - 6 - cW;
        Ui.button(g, cX, by, cancel, null, false, 0, in(cX, by, cW, Ui.BTN_H, mx, my));
        Ui.button(g, okX, by, ok, null, true, RED, in(okX, by, okW, Ui.BTN_H, mx, my));
        topHits.add(new Hit(cX, by, cW, Ui.BTN_H, () -> dialog = 0));
        topHits.add(new Hit(okX, by, okW, Ui.BTN_H, this::confirmDialog));
        g.pose().popPose();
    }

    // ================================================================== Shorts
    private List<Tube.Vid> shortsList;           // свой список (полка на главной, канал) или null — общая лента
    private int shortsIdx;
    private String shortsPlaying;
    private long shortsAt, shortsWheelAt;
    private int shortsDir = 1;
    private boolean shortsComments;
    private float shortsCommentScroll;
    private int[] shortsPanel = {0, 0, 0, 0};
    private static final String SHORTS_QUERY = "minecraft";

    private Feed shortsFeed() {
        Feed f = feeds.computeIfAbsent("sh:" + SHORTS_QUERY, k -> new Feed(SHORTS_QUERY, false));
        f.shorts = true;
        return f;
    }

    private List<Tube.Vid> shortsItems() {
        if (shortsList != null) return shortsList;
        Feed f = shortsFeed();
        f.poll();
        if (!f.loaded && f.pending == null && f.error == null) f.load();
        return f.vids;
    }

    private void openShorts(List<Tube.Vid> list, int idx) {
        if (view != View.SHORTS) pushBack();
        os.click();
        enter(View.SHORTS, null, 0);
        shortsList = list != null ? new ArrayList<>(list) : null;
        shortsIdx = Math.max(0, idx);
        shortsPlaying = null;
        shortsComments = false;
    }

    private void shortsStep(int d) {
        List<Tube.Vid> items = shortsItems();
        int ni = shortsIdx + d;
        if (ni < 0 || ni >= items.size()) return;
        shortsIdx = ni;
        shortsDir = d;
        shortsAt = System.nanoTime();
        shortsCommentScroll = 0;
        if (shortsList == null && items.size() - ni < 4) shortsFeed().load();
    }

    private void shortsScroll(int mx, int my, double delta) {
        if (shortsComments && in(shortsPanel[0], shortsPanel[1], shortsPanel[2], shortsPanel[3], mx, my)) {
            shortsCommentScroll = Math.max(0, shortsCommentScroll - (float) delta * 30);
            return;
        }
        long now = System.nanoTime();
        if (now - shortsWheelAt < 280_000_000L) return;          // одно движение колеса — один ролик
        shortsWheelAt = now;
        shortsStep(delta < 0 ? 1 : -1);
    }

    private int shorts(GuiGraphics g, int mx, int my) {
        List<Tube.Vid> items = shortsItems();
        int x0 = side0(), aw = w - x0;
        if (items.isEmpty()) {
            Feed f = shortsList == null ? shortsFeed() : null;
            if (f != null && f.error != null) errorBox(g, x0 + 8, TOP + 20, aw - 16, f.error, () -> f.load());
            else spinner(g, x0 + aw / 2, h / 2, Theme.TEXT3);
            return 0;
        }
        if (shortsIdx >= items.size()) shortsIdx = items.size() - 1;
        Tube.Vid v = items.get(shortsIdx);
        if (!v.id().equals(shortsPlaying)) {
            shortsPlaying = v.id();
            session.open(v, 0, true);
        }
        int ph = h - TOP - 10, pw = ph * 9 / 16;
        int actW = 34;
        int panelW = shortsComments ? Math.min(210, aw - pw - actW - 26) : 0;
        boolean panelFits = panelW >= 130;
        int total = pw + 8 + actW + (shortsComments && panelFits ? 10 + panelW : 0);
        int px = x0 + Math.max(6, (aw - total) / 2), py = TOP + 4;
        // смена ролика: новый въезжает снизу (или сверху)
        float t = Math.min(1, (System.nanoTime() - shortsAt) / 1e9F / 0.24F);
        float k = 1 - Anim.easeOut(t);
        int dy = Math.round(k * ph * 0.35F * shortsDir);
        g.pose().pushPose();
        g.pose().translate(0, dy, 0);
        fade = 1 - k * 0.8F;
        try {
            shortsPlayer(g, v, px, py, pw, ph, mx, my);
        } finally {
            fade = 1;
            g.pose().popPose();
        }
        // кнопки справа
        int ax = px + pw + 8, ay = py + ph - 4;
        Tube.Video video = session.video();
        ay = shortsButton(g, ax, ay, OsAtlas.G_CHEV_D, null, mx, my, () -> shortsStep(1), shortsIdx + 1 < items.size());
        ay = shortsButton(g, ax, ay, OsAtlas.G_CHEV_U, null, mx, my, () -> shortsStep(-1), shortsIdx > 0);
        ay -= 8;
        boolean later = TubeStore.inLater(v.id());
        ay = shortsButton(g, ax, ay, later ? OsAtlas.G_CHECK : OsAtlas.G_CLOCK, null, mx, my, () -> TubeStore.toggleLater(v), true);
        ay = shortsButton(g, ax, ay, OsAtlas.G_COMMENT, commentsCount > 0 && v.url().equals(commentsFor) ? count(commentsCount) : null, mx, my,
                () -> shortsComments = !shortsComments, true);
        shortsButton(g, ax, ay, OsAtlas.G_THUMB, video != null && video.likes() > 0 ? count(video.likes()) : null, mx, my, () -> {}, true);
        // комментарии сбоку
        if (shortsComments && panelFits) {
            int cx = ax + actW + 10, cy = py;
            shortsPanel = new int[] {cx, cy, panelW, ph};
            rect(g, cx, cy, panelW, ph, 5, Theme.BG2);
            hit(cx, cy, panelW, ph, () -> {});
            int inner = commentsSection(g, v.url(), cx + 8, cy + 8 - Math.round(shortsCommentScroll), panelW - 16, mx, my);
            float max = Math.max(0, inner - (cy + ph - 8) + shortsCommentScroll);
            if (shortsCommentScroll > max) shortsCommentScroll = max;
            fill(g, cx, cy - 6, panelW, 6, Theme.BG);           // аккуратный верхний край под строкой поиска
        } else if (shortsComments) {
            // места сбоку нет — комментарии выезжают листом поверх нижней части ролика
            int sy = py + ph * 30 / 100, sh = ph - (sy - py);
            shortsPanel = new int[] {px, sy, pw, sh};
            g.pose().pushPose();
            g.pose().translate(0, 0, 40);
            rect(g, px, sy, pw, sh, 6, Theme.BG2);
            hit(px, sy, pw, sh, () -> {});             // клики по листу не ставят ролик на паузу
            int inner = commentsSection(g, v.url(), px + 6, sy + 8 - Math.round(shortsCommentScroll), pw - 12, mx, my);
            float max = Math.max(0, inner - (sy + sh - 8) + shortsCommentScroll);
            if (shortsCommentScroll > max) shortsCommentScroll = max;
            rect(g, px, sy, pw, 7, 6, Theme.BG2);
            pill(g, px + pw / 2 - 10, sy + 2, 20, 3, Theme.CONTROL2);
            g.pose().popPose();
            hit(px, sy, pw, 7, () -> shortsComments = false);
        } else shortsPanel = new int[] {0, 0, 0, 0};
        return 0;
    }

    private int shortsButton(GuiGraphics g, int x, int bottom, Sprite icon, String label, int mx, int my, Runnable action, boolean enabled) {
        int d = 28, y = bottom - d - (label != null ? 11 : 0);
        boolean over = enabled && in(x, y, d, d, mx, my);
        float hv = Anim.hover(x, y, 74, over);
        disc(g, x, y, d, enabled ? Theme.mix(Theme.CONTROL, Theme.CONTROL2, hv) : Theme.alpha(Theme.CONTROL, 0x60));
        glyph(g, icon, x + (d - icon.w()) / 2, y + (d - icon.h()) / 2, enabled ? Theme.TEXT : Theme.TEXT3);
        if (label != null) textCentered(g, label, x + d / 2, y + d + 2, Theme.TEXT2, false, 44);
        if (enabled) hit(x, y, d, d, () -> {
            os.click();
            action.run();
        });
        return y - 6;
    }

    private void shortsPlayer(GuiGraphics g, Tube.Vid v, int px, int py, int pw, int ph, int mx, int my) {
        rect(g, px, py, pw, ph, 6, 0xFF000000);
        ResourceLocation tex = session.frame();
        if (tex != null) {
            int fw = session.frameW(), fh = session.frameH();
            float k = Math.min(pw / (float) fw, ph / (float) fh);
            int dw = Math.round(fw * k), dh = Math.round(fh * k);
            blit(g, tex, px + (pw - dw) / 2, py + (ph - dh) / 2, dw, dh, 0, 0, fw, fh, fw, fh);
        } else {
            ResourceLocation t = Thumbs.get(v.thumb(), false);   // обложка 16:9 — берём середину
            if (t != null) {
                tint(0.55F, 0.55F, 0.55F, 1);
                int cropW = 180 * 9 / 16;
                blit(g, t, px, py, pw, ph, (320 - cropW) / 2, 0, cropW, 180, 320, 180);
                untint();
            }
        }
        roundCorners(g, px, py, pw, ph, Theme.BG);
        // низ: затемнение, канал, название, тонкая полоса прогресса
        for (int i = 0; i < 40; i++) fill(g, px, py + ph - 40 + i, pw, 1, (int) (i * 4.5F) << 24);
        int ty = py + ph - 30;
        avatar(g, v.avatar(), v.channel(), px + 6, ty - 2, 12);
        text(g, v.channel() != null ? v.channel() : "", px + 22, ty, Theme.WHITE, true, pw - 28);
        String curl = v.channelUrl();
        hit(px + 6, ty - 2, Math.min(pw - 12, 16 + OsDraw.width(v.channel() != null ? v.channel() : "", true)), 12, () -> openChannel(curl));
        text(g, title(v), px + 6, ty + 12, 0xE6FFFFFF, false, pw - 12);
        long dur = session.durationMs(), pos = session.positionMs();
        float f = dur > 0 ? Math.min(1, pos / (float) dur) : 0;
        fill(g, px + 3, py + ph - 3, pw - 6, 2, 0x40FFFFFF);
        fill(g, px + 3, py + ph - 3, Math.round((pw - 6) * f), 2, RED);
        if (session.buffering()) spinner(g, px + pw / 2, py + ph / 2, 0xE6FFFFFF);
        else if (session.paused()) {
            disc(g, px + pw / 2 - 15, py + ph / 2 - 15, 30, 0x99000000);
            glyph(g, OsAtlas.G_PLAY, px + pw / 2 - 5, py + ph / 2 - 7, Theme.WHITE, 2);
        }
        if (session.phase() == TubeSession.Phase.ERROR) {
            fill(g, px, py, pw, ph, 0xB0000000);
            textCentered(g, tr(whyKey(session.error() != null ? session.error() : "video")), px + pw / 2, py + ph / 2 - 4, Theme.WHITE, false, pw - 10);
        }
        // звук: кнопка в правом верхнем углу ролика
        boolean overMute = in(px + pw - 20, py + 5, 15, 13, mx, my);
        rect(g, px + pw - 20, py + 5, 15, 13, 3, overMute ? 0x80000000 : 0x50000000);
        glyph(g, speakerIcon(), px + pw - 17, py + 8, Theme.WHITE);
        volumeOsd(g, px, py + 16, pw);
        // перемотка щелчком по полосе, остальное — пауза
        hit(px, py, pw, ph - 40, session::toggle);
        hit(px + pw - 20, py + 5, 15, 13, this::toggleMute);
        hit(px, py + ph - 6, pw, 6, () -> {
            float k = Math.max(0, Math.min(1, (lastMx - px) / (float) pw));
            if (dur > 0) session.seek((long) (dur * k));
        });
    }

    /** Полка Shorts на главной: вертикальные карточки. */
    private int shortsShelf(GuiGraphics g, int x0, int y, int cw, int mx, int my) {
        List<Tube.Vid> items = shortsItems();
        glyph(g, OsAtlas.G_SHORTS, x0, y, RED);
        text(g, tr("os.retrotech.tube.shorts"), x0 + 11, y, Theme.TEXT, true, cw);
        y += 13;
        int sw = 66, sh = sw * 16 / 9, n = Math.max(1, (cw + 6) / (sw + 6));
        if (items.isEmpty()) {
            for (int i = 0; i < n; i++) skeleton(g, x0 + i * (sw + 6), y, sw, sh, 4);
            return y + sh + 12;
        }
        for (int i = 0; i < Math.min(n, items.size()); i++) {
            int x = x0 + i * (sw + 6);
            shortCard(g, items.get(i), x, y, sw, sh, mx, my, items, i);
        }
        return y + sh + 12;
    }

    private void shortCard(GuiGraphics g, Tube.Vid v, int x, int y, int sw, int sh, int mx, int my, List<Tube.Vid> list, int idx) {
        boolean over = in(x, y, sw, sh, mx, my) && my >= TOP;
        float hv = Anim.hover(x, y, 75, over);
        ResourceLocation t = Thumbs.get(v.thumb(), false);
        if (t == null) skeleton(g, x, y, sw, sh, 4);
        else {
            int cropW = 180 * 9 / 16;
            blit(g, t, x, y, sw, sh, (320 - cropW) / 2, 0, cropW, 180, 320, 180);
            roundCorners(g, x, y, sw, sh, Theme.BG);
        }
        for (int i = 0; i < 30; i++) fill(g, x, y + sh - 30 + i, sw, 1, (int) (i * 6F) << 24);
        List<String> lines = wrap(title(v), sw - 8, 2, false);
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), x + 4, y + sh - 24 + i * 10, Theme.WHITE, false, sw - 8);
        if (hv > 0.02F) outline(g, x, y, sw, sh, 4, Theme.alpha(RED, (int) (0xC0 * hv)));
        hitIn(x, y, sw, sh, () -> openShorts(list, idx));
    }

    // ================================================================== плейлисты
    private String playlistKey;                  // "own:<id>" или адрес плейлиста YouTube
    private Tube.PlaylistPage ytList;
    private CompletableFuture<Tube.PlaylistPage> ytLoad;
    private String ytError;

    private void openPlaylistKey(String key) {
        if (!key.equals(playlistKey)) {
            playlistKey = key;
            ytList = null;
            ytError = null;
            ytLoad = key.startsWith("own:") ? null : Tube.playlist(key, null);
        }
    }

    private void openPlaylist(String key) {
        go(View.PLAYLIST, key, true);
    }

    private int playlists(GuiGraphics g, int y0, int mx, int my) {
        int x0 = cx0(), cw = cw();
        int y = y0 + 4;
        text(g, tr("os.retrotech.tube.playlists"), x0, y, Theme.TEXT, true, cw);
        String nl = tr("os.retrotech.tube.new_playlist");
        int bw = Ui.buttonWidth(nl, OsAtlas.G_PLUS);
        Ui.button(g, x0 + cw - bw, y - 2, nl, OsAtlas.G_PLUS, true, RED, in(x0 + cw - bw, y - 2, bw, Ui.BTN_H, mx, my));
        hitIn(x0 + cw - bw, y - 2, bw, Ui.BTN_H, () -> {
            saveVid = null;
            openDialog(1, null);
        });
        y += 18;
        List<Object> all = new ArrayList<>(TubeStore.playlists());
        all.addAll(TubeStore.savedLists());
        if (all.isEmpty()) return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.empty.playlists")) - y0;
        int cols = Math.max(1, (cw + GAP) / (MIN_CARD + GAP));
        int cardW = (cw - (cols - 1) * GAP) / cols, th = cardW * 9 / 16, cardH = th + 30;
        for (int i = 0; i < all.size(); i++) {
            int x = x0 + (i % cols) * (cardW + GAP), cy = y + (i / cols) * (cardH + 6);
            if (cy > h || cy + cardH < TOP) continue;
            Object o = all.get(i);
            if (o instanceof TubeStore.Own own) {
                Tube.Vid first = own.vids.isEmpty() ? null : own.vids.get(0);
                plistCard(g, x, cy, cardW, th, own.name, tr("os.retrotech.tube.my"), first != null ? first.thumb() : null, own.vids.size(),
                        mx, my, () -> openPlaylist("own:" + own.id));
            } else if (o instanceof Tube.Plist p) {
                plistCard(g, x, cy, cardW, th, p.name(), p.channel(), p.thumb(), p.count(), mx, my, () -> openPlaylist(p.url()));
            }
        }
        return y + ((all.size() + cols - 1) / cols) * (cardH + 6) - y0;
    }

    /** Карточка плейлиста: «стопка» обложек, число видео. */
    private void plistCard(GuiGraphics g, int x, int y, int cw, int th, String name, String sub, String thumb, long n, int mx, int my, Runnable open) {
        boolean over = in(x, y, cw, th + 28, mx, my) && my >= TOP;
        float hv = Anim.hover(x, y, 76, over);
        rect(g, x + 6, y, cw - 12, 4, 2, Theme.CONTROL2);
        rect(g, x + 3, y + 2, cw - 6, 4, 2, Theme.mix(Theme.CONTROL2, Theme.TEXT3, 0.4F));
        int ty = y + 4, thh = th - 4;
        ResourceLocation t = thumb != null ? Thumbs.get(thumb, false) : null;
        if (t != null) {
            blit(g, t, x, ty, cw, thh, 0, 0, 320, 180, 320, 180);
            roundCorners(g, x, ty, cw, thh, Theme.BG);
        } else {
            rect(g, x, ty, cw, thh, 3, Theme.CONTROL);
            glyph(g, OsAtlas.G_LINES, x + cw / 2 - 7, ty + thh / 2 - 7, Theme.TEXT3, 2);
        }
        if (hv > 0.02F) fill(g, x, ty, cw, thh, (int) (0x30 * hv) << 24);
        String cnt = n >= 0 ? String.valueOf(n) : "";
        int bw = OsDraw.width(cnt, true) + 16;
        rect(g, x + cw - bw - 3, ty + thh - 12, bw, 10, 2, 0xCC000000);
        glyph(g, OsAtlas.G_LINES, x + cw - bw, ty + thh - 11, Theme.WHITE);
        text(g, cnt, x + cw - bw + 10, ty + thh - 11, Theme.WHITE, true, bw);
        text(g, name != null ? name : "", x, ty + thh + 4, Theme.TEXT, true, cw);
        text(g, sub != null ? sub : "", x, ty + thh + 14, Theme.TEXT3, false, cw);
        hitIn(x, y, cw, th + 28, open);
    }

    private int plistRow(GuiGraphics g, List<Tube.Plist> lists, int x0, int y, int cw, int mx, int my) {
        int cardW = 110, n = Math.max(1, Math.min(lists.size(), (cw + GAP) / (cardW + GAP))), th = cardW * 9 / 16;
        for (int i = 0; i < n; i++) {
            Tube.Plist p = lists.get(i);
            plistCard(g, x0 + i * (cardW + GAP), y, cardW, th, p.name(), p.channel(), p.thumb(), p.count(), mx, my, () -> openPlaylist(p.url()));
        }
        return y + th + 28;
    }

    private int playlist(GuiGraphics g, int y0, int mx, int my) {
        int x0 = cx0(), cw = cw();
        int y = y0 + 4;
        if (playlistKey == null) return 0;
        boolean own = playlistKey.startsWith("own:");
        String name, sub;
        List<Tube.Vid> vids;
        TubeStore.Own o = own ? TubeStore.playlist(playlistKey.substring(4)) : null;
        if (own) {
            if (o == null) return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.empty.playlist")) - y0;
            name = o.name;
            sub = tr("os.retrotech.tube.my");
            vids = o.vids;
        } else {
            if (ytLoad != null && ytLoad.isDone()) {
                try {
                    Tube.PlaylistPage p = ytLoad.join();
                    if (ytList == null) ytList = p;
                    else {
                        List<Tube.Vid> allV = new ArrayList<>(ytList.vids());
                        allV.addAll(p.vids());
                        ytList = new Tube.PlaylistPage(ytList.url(), ytList.name(), ytList.channel(), ytList.count(), allV, p.more());
                    }
                } catch (Exception e) {
                    ytError = TubeSessionErrors.reason(e);
                }
                ytLoad = null;
            }
            if (ytList == null) {
                if (ytError != null) return errorBox(g, x0, y, cw, ytError, () -> {
                    String k = playlistKey;
                    playlistKey = null;
                    openPlaylistKey(k);
                }) - y0;
                skeleton(g, x0, y, 120, 68, 4);
                skeleton(g, x0 + 130, y + 6, 120, 9, 2);
                return y + 80 - y0;
            }
            name = ytList.name();
            sub = ytList.channel();
            vids = ytList.vids();
        }
        // шапка
        int tw = Math.min(140, cw / 3), th = tw * 9 / 16;
        Tube.Vid first = vids.isEmpty() ? null : vids.get(0);
        ResourceLocation t = first != null ? Thumbs.get(first.thumb(), false) : null;
        if (t != null) {
            blit(g, t, x0, y, tw, th, 0, 0, 320, 180, 320, 180);
            roundCorners(g, x0, y, tw, th, Theme.BG);
        } else {
            rect(g, x0, y, tw, th, 4, Theme.CONTROL);
            glyph(g, OsAtlas.G_LINES, x0 + tw / 2 - 7, y + th / 2 - 7, Theme.TEXT3, 2);
        }
        int hx = x0 + tw + 10, hw = cw - tw - 10;
        List<String> title = wrap(name != null ? name : "", hw, 2, true);
        for (int i = 0; i < title.size(); i++) text(g, title.get(i), hx, y + 2 + i * 10, Theme.TEXT, true, hw);
        long n = own ? vids.size() : ytList.count() >= 0 ? ytList.count() : vids.size();
        text(g, tr("os.retrotech.tube.videos_count", n) + (sub != null ? " · " + sub : ""), hx, y + 4 + title.size() * 10, Theme.TEXT3, false, hw);
        int by = y + th - Ui.BTN_H, bx = hx;
        String play = tr("os.retrotech.tube.play_all"), shuf = tr("os.retrotech.tube.shuffle");
        int pw2 = Ui.buttonWidth(play, OsAtlas.G_PLAY);
        String qName = name;
        if (!vids.isEmpty()) {
            Ui.button(g, bx, by, play, OsAtlas.G_PLAY, true, RED, in(bx, by, pw2, Ui.BTN_H, mx, my));
            hitIn(bx, by, pw2, Ui.BTN_H, () -> playQueue(vids, 0, qName));
            bx += pw2 + 4;
            int sw2 = Ui.buttonWidth(shuf, OsAtlas.G_SHUFFLE);
            if (bx + sw2 <= x0 + cw) {
                Ui.button(g, bx, by, shuf, OsAtlas.G_SHUFFLE, false, 0, in(bx, by, sw2, Ui.BTN_H, mx, my));
                hitIn(bx, by, sw2, Ui.BTN_H, () -> {
                    List<Tube.Vid> mixed = new ArrayList<>(vids);
                    java.util.Collections.shuffle(mixed);
                    playQueue(mixed, 0, qName);
                });
                bx += sw2 + 4;
            }
        }
        if (own) {
            String ren = tr("os.retrotech.tube.rename"), del = tr("os.retrotech.tube.delete");
            int rw = Ui.buttonWidth(ren, null), dw = Ui.buttonWidth(del, OsAtlas.G_TRASH);
            if (bx + rw + 4 + dw <= x0 + cw) {
                Ui.button(g, bx, by, ren, null, false, 0, in(bx, by, rw, Ui.BTN_H, mx, my));
                String id = o.id;
                hitIn(bx, by, rw, Ui.BTN_H, () -> openDialog(2, id));
                bx += rw + 4;
                Ui.button(g, bx, by, del, OsAtlas.G_TRASH, false, 0, in(bx, by, dw, Ui.BTN_H, mx, my));
                hitIn(bx, by, dw, Ui.BTN_H, () -> {
                    os.click();
                    TubeStore.deletePlaylist(id);
                    goBack();
                });
            }
        } else {
            boolean saved = TubeStore.listSaved(ytList.url());
            String sl = tr(saved ? "os.retrotech.tube.later_added" : "os.retrotech.tube.save");
            int sw3 = Ui.buttonWidth(sl, saved ? OsAtlas.G_CHECK : OsAtlas.G_PLUS);
            if (bx + sw3 <= x0 + cw) {
                Ui.button(g, bx, by, sl, saved ? OsAtlas.G_CHECK : OsAtlas.G_PLUS, false, 0, in(bx, by, sw3, Ui.BTN_H, mx, my));
                Tube.PlaylistPage pl = ytList;
                hitIn(bx, by, sw3, Ui.BTN_H, () -> {
                    os.click();
                    Tube.Vid f0 = pl.vids().isEmpty() ? null : pl.vids().get(0);
                    TubeStore.toggleSavedList(new Tube.Plist(pl.url(), pl.name(), pl.channel(), f0 != null ? f0.thumb() : null, pl.count()));
                });
            }
        }
        y += th + 12;
        fill(g, x0, y - 6, cw, 1, Theme.SEP);
        if (vids.isEmpty()) return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.empty.playlist")) - y0;
        for (int i = 0; i < vids.size(); i++) {
            Tube.Vid v = vids.get(i);
            int rowH = 40;
            if (y > h || y + rowH < TOP) {
                y += rowH + 4;
                continue;
            }
            boolean over = in(x0, y, cw, rowH, mx, my) && my >= TOP;
            float hv = Anim.hover(x0, y, 77, over);
            if (hv > 0.02F) rect(g, x0 - 3, y - 2, cw + 6, rowH + 4, 3, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
            textCentered(g, String.valueOf(i + 1), x0 + 8, y + 16, Theme.TEXT3, false, 16);
            int ttw = 72, tth = 40;
            thumb(g, v, x0 + 18, y, ttw, tth, Theme.BG);
            int tx = x0 + 18 + ttw + 8, tw2 = cw - (tx - x0) - (own ? 20 : 4);
            List<String> lines = wrap(title(v), tw2, 2, false);
            for (int k = 0; k < lines.size(); k++) text(g, lines.get(k), tx, y + 2 + k * 10, Theme.TEXT, false, tw2);
            text(g, v.channel() != null ? v.channel() : "", tx, y + 24, Theme.TEXT3, false, tw2);
            int idx = i;
            hitIn(x0, y, cw, rowH, () -> playQueue(vids, idx, qName));
            if (own && hv > 0.3F) {
                boolean overX = in(x0 + cw - 14, y + 12, 13, 13, mx, my);
                Ui.iconButton(g, OsAtlas.G_X, x0 + cw - 14, y + 12, 13, Theme.TEXT2, overX);
                String lid = o.id;
                hitIn(x0 + cw - 14, y + 12, 13, 13, () -> {
                    os.click();
                    TubeStore.togglePlaylist(lid, v);
                });
            }
            y += rowH + 4;
        }
        if (!own && ytList.more() != null) {
            if (ytLoad == null && y - h < 200) ytLoad = Tube.playlist(ytList.url(), ytList.more());
            if (ytLoad != null) {
                spinner(g, x0 + cw / 2, y + 8, Theme.TEXT3);
                y += 20;
            }
        }
        return y + 4 - y0;
    }

    // ================================================================== вкладки канала
    private int channelTab;
    private final Map<String, TabState> tabStates = new HashMap<>();

    private static final class TabState {
        final List<Tube.Vid> vids = new ArrayList<>();
        final List<Tube.Plist> lists = new ArrayList<>();
        Object more;
        CompletableFuture<Tube.TabPage> load;
        String error;
        boolean loaded;
    }

    private int channelTabs(GuiGraphics g, Tube.Channel c, int x0, int y, int cw, int mx, int my) {
        List<Tube.Tab> tabs = c.tabs();
        if (tabs.isEmpty()) {
            if (c.vids().isEmpty()) return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.no_results"));
            return cards(g, c.vids(), x0, y, cw, mx, my, false, () -> {}, false);
        }
        if (channelTab >= tabs.size()) channelTab = 0;
        // вкладки с подчёркиванием
        int tx = x0;
        for (int i = 0; i < tabs.size(); i++) {
            String label = tr("os.retrotech.tube.tab." + tabs.get(i).kind());
            int lw = OsDraw.width(label, true) + 12;
            boolean sel = i == channelTab, over = in(tx, y, lw, 14, mx, my) && my >= TOP;
            text(g, label, tx + 6, y + 3, sel ? Theme.TEXT : over ? Theme.TEXT2 : Theme.TEXT3, true, lw);
            float s = Anim.to(Anim.key(i, 9, 78), sel, 1.6F);
            if (s > 0.02F) fill(g, tx + 6 + Math.round((lw - 12) * (1 - s) / 2), y + 13, Math.round((lw - 12) * s), 2, RED);
            int k = i;
            hitIn(tx, y, lw, 15, () -> {
                if (channelTab != k) {
                    channelTab = k;
                    viewAt = System.nanoTime();
                }
            });
            tx += lw + 2;
        }
        y += 16;
        fill(g, x0, y - 1, cw, 1, Theme.SEP);
        y += 8;
        Tube.Tab tab = tabs.get(channelTab);
        String key = c.url() + "|" + tab.kind();
        TabState st = tabStates.computeIfAbsent(key, k -> {
            TabState n = new TabState();
            if (tab.kind().equals("videos") && !c.vids().isEmpty()) {   // первая страница «Видео» уже есть
                n.vids.addAll(c.vids());
                n.more = c.more();
                n.loaded = true;
            }
            return n;
        });
        if (st.load != null && st.load.isDone()) {
            try {
                Tube.TabPage p = st.load.join();
                for (Tube.Vid v : p.vids()) if (st.vids.stream().noneMatch(x -> x.id().equals(v.id()))) st.vids.add(v);
                st.lists.addAll(p.lists());
                st.more = p.more();
            } catch (Exception e) {
                st.error = TubeSessionErrors.reason(e);
            }
            st.loaded = true;
            st.load = null;
        }
        if (!st.loaded && st.load == null && st.error == null) st.load = Tube.channelTab(tab.handler(), null);
        Runnable more = () -> {
            if (st.more != null && st.load == null) st.load = Tube.channelTab(tab.handler(), st.more);
        };
        if (!st.loaded) return skeletonGrid(g, x0, y, cw);
        if (st.vids.isEmpty() && st.lists.isEmpty()) {
            if (st.error != null) return errorBox(g, x0, y, cw, st.error, () -> {
                st.error = null;
                st.loaded = false;
            });
            return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.no_results"));
        }
        if (tab.kind().equals("playlists")) {
            int cols = Math.max(1, (cw + GAP) / (MIN_CARD + GAP));
            int cardW = (cw - (cols - 1) * GAP) / cols, th = cardW * 9 / 16, cardH = th + 30;
            for (int i = 0; i < st.lists.size(); i++) {
                Tube.Plist p = st.lists.get(i);
                int x = x0 + (i % cols) * (cardW + GAP), cy = y + (i / cols) * (cardH + 6);
                if (cy > h || cy + cardH < TOP) continue;
                plistCard(g, x, cy, cardW, th, p.name(), p.channel(), p.thumb(), p.count(), mx, my, () -> openPlaylist(p.url()));
            }
            int end = y + ((st.lists.size() + cols - 1) / cols) * (cardH + 6);
            if (st.more != null && end - h < 200) more.run();
            return end;
        }
        if (tab.kind().equals("shorts")) {
            int sw = 72, sh = sw * 16 / 9, cols = Math.max(1, (cw + 6) / (sw + 6));
            sw = (cw - (cols - 1) * 6) / cols;
            sh = sw * 16 / 9;
            for (int i = 0; i < st.vids.size(); i++) {
                int x = x0 + (i % cols) * (sw + 6), cy = y + (i / cols) * (sh + 6);
                if (cy > h || cy + sh < TOP) continue;
                shortCard(g, st.vids.get(i), x, cy, sw, sh, mx, my, st.vids, i);
            }
            int end = y + ((st.vids.size() + cols - 1) / cols) * (sh + 6);
            if (st.more != null && end - h < 200) more.run();
            return end;
        }
        return cards(g, st.vids, x0, y, cw, mx, my, st.load != null, more, st.more != null);
    }

    // ------------------------------------------------------------------ аватарки
    private static void avatar(GuiGraphics g, String url, String name, int x, int y, int d) {
        ResourceLocation tex = Thumbs.get(url, true);
        if (tex != null) {
            blit(g, tex, x, y, d, d, 0, 0, 88, 88, 88, 88);
            return;
        }
        // нет картинки — цветной кружок с буквой
        int c = 0xFF000000 | (name != null ? name.hashCode() : 0) & 0x7F7F7F | 0x404040;
        disc(g, x, y, d, c);
        String letter = name != null && !name.isEmpty() ? name.substring(0, 1).toUpperCase() : "?";
        textCentered(g, letter, x + d / 2, y + (d - 7) / 2, Theme.WHITE, true, d);
    }

    // ================================================================== аккаунт PearTube
    /** Кнопка-аватар в правом верхнем углу: скин игрока в кружке. */
    private void accountButton(GuiGraphics g, int x, int y, int mx, int my) {
        boolean over = in(x, y, 15, 15, mx, my), sel = view == View.ACCOUNT;
        float hv = Anim.hover(x, y, 120, over), s = Anim.to(Anim.key(x, y, 121), sel, 1.6F);
        if (s > 0.02F) disc(g, x - 1, y - 1, 17, Theme.alpha(RED, (int) (0xFF * s)));
        disc(g, x, y, 15, Theme.mix(Theme.CONTROL, Theme.CONTROL2, hv));
        face(g, x + 3, y + 3, 9);
        hit(x, y, 15, 15, () -> go(View.ACCOUNT, null, true));
    }

    private static void face(GuiGraphics g, int x, int y, int size) {
        var p = Minecraft.getInstance().player;
        if (p != null) PlayerFaceRenderer.draw(g, p.getSkin(), x, y, size);
        else glyph(g, OsAtlas.G_PERSON, x + (size - OsAtlas.G_PERSON.w()) / 2, y + (size - OsAtlas.G_PERSON.h()) / 2, Theme.TEXT2);
    }

    private static String playerName() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getGameProfile().getName() : "Player";
    }

    /** «Для вас» на главной: похожие на то, что смотрели (без просмотренного). */
    private int forYou(GuiGraphics g, int x0, int y, int cw, int mx, int my) {
        int cols = Math.max(1, (cw + GAP) / (MIN_CARD + GAP));
        List<Tube.Vid> recs = TubeStore.recs(cols * (cols == 1 ? 2 : 1));
        if (recs.size() < Math.min(2, cols)) return y;
        glyph(g, OsAtlas.G_STAR_S, x0, y + 1, RED);
        String title = tr("os.retrotech.tube.foryou");
        int tw = text(g, title, x0 + 11, y, Theme.TEXT, true, cw - 11);
        String why = tr("os.retrotech.tube.foryou_why");
        if (OsDraw.width(why, false) <= cw - tw - 24) text(g, why, x0 + 11 + tw + 6, y, Theme.TEXT3, false, cw - tw - 24);
        y += 13;
        return cards(g, recs, x0, y, cw, mx, my, false, () -> {}, false) + 6;
    }

    private CompletableFuture<TubeImport.Result> importJob;
    private TubeStore.Added imported;
    /** 0 — ничего, 1 — в папке пусто, 2 — ошибка чтения. */
    private int importProblem;
    private CompletableFuture<Integer> importCount;
    private int importFiles = -1;
    private long importCountAt;

    private static java.nio.file.Path importDir() {
        return TubeImport.dir(Minecraft.getInstance().gameDirectory.toPath());
    }

    private void pollImport() {
        if (importJob != null && importJob.isDone()) {
            try {
                TubeImport.Result r = importJob.join();
                if (r.empty()) importProblem = 1;
                else {
                    imported = TubeStore.merge(r);
                    TubeTitles.fill(tr("os.retrotech.tube.unavailable"));
                    os.notify(this, tr("os.retrotech.tube.acc.import_done"), importSummary(imported));
                }
            } catch (Exception e) {
                importProblem = 2;
            }
            importJob = null;
            importCountAt = 0;
        }
        if (importCount != null && importCount.isDone()) {
            importFiles = importCount.getNow(0);
            importCount = null;
        }
        long now = System.nanoTime();
        if (importCount == null && importJob == null && now - importCountAt > 2_000_000_000L) {     // папку смотрим в фоне раз в 2 с
            importCountAt = now;
            java.nio.file.Path dir = importDir();
            importCount = CompletableFuture.supplyAsync(() -> TubeImport.count(dir));
        }
    }

    private static String importSummary(TubeStore.Added a) {
        if (!a.any()) return tr("os.retrotech.tube.acc.nothing_new");
        List<String> parts = new ArrayList<>();
        if (a.subs() > 0) parts.add(tr("os.retrotech.tube.acc.n_subs", a.subs()));
        if (a.lists() > 0) parts.add(tr("os.retrotech.tube.acc.n_lists", a.lists()));
        if (a.vids() + a.later() > 0) parts.add(tr("os.retrotech.tube.acc.n_vids", a.vids() + a.later()));
        if (a.history() > 0) parts.add(tr("os.retrotech.tube.acc.n_hist", a.history()));
        String out = String.join(" · ", parts);
        return out.isEmpty() ? out : Character.toUpperCase(out.charAt(0)) + out.substring(1);
    }

    private void startImport() {
        if (importJob != null) return;
        os.click();
        imported = null;
        importProblem = 0;
        importJob = TubeImport.run(importDir());
    }

    private static void openFolder(java.nio.file.Path dir) {
        try {
            java.nio.file.Files.createDirectories(dir);
            net.minecraft.Util.getPlatform().openFile(dir.toFile());
        } catch (Exception ignored) {
            // нет проводника — путь виден на экране
        }
    }

    private int account(GuiGraphics g, int y0, int mx, int my) {
        int x0 = cx0(), cw = cw();
        pollImport();
        int y = y0 + 4;
        // шапка: скин, имя, где хранится
        int hh = 46;
        rect(g, x0, y, cw, hh, 6, Theme.BG2);
        rect(g, x0, y, 4, hh, 6, RED, TL | BL);
        disc(g, x0 + 10, y + 7, 32, RED);
        disc(g, x0 + 11, y + 8, 30, Theme.BG2);
        face(g, x0 + 14, y + 11, 24);
        text(g, playerName(), x0 + 50, y + 11, Theme.TEXT, true, cw - 58);
        text(g, tr("os.retrotech.tube.acc.local"), x0 + 50, y + 24, Theme.TEXT2, false, cw - 58);
        y += hh + 8;
        // счётчики — плитки-ссылки
        View[] views = {View.SUBS, View.PLAYLISTS, View.LATER, View.HISTORY};
        String[] labels = {"os.retrotech.tube.subs", "os.retrotech.tube.playlists", "os.retrotech.tube.later", "os.retrotech.tube.history"};
        int[] counts = {TubeStore.subs().size(), TubeStore.playlists().size() + TubeStore.savedLists().size(), TubeStore.later().size(),
                TubeStore.history().size()};
        int cols = cw >= 360 ? 4 : 2, gap = 6, tw = (cw - (cols - 1) * gap) / cols, th = 32;
        for (int i = 0; i < 4; i++) {
            int tx = x0 + i % cols * (tw + gap), ty = y + i / cols * (th + gap);
            boolean over = in(tx, ty, tw, th, mx, my) && my >= TOP;
            float hv = Anim.hover(tx, ty, 122, over);
            rect(g, tx, ty, tw, th, 5, Theme.mix(Theme.BG2, Theme.CONTROL, hv));
            text(g, Integer.toString(counts[i]), tx + 8, ty + 7, Theme.TEXT, true, tw - 16);
            text(g, tr(labels[i]), tx + 8, ty + 19, Theme.TEXT2, false, tw - 16);
            View v = views[i];
            hitIn(tx, ty, tw, th, () -> go(v, null, true));
        }
        y += (4 / cols) * (th + gap) + 8;
        // перенос из YouTube
        glyph(g, OsAtlas.G_DOWN, x0, y + 1, RED);
        text(g, tr("os.retrotech.tube.acc.import"), x0 + 11, y, Theme.TEXT, true, cw - 11);
        y += 14;
        int cy = y, ix = x0 + 10, iw = cw - 20;
        y += 8;
        for (String line : wrap(tr("os.retrotech.tube.acc.import_about"), iw, 2, false)) {
            text(g, line, ix, y, Theme.TEXT2, false, iw);
            y += 10;
        }
        y += 6;
        y = step(g, 1, tr("os.retrotech.tube.acc.step1"), tr("os.retrotech.tube.acc.open"),
                () -> openLink("https://takeout.google.com/"), ix, y, iw, mx, my);
        y = step(g, 2, tr("os.retrotech.tube.acc.step2"), null, null, ix, y, iw, mx, my);
        java.nio.file.Path dir = importDir();
        y = step(g, 3, tr("os.retrotech.tube.acc.step3"), tr("os.retrotech.tube.acc.folder"), () -> openFolder(dir), ix, y, iw, mx, my);
        y += 2;
        fill(g, ix, y, iw, 1, Theme.SEP);
        y += 8;
        // кнопка и состояние
        String label = tr("os.retrotech.tube.acc.do_import");
        int bw = Ui.buttonWidth(label, OsAtlas.G_DOWN), bx = ix + iw - bw;
        boolean busy = importJob != null;
        boolean overB = in(bx, y, bw, Ui.BTN_H, mx, my) && my >= TOP && !busy;
        Ui.button(g, bx, y, label, OsAtlas.G_DOWN, !busy, RED, overB);
        if (!busy) hitIn(bx, y, bw, Ui.BTN_H, this::startImport);
        int sw = iw - bw - 8;
        String status;
        int color = Theme.TEXT2;
        if (busy) {
            spinner(g, ix + 5, y + 6, Theme.TEXT2);
            status = tr("os.retrotech.tube.acc.importing");
        } else if (imported != null) {
            status = importSummary(imported);
            color = imported.any() ? 0xFF34C759 : Theme.TEXT2;
        } else if (importProblem == 1) {
            status = tr("os.retrotech.tube.acc.no_files");
        } else if (importProblem == 2) {
            status = tr("os.retrotech.tube.acc.failed");
            color = RED;
        } else if (importFiles > 0) {
            status = tr("os.retrotech.tube.acc.files", importFiles);
        } else {
            status = tr("os.retrotech.tube.acc.empty");
        }
        int sx = busy ? ix + 14 : ix;
        List<String> st = wrap(status, sw - (sx - ix), 2, false);
        int sy = st.size() > 1 ? y - 3 : y + 3;
        for (String line : st) {
            text(g, line, sx, sy, color, false, sw - (sx - ix));
            sy += 10;
        }
        y += Math.max(Ui.BTN_H, sy - y) + 8;
        for (String line : wrap(tr("os.retrotech.tube.acc.newpipe"), iw, 2, false)) {
            text(g, line, ix, y, Theme.TEXT3, false, iw);
            y += 10;
        }
        y += 4;
        outline(g, x0, cy, cw, y - cy, 6, Theme.SEP);
        y += 12;
        // рекомендации
        glyph(g, OsAtlas.G_STAR_S, x0, y + 1, RED);
        text(g, tr("os.retrotech.tube.foryou"), x0 + 11, y, Theme.TEXT, true, cw - 11);
        y += 14;
        String reset = tr("os.retrotech.tube.acc.reset");
        int rw = Ui.buttonWidth(reset, null);
        List<String> about = wrap(tr("os.retrotech.tube.acc.recs_about"), cw - rw - 10, 2, false);
        for (int i = 0; i < about.size(); i++) text(g, about.get(i), x0, y + i * 10, Theme.TEXT2, false, cw - rw - 10);
        int ry = y + (about.size() > 1 ? 3 : 0) - 2;
        boolean overR = in(x0 + cw - rw, ry, rw, Ui.BTN_H, mx, my) && my >= TOP;
        Ui.button(g, x0 + cw - rw, ry, reset, null, false, 0, overR);
        hitIn(x0 + cw - rw, ry, rw, Ui.BTN_H, () -> {
            os.click();
            TubeStore.clearRecs();
        });
        y += Math.max(Ui.BTN_H, about.size() * 10) + 10;
        return y - y0;
    }

    /** Шаг инструкции: номер в кружке, текст (до 2 строк), кнопка справа. */
    private int step(GuiGraphics g, int n, String label, String button, Runnable action, int x, int y, int w, int mx, int my) {
        int bw = button != null ? Ui.buttonWidth(button, null) : 0;
        int tw = w - 18 - (bw > 0 ? bw + 8 : 0);
        List<String> lines = wrap(label, tw, 2, false);
        int hgt = Math.max(Ui.BTN_H, lines.size() * 10 + 2);
        disc(g, x, y + (hgt - 12) / 2, 12, RED);
        textCentered(g, Integer.toString(n), x + 6, y + (hgt - 12) / 2 + 3, Theme.WHITE, true, 12);
        int ty = y + (hgt - lines.size() * 10) / 2 + 1;
        for (String line : lines) {
            text(g, line, x + 18, ty, Theme.TEXT, false, tw);
            ty += 10;
        }
        if (button != null) {
            int bx = x + w - bw, by = y + (hgt - Ui.BTN_H) / 2;
            boolean over = in(bx, by, bw, Ui.BTN_H, mx, my) && my >= TOP;
            Ui.button(g, bx, by, button, null, false, 0, over);
            hitIn(bx, by, bw, Ui.BTN_H, () -> {
                os.click();
                action.run();
            });
        }
        return y + hgt + 6;
    }

    private static void openLink(String url) {
        try {
            net.minecraft.Util.getPlatform().openUri(url);
        } catch (Exception ignored) {
            // нет браузера — адрес написан на экране
        }
    }

    // ------------------------------------------------------------------ навигация
    private void go(View v, String arg, boolean reset) {
        if (v == view && !reset) return;
        if (v == view && v != View.WATCH && v != View.CHANNEL && v != View.SEARCH) {
            scrollTarget = 0;
            return;
        }
        os.click();
        pushBack();
        enter(v, arg, 0);
    }

    private void enter(View v, String arg, float scrollTo) {
        if (view == View.WATCH && v != View.WATCH && full) toggleFull();
        view = v;
        viewAt = System.nanoTime();
        scroll = scrollTarget = scrollTo;
        qualityMenu = false;
        if (v == View.SEARCH && arg != null) {
            query = arg;
            input.setLength(0);
            input.append(arg);
        }
        if (v == View.CHANNEL && arg != null && !arg.equals(channelUrl)) {
            channelUrl = arg;
            channelTab = 0;
            channel = null;
            channelError = null;
            channelMore = false;
            channelLoad = Tube.channel(arg, null);
        }
        if (v == View.SUBS) subsFeed = null;
        if (v == View.PLAYLIST && arg != null) openPlaylistKey(arg);
        if (v == View.SHORTS) {
            shortsPlaying = null;               // при входе — заново запустить текущий short
            shortsAt = System.nanoTime();
        } else if (shortsPlaying != null) {
            session.stop();
            shortsPlaying = null;
        }
        savePopover = false;
        ccMenu = false;
        // вернулись к видео, которое остановили (например, после Shorts) — продолжаем с того же места
        if (v == View.WATCH && !openingVideo && session.phase() == TubeSession.Phase.IDLE && session.vid() != null) {
            session.open(session.vid(), -1);
        }
    }

    private boolean openingVideo;

    private void goBack() {
        if (back.isEmpty()) return;
        os.click();
        Object[] b = back.pop();
        enter((View) b[0], (String) b[1], (Float) b[2]);
    }

    private void pushBack() {
        String arg = view == View.SEARCH ? query : view == View.CHANNEL ? channelUrl : view == View.PLAYLIST ? playlistKey : null;
        back.push(new Object[] {view, arg, scrollTarget});
        while (back.size() > 30) back.removeLast();
    }

    /** Видео из «Чирика» («смотреть вместе»): окно PearTube открывается сразу на нужном месте. */
    public void openShared(Tube.Vid v, long startMs) {
        if (!VideoLib.ok()) {
            os.open(this);
            return;
        }
        try {
            if (crashed != null) crashed = null;
            if (shortsPlaying != null) {
                session.stop();
                shortsPlaying = null;
            }
            openVideo(v, startMs);
            os.open(this);
        } catch (Throwable t) {
            crash(t);
        }
    }

    private void openVideo(Tube.Vid v, long startMs) {
        queue = null;
        openVideo0(v, startMs);
    }

    private void openVideo0(Tube.Vid v, long startMs) {
        if (view != View.WATCH) pushBack();
        os.click();
        openingVideo = true;
        try {
            enter(View.WATCH, null, 0);
        } finally {
            openingVideo = false;
        }
        descOpen = false;
        endedAt = 0;
        autoplayCancelled = false;
        session.open(v, startMs);
    }

    private void openChannel(String url) {
        if (url == null) return;
        go(View.CHANNEL, url, true);
    }

    private void submit(String q) {
        q = q.trim();
        focused = false;
        suggestions = List.of();
        if (q.isEmpty()) return;
        String id = Tube.videoId(q);
        if (id != null && (q.contains("youtu") || q.length() == 11)) {           // вставили ссылку — сразу видео
            openVideo(new Tube.Vid(id, "https://www.youtube.com/watch?v=" + id, q, null, null, 0, -1, null,
                    "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg", false, null, q.contains("/shorts/")), -1);
            return;
        }
        feeds.remove("s:" + q);                       // свежие результаты
        go(View.SEARCH, q, true);
        input.setLength(0);
        input.append(q);
    }

    private void toggleFull() {
        full = !full;
        qualityMenu = false;
        if (full) {
            wasMaxBeforeFull = os.maximized(this);
            if (!wasMaxBeforeFull) os.toggleMaximize(this);
        } else if (!wasMaxBeforeFull && os.maximized(this)) os.toggleMaximize(this);
    }

    // ------------------------------------------------------------------ ввод
    private void hit(int x, int y, int w, int h, Runnable r) {
        hits.add(new Hit(x, y, w, h, r));
    }

    /** Область внутри прокручиваемого содержимого: кликается только ниже верхней строки. */
    private void hitIn(int x, int y, int w, int h, Runnable r) {
        int top = Math.max(y, TOP);
        if (y + h <= top) return;
        hits.add(new Hit(x, top, w, y + h - top, r));
    }

    private void hitIn0(int x, int y, int w, int h, Runnable r, boolean fullscreen) {
        if (fullscreen) hit(x, y, w, h, r);
        else hitIn(x, y, w, h, r);
    }

    /** Поверх всего (выпадающие списки) — проверяется первым. */
    private void hitTop(int x, int y, int w, int h, Runnable r) {
        hits.add(new Hit(x, y, w, h, () -> {}));          // чтобы клик не провалился сквозь
        topHits.add(new Hit(x, y, w, h, r));
    }

    private void hitTop0(int x, int y, int w, int h, Runnable r, boolean fullscreen) {
        topHits.add(new Hit(x, y, w, h, r));
    }

    private final List<Hit> topHits = new ArrayList<>();

    @Override
    public boolean click(int mx, int my) {
        if (!VideoLib.ok()) return noLib.click(mx, my);
        try {
            return clickSafe(mx, my);
        } catch (Throwable t) {
            crash(t);
            return true;
        }
    }

    private boolean clickSafe(int mx, int my) {
        lastMx = mx;
        lastMy = my;
        List<Hit> top = List.copyOf(topHits);
        topHits.clear();
        for (Hit hit : top) {
            if (in(hit.x, hit.y, hit.w, hit.h, mx, my)) {
                hit.action.run();
                return true;
            }
        }
        boolean wasFocused = focused;
        boolean inSearch = in(searchBox[0], searchBox[1], searchBox[2], searchBox[3], mx, my);
        if (!inSearch) {
            focused = false;
            if (wasFocused) suggestions = List.of();
        }
        if (dialog != 0) return true;                       // окно ввода модальное: всё мимо него игнорируем
        if (qualityMenu || ccMenu) {
            qualityMenu = false;
            ccMenu = false;
            return true;
        }
        if (savePopover) {
            savePopover = false;
            return true;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (in(hit.x, hit.y, hit.w, hit.h, mx, my)) {
                hit.action.run();
                return true;
            }
        }
        return my >= TOP || full;
    }

    @Override
    public void drag(int mx, int my) {
        if (!VideoLib.ok()) return;
        lastMx = mx;
        lastMy = my;
        lastMove = System.nanoTime();
        if (dragging == 1) seekFrac = Math.max(0, Math.min(1, (mx - seekBar[0]) / (float) seekBar[1]));
        else if (dragging == 2) TubeStore.volume(Math.round(Math.max(0, Math.min(1, (mx - volBar[0]) / (float) volBar[1])) * 100));
        else if (dragging == 3) {
            if (Math.abs(mx - miniPressX) + Math.abs(my - miniPressY) > 3) miniMoved = true;
            if (miniMoved) {
                miniX = mx - miniGrabX;
                miniY = my - miniGrabY;
            }
        }
    }

    @Override
    public void release() {
        if (!VideoLib.ok()) return;
        try {
            if (dragging == 1) {
                long dur = session.durationMs();
                if (dur > 0) session.seek((long) (dur * seekFrac));
            }
            if (dragging == 3) {
                if (miniMoved) {                       // отпустили — к ближайшему углу
                    int[] r = miniRect;
                    float cx = miniX + r[2] / 2F, cy = miniY + r[3] / 2F;
                    float midX = (side0() + w) / 2F, midY = (TOP + h) / 2F;
                    miniCorner = (cx < midX ? 1 : 0) + (cy < midY ? 2 : 0);
                } else expandMini();
            }
        } catch (Throwable t) {
            crash(t);
        }
        dragging = 0;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (!VideoLib.ok()) return false;
        if (full || ((view == View.WATCH || view == View.SHORTS) && in(volArea[0], volArea[1], volArea[2], volArea[3], mx, my))) {
            nudgeVolume(delta > 0 ? 5 : -5);           // колесо над громкостью (во весь экран — где угодно)
            return true;
        }

        if (view == View.SHORTS) {
            shortsScroll(mx, my, delta);
            return true;
        }
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - (float) delta * 30));
        return true;
    }

    @Override
    public boolean back() {
        if (!VideoLib.ok()) return false;
        if (dialog != 0) {
            dialog = 0;
            return true;
        }
        if (qualityMenu || ccMenu || savePopover) {
            qualityMenu = false;
            ccMenu = false;
            savePopover = false;
            return true;
        }
        if (full) {
            toggleFull();
            return true;
        }
        if (focused) {
            focused = false;
            suggestions = List.of();
            return true;
        }
        if (!back.isEmpty()) {
            goBack();
            return true;
        }
        return false;
    }

    @Override
    public boolean key(int key, int mods) {
        if (!VideoLib.ok()) return false;
        try {
            return keySafe(key, mods);
        } catch (Throwable t) {
            crash(t);
            return true;
        }
    }

    private boolean keySafe(int key, int mods) {
        boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
        if (dialog != 0) {
            switch (key) {
                case InputConstants.KEY_BACKSPACE -> {
                    if (ctrl) dialogText.setLength(0);
                    else if (dialogText.length() > 0) dialogText.setLength(dialogText.length() - 1);
                }
                case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> confirmDialog();
                case InputConstants.KEY_V -> {
                    if (ctrl) {
                        String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                        if (clip != null) dialogText.append(clip.replace('\n', ' ').trim());
                        if (dialogText.length() > 60) dialogText.setLength(60);
                    }
                }
                default -> {}
            }
            return true;
        }
        if (view == View.SHORTS && !focused) {
            switch (key) {
                case InputConstants.KEY_DOWN, InputConstants.KEY_J -> {
                    shortsStep(1);
                    return true;
                }
                case InputConstants.KEY_UP, InputConstants.KEY_K -> {
                    shortsStep(-1);
                    return true;
                }
                case InputConstants.KEY_SPACE -> {
                    session.toggle();
                    return true;
                }
                default -> {}
            }
        }
        if (focused) {
            switch (key) {
                case InputConstants.KEY_BACKSPACE -> {
                    if (ctrl) input.setLength(0);
                    else if (input.length() > 0) input.setLength(input.length() - 1);
                    typedAt = System.nanoTime();
                    suggestSel = -1;
                }
                case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER ->
                        submit(suggestSel >= 0 && suggestSel < suggestions.size() ? suggestions.get(suggestSel) : input.toString());
                case InputConstants.KEY_DOWN -> suggestSel = Math.min(suggestions.size() - 1, suggestSel + 1);
                case InputConstants.KEY_UP -> suggestSel = Math.max(-1, suggestSel - 1);
                case InputConstants.KEY_V -> {
                    if (ctrl) {
                        String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                        if (clip != null) input.append(clip.replace('\n', ' ').trim());
                        typedAt = System.nanoTime();
                    }
                }
                case InputConstants.KEY_A -> {
                    if (ctrl) input.setLength(0);
                }
                default -> {}
            }
            return true;
        }
        if (view == View.WATCH || full) {
            switch (key) {
                case InputConstants.KEY_SPACE, InputConstants.KEY_K -> {
                    session.toggle();
                    return true;
                }
                case InputConstants.KEY_LEFT, InputConstants.KEY_J -> {
                    session.seek(session.positionMs() - (key == InputConstants.KEY_J ? 10_000 : 5_000));
                    return true;
                }
                case InputConstants.KEY_RIGHT, InputConstants.KEY_L -> {
                    session.seek(session.positionMs() + (key == InputConstants.KEY_L ? 10_000 : 5_000));
                    return true;
                }
                case InputConstants.KEY_F -> {
                    toggleFull();
                    return true;
                }
                case InputConstants.KEY_UP, InputConstants.KEY_DOWN -> {
                    nudgeVolume(key == InputConstants.KEY_UP ? 5 : -5);
                    return true;
                }
                default -> {}
            }
        }
        if (key == InputConstants.KEY_M && session.phase() != TubeSession.Phase.IDLE) {
            toggleMute();
            return true;
        }
        if (key == InputConstants.KEY_SPACE && miniVisible()) {          // мини-плеер: пробел — его пауза, а не музыки
            session.toggle();
            return true;
        }
        if (key == InputConstants.KEY_SLASH) {
            focused = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean typed(char c) {
        if (!VideoLib.ok()) return false;
        if (dialog != 0) {
            if (c >= ' ' && c != 127 && dialogText.length() < 60) dialogText.append(c);
            return true;
        }
        if (!focused) return false;
        if (c >= ' ' && c != 127 && input.length() < 120) {
            input.append(c);
            typedAt = System.nanoTime();
            suggestSel = -1;
        }
        return true;
    }

    /** Подсказки поиска: запрос через 250 мс после последней клавиши. */
    private void pollSuggestions() {
        if (suggestLoad != null && suggestLoad.isDone()) {
            try {
                suggestions = focused ? suggestLoad.join() : List.of();
            } catch (Exception e) {
                suggestions = List.of();
            }
            suggestLoad = null;
        }
        if (focused && typedAt > 0 && System.nanoTime() - typedAt > 250_000_000L && suggestLoad == null) {
            typedAt = 0;
            String q = input.toString().trim();
            if (q.length() >= 2 && Tube.videoId(q) == null) suggestLoad = Tube.suggest(q);
            else suggestions = List.of();
        }
    }

    // ------------------------------------------------------------------ текст
    private final Map<String, List<String>> wrapCache = new HashMap<>();

    /** Перенос по словам в не больше чем lines строк; последняя — с многоточием. */
    private List<String> wrap(String s, int maxPx, int lines, boolean bold) {
        if (s == null) return List.of();
        String key = maxPx + "|" + lines + "|" + bold + "|" + s;
        List<String> c = wrapCache.get(key);
        if (c != null) return c;
        List<String> out = new ArrayList<>();
        String[] words = s.trim().split("\\s+");
        StringBuilder line = new StringBuilder();
        int i = 0;
        while (i < words.length && out.size() < lines) {
            String cand = line.length() == 0 ? words[i] : line + " " + words[i];
            if (OsDraw.width(cand, bold) <= maxPx) {
                line.setLength(0);
                line.append(cand);
                i++;
            } else if (line.length() == 0) {
                out.add(fit(words[i], maxPx, bold));      // одно длинное слово
                i++;
            } else {
                out.add(line.toString());
                line.setLength(0);
            }
        }
        if (line.length() > 0 && out.size() < lines) out.add(line.toString());
        if (i < words.length && !out.isEmpty()) {
            String last = out.get(out.size() - 1);
            String rest = last;
            for (int k = i; k < words.length && OsDraw.width(rest, bold) < maxPx * 2; k++) rest += " " + words[k];
            out.set(out.size() - 1, fit(rest, maxPx, bold));
        }
        if (wrapCache.size() > 600) wrapCache.clear();
        wrapCache.put(key, out);
        return out;
    }

    /** Перенос описания: строки и абзацы. */
    private List<String> wrapText(String s, int maxPx, int lines) {
        List<String> out = new ArrayList<>();
        for (String para : s.split("\n")) {
            if (out.size() >= lines) break;
            if (para.isBlank()) {
                if (!out.isEmpty() && !out.get(out.size() - 1).isEmpty()) out.add("");
                continue;
            }
            out.addAll(wrap(para, maxPx, lines - out.size(), false));
        }
        while (!out.isEmpty() && out.get(out.size() - 1).isEmpty()) out.remove(out.size() - 1);
        return out;
    }

    static String time(long sec) {
        if (sec < 0) sec = 0;
        long hh = sec / 3600, mm = sec % 3600 / 60, ss = sec % 60;
        return hh > 0 ? String.format("%d:%02d:%02d", hh, mm, ss) : String.format("%d:%02d", mm, ss);
    }

    /** 1 234 567 → «1,2 млн» / «1.2M». */
    static String count(long n) {
        if (n < 1000) return String.valueOf(Math.max(0, n));
        boolean ru = tr("os.retrotech.tube.k", "x").contains("тыс");
        String key;
        double v;
        if (n >= 1_000_000_000L) {
            key = "os.retrotech.tube.b";
            v = n / 1e9;
        } else if (n >= 1_000_000L) {
            key = "os.retrotech.tube.m";
            v = n / 1e6;
        } else {
            key = "os.retrotech.tube.k";
            v = n / 1e3;
        }
        String num = v >= 100 ? String.valueOf((long) v) : String.format(java.util.Locale.ROOT, "%.1f", v).replaceAll("\\.0$", "");
        if (ru) num = num.replace('.', ',');
        return tr(key, num);
    }

    /** Причины ошибок (общие с сессией). */
    private static final class TubeSessionErrors {
        static String reason(Throwable e) {
            Throwable c = e;
            while (c.getCause() != null && c.getCause() != c) c = c.getCause();
            String n = c.getClass().getSimpleName();
            if (n.contains("NotBot") || n.contains("ReCaptcha")) return "bot";
            if (c instanceof java.io.IOException) return "net";
            return "video";
        }
    }
}
