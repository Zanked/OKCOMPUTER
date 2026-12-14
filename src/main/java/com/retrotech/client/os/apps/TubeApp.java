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
import com.retrotech.client.tube.TubeSession;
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

    private enum View { HOME, SEARCH, WATCH, CHANNEL, SUBS, LATER, HISTORY }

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
    private int dragging;              // 1 — перемотка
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
            pending = Tube.search(query, channels && !loaded, loaded ? more : null);
        }

        void poll() {
            if (pending == null || !pending.isDone()) return;
            try {
                Tube.Feed f = pending.join();
                for (Tube.Vid v : f.vids()) if (vids.stream().noneMatch(x -> x.id().equals(v.id()))) vids.add(v);
                chans.addAll(f.chans());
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
        try {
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
        };
        maxScroll = Math.max(0, contentH - (h - TOP - 2));
        if (scrollTarget > maxScroll) scrollTarget = maxScroll;
        scrollbar(g);
        Ui.fadeIn(g, side0(), TOP, w - side0(), h - TOP, viewAt, Theme.BG);
        topBar(g, mx, my);
        if (side()) sidebar(g, mx, my);
        if (focused && !suggestions.isEmpty()) suggestionsList(g, mx, my);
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
        String[] labels = {"os.retrotech.tube.home", "os.retrotech.tube.subs", "os.retrotech.tube.later", "os.retrotech.tube.history"};
        Sprite[] icons = {OsAtlas.G_HOME, OsAtlas.G_PERSON, OsAtlas.G_CLOCK, OsAtlas.G_HISTORY};
        View[] views = {View.HOME, View.SUBS, View.LATER, View.HISTORY};
        for (int i = 0; i < 4; i++) {
            int y = 40 + i * 15;
            boolean sel = view == views[i];
            boolean over = in(5, y, sw - 10, 14, mx, my);
            sideItem(g, 5, y, sw - 10, icons[i], tr(labels[i]), sel, over);
            View v = views[i];
            hit(5, y, sw - 10, 14, () -> go(v, null, true));
        }
        List<TubeStore.Sub> subs = TubeStore.subs();
        if (!subs.isEmpty()) {
            int y = 40 + 4 * 15 + 8;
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
        int sw = Math.min(260, w - x - GAP - 2);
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
        float hv = Anim.hover(x, y, 66, over);
        rect(g, x, y, cw, ch, 4, Theme.mix(0xFF1C1B2A, 0xFF2A2840, hv));
        int tw = 88, th = 50;
        thumb(g, s.vid(), x + 4, y + 4, tw, th, 0xFF1C1B2A);
        text(g, tr("os.retrotech.tube.continue"), x + tw + 12, y + 7, 0xB3FFFFFF, true, cw - tw - 20);
        List<String> lines = wrap(s.vid().title(), cw - tw - 40, 2, true);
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
        float hv = Anim.hover(x, y, 67, over);
        if (hv > 0.02F) rect(g, x - 3, y - 3, cw + 6, th + 46, 4, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
        thumb(g, v, x, y, cw, th, Theme.mix(Theme.BG, Theme.HOVER | 0xFF000000, (Theme.HOVER >>> 24) / 255F * hv));
        int ty = y + th + 4;
        List<String> lines = wrap(v.title(), cw, 2, false);
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), x, ty + i * 10, Theme.TEXT, false, cw);
        ty += 21;
        text(g, v.channel() != null ? v.channel() : "", x, ty, Theme.TEXT2, false, cw);
        text(g, meta(v), x, ty + 10, Theme.TEXT3, false, cw);
        hitIn(x, y, cw, th + 42, () -> openVideo(v, -1));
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
        String why = switch (reason) {
            case "bot" -> "os.retrotech.tube.err.bot";
            case "net" -> "os.retrotech.tube.err.net";
            default -> "os.retrotech.tube.err.video";
        };
        textCentered(g, tr(why), cx, y + 54, Theme.TEXT2, false, cw - 10);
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
        int bottom = iy;
        if (video != null) {
            int ry = wide ? y : iy + 6;
            int rx = wide ? x0 + pw + 10 : x0;
            int rw = wide ? relW : cw;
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
        } else if (session.phase() == TubeSession.Phase.LOADING && v != null) {
            bottom = Math.max(bottom, y + ph + 60);
        }
        return bottom + 6 - y0;
    }

    private int relatedRow(GuiGraphics g, Tube.Vid v, int x, int y, int rw, int mx, int my) {
        int tw = rw >= 220 ? 96 : 64, th = tw * 9 / 16;
        boolean over = in(x, y, rw, th, mx, my) && my >= TOP;
        float hv = Anim.hover(x, y, 69, over);
        if (hv > 0.02F) rect(g, x - 2, y - 2, rw + 4, th + 4, 3, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
        thumb(g, v, x, y, tw, th, Theme.BG);
        int tx = x + tw + 5, tw2 = rw - tw - 5;
        List<String> lines = wrap(v.title(), tw2, 2, false);
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), tx, y + i * 10, Theme.TEXT, false, tw2);
        text(g, v.channel() != null ? v.channel() : "", tx, y + 21, Theme.TEXT2, false, tw2);
        if (th >= 40) text(g, meta(v), tx, y + 31, Theme.TEXT3, false, tw2);
        hitIn(x, y, rw, th, () -> openVideo(v, -1));
        return y + Math.max(th, 30);
    }

    /** Название, канал с подпиской, «Позже», лайки, описание. */
    private int info(GuiGraphics g, Tube.Vid v, Tube.Video video, int x, int y, int pw, int mx, int my) {
        List<String> title = wrap(v.title(), pw, 2, true);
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
        boolean saved = TubeStore.inLater(v.id());
        String laterL = tr(saved ? "os.retrotech.tube.later_added" : "os.retrotech.tube.later_add");
        int lw = Ui.buttonWidth(laterL, OsAtlas.G_CLOCK);
        if (bx - lw - 4 > nx + 60) {
            bx -= lw + 4;
            Ui.button(g, bx, y + 2, laterL, OsAtlas.G_CLOCK, false, 0, in(bx, y + 2, lw, Ui.BTN_H, mx, my));
            hitIn(bx, y + 2, lw, Ui.BTN_H, () -> {
                os.click();
                TubeStore.toggleLater(v);
            });
        }
        if (video != null && video.likes() > 0) {
            String likes = count(video.likes());
            int kw = Ui.buttonWidth(likes, OsAtlas.G_THUMB);
            if (bx - kw - 4 > nx + 60) {
                bx -= kw + 4;
                Ui.button(g, bx, y + 2, likes, OsAtlas.G_THUMB, false, 0, false);
            }
        }
        y += 24;
        // описание
        if (video != null && video.description() != null && !video.description().isBlank()) {
            List<String> lines = wrapText(video.description(), pw - 12, descOpen ? 40 : 3);
            int dh = lines.size() * 10 + 10 + 11;
            boolean over = in(x, y, pw, dh, mx, my) && my >= TOP;
            rect(g, x, y, pw, dh, 4, over ? Theme.CONTROL : Theme.BG2);
            for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), x + 6, y + 6 + i * 10, Theme.TEXT, false, pw - 12);
            text(g, tr(descOpen ? "os.retrotech.tube.less" : "os.retrotech.tube.more"), x + 6, y + dh - 13, Theme.TEXT, true, pw - 12);
            hitIn(x, y, pw, dh, () -> descOpen = !descOpen);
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
        boolean show = session.paused() || session.ended() || dragging == 1 || qualityMenu || (over && !(fullscreen && idle));
        float a = Anim.value(Anim.key(px, py, 70), show ? 1 : 0, show ? 1.4F : 0.6F);
        if (session.buffering()) spinner(g, px + pw / 2, py + ph / 2, 0xE6FFFFFF);
        else if (session.paused() && !session.ended()) {
            disc(g, px + pw / 2 - 15, py + ph / 2 - 15, 30, 0x99000000);
            glyph(g, OsAtlas.G_PLAY, px + pw / 2 - 5, py + ph / 2 - 7, Theme.WHITE, 2);
        }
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
            String t = time(Math.round(pos / 1000F)) + " / " + (dur > 0 ? time(Math.round(dur / 1000F)) : "--:--");
            text(g, t, px + 22, ry, 0xE6FFFFFF, false, pw / 2);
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
            hitIn0(qx, ry - 2, qw, 11, () -> qualityMenu = !qualityMenu, fullscreen);
            if (qualityMenu) qualityPopup(g, qx + qw, ry - 6, mx, my, fullscreen);
        } finally {
            fade = 1;
        }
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
        if (video == null || video.related().isEmpty()) return;
        if (endedAt == 0) endedAt = System.nanoTime();
        Tube.Vid next = video.related().get(0);
        fill(g, px, py, pw, ph, 0xB0000000);
        float t = (System.nanoTime() - endedAt) / 1e9F;
        int left = Math.max(0, 5 - (int) t);
        int cx = px + pw / 2, cy = py + ph / 2;
        if (!autoplayCancelled) {
            textCentered(g, tr("os.retrotech.tube.next_in", left), cx, cy - 30, 0xCCFFFFFF, true, pw - 10);
            if (t >= 5) {
                Tube.Vid n = next;
                openVideo(n, 0);
                return;
            }
        } else textCentered(g, tr("os.retrotech.tube.up_next"), cx, cy - 30, 0xCCFFFFFF, true, pw - 10);
        int tw = Math.min(120, pw / 2), th = tw * 9 / 16;
        thumb(g, next, cx - tw / 2, cy - 18, tw, th, 0xFF000000);
        textCentered(g, fit(next.title(), pw - 20, true), cx, cy - 18 + th + 4, Theme.WHITE, true, pw - 20);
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
        hitIn0(cx - tw / 2, cy - 18, tw, th, () -> openVideo(n, 0), full);
    }

    private void errorOverlay(GuiGraphics g, int px, int py, int pw, int ph) {
        int cx = px + pw / 2, cy = py + ph / 2;
        String why = switch (session.error() != null ? session.error() : "video") {
            case "bot" -> "os.retrotech.tube.err.bot";
            case "net" -> "os.retrotech.tube.err.net";
            default -> "os.retrotech.tube.err.video";
        };
        textCentered(g, tr("os.retrotech.tube.err.title"), cx, cy - 18, Theme.WHITE, true, pw - 10);
        textCentered(g, tr(why), cx, cy - 6, 0xCCFFFFFF, false, pw - 10);
        String label = tr("os.retrotech.tube.retry");
        int bw = Ui.buttonWidth(label, null);
        Ui.button(g, cx - bw / 2, cy + 8, label, null, true, RED, in(cx - bw / 2, cy + 8, bw, Ui.BTN_H, lastMx, lastMy));
        Tube.Vid v = session.vid();
        hitIn0(cx - bw / 2, cy + 8, bw, Ui.BTN_H, () -> {
            if (v != null) session.open(v, session.positionMs());
        }, full);
    }

    private static void spinner(GuiGraphics g, int cx, int cy, int color) {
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
                            channel.description(), all, more.more());
                } else channel = more;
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
        y += 52;
        fill(g, x0, y, cw, 1, Theme.SEP);
        y += 8;
        if (c.vids().isEmpty()) return emptyBox(g, x0, y, cw, tr("os.retrotech.tube.no_results")) - y0;
        return cards(g, c.vids(), x0, y, cw, mx, my, channelLoad != null, () -> {
            if (c.more() != null && channelLoad == null) {
                channelMore = true;
                channelLoad = Tube.channel(c.url(), c.more());
            }
        }, c.more() != null) - y0;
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
        float hv = Anim.hover(x, y, 73, over);
        if (hv > 0.02F) rect(g, x - 3, y - 3, cw + 6, th + 6, 4, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
        thumb(g, v, x, y, tw, th, Theme.BG);
        int tx = x + tw + 8, tw2 = cw - tw - 30;
        List<String> lines = wrap(v.title(), tw2, 2, true);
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

    // ------------------------------------------------------------------ навигация
    private void go(View v, String arg, boolean reset) {
        if (v == view && !reset) return;
        if (v == view && v != View.WATCH && v != View.CHANNEL && v != View.SEARCH) {
            scrollTarget = 0;
            return;
        }
        os.click();
        back.push(new Object[] {view, view == View.SEARCH ? query : view == View.CHANNEL ? channelUrl : null, scrollTarget});
        while (back.size() > 30) back.removeLast();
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
            channel = null;
            channelError = null;
            channelMore = false;
            channelLoad = Tube.channel(arg, null);
        }
        if (v == View.SUBS) subsFeed = null;
    }

    private void goBack() {
        if (back.isEmpty()) return;
        os.click();
        Object[] b = back.pop();
        enter((View) b[0], (String) b[1], (Float) b[2]);
    }

    private void openVideo(Tube.Vid v, long startMs) {
        if (view != View.WATCH) {
            back.push(new Object[] {view, view == View.SEARCH ? query : view == View.CHANNEL ? channelUrl : null, scrollTarget});
        }
        os.click();
        enter(View.WATCH, null, 0);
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
                    "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg", false, null), -1);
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
        try {
            return clickSafe(mx, my);
        } catch (Throwable t) {
            crash(t);
            return true;
        }
    }

    private boolean clickSafe(int mx, int my) {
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
        if (qualityMenu) {
            qualityMenu = false;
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
        lastMx = mx;
        lastMy = my;
        lastMove = System.nanoTime();
        if (dragging == 1) seekFrac = Math.max(0, Math.min(1, (mx - seekBar[0]) / (float) seekBar[1]));
    }

    @Override
    public void release() {
        try {
            if (dragging == 1) {
                long dur = session.durationMs();
                if (dur > 0) session.seek((long) (dur * seekFrac));
            }
        } catch (Throwable t) {
            crash(t);
        }
        dragging = 0;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (full) return true;
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - (float) delta * 30));
        return true;
    }

    @Override
    public boolean back() {
        if (qualityMenu) {
            qualityMenu = false;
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
        try {
            return keySafe(key, mods);
        } catch (Throwable t) {
            crash(t);
            return true;
        }
    }

    private boolean keySafe(int key, int mods) {
        boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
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
                default -> {}
            }
        }
        if (key == InputConstants.KEY_SLASH) {
            focused = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean typed(char c) {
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
