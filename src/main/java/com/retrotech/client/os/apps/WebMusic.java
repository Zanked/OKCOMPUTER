package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.client.music.Library;
import com.retrotech.client.music.Library.Track;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.tube.TubeStore;
import com.retrotech.tube.Tube;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Раздел «YouTube Music» в «Музыке»: поиск песен (с подсказками), жанры, любимые песни. Песни играют тем же
 * плеером, что и музыка из папки: очередь, «Сейчас играет», визуализатор, пульт в строке меню. Когда очередь
 * кончается — дальше идут похожие песни.
 */
final class WebMusic {
    private static final int ROW = 23;
    private static final String[] GENRE_QUERY = {"поп хиты", "rock hits", "хип-хоп хиты", "lofi hip hop", "electronic music",
            "phonk", "C418 minecraft", "jazz"};
    private static final int HEART = 0xFFFF4F8B;

    private final OsScreen os;
    private final int x0;
    private int w, h, cw;

    // поиск
    private final StringBuilder input = new StringBuilder();
    private boolean focused;
    private String query = "";
    private List<String> suggestions = List.of();
    private CompletableFuture<List<String>> suggestLoad;
    private long typedAt;
    private int suggestSel = -1;

    // результаты
    private final List<Tube.Vid> vids = new ArrayList<>();
    private Object more;
    private boolean loaded;
    private String error;
    private CompletableFuture<Tube.Feed> pending;
    private final com.retrotech.client.os.Smooth scroll = new com.retrotech.client.os.Smooth();
    private long shownAt = System.nanoTime();

    /** Кликабельное этого кадра. */
    private final List<Object[]> hits = new ArrayList<>();          // {x, y, w, h, Runnable}
    private final List<Object[]> topHits = new ArrayList<>();

    private final VideoLibPanel noLib = new VideoLibPanel(0xFFFA2D55);

    WebMusic(OsScreen os, int x0) {
        this.os = os;
        this.x0 = x0;
    }

    // ------------------------------------------------------------------ данные
    private void search(String q) {
        q = q.trim();
        focused = false;
        suggestions = List.of();
        input.setLength(0);
        input.append(q);
        if (q.isEmpty()) {
            query = "";
            return;
        }
        if (q.equals(query) && (loaded || pending != null) && error == null) return;
        query = q;
        vids.clear();
        more = null;
        loaded = false;
        error = null;
        scroll.reset();
        shownAt = System.nanoTime();
        pending = Tube.music(q, null);
    }

    private void loadMore() {
        if (pending != null || !loaded || more == null || error != null) return;
        pending = Tube.music(query, more);
    }

    private void poll() {
        if (pending != null && pending.isDone()) {
            CompletableFuture<Tube.Feed> f = pending;
            pending = null;
            try {
                Tube.Feed feed = f.join();
                for (Tube.Vid v : feed.vids()) if (vids.stream().noneMatch(x -> x.id().equals(v.id()))) vids.add(v);
                more = feed.more();
                loaded = true;
            } catch (Exception e) {
                error = com.retrotech.client.tube.TubeSession.reason(e);
                loaded = true;
            }
        }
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
            if (q.length() >= 2) suggestLoad = Tube.suggest(q);
            else suggestions = List.of();
        }
    }

    private static List<Track> tracks(List<Tube.Vid> list) {
        List<Track> out = new ArrayList<>(list.size());
        for (Tube.Vid v : list) out.add(Library.stream(v));
        return out;
    }

    private boolean home() {
        return query.isEmpty();
    }

    // ------------------------------------------------------------------ отрисовка
    void render(GuiGraphics g, int w, int h, int mx, int my) {
        this.w = w;
        this.h = h;
        this.cw = w - x0 - 12;
        hits.clear();
        topHits.clear();
        if (!com.retrotech.tube.VideoLib.ok()) {
            noLib.render(g, x0, 30, w - x0, h - 30, mx, my);
            return;
        }
        poll();
        TubeStore.flush(false);
        searchBar(g, mx, my);
        if (home()) homeView(g, mx, my);
        else results(g, mx, my);
        Ui.fadeIn(g, x0 - 4, 56, w - x0 + 4, h - 56, shownAt, Theme.BG);
        if (focused && !suggestions.isEmpty()) suggestionsList(g, mx, my);
    }

    private void searchBar(GuiGraphics g, int mx, int my) {
        int x = x0, y = 37, sw = cw;
        float f = Anim.to(Anim.key(x, y, 91), focused, 1.4F);
        pill(g, x, y, sw, 15, Theme.mix(Theme.CONTROL, Theme.CARD, f));
        if (f > 0.02F) outline(g, x - 1, y - 1, sw + 2, 17, 7, Theme.alpha(Theme.ACCENT, (int) (0xB0 * f)));
        glyph(g, OsAtlas.G_SEARCH, x + 6, y + 4, Theme.TEXT3);
        String shown = input.toString();
        int tx = x + 18, maxPx = sw - 32;
        boolean blink = focused && (System.nanoTime() / 500_000_000L) % 2 == 0;
        if (shown.isEmpty()) {
            text(g, tr("os.retrotech.music.web.search"), tx, y + 4, Theme.TEXT3, false, maxPx);
            if (blink) fill(g, tx, y + 3, 1, 9, Theme.ACCENT);
        } else {
            String vis = shown;
            while (OsDraw.width(vis, false) > maxPx - 3 && vis.length() > 1) vis = vis.substring(1);
            int end = text(g, vis, tx, y + 4, Theme.TEXT, false, maxPx);
            if (blink) fill(g, tx + end + 1, y + 3, 1, 9, Theme.ACCENT);
            boolean overX = in(x + sw - 14, y + 1, 12, 13, mx, my);
            glyph(g, OsAtlas.G_X, x + sw - 11, y + 4, overX ? Theme.TEXT : Theme.TEXT3);
        }
        hit(x, y, sw, 15, () -> {
            focused = true;
            suggestSel = -1;
            typedAt = System.nanoTime();
        });
        if (!shown.isEmpty()) {                                       // крестик — после поля: щелчки проверяются с конца
            hit(x + sw - 15, y, 14, 15, () -> {
                input.setLength(0);
                suggestions = List.of();
                suggestLoad = null;
                suggestSel = -1;
                if (!query.isEmpty()) {
                    query = "";
                    scroll.reset();
                    shownAt = System.nanoTime();
                }
                focused = true;
                typedAt = 0;
            });
        }
    }

    private void suggestionsList(GuiGraphics g, int mx, int my) {
        int x = x0, y = 54, sw = cw;
        int n = suggestions.size(), hh = n * 13 + 4;
        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        shadow(g, x, y, sw, hh, 3, Theme.dark ? 0x60 : 0x24);
        rect(g, x, y, sw, hh, 3, Theme.POPOVER);
        outline(g, x, y, sw, hh, 3, Theme.dark ? 0x26FFFFFF : 0x1A000000);
        for (int i = 0; i < n; i++) {
            int ry = y + 2 + i * 13;
            boolean over = in(x + 2, ry, sw - 4, 13, mx, my) || i == suggestSel;
            if (over) rect(g, x + 2, ry, sw - 4, 13, 2, Theme.ACCENT_SOFT);
            glyph(g, OsAtlas.G_SEARCH, x + 7, ry + 3, Theme.TEXT3);
            String s = suggestions.get(i);
            text(g, s, x + 19, Ui.ty(ry, 13), Theme.TEXT, false, sw - 26);
            topHits.add(new Object[] {x + 2, ry, sw - 4, 13, (Runnable) () -> search(s)});
        }
        g.pose().popPose();
    }

    /** Жанры и любимые песни. */
    private void homeView(GuiGraphics g, int mx, int my) {
        int y = 60;
        text(g, tr("os.retrotech.music.web.genres"), x0, y, Theme.TEXT, true, cw);
        y += 12;
        int x = x0;
        for (int k = 0; k < GENRE_QUERY.length; k++) {
            String label = tr("os.retrotech.music.genre" + k);
            int pw = OsDraw.width(label, true) + 14;
            if (x + pw > x0 + cw) {
                x = x0;
                y += 16;
            }
            if (y > 100) break;                                   // не больше двух рядов
            boolean over = in(x, y, pw, 13, mx, my);
            int[] pal = Library.DEFAULT_PALETTE;
            int c = pal[k % 3];
            pill(g, x, y, pw, 13, over ? c : Theme.alpha(c, 0x30));
            text(g, label, x + 7, Ui.ty(y, 13), over ? Theme.WHITE : Theme.mix(c, Theme.TEXT, Theme.dark ? 0.35F : 0.55F), true, pw);
            String q = GENRE_QUERY[k];
            hit(x, y, pw, 13, () -> {
                os.click();
                search(q);
            });
            x += pw + 5;
        }
        y += 22;
        List<Tube.Vid> liked = TubeStore.songs();
        text(g, tr("os.retrotech.music.web.liked"), x0, y, Theme.TEXT, true, cw - 40);
        if (!liked.isEmpty()) {
            textRight(g, String.valueOf(liked.size()), x0 + cw - 30, y, Theme.TEXT3, false, 40);
            boolean over = in(x0 + cw - 13, y - 3, 13, 13, mx, my);
            Ui.iconButton(g, OsAtlas.G_SHUFFLE, x0 + cw - 13, y - 3, 13, Theme.TEXT2, over);
            hit(x0 + cw - 13, y - 3, 13, 13, () -> {
                os.click();
                MusicPlayer.setShuffle(true);
                MusicPlayer.play(tracks(liked), (int) (Math.random() * liked.size()));
            });
        }
        y += 12;
        if (liked.isEmpty()) {
            glyph(g, OsAtlas.G_HEART, x0, y + 3, Theme.TEXT3);
            text(g, tr("os.retrotech.music.web.liked_empty"), x0 + 12, y + 2, Theme.TEXT3, false, cw - 12);
            return;
        }
        rows(g, liked, y, mx, my, false);
    }

    private void results(GuiGraphics g, int mx, int my) {
        int y = 60;
        if (!loaded && pending != null) {
            TubeApp.spinner(g, x0 + cw / 2, h / 2 + 10, Theme.alpha(Theme.TEXT2, 0xE6));
            return;
        }
        if (error != null && vids.isEmpty()) {
            textCentered(g, tr("os.retrotech.tube.err." + error), x0 + cw / 2, h / 2 - 6, Theme.TEXT2, false, cw);
            String r = tr("os.retrotech.tube.retry");
            int bw = Ui.buttonWidth(r, null), bx = x0 + (cw - bw) / 2, by = h / 2 + 8;
            Ui.button(g, bx, by, r, null, true, Theme.ACCENT, in(bx, by, bw, Ui.BTN_H, mx, my));
            hit(bx, by, bw, Ui.BTN_H, () -> {
                String q = query;
                query = "";
                search(q);
            });
            return;
        }
        if (vids.isEmpty()) {
            textCentered(g, tr("os.retrotech.music.web.nothing"), x0 + cw / 2, h / 2, Theme.TEXT2, true, cw);
            return;
        }
        text(g, tr("os.retrotech.music.web.results"), x0, y, Theme.TEXT, true, cw);
        rows(g, vids, y + 12, mx, my, true);
    }

    /** Список песен с прокруткой. */
    private void rows(GuiGraphics g, List<Tube.Vid> list, int top, int mx, int my, boolean paged) {
        int vh = h - top - 2, all = list.size() * ROW, off = scroll.step(all - vh);
        if (paged && scroll.target() + vh >= all - 3 * ROW) loadMore();
        if (my < top || my >= h - 2) my = -999;
        clip(g, x0 - 6, top, cw + 12, vh);
        Track cur = MusicPlayer.current();
        String curUrl = cur != null ? cur.url() : null;
        for (int i = off / ROW; i < list.size() && i * ROW - off < vh; i++) {
            int idx = i;
            Tube.Vid v = list.get(idx);
            int y = top + i * ROW - off;
            boolean isCur = curUrl != null && Tube.videoId(curUrl) != null && Tube.videoId(curUrl).equals(v.id());
            boolean over = in(x0 - 4, y, cw + 8, ROW, mx, my) && !(focused && !suggestions.isEmpty());
            if (isCur) rect(g, x0 - 4, y, cw + 8, ROW, 3, Theme.ACCENT);
            else if (over) rect(g, x0 - 4, y, cw + 8, ROW, 3, Theme.HOVER);
            String cover = v.thumb() != null ? "web:" + v.thumb() : null;
            MusicApp.cover(g, cover, x0, y + 2, 19);
            roundCorners(g, x0, y + 2, 19, 19, isCur ? Theme.ACCENT : over ? Theme.mix(Theme.BG, Theme.dark ? 0xFFFFFFFF : 0xFF000000, Theme.dark ? 0.07F : 0.063F) : Theme.BG);
            if (isCur) {
                fill(g, x0, y + 2, 19, 19, 0x66000000);
                if (MusicPlayer.buffering()) TubeApp.spinnerSmall(g, x0 + 9, y + 11, Theme.WHITE);
                else if (MusicPlayer.playing()) MusicApp.eq(g, x0 + 5, y + 7, Theme.WHITE);
                else glyph(g, OsAtlas.G_PAUSE, x0 + 6, y + 8, Theme.WHITE);
            }
            int fg = isCur ? Theme.WHITE : Theme.TEXT, fg2 = isCur ? 0xD9FFFFFF : Theme.TEXT2;
            int tw = cw - 25 - 56;
            text(g, v.title(), x0 + 24, y + 2, fg, true, tw);
            text(g, v.channel() != null ? Tube.artist(v.channel()) : "", x0 + 24, y + 13, fg2, false, tw);
            if (v.seconds() > 0) textRight(g, Library.time((int) v.seconds()), x0 + cw, y + 8, fg2, false, 40);
            boolean liked = TubeStore.songLiked(v.id());
            int hx = x0 + cw - 44;
            boolean overHeart = in(hx - 3, y + 5, 13, 13, mx, my);
            if (liked || over || overHeart) {
                int hc = isCur ? Theme.WHITE : liked ? HEART : overHeart ? Theme.TEXT : Theme.TEXT3;
                glyph(g, OsAtlas.G_HEART, hx, y + 8, hc);
            }
            rowHit(top, hx - 3, y + 5, 13, 13, () -> {
                os.click();
                TubeStore.toggleSong(v);
            });
            rowHit(top, x0 - 4, y, cw + 8, ROW, () -> {
                os.click();
                if (isCur) MusicPlayer.toggle();
                else MusicPlayer.play(tracks(list), idx);
            });
        }
        if (paged && pending != null && loaded) {
            int y = top + all - off;
            if (y < h - 8) TubeApp.spinnerSmall(g, x0 + cw / 2, y + 6, Theme.TEXT3);
        }
        unclip(g);
        if (all > vh) {
            int sh = Math.max(10, vh * vh / all);
            int sy = top + (vh - sh) * off / (all - vh);
            pill(g, w - 5, sy, 3, sh, Theme.dark ? 0x59FFFFFF : 0x40000000);
        }
    }

    /** Строка списка нажимается только в видимой части. */
    private void rowHit(int top, int x, int y, int w, int rh, Runnable r) {
        int y0 = Math.max(top, y), y1 = Math.min(h - 2, y + rh);
        if (y1 > y0) hit(x, y0, w, y1 - y0, r);
    }

    private void hit(int x, int y, int w, int h, Runnable r) {
        hits.add(new Object[] {x, y, w, h, r});
    }

    // ------------------------------------------------------------------ ввод
    boolean click(int mx, int my) {
        if (!com.retrotech.tube.VideoLib.ok()) return noLib.click(mx, my);
        for (Object[] o : List.copyOf(topHits)) {
            if (in((int) o[0], (int) o[1], (int) o[2], (int) o[3], mx, my)) {
                ((Runnable) o[4]).run();
                return true;
            }
        }
        boolean inSearch = in(x0, 37, cw, 15, mx, my);
        if (!inSearch && focused) {
            focused = false;
            suggestions = List.of();
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Object[] o = hits.get(i);
            if (in((int) o[0], (int) o[1], (int) o[2], (int) o[3], mx, my)) {
                ((Runnable) o[4]).run();
                return true;
            }
        }
        return false;
    }

    boolean scroll(double delta) {
        if (!com.retrotech.tube.VideoLib.ok()) return false;
        int d = delta > 0 ? -1 : delta < 0 ? 1 : 0;
        scroll.by(d * 34);
        return true;
    }

    boolean back() {
        if (!com.retrotech.tube.VideoLib.ok()) return false;
        if (focused) {
            focused = false;
            suggestions = List.of();
            return true;
        }
        if (!query.isEmpty()) {
            query = "";
            input.setLength(0);
            scroll.reset();
            shownAt = System.nanoTime();
            return true;
        }
        return false;
    }

    boolean key(int key, int mods) {
        if (!com.retrotech.tube.VideoLib.ok()) return false;
        boolean ctrl = (mods & 2) != 0 || (mods & 8) != 0;
        if (!focused) {
            if (key == InputConstants.KEY_SLASH || (ctrl && key == InputConstants.KEY_F)) {
                focused = true;
                return true;
            }
            return false;
        }
        switch (key) {
            case InputConstants.KEY_BACKSPACE -> {
                if (ctrl) input.setLength(0);
                else if (input.length() > 0) input.setLength(input.length() - 1);
                typedAt = System.nanoTime();
                suggestSel = -1;
            }
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER ->
                    search(suggestSel >= 0 && suggestSel < suggestions.size() ? suggestions.get(suggestSel) : input.toString());
            case InputConstants.KEY_DOWN -> suggestSel = Math.min(suggestions.size() - 1, suggestSel + 1);
            case InputConstants.KEY_UP -> suggestSel = Math.max(-1, suggestSel - 1);
            case InputConstants.KEY_V -> {
                if (ctrl) {
                    String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                    if (clip != null) input.append(clip.replace('\n', ' ').trim());
                    if (input.length() > 120) input.setLength(120);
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

    boolean typed(char c) {
        if (!com.retrotech.tube.VideoLib.ok()) return false;
        if (!focused) return false;
        if (c >= ' ' && c != 127 && input.length() < 120) {
            input.append(c);
            typedAt = System.nanoTime();
            suggestSel = -1;
        }
        return true;
    }

    boolean focused() {
        return focused;
    }
}
