package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.Library.Album;
import com.retrotech.client.music.Library.Artist;
import com.retrotech.client.music.Library.Playlist;
import com.retrotech.client.music.Library.Track;
import com.retrotech.client.music.Loud;
import com.retrotech.client.music.Songbook;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.apps.MusicApp;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * «Музыка» на телефоне — в духе Apple Music: вкладки «Главная» и «Медиатека», круглая кнопка поиска, списки
 * плейлистов, исполнителей, альбомов и песен, страница альбома, мини-плеер над вкладками и полноэкранный
 * «Сейчас играет» с перемоткой и громкостью. Медиатека и плеер — те же, что на компьютере.
 */
final class PhoneMusic implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13;
    private static final int RED = 0xFFFA2D48;

    enum Kind { HOME, LIBRARY, SEARCH, PLAYLISTS, ARTISTS, ALBUMS, SONGS, ALBUM, ARTIST, PLAYLIST, PLACES, PLACE, PICK, PEOPLE }

    /** Страница со своей прокруткой (data — альбом, исполнитель или плейлист). */
    private static final class Page {
        final Kind kind;
        final Object data;
        float scroll, target, max;

        Page(Kind kind, Object data) {
            this.kind = kind;
            this.data = data;
        }
    }

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();
    private final Deque<Page> stack = new ArrayDeque<>();
    private Kind tab = Kind.LIBRARY;
    private final StringBuilder query = new StringBuilder();
    private long pageAt = System.nanoTime();
    // касание
    private int pressX, pressY;
    private float scrollStart;
    private boolean pressed, moved, seeking, volume;
    private float seekFrac;
    // «Сейчас играет»
    private boolean np;
    private long npAt = -1;

    PhoneMusic() {
        stack.push(new Page(Kind.LIBRARY, null));
    }

    private Page page() {
        return stack.peek();
    }

    /** «Места»: музыка, которая сама играет в церкви, кафе или на площади. */
    private final PhonePlaces places = new PhonePlaces(this);

    void hit(int x, int y, int w, int h, Runnable r) { hits.add(new Hit(x, y, w, h, r)); }

    /** Место, для которого сейчас выбирают музыку; 0 — обычная медиатека. */
    private int picking() {
        for (Page p : stack) if (p.kind == Kind.PICK) return (int) p.data;
        return 0;
    }

    private int place() { return page().kind == Kind.PLACE ? (int) page().data : 0; }

    void go(Kind k, Object data) {
        stack.push(new Page(k, data));
        pageAt = System.nanoTime();
        click(1.3F);
    }

    private void switchTab(Kind k) {
        places.stop(place());
        tab = k;
        stack.clear();
        stack.push(new Page(k, null));
        pageAt = System.nanoTime();
        click(1.2F);
    }

    @Override
    public boolean back() {
        if (np) {
            setNp(false);
            return true;
        }
        if (places.naming()) {
            places.stop(place());
            return true;
        }
        if (stack.size() > 1) {
            stack.pop();
            pageAt = System.nanoTime();
            click(1.1F);
            return true;
        }
        return false;
    }

    @Override
    public boolean wantsText() {
        return tab == Kind.SEARCH && stack.size() == 1 && !np || places.naming();
    }

    @Override
    public boolean lightStatus() {
        return !Theme.dark && npValue() < 0.5F;
    }

    /** Рисуем альбом из нескольких дисков (заголовки дисков в списке). */
    private boolean discs;

    // ------------------------------------------------------------------ кадр
    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        Page p = page();
        int bg = p.kind == Kind.PLACE || p.kind == Kind.PEOPLE ? Theme.BG2 : Theme.BG;
        fill(g, 0, 0, W, H, bg);
        p.scroll += (p.target - p.scroll) * 0.35F;
        if (Math.abs(p.target - p.scroll) < 0.05F) p.scroll = p.target;
        boolean npOpen = npValue() > 0.99F;
        int cmx = npOpen ? -999 : mx, cmy = npOpen ? -999 : my;
        // новая страница въезжает справа
        float in = Anim.easeOut(Math.min(1, (System.nanoTime() - pageAt) / 2.2e8F));
        g.pose().pushPose();
        g.pose().translate(Math.round(18 * (1 - in)), 0, 0);
        float baseFade = fade;                                       // поверх затухания при открытии/закрытии
        fade = baseFade * (0.4F + 0.6F * in);
        int bottom = H - (Tunes.current() != null ? 38 : 21);
        int y0 = TOP + (stack.size() > 1 ? 12 : 1);
        int contentH, barY = cmy;
        if (cmy >= bottom) cmy = -999;                                 // над вкладками строки не подсвечиваются
        try {
            contentH = switch (p.kind) {
                case HOME -> home(g, y0, cmx, cmy, bottom);
                case LIBRARY -> library(g, y0, cmx, cmy, bottom);
                case SEARCH -> search(g, y0, cmx, cmy, bottom);
                case PLAYLISTS -> playlists(g, y0, cmx, cmy, bottom);
                case ARTISTS -> artists(g, y0, cmx, cmy, bottom);
                case ALBUMS -> albums(g, y0, cmx, cmy, bottom);
                case SONGS -> songsPage(g, y0, cmx, cmy, bottom);
                case ALBUM -> album(g, y0, cmx, cmy, bottom);
                case ARTIST -> artist(g, y0, cmx, cmy, bottom);
                case PLAYLIST -> playlist(g, y0, cmx, cmy, bottom);
                case PLACES -> places.list(g, y0, p.scroll, cmx, cmy, bottom);
                case PLACE -> places.place(g, (int) p.data, y0, p.scroll, cmx, cmy, bottom);
                case PICK -> pick(g, y0, cmx, cmy, bottom);
                case PEOPLE -> places.people(g, y0, p.scroll, cmx, cmy, bottom);
            };
        } finally {
            fade = baseFade;
            g.pose().popPose();
        }
        p.max = Math.max(0, contentH - (bottom - y0) + 6);
        p.target = Math.max(0, Math.min(p.max, p.target));
        // верх: фон под строкой состояния и кнопка «назад»
        fill(g, 0, 0, W, TOP, bg);
        if (stack.size() > 1) {
            fill(g, 0, TOP, W, 11, bg);
            Page parent = stack.stream().skip(1).findFirst().orElse(null);
            String back = parent != null ? parent.kind == Kind.PLACE ? pageTitle(parent) : title(parent.kind) : "";
            boolean ob = in(2, TOP, 70, 11, cmx, cmy);
            glyph(g, OsAtlas.G_CHEV_L, 5, TOP + 2, RED);
            text(g, back, 12, TOP + 2, ob ? Theme.mix(RED, Theme.BG, 0.35F) : RED, false, 76);
            hits.add(new Hit(0, TOP, 88, 11, this::back));
            if (p.scroll > 14) {                                      // маленький заголовок, когда большой уехал
                String t = pageTitle(p);
                textRight(g, t, W - 6, TOP + 2, Theme.TEXT, true, Math.max(20, W - 20 - Math.min(76, width(back, false)) - 16));
            }
            if (p.scroll > 2) fill(g, 0, TOP + 11, W, 1, Theme.SEP);
        } else if (p.scroll > 2) fill(g, 0, TOP, W, 1, Theme.SEP);
        hits.add(new Hit(0, bottom, W, H - bottom, () -> {}));        // и не нажимаются
        miniPlayer(g, cmx, barY);
        tabBar(g, cmx, barY);
        float n = npValue();
        if (n > 0) nowPlaying(g, mx, my, n);
    }

    private String title(Kind k) {
        return tr(switch (k) {
            case HOME -> "os.retrotech.pm.home";
            case LIBRARY -> "os.retrotech.pm.library";
            case SEARCH -> "os.retrotech.pm.search";
            case PLAYLISTS -> "os.retrotech.pm.playlists";
            case ARTISTS -> "os.retrotech.pm.artists";
            case ALBUMS -> "os.retrotech.pm.albums";
            case PLACES -> "os.retrotech.places.title";
            case PLACE, PICK -> "os.retrotech.places.pick";
            case PEOPLE -> "os.retrotech.places.people";
            default -> "os.retrotech.pm.songs";
        });
    }

    private String pageTitle(Page p) {
        return switch (p.kind) {
            case ALBUM -> albumName(((Album) p.data).title());
            case ARTIST -> artistName(((Artist) p.data).name());
            case PLAYLIST -> ((Playlist) p.data).name();
            case PLACE -> {
                var o = com.retrotech.client.places.ClientPlaces.get((int) p.data);
                yield o == null ? "" : com.retrotech.client.places.PlaceForm.name(o);
            }
            default -> title(p.kind);
        };
    }

    /** Заголовок страницы (крупный жирный, одной высоты на всех страницах). Возвращает высоту. */
    int bigTitle(GuiGraphics g, String s, int y) {
        text(g, s, 7, y + 3, Theme.TEXT, true, W - 30);
        fill(g, 7, y + 13, Math.min(width(s, true), W - 30), 1, Theme.alpha(RED, 0x99));
        return 18;
    }

    // ------------------------------------------------------------------ страницы
    private int library(GuiGraphics g, int y0, int mx, int my, int bottom) {
        Library lib = Library.get();
        int y = y0 - Math.round(page().scroll), start = y;
        y += bigTitle(g, title(Kind.LIBRARY), y);
        var player = Minecraft.getInstance().player;
        if (player != null) {
            disc(g, W - 20, y - 18, 14, 0xFFE5D4FF);
            playerFace(g, player.getSkin(), W - 18, y - 16, 10);
        }
        if (lib.tracks.isEmpty()) {
            glyphCentered(g, OsAtlas.G_NOTE, W / 2, y + 16, Theme.TEXT3);
            textCentered(g, tr("os.retrotech.pm.empty"), W / 2, y + 26, Theme.TEXT, true, W - 12);
            textCentered(g, tr("os.retrotech.pm.empty_hint"), W / 2, y + 36, Theme.TEXT2, false, W - 12);
            y += 48;
        } else {
            y = coverGrid(g, lib.albums.subList(0, Math.min(6, lib.albums.size())), y + 2, mx, my, bottom, 3) + 2;
        }
        String[] keys = {"playlists", "artists", "albums", "songs"};
        Sprite[] icons = {OsAtlas.G_LIST, OsAtlas.G_PERSON, OsAtlas.G_DISC, OsAtlas.G_NOTE};
        Kind[] kinds = {Kind.PLAYLISTS, Kind.ARTISTS, Kind.ALBUMS, Kind.SONGS};
        for (int i = 0; i < 4; i++) {
            Kind k = kinds[i];
            y = navRow(g, y, icons[i], tr("os.retrotech.pm." + keys[i]), mx, my, bottom, () -> go(k, null));
        }
        if (lib.albums.size() > 1) {
            y += 6;
            text(g, tr("os.retrotech.pm.recent"), 7, y, Theme.TEXT, true, W - 14);
            y += 12;
            List<Album> recent = new ArrayList<>(lib.albums);
            java.util.Collections.reverse(recent);
            y = coverGrid(g, recent.subList(0, Math.min(4, recent.size())), y, mx, my, bottom, 2);
        }
        return y - start;
    }

    /** С чего начать выбор музыки для места. */
    private int pick(GuiGraphics g, int y0, int mx, int my, int bottom) {
        int y = y0 - Math.round(page().scroll), start = y;
        y += bigTitle(g, title(Kind.PICK), y);
        for (String s : com.retrotech.client.places.PlaceForm.wrap(tr("os.retrotech.places.pick_hint"), W - 14)) {
            text(g, s, 7, y, Theme.TEXT2, false, W - 12);
            y += 9;
        }
        y += 5;
        y = navRow(g, y, OsAtlas.G_DISC, title(Kind.ALBUMS), mx, my, bottom, () -> go(Kind.ALBUMS, null));
        y = navRow(g, y, OsAtlas.G_NOTE, title(Kind.SONGS), mx, my, bottom, () -> go(Kind.SONGS, null));
        y = navRow(g, y, OsAtlas.G_PERSON, title(Kind.ARTISTS), mx, my, bottom, () -> go(Kind.ARTISTS, null));
        y += 8;
        List<Playlist> pls = new ArrayList<>(Songbook.playlists());
        pls.removeIf(p -> p.tracks().isEmpty());
        if (!pls.isEmpty()) {
            text(g, title(Kind.PLAYLISTS), 7, y, Theme.TEXT, true, W - 14);
            y += 12;
            for (Playlist pl : pls) y = playlistRow(g, y, pl, mx, my, bottom);
        }
        return y - start;
    }

    private int home(GuiGraphics g, int y0, int mx, int my, int bottom) {
        Library lib = Library.get();
        int y = y0 - Math.round(page().scroll), start = y;
        y += bigTitle(g, title(Kind.HOME), y);
        // «Перемешать все»
        boolean can = !lib.tracks.isEmpty();
        boolean ob = can && visible(y, 14, bottom) && in(6, y, W - 12, 14, mx, my);
        rect(g, 6, y, W - 12, 14, 5, ob ? Theme.HOVER : Theme.CONTROL);
        String sh = tr("os.retrotech.pm.shuffle_all");
        int tw = width(sh, true) + 12;
        glyph(g, OsAtlas.G_SHUFFLE, W / 2 - tw / 2, y + 4, can ? RED : Theme.TEXT3);
        text(g, sh, W / 2 - tw / 2 + 12, y + 3, can ? RED : Theme.TEXT3, true, W - 30);
        if (can && visible(y, 14, bottom)) hits.add(new Hit(6, y, W - 12, 14, () -> shuffle(lib.tracks)));
        y += 20;
        Track cur = Tunes.current();
        if (cur != null) {
            rect(g, 6, y, W - 12, 34, 6, Theme.CARD);
            outline(g, 6, y, W - 12, 34, 6, Theme.SEP);
            MusicApp.cover(g, cur.cover(), 9, y + 3, 28);
            text(g, cur.title(), 41, y + 7, Theme.TEXT, true, W - 70);
            text(g, artistName(cur.artist()), 41, y + 18, Theme.TEXT2, false, W - 70);
            iconBtn(g, Tunes.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, W - 24, y + 11, RED, mx, my, bottom, Tunes::toggle);
            if (visible(y, 34, bottom)) hits.add(new Hit(6, y, W - 36, 34, () -> setNp(true)));
            y += 40;
        }
        if (!lib.albums.isEmpty()) {
            text(g, tr("os.retrotech.pm.foryou"), 7, y, Theme.TEXT, true, W - 14);
            y += 12;
            List<Album> pick = new ArrayList<>(lib.albums);
            var level = Minecraft.getInstance().level;
            long seed = level != null ? level.getDayTime() / 24000L : 0;
            java.util.Collections.shuffle(pick, new java.util.Random(seed));      // подборка меняется раз в игровой день
            y = coverGrid(g, pick.subList(0, Math.min(4, pick.size())), y, mx, my, bottom, 2);
        }
        List<Playlist> pls = new ArrayList<>(Songbook.playlists());
        pls.removeIf(p -> p.tracks().isEmpty());
        if (!pls.isEmpty()) {
            y += 4;
            text(g, tr("os.retrotech.pm.playlists"), 7, y, Theme.TEXT, true, W - 14);
            y += 12;
            for (Playlist pl : pls) y = playlistRow(g, y, pl, mx, my, bottom);
        }
        return y - start;
    }

    private int search(GuiGraphics g, int y0, int mx, int my, int bottom) {
        Library lib = Library.get();
        int y = y0 - Math.round(page().scroll), start = y;
        y += bigTitle(g, title(Kind.SEARCH), y);
        rect(g, 6, y, W - 12, 14, 5, Theme.CONTROL);
        glyph(g, OsAtlas.G_SEARCH, 10, y + 4, Theme.TEXT3);
        String q = query.toString();
        if (q.isEmpty()) text(g, tr("os.retrotech.pm.search_hint"), 21, y + 3, Theme.TEXT3, false, W - 40);
        else {
            String vis = q;
            while (width(vis, false) > W - 44 && vis.length() > 1) vis = vis.substring(1);
            int e = text(g, vis, 21, y + 3, Theme.TEXT, false, W - 40);
            if ((System.nanoTime() / 500_000_000L) % 2 == 0) fill(g, 21 + e + 1, y + 3, 1, 8, RED);
            glyph(g, OsAtlas.G_X, W - 17, y + 4, Theme.TEXT3);
            if (visible(y, 14, bottom)) hits.add(new Hit(W - 22, y, 16, 14, () -> query.setLength(0)));
        }
        y += 20;
        if (q.isEmpty()) {
            if (!lib.artists.isEmpty()) {
                text(g, tr("os.retrotech.pm.artists"), 7, y, Theme.TEXT, true, W - 14);
                y += 12;
                for (Artist a : lib.artists) y = artistRow(g, y, a, mx, my, bottom);
            }
        } else {
            String low = q.toLowerCase(Locale.ROOT);
            List<Track> found = new ArrayList<>();
            for (Track t : lib.tracks) {
                if (contains(t.title(), low) || contains(t.artist(), low) || contains(t.album(), low)) found.add(t);
                if (found.size() >= 50) break;
            }
            if (found.isEmpty()) {
                textCentered(g, tr("os.retrotech.pm.nothing"), W / 2, y + 10, Theme.TEXT2, false, W - 12);
                y += 24;
            } else for (int i = 0; i < found.size(); i++) y = songRow(g, y, found, i, mx, my, bottom);
        }
        return y - start;
    }

    private static boolean contains(String s, String low) {
        return s != null && s.toLowerCase(Locale.ROOT).contains(low);
    }

    private int playlists(GuiGraphics g, int y0, int mx, int my, int bottom) {
        int y = y0 - Math.round(page().scroll), start = y;
        y += bigTitle(g, title(Kind.PLAYLISTS), y);
        List<Playlist> list = Songbook.playlists();
        if (list.isEmpty()) y = emptyLine(g, y);
        for (Playlist pl : list) y = playlistRow(g, y, pl, mx, my, bottom);
        return y - start;
    }

    private int artists(GuiGraphics g, int y0, int mx, int my, int bottom) {
        int y = y0 - Math.round(page().scroll), start = y;
        y += bigTitle(g, title(Kind.ARTISTS), y);
        List<Artist> list = Library.get().artists;
        if (list.isEmpty()) y = emptyLine(g, y);
        for (Artist a : list) y = artistRow(g, y, a, mx, my, bottom);
        return y - start;
    }

    private int albums(GuiGraphics g, int y0, int mx, int my, int bottom) {
        int y = y0 - Math.round(page().scroll), start = y;
        y += bigTitle(g, title(Kind.ALBUMS), y);
        List<Album> list = Library.get().albums;
        if (list.isEmpty()) y = emptyLine(g, y);
        y = coverGrid(g, list, y, mx, my, bottom, 2);
        return y - start;
    }

    private int songsPage(GuiGraphics g, int y0, int mx, int my, int bottom) {
        int y = y0 - Math.round(page().scroll), start = y;
        y += bigTitle(g, title(Kind.SONGS), y);
        List<Track> list = Library.get().tracks;
        if (list.isEmpty()) y = emptyLine(g, y);
        else y = playButtons(g, y, list, mx, my, bottom);
        for (int i = 0; i < list.size(); i++) y = songRow(g, y, list, i, mx, my, bottom);
        return y - start;
    }

    private int album(GuiGraphics g, int y0, int mx, int my, int bottom) {
        Album a = (Album) page().data;
        discs = a.multiDisc();
        try {
            return collection(g, y0, a.cover(), albumName(a.title()), artistName(a.artist()), a.year(), a.tracks(), mx, my, bottom, true);
        } finally {
            discs = false;
        }
    }

    private int playlist(GuiGraphics g, int y0, int mx, int my, int bottom) {
        Playlist pl = Songbook.find(((Playlist) page().data).id());           // список мог поменяться
        if (pl == null) pl = (Playlist) page().data;
        return collection(g, y0, pl.cover(), pl.name(), tr("os.retrotech.pm.count", pl.tracks().size()), null, pl.tracks(), mx, my, bottom, false);
    }

    private int artist(GuiGraphics g, int y0, int mx, int my, int bottom) {
        Artist a = (Artist) page().data;
        int y = y0 - Math.round(page().scroll), start = y;
        y += bigTitle(g, artistName(a.name()), y);
        y = playButtons(g, y, a.tracks(), mx, my, bottom);
        if (a.albums().size() > 1) {
            text(g, tr("os.retrotech.pm.albums"), 7, y, Theme.TEXT, true, W - 14);
            y = coverGrid(g, a.albums(), y + 12, mx, my, bottom, 2);
            y += 2;
            text(g, tr("os.retrotech.pm.songs"), 7, y, Theme.TEXT, true, W - 14);
            y += 12;
        }
        for (int i = 0; i < a.tracks().size(); i++) y = songRow(g, y, a.tracks(), i, mx, my, bottom);
        return y - start;
    }

    /** Альбом или плейлист: обложка, название, исполнитель, «Слушать»/«Перемешать» и треки с номерами. */
    private int collection(GuiGraphics g, int y0, String cover, String name, String sub, String year, List<Track> tracks,
                           int mx, int my, int bottom, boolean numbers) {
        int y = y0 - Math.round(page().scroll) + 2, start = y;
        int cs = 64;
        shadow(g, W / 2 - cs / 2, y, cs, cs, 5, 18);
        MusicApp.cover(g, cover, W / 2 - cs / 2, y, cs);
        y += cs + 5;
        textCentered(g, name, W / 2, y, Theme.TEXT, true, W - 12);
        textCentered(g, sub, W / 2, y + 10, RED, false, W - 12);
        y += 20;
        if (year != null && !year.isEmpty()) {
            textCentered(g, year, W / 2, y - 1, Theme.TEXT3, false, W - 12);
            y += 10;
        }
        y = playButtons(g, y + 2, tracks, mx, my, bottom);
        int lastDisc = -1;
        for (int i = 0; i < tracks.size(); i++) {
            Track t = tracks.get(i);
            int rh = 14;
            int disc = Math.max(1, t.disc());
            if (discs && disc != lastDisc) {                            // «Диск 1», «Диск 2» — как в Apple Music
                lastDisc = disc;
                if (visible(y, 16, bottom)) {
                    glyph(g, OsAtlas.G_DISC, 7, y + 4, Theme.TEXT3);
                    text(g, tr("os.retrotech.pm.disc", disc), 18, y + 5, Theme.TEXT, true, W - 26);
                    fill(g, 7, y + 15, W - 7, 1, Theme.SEP);
                }
                y += 16;
            }
            if (visible(y, rh, bottom)) {
                boolean cur = t.equals(Tunes.current());
                boolean over = in(0, y, W, rh, mx, my);
                if (over) fill(g, 0, y, W, rh, Theme.HOVER);
                if (cur) bars(g, 8, y + 4);
                else textRight(g, String.valueOf(numbers && t.number() > 0 ? t.number() : i + 1), 15, y + 3, Theme.TEXT3, false, 12);
                String len = t.seconds() > 0 ? Library.time(t.seconds()) : "";
                int lw = width(len, false);
                text(g, t.title(), 20, y + 3, t.missing() ? Theme.TEXT3 : cur ? RED : Theme.TEXT, false, W - 31 - lw);
                if (lw > 0) textRight(g, len, W - 7, y + 3, Theme.TEXT3, false, lw + 2);
                fill(g, 20, y + rh - 1, W - 20, 1, Theme.SEP);
                int k = i;
                if (!t.missing()) hits.add(new Hit(0, y, W, rh, () -> play(tracks, k)));
            }
            y += rh;
        }
        return y - start + 2;
    }

    // ------------------------------------------------------------------ элементы
    boolean visible(int y, int h, int bottom) {
        int top = TOP + (stack.size() > 1 ? 12 : 1);
        return y + h > top && y < H;                          // под полупрозрачной полосой вкладок содержимое тоже видно
    }

    private int emptyLine(GuiGraphics g, int y) {
        textCentered(g, tr("os.retrotech.pm.empty"), W / 2, y + 8, Theme.TEXT2, false, W - 12);
        return y + 24;
    }

    /** Сетка обложек (3 или 2 в ряд) с названием и исполнителем; нажатие — страница альбома. */
    private int coverGrid(GuiGraphics g, List<Album> list, int y, int mx, int my, int bottom, int cols) {
        int gap = cols == 3 ? 4 : 6, cw = (W - 12 - gap * (cols - 1)) / cols;
        int rowH = cw + (cols == 3 ? 12 : 23);
        for (int i = 0; i < list.size(); i++) {
            Album a = list.get(i);
            int x = 6 + (i % cols) * (cw + gap), yy = y + (i / cols) * rowH;
            if (!visible(yy, rowH, bottom)) continue;
            boolean over = in(x, yy, cw, rowH - 2, mx, my);
            MusicApp.cover(g, a.cover(), x, yy - (over ? 1 : 0), cw);
            text(g, albumName(a.title()), x, yy + cw + 2, Theme.TEXT, cols == 2, cw);
            if (cols == 2) text(g, artistName(a.artist()), x, yy + cw + 13, Theme.TEXT2, false, cw);
            hits.add(new Hit(x, yy, cw, rowH - 2, () -> go(Kind.ALBUM, a)));
        }
        return y + (list.size() + cols - 1) / cols * rowH;
    }

    int navRow(GuiGraphics g, int y, Sprite icon, String label, int mx, int my, int bottom, Runnable r) {
        int rh = 15;
        if (visible(y, rh, bottom)) {
            boolean over = in(0, y, W, rh, mx, my);
            if (over) fill(g, 0, y, W, rh, Theme.HOVER);
            glyphCentered(g, icon, 12, y + rh / 2, RED);
            text(g, label, 22, y + 4, Theme.TEXT, false, W - 40);
            glyph(g, OsAtlas.G_CHEV_R, W - 12, y + 4, Theme.TEXT3);
            fill(g, 22, y + rh - 1, W - 22, 1, Theme.SEP);
            hits.add(new Hit(0, y, W, rh, r));
        }
        return y + rh;
    }

    private int songRow(GuiGraphics g, int y, List<Track> list, int i, int mx, int my, int bottom) {
        int rh = 23;
        if (visible(y, rh, bottom)) {
            Track t = list.get(i);
            boolean cur = t.equals(Tunes.current());
            boolean over = in(0, y, W, rh, mx, my);
            if (over) fill(g, 0, y, W, rh, Theme.HOVER);
            MusicApp.cover(g, t.cover(), 6, y + 2, 18);
            text(g, t.title(), 27, y + 2, cur ? RED : Theme.TEXT, false, W - 34);
            text(g, artistName(t.artist()), 27, y + 13, Theme.TEXT2, false, W - 34);
            fill(g, 27, y + rh - 1, W - 27, 1, Theme.SEP);
            hits.add(new Hit(0, y, W, rh, () -> play(list, i)));
        }
        return y + rh;
    }

    private int artistRow(GuiGraphics g, int y, Artist a, int mx, int my, int bottom) {
        int rh = 18;
        if (visible(y, rh, bottom)) {
            boolean over = in(0, y, W, rh, mx, my);
            if (over) fill(g, 0, y, W, rh, Theme.HOVER);
            int[] pal = Library.palette(a.cover());
            disc(g, 7, y + 2, 14, pal[0]);
            String n = artistName(a.name());
            String ini = n.isEmpty() ? "?" : n.substring(0, 1).toUpperCase(Locale.ROOT);
            textCentered(g, ini, 14, y + 5, Theme.WHITE, true, 12);
            text(g, n, 26, y + 5, Theme.TEXT, false, W - 42);
            glyph(g, OsAtlas.G_CHEV_R, W - 12, y + 6, Theme.TEXT3);
            fill(g, 26, y + rh - 1, W - 26, 1, Theme.SEP);
            hits.add(new Hit(0, y, W, rh, () -> go(Kind.ARTIST, a)));
        }
        return y + rh;
    }

    private int playlistRow(GuiGraphics g, int y, Playlist pl, int mx, int my, int bottom) {
        int rh = 23;
        if (visible(y, rh, bottom)) {
            boolean over = in(0, y, W, rh, mx, my);
            if (over) fill(g, 0, y, W, rh, Theme.HOVER);
            MusicApp.cover(g, pl.cover(), 6, y + 2, 18);
            text(g, pl.name(), 27, y + 2, Theme.TEXT, false, W - 42);
            text(g, tr("os.retrotech.pm.count", pl.tracks().size()), 27, y + 13, Theme.TEXT2, false, W - 42);
            glyph(g, OsAtlas.G_CHEV_R, W - 12, y + 8, Theme.TEXT3);
            fill(g, 27, y + rh - 1, W - 27, 1, Theme.SEP);
            hits.add(new Hit(0, y, W, rh, () -> go(Kind.PLAYLIST, pl)));
        }
        return y + rh;
    }

    /** «Слушать» — широкая серая кнопка с красным текстом, рядом круглая «Перемешать». */
    private int playButtons(GuiGraphics g, int y, List<Track> tracks, int mx, int my, int bottom) {
        boolean vis = visible(y, 14, bottom) && !tracks.isEmpty();
        int bw = W - 12 - 18;
        boolean over = vis && in(6, y, bw, 14, mx, my);
        rect(g, 6, y, bw, 14, 5, over ? Theme.HOVER : Theme.CONTROL);
        String label = tr(picking() != 0 ? "os.retrotech.places.set" : "os.retrotech.pm.play");
        int tw = width(label, true) + 10;
        glyph(g, picking() != 0 ? OsAtlas.G_PIN : OsAtlas.G_PLAY, 6 + bw / 2 - tw / 2, y + 4, RED);
        text(g, label, 6 + bw / 2 - tw / 2 + 10, y + 3, RED, true, bw - 14);
        if (vis) hits.add(new Hit(6, y, bw, 14, () -> {
            if (set(tracks, false)) return;
            Tunes.setShuffle(false);
            play(tracks, 0);
        }));
        int sx = W - 20;
        boolean os = vis && in(sx, y, 14, 14, mx, my);
        disc(g, sx, y, 14, os ? Theme.HOVER : Theme.CONTROL);
        glyphCentered(g, OsAtlas.G_SHUFFLE, sx + 7, y + 7, RED);
        if (vis) hits.add(new Hit(sx, y, 14, 14, () -> shuffle(tracks)));
        return y + 20;
    }

    private void iconBtn(GuiGraphics g, Sprite s, int x, int y, int color, int mx, int my, int bottom, Runnable r) {
        boolean over = in(x - 2, y - 2, 16, 16, mx, my);
        if (over) disc(g, x - 2, y - 2, 16, Theme.HOVER);
        glyphCentered(g, s, x + 6, y + 6, color);
        if (visible(y, 12, bottom)) hits.add(new Hit(x - 2, y - 2, 16, 16, () -> {
            click(1.2F);
            r.run();
        }));
    }

    /** Три «прыгающих» столбика у играющей песни. */
    private static void bars(GuiGraphics g, int x, int y) {
        long t = System.nanoTime() / 90_000_000L;
        for (int i = 0; i < 3; i++) {
            int h = Tunes.playing() ? 2 + (int) ((t * (i + 2) + i * 3) % 5) : 2;
            fill(g, x + i * 2, y + 6 - h, 1, h, RED);
        }
    }

    // ------------------------------------------------------------------ мини-плеер и вкладки
    private void miniPlayer(GuiGraphics g, int mx, int my) {
        Track cur = Tunes.current();
        if (cur == null) return;
        int x = 6, y = H - 36, w = W - 12, h = 16;
        rect(g, x, y + 1, w, h, 8, 0x22000000);
        rect(g, x, y, w, h, 8, Theme.dark ? 0xF02C2C30 : 0xF2FFFFFF);
        outline(g, x, y, w, h, 8, Theme.dark ? 0x22FFFFFF : 0x14000000);
        MusicApp.cover(g, cur.cover(), x + 3, y + 2, 12);
        text(g, cur.title(), x + 19, y + 4, Theme.TEXT, true, w - 52);
        int bx = x + w - 30;
        mini(g, Tunes.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, bx, y + 2, mx, my, Tunes::toggle);
        mini(g, OsAtlas.G_NEXT, bx + 14, y + 2, mx, my, Tunes::next);
        hits.add(new Hit(x, y, w - 32, h, () -> setNp(true)));        // добавлен после содержимого — проверяется раньше
    }

    private void mini(GuiGraphics g, Sprite s, int x, int y, int mx, int my, Runnable r) {
        boolean over = in(x, y, 12, 12, mx, my);
        if (over) disc(g, x, y, 12, Theme.HOVER);
        glyphCentered(g, s, x + 6, y + 6, Theme.TEXT);
        hits.add(new Hit(x, y, 12, 12, () -> {
            click(1.2F);
            r.run();
        }));
    }

    private void tabBar(GuiGraphics g, int mx, int my) {
        int y = H - 19, h = 15, pw = W - 32;
        // мягкая подложка, чтобы содержимое под вкладками не мешало
        for (int i = 0; i < 6; i++) fill(g, 0, y - 6 + i, W, 1, Theme.alpha(Theme.BG, (int) (0x40 * (i + 1) / 6F)));
        fill(g, 0, y, W, H - y, Theme.alpha(Theme.BG, 0x40));
        rect(g, 6, y + 1, pw, h, 8, 0x1A000000);
        rect(g, 6, y, pw, h, 8, Theme.dark ? 0xF02C2C30 : 0xF2FFFFFF);
        outline(g, 6, y, pw, h, 8, Theme.dark ? 0x22FFFFFF : 0x14000000);
        Kind[] tabs = {Kind.HOME, Kind.LIBRARY, Kind.PLACES};
        Sprite[] icons = {OsAtlas.G_HOME, OsAtlas.G_GRID, OsAtlas.G_PIN};
        int tw = (pw - 4) / 3;
        for (int i = 0; i < 3; i++) {
            int x = 8 + i * tw;
            boolean sel = tab == tabs[i];
            if (sel) rect(g, x, y + 2, tw, h - 4, 6, Theme.alpha(RED, 0x26));
            glyphCentered(g, icons[i], x + tw / 2, y + h / 2, sel ? RED : Theme.TEXT2);
            Kind k = tabs[i];
            hits.add(new Hit(x, y, tw, h, () -> {
                if (tab == k && stack.size() > 1) {                    // повторное нажатие — к началу вкладки
                    while (stack.size() > 1) stack.pop();
                    pageAt = System.nanoTime();
                } else if (tab != k) switchTab(k);
            }));
        }
        int sx = W - 22;
        boolean sel = tab == Kind.SEARCH;
        disc(g, sx, y, 16, Theme.dark ? 0xF02C2C30 : 0xF2FFFFFF);
        if (sel) disc(g, sx + 2, y + 2, 12, Theme.alpha(RED, 0x26));
        glyphCentered(g, OsAtlas.G_SEARCH, sx + 8, y + 8, sel ? RED : Theme.TEXT2);
        hits.add(new Hit(sx, y, 16, 16, () -> {
            if (tab != Kind.SEARCH) switchTab(Kind.SEARCH);
        }));
    }

    // ------------------------------------------------------------------ «Сейчас играет»
    private void setNp(boolean on) {
        if (on && Tunes.current() == null) return;
        if (np == on) return;
        np = on;
        npAt = System.nanoTime();
        click(on ? 1.4F : 1.1F);
    }

    private float npValue() {
        if (npAt < 0) return 0;
        float k = Math.min(1, (System.nanoTime() - npAt) / 3.0e8F);
        return np ? Anim.easeOut(k) : 1 - Anim.easeOut(k);
    }

    private void nowPlaying(GuiGraphics g, int mx, int my, float n) {
        Track cur = Tunes.current();
        if (cur == null) {
            np = false;
            return;
        }
        int dy = Math.round(H * (1 - n));
        g.pose().pushPose();
        g.pose().translate(0, dy, 0);
        int[] pal = Library.palette(cur.cover());
        int top = Theme.mix(pal[0], 0xFF000000, 0.35F), bot = Theme.mix(pal[Math.min(1, pal.length - 1)], 0xFF000000, 0.6F);
        for (int y = 0; y < H; y += 2) fill(g, 0, y, W, 2, Theme.mix(top, bot, y / (float) H));
        int imy = my - dy;
        boolean live = n > 0.99F;
        hits.clear();                                                    // плеер закрывает всё под собой
        int ix = live ? mx : -999, iy = live ? imy : -999;
        pill(g, W / 2 - 9, 15, 18, 3, 0x80FFFFFF);
        if (live) hits.add(new Hit(W / 2 - 24, 11, 48, 10, () -> setNp(false)));
        int cs = 70, cx = W / 2 - cs / 2, cy = 21;
        boolean playing = Tunes.playing();
        int shrink = playing ? 0 : 6;                                    // на паузе обложка чуть уменьшается (как в iOS)
        shadow(g, cx + shrink, cy + shrink, cs - 2 * shrink, cs - 2 * shrink, 5, 60);
        MusicApp.cover(g, cur.cover(), cx + shrink, cy + shrink, cs - 2 * shrink);
        int y = cy + cs + 4;
        text(g, cur.title(), 8, y, 0xFFFFFFFF, true, W - 32);
        text(g, artistName(cur.artist()), 8, y + 11, 0xB3FFFFFF, false, W - 32);
        if (!cur.stream()) {                                             // сердечко и «колонка» — справа от названия
            boolean liked = Songbook.liked(cur), oh = in(W - 21, y - 2, 16, 12, ix, iy), ob = in(W - 21, y + 9, 16, 12, ix, iy);
            glyph(g, OsAtlas.G_HEART, W - 17, y, liked ? 0xFFFF5C74 : oh ? 0xE6FFFFFF : 0x80FFFFFF);
            hits.add(new Hit(W - 21, y - 2, 16, 12, () -> {
                click(1.3F);
                Songbook.like(cur);
            }));
            if (Loud.on() && Loud.available()) rect(g, W - 18, y + 9, 11, 11, 2, 0xE6FFFFFF);
            glyph(g, OsAtlas.G_BOOM, W - 16, y + 10, !Loud.available() ? 0x40FFFFFF : Loud.on() ? 0xFF303036 : ob ? 0xE6FFFFFF : 0x99FFFFFF);
            if (Loud.available()) hits.add(new Hit(W - 21, y + 9, 16, 12, () -> {
                click(1.3F);
                Loud.toggle();
            }));
        }
        // перемотка
        int py = y + 24, bx = 8, bw = W - 16;
        float frac = cur.seconds() > 0 ? Math.min(1, Tunes.positionMs(0) / (cur.seconds() * 1000F)) : 0;
        if (seeking) frac = seekFrac;
        int th = seeking ? 3 : 2;
        rect(g, bx, py - th / 2, bw, th, 1, 0x40FFFFFF);
        rect(g, bx, py - th / 2, Math.round(bw * frac), th, 1, 0xE6FFFFFF);
        if (cur.seconds() > 0) {
            int el = Math.round(frac * cur.seconds());
            text(g, Library.time(el), bx, py + 4, 0x99FFFFFF, false, 40);
            textRight(g, "-" + Library.time(Math.max(0, cur.seconds() - el)), bx + bw, py + 4, 0x99FFFFFF, false, 40);
        }
        // кнопки
        int cyb = py + 18;
        npBtn(g, OsAtlas.G_PREV, W / 2 - 34, cyb, ix, iy, Tunes::prev, 1);
        npBtn(g, playing ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, W / 2, cyb, ix, iy, Tunes::toggle, 2);
        npBtn(g, OsAtlas.G_NEXT, W / 2 + 34, cyb, ix, iy, Tunes::next, 1);
        // громкость
        int vy = cyb + 16;
        glyph(g, OsAtlas.G_SPEAKER_S, 6, vy - 3, 0x99FFFFFF);
        int vx = 16, vw = W - 32;
        float v = PhonePrefs.volume() / 100F;
        rect(g, vx, vy - 1, vw, volume ? 3 : 2, 1, 0x40FFFFFF);
        rect(g, vx, vy - 1, Math.round(vw * v), volume ? 3 : 2, 1, 0xE6FFFFFF);
        glyph(g, OsAtlas.G_SPEAKER, W - 13, vy - 3, 0x99FFFFFF);
        npSeek = new int[] {bx, py - 5, bw, 12};
        npVol = new int[] {vx, vy - 5, vw, 10};
        g.pose().popPose();
    }

    private int[] npSeek, npVol;

    private void npBtn(GuiGraphics g, Sprite s, int cx, int cy, int mx, int my, Runnable r, int scale) {
        int hw = 7 + 2 * scale;                                         // у паузы кружок лишь чуть больше: рядом время и громкость
        boolean over = in(cx - hw, cy - hw, hw * 2, hw * 2, mx, my);
        if (over) disc(g, cx - hw, cy - hw, hw * 2, 0x26FFFFFF);
        glyph(g, s, cx - s.w() * scale / 2, cy - s.h() * scale / 2, 0xFFFFFFFF, scale);
        hits.add(new Hit(cx - hw, cy - hw, hw * 2, hw * 2, () -> {
            click(1.2F);
            r.run();
        }));
    }

    // ------------------------------------------------------------------ касания
    @Override
    public void press(int x, int y) {
        pressX = x;
        pressY = y;
        pressed = true;
        moved = false;
        scrollStart = page().target;
        if (npValue() <= 0 && y < H - (Tunes.current() != null ? 38 : 21) && onPlaces() && places.form.press(x, y)) return;
        if (npValue() > 0.99F) {
            if (npSeek != null && in(npSeek[0] - 3, npSeek[1], npSeek[2] + 6, npSeek[3], x, y)) {
                seeking = true;
                seekFrac = Math.max(0, Math.min(1, (x - npSeek[0]) / (float) npSeek[2]));
            } else if (npVol != null && in(npVol[0] - 3, npVol[1], npVol[2] + 6, npVol[3], x, y)) {
                volume = true;
                setVolume(x);
            }
        }
    }

    @Override
    public void drag(int x, int y) {
        if (!pressed) return;
        if (places.form.dragging()) {
            places.form.drag(x);
            return;
        }
        if (seeking) {
            seekFrac = Math.max(0, Math.min(1, (x - npSeek[0]) / (float) npSeek[2]));
            return;
        }
        if (volume) {
            setVolume(x);
            return;
        }
        if (Math.abs(y - pressY) > 3 || Math.abs(x - pressX) > 3) moved = true;
        if (np) {
            if (y - pressY > 24) {                                       // смахнуть вниз — свернуть плеер
                pressed = false;
                setNp(false);
            }
            return;
        }
        if (moved) page().target = Math.max(0, Math.min(page().max, scrollStart - (y - pressY)));
    }

    @Override
    public void release(int x, int y) {
        if (places.form.dragging()) places.form.release();
        else if (seeking) {
            seeking = false;
            Tunes.seek(seekFrac);
        } else if (volume) {
            volume = false;
            PhonePrefs.save();
        } else if (pressed && !moved) {
            if (places.naming() && y < H - 21) {
                places.stop(place());
                pressed = false;
                return;
            }
            if (np || !over(x, y))
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (in(h.x, h.y, h.w, h.h, x, y)) {
                    h.run.run();
                    break;
                }
            }
        }
        pressed = false;
    }

    private void setVolume(int x) {
        float v = Math.max(0, Math.min(1, (x - npVol[0]) / (float) npVol[2]));
        PhonePrefs.setVolume(Math.round(v * 100));
        com.retrotech.client.music.MusicPlayer.phoneVolume = PhonePrefs.volume();
    }

    @Override
    public void scroll(double delta) {
        if (np) return;
        Page p = page();
        p.target = Math.max(0, Math.min(p.max, p.target - (float) delta * 14));
    }

    @Override
    public boolean key(int key) {
        if (places.key(place(), key)) return true;
        if (tab == Kind.SEARCH && stack.size() == 1 && key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) {
            if (query.length() > 0) query.setLength(query.length() - 1);
            return true;
        }
        return false;
    }

    @Override
    public void typed(char c) {
        if (places.naming()) {
            places.typed(c);
            return;
        }
        if (tab != Kind.SEARCH || stack.size() != 1 || np) return;
        if (c >= ' ' && query.length() < 40) query.append(c);
    }

    // ------------------------------------------------------------------ разное
    private boolean onPlaces() { return page().kind == Kind.PLACES || page().kind == Kind.PLACE || page().kind == Kind.PEOPLE; }

    /** Нажали на строку настройки; вкладки и мини-плеер поверх неё — важнее. */
    private boolean over(int x, int y) { return onPlaces() && y < H - (Tunes.current() != null ? 38 : 21) && places.form.tap(x, y); }

    /** Выбирают музыку для места: вместо проигрывания — поставить и вернуться. */
    private boolean set(List<Track> list, boolean mix) {
        int id = picking();
        if (id == 0) return false;
        click(1.4F);
        places.picked(id, list, mix);
        while (stack.size() > 1 && page().kind != Kind.PLACE) stack.pop();
        pageAt = System.nanoTime();
        return true;
    }

    private void play(List<Track> list, int i) {
        if (set(List.of(list.get(i)), false)) return;
        click(1.3F);
        Tunes.play(list, i);
    }

    private void shuffle(List<Track> list) {
        if (list.isEmpty() || set(list, true)) return;
        click(1.3F);
        Tunes.setShuffle(true);
        Tunes.play(list, new java.util.Random().nextInt(list.size()));
    }

    private static String artistName(String a) {
        return a != null ? a : tr("os.retrotech.music.unknown");
    }

    private static String albumName(String a) {
        return a != null ? a : tr("os.retrotech.music.singles");
    }

    private static void click(float pitch) {
        PhoneOs.click(pitch);
    }
}
