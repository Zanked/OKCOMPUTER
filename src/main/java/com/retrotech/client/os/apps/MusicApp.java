package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.Library.Album;
import com.retrotech.client.music.Library.Artist;
import com.retrotech.client.music.Library.Playlist;
import com.retrotech.client.music.Library.Track;
import com.retrotech.client.music.Meter;
import com.retrotech.client.music.Loud;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.music.Songbook;
import com.retrotech.client.os.MenuItem;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Smooth;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * «Музыка»: .ogg из папки paranoid/music, альбомы и исполнители по тегам, подпапки = плейлисты.
 * Плеер — в панели инструментов, как у настольного медиаплеера: кнопки, «табло» с обложкой и громкость.
 */
public class MusicApp implements OsApp {
    private enum View { HOME, ALBUMS, ARTISTS, SONGS, WEB, PLACES, ALBUM, ARTIST, PLAYLIST, NOW }

    private static final int SIDE = 104, X0 = 116;
    private static final int LCD_Y = 3, LCD_W = 170, LCD_H = 25;
    private static final int VOL_W = 34;
    private static final int NAV = 6, PL_HEAD = 34 + NAV * 15 + 3, PL_Y = PL_HEAD + 10, PL_STEP = 15;
    private static final int GRID_Y = 60, CELL = 76, ROW = 92;
    private static final int LIST_Y = 121, LIST_ROW = 12;
    private static final ResourceLocation BANNER = tex("banner_music");

    private final OsScreen os;
    private View view = View.HOME;
    private Album album;
    private Artist artist;
    private Playlist playlist;
    private final Smooth scroll = new Smooth(), plScroll = new Smooth();
    /** Что сейчас тянут: 1 — перемотка, 2 — громкость. */
    private int dragging;
    private double seekFrac;

    /** Откуда открыли «Сейчас играет» — туда же и вернёмся. */
    private View beforeNow = View.HOME;
    private final NowPlaying now;
    private final WebMusic web;
    /** «Места»: музыка, которая сама играет в церкви, кафе или на площади. */
    private final PlacesPane places;
    /** Переливающийся фон баннера на главной, пока что-то играет. */
    private final Flow bannerFlow = new Flow(6, 0.18F);
    private final float[] bands = new float[3];
    private float bass;

    public MusicApp(OsScreen os) {
        this.os = os;
        this.now = new NowPlaying(os, this::closeNow);
        this.web = new WebMusic(os, X0);
        this.places = new PlacesPane(os, X0, () -> go(View.ALBUMS));
    }

    /** Экран ОС закрыт: отдаём текстуры переливающихся фонов. */
    public void dispose() {
        now.dispose();
        places.dispose();
        bannerFlow.release();
    }

    /** Открыть «Сейчас играет» во всё окно. */
    public void showNow() {
        if (view == View.NOW) return;
        beforeNow = view;
        viewAt = System.nanoTime();
        view = View.NOW;
    }

    private void closeNow() {
        viewAt = System.nanoTime();
        view = beforeNow == View.NOW ? View.HOME : beforeNow;
    }

    @Override
    public String title() {
        return tr("os.retrotech.app.music");
    }

    private int w = 416, h = 256;
    private long viewAt;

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
        return 416;
    }

    @Override
    public int defaultHeight() {
        return 256;
    }

    @Override
    public int minWidth() {
        return 330;
    }

    @Override
    public int minHeight() {
        return 190;
    }

    private int cw() {
        return w - X0 - 12;
    }

    /** «Табло» плеера по центру панели, громкость у правого края. */
    private int lcdX() {
        return Math.max(166, (SIDE + w) / 2 - LCD_W / 2 - 10);
    }

    private int volX() {
        return w - 60;
    }

    private int cols() {
        return Math.max(1, (cw() + 12) / CELL);
    }

    /** Высоты прокручиваемых областей: сетка, песни, плейлисты. */
    private int gridH() {
        return h - GRID_Y - 2;
    }

    private int listH() {
        return h - LIST_Y - 4;
    }

    private int plH() {
        return h - PL_Y - 4;
    }

    /** Строка под мышью (−1 — мимо): песня или плейлист. */
    private int trackAt(int mx, int my, int n) {
        if (!in(X0 - 4, LIST_Y, cw() + 8, listH(), mx, my)) return -1;
        int i = (my - LIST_Y + scroll.now()) / LIST_ROW;
        return i < n ? i : -1;
    }

    private int playlistAt(int mx, int my, int n) {
        if (!in(5, PL_Y, SIDE - 10, plH(), mx, my)) return -1;
        int y = my - PL_Y + plScroll.now(), i = y / PL_STEP;
        return i < n && y % PL_STEP < 14 ? i : -1;
    }

    /** Второй столбец списка треков. */
    private int col2() {
        return X0 + 18 + (cw() - 18) * 46 / 100;
    }

    @Override
    public void opened() {
        if (Library.get().tracks.isEmpty()) Library.rescan();
    }

    // ------------------------------------------------------------------ helpers shared with widgets
    public static float fraction(float pt) {
        Track cur = MusicPlayer.current();
        if (cur == null || cur.seconds() <= 0) return 0;
        return Math.min(1F, MusicPlayer.positionMs(pt) / (cur.seconds() * 1000F));
    }

    /** Обложка size x size (128 → 64, 32, 16 — без дробного масштаба), либо обложка по умолчанию. */
    public static void cover(GuiGraphics g, String cover, int x, int y, int size) {
        ResourceLocation rl = cover != null ? Library.cover(cover) : null;
        if (rl != null) blit(g, rl, x, y, size, size, 0, 0, Library.COVER, Library.COVER, Library.COVER, Library.COVER);
        else blit(g, ATLAS, x, y, size, size, OsAtlas.COVER_DEFAULT.u(), OsAtlas.COVER_DEFAULT.v(), 48, 48, OsAtlas.SIZE, OsAtlas.SIZE);
    }

    private static String artistName(String a) {
        return a != null ? a : tr("os.retrotech.music.unknown");
    }

    private static String albumName(String a) {
        return a != null ? a : tr("os.retrotech.music.singles");
    }

    private List<Track> tracks() {
        return switch (view) {
            case ALBUM -> album.tracks();
            case ARTIST -> artist.tracks();
            case PLAYLIST -> playlist.tracks();
            default -> Library.get().tracks;
        };
    }

    private void go(View v) {
        if (view != v) viewAt = System.nanoTime();
        view = v;
        scroll.reset();
        os.click();
    }

    /** Сброс выбранного альбома/плейлиста, если после пересканирования его больше нет. */
    private void validate() {
        Library lib = Library.get();
        if (view == View.ALBUM && !lib.albums.contains(album)) view = View.ALBUMS;
        if (view == View.ARTIST && !lib.artists.contains(artist)) view = View.ARTISTS;
        if (view == View.PLAYLIST) {
            playlist = Songbook.find(playlist.id());                   // список мог поменяться — берём свежий
            if (playlist == null) view = View.HOME;
        }
    }

    // ------------------------------------------------------------------ render
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        validate();
        if (view == View.NOW) {
            now.render(g, w, h, mx, my, pt);
            Ui.fadeIn(g, 0, 0, w, h, viewAt, 0xFF000000);
            return;
        }
        Library lib = Library.get();
        sidebar(g, mx, my, lib);
        toolbar(g, mx, my, pt);
        switch (view) {
            case HOME -> home(g, mx, my, lib);
            case ALBUMS -> grid(g, mx, my, lib, true);
            case ARTISTS -> grid(g, mx, my, lib, false);
            case WEB -> web.render(g, w, h, mx, my);
            case PLACES -> places.render(g, w, h, mx, my);
            default -> list(g, mx, my);
        }
        if (picking()) places.banner(g, SIDE, w, h, mx, my);
        Ui.fadeIn(g, SIDE, 31, w - SIDE, h - 31, viewAt, Theme.BG);
    }

    private void sidebar(GuiGraphics g, int mx, int my, Library lib) {
        rect(g, 0, 0, SIDE, h, OsDraw.winR, Theme.SIDEBAR, TL | BL);
        fill(g, SIDE - 1, 0, 1, h, Theme.dark ? 0xFF000000 : 0x1A000000);
        Ui.sideHeader(g, tr("os.retrotech.music.library"), 10, 24);
        Sprite[] icons = {OsAtlas.G_HOME, OsAtlas.G_DISC, OsAtlas.G_PERSON, OsAtlas.G_NOTE, OsAtlas.G_RADIO, OsAtlas.G_PIN};
        int active = switch (view) {
            case HOME -> 0;
            case ALBUMS, ALBUM -> 1;
            case ARTISTS, ARTIST -> 2;
            case SONGS -> 3;
            case WEB -> 4;
            case PLACES -> 5;
            default -> -1;
        };
        for (int k = 0; k < NAV; k++) {
            int y = 34 + k * 15;
            Ui.sideItem(g, 5, y, SIDE - 10, icons[k], tr("os.retrotech.music.nav" + k), k == active, in(5, y, SIDE - 10, 14, mx, my));
        }
        Ui.sideHeader(g, tr("os.retrotech.music.playlists"), 10, PL_HEAD);
        Ui.iconButton(g, OsAtlas.G_PLUS, SIDE - 17, PL_HEAD - 3, 11, Theme.TEXT2, in(SIDE - 17, PL_HEAD - 3, 11, 11, mx, my));
        List<Playlist> pls = Songbook.playlists();
        int ps = plScroll.step(pls.size() * PL_STEP - plH()), overPl = playlistAt(mx, my, pls.size());
        boolean cut = pls.size() * PL_STEP > plH();
        if (cut) clip(g, 0, PL_Y, SIDE - 1, plH());
        for (int i = ps / PL_STEP; i < pls.size() && i * PL_STEP - ps < plH(); i++) {
            Playlist p = pls.get(i);
            int y = PL_Y + i * PL_STEP - ps;
            Sprite icon = p.id().equals(Songbook.LIKED) ? OsAtlas.G_HEART : Songbook.own(p) ? OsAtlas.G_LIST : OsAtlas.G_FOLDER;
            boolean naming = p.id().equals(nameOf);
            Ui.sideItem(g, 5, y, SIDE - 10, icon, naming ? "" : p.name(), view == View.PLAYLIST && p.id().equals(playlist.id()), i == overPl);
            if (naming) {                                                // имя правится прямо в строке
                rect(g, 19, y + 1, SIDE - 26, 12, 2, Theme.dark ? 0xFF2C2C2F : 0xFFFFFFFF);
                outline(g, 19, y + 1, SIDE - 26, 12, 2, Theme.ACCENT);
                String s = name.toString();
                while (OsDraw.width(s, false) > SIDE - 34) s = s.substring(1);
                int e = OsDraw.width(s, false);
                text(g, s, 22, y + 3, Theme.TEXT, false, SIDE - 30);
                if (System.nanoTime() / 500_000_000L % 2 == 0) fill(g, 22 + e + (e > 0 ? 1 : 0), y + 3, 1, 8, Theme.ACCENT);
            }
        }
        if (cut) unclip(g);
    }

    private void toolbar(GuiGraphics g, int mx, int my, float pt) {
        Track cur = MusicPlayer.current();
        Ui.iconButton(g, OsAtlas.G_PREV, 114, 9, 13, Theme.TEXT, in(114, 9, 13, 13, mx, my));
        Ui.iconButton(g, MusicPlayer.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, 130, 9, 13, Theme.TEXT, in(130, 9, 13, 13, mx, my));
        Ui.iconButton(g, OsAtlas.G_NEXT, 146, 9, 13, Theme.TEXT, in(146, 9, 13, 13, mx, my));

        rect(g, lcdX(), LCD_Y, LCD_W, LCD_H, 2, Theme.dark ? 0xFF2C2C2F : 0xFFF1F1F4);
        outline(g, lcdX(), LCD_Y, LCD_W, LCD_H, 2, Theme.dark ? 0x14FFFFFF : 0x14000000);
        int tx = lcdX() + 22, tw = LCD_W - 26, cx = tx + tw / 2;
        if (cur == null) {
            glyph(g, OsAtlas.G_LOGO, lcdX() + LCD_W / 2 - 5, LCD_Y + 9, Theme.TEXT3);
        } else {
            cover(g, cur.cover(), lcdX() + 2, LCD_Y + 3, 18);
            boolean hover = in(lcdX(), LCD_Y, LCD_W, LCD_H, mx, my) || dragging == 1;
            textCentered(g, cur.title(), cx, LCD_Y + 3, Theme.TEXT, true, tw);
            float f = dragging == 1 ? (float) seekFrac : fraction(pt);
            if (hover) {
                long ms = dragging == 1 ? (long) (seekFrac * cur.seconds() * 1000) : MusicPlayer.positionMs(pt);
                text(g, Library.time((int) (ms / 1000)), tx, LCD_Y + 13, Theme.TEXT2, false, 40);
                textRight(g, "-" + Library.time(Math.max(0, cur.seconds() - (int) (ms / 1000))), tx + tw, LCD_Y + 13, Theme.TEXT2, false, 40);
                textCentered(g, artistName(cur.artist()), cx, LCD_Y + 13, Theme.TEXT2, false, tw - 70);
            } else if (MusicPlayer.buffering()) {
                textCentered(g, tr("os.retrotech.music.loading"), cx, LCD_Y + 13, Theme.TEXT3, false, tw);
            } else if (MusicPlayer.error() != null && !MusicPlayer.playing()) {
                textCentered(g, tr("os.retrotech.tube.err." + MusicPlayer.error()), cx, LCD_Y + 13, 0xFFE5283A, false, tw);
            } else textCentered(g, artistName(cur.artist()), cx, LCD_Y + 13, Theme.TEXT2, false, tw);
            fill(g, tx, LCD_Y + 23, tw, 1, Theme.CONTROL2);
            fill(g, tx, LCD_Y + 23, Math.round(tw * f), 1, Theme.ACCENT);
        }
        glyph(g, OsAtlas.G_SPEAKER_S, volX() - 9, 12, Theme.TEXT2);
        Ui.slider(g, volX(), 11, VOL_W, OsConfig.VOLUME.get() / 100F);
        boolean loud = Loud.on() && Loud.available();
        if (loud) rect(g, w - 22, 9, 13, 13, 3, Theme.ACCENT);
        else Ui.iconButton(g, OsAtlas.G_BOOM, w - 22, 9, 13, Loud.available() ? Theme.TEXT2 : Theme.TEXT3, in(w - 22, 9, 13, 13, mx, my));
        if (loud) glyph(g, OsAtlas.G_BOOM, w - 19, 11, Theme.WHITE);
        fill(g, SIDE, 30, w - SIDE, 1, Theme.SEP);
    }

    // ---- home
    private void home(GuiGraphics g, int mx, int my, Library lib) {
        int bx = 112, by = 38;
        int bw = cw() + 8;
        Track cur = MusicPlayer.current();
        if (cur != null) {        // играет трек — баннер переливается цветами его обложки и дышит на басах
            if (MusicPlayer.playing()) Meter.at(MusicPlayer.positionMs(0), bands);
            else bands[0] = 0;
            bass += (bands[0] - bass) * (bands[0] > bass ? 0.5F : 0.12F);
            bannerFlow.render(g, bx, by, bw, 72, Library.palette(cur.cover()), bass, MusicPlayer.playing() ? 1 : 0);
            fill(g, bx, by, bw, 72, 0x14000000);
        } else blit(g, BANNER, bx, by, bw, 72, OsAtlas.BANNER_W - bw, 0, bw, 72, OsAtlas.BANNER_W, 72);
        roundCorners(g, bx, by, bw, 72, Theme.BG);
        String kicker, title, sub;
        String cov;
        if (cur != null) {
            kicker = tr("os.retrotech.music.now");
            title = cur.title();
            sub = artistName(cur.artist());
            cov = cur.cover();
        } else if (!lib.tracks.isEmpty()) {
            kicker = tr("os.retrotech.music.library").toUpperCase(Locale.ROOT);
            title = tr("os.retrotech.music.mine");
            sub = tr("os.retrotech.music.stats", lib.tracks.size(), lib.albums.size());
            cov = lib.albums.isEmpty() ? null : lib.albums.get(0).cover();
        } else {
            kicker = tr("os.retrotech.music.library").toUpperCase(Locale.ROOT);
            title = tr("os.retrotech.music.none");
            sub = tr("os.retrotech.music.empty");
            cov = null;
        }
        text(g, kicker, bx + 12, by + 8, 0xCCFFFFFF, true, 200);
        textBig(g, title, bx + 12, by + 18, Theme.WHITE, 2, true, 200);
        text(g, sub, bx + 12, by + 35, 0xE6FFFFFF, false, 200);
        int y = by + 50;
        if (lib.tracks.isEmpty() && cur == null) {
            bannerButton(g, bx + 12, y, tr("os.retrotech.music.open"), OsAtlas.G_FOLDER, true, mx, my);
        } else {
            boolean playingHere = cur != null && MusicPlayer.playing();
            int w = bannerButton(g, bx + 12, y, tr(playingHere ? "os.retrotech.music.pause" : "os.retrotech.music.play"),
                    playingHere ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, true, mx, my);
            if (!lib.tracks.isEmpty()) bannerButton(g, bx + 18 + w, y, tr("os.retrotech.music.shuffle"), OsAtlas.G_SHUFFLE, false, mx, my);
        }
        cover(g, cov, bx + bw - 72, by + 4, 64);

        text(g, tr("os.retrotech.music.albums"), X0, 120, Theme.TEXT, true, 200);
        if (!lib.albums.isEmpty()) {
            boolean over = in(X0 + cw() - 70, 118, 70, 11, mx, my);
            int aw = OsDraw.width(tr("os.retrotech.shop.all"), false);
            text(g, tr("os.retrotech.shop.all"), X0 + cw() - aw - 6, 120, over ? Theme.ACCENT : Theme.TEXT2, false, 60);
            glyph(g, OsAtlas.G_CHEV_R_S, X0 + cw() - 3, 121, over ? Theme.ACCENT : Theme.TEXT2);
        }
        for (int i = 0; i < cols() && i < lib.albums.size(); i++) {
            Album a = lib.albums.get(i);
            cell(g, mx, my, X0 + i * CELL, 132, a.cover(), albumName(a.title()), artistName(a.artist()), false);
        }
        if (lib.albums.isEmpty()) {
            Ui.group(g, X0, 132, cw(), 80);
            textCentered(g, tr("os.retrotech.music.empty"), X0 + cw() / 2, 160, Theme.TEXT2, false, cw() - 20);
            textCentered(g, tr("os.retrotech.music.empty2"), X0 + cw() / 2, 172, Theme.TEXT3, false, cw() - 20);
        }
        if (h >= 250) text(g, tr("os.retrotech.music.count", lib.tracks.size(), lib.artists.size(), Songbook.playlists().size()), X0, h - 20, Theme.TEXT3, false, cw());
    }

    private static int bannerButtonWidth(String label, Sprite icon) {
        return OsDraw.width(label, true) + 20 + icon.w();
    }

    private int bannerButton(GuiGraphics g, int x, int y, String label, Sprite icon, boolean primary, int mx, int my) {
        int w = bannerButtonWidth(label, icon);
        boolean over = in(x, y, w, Ui.BTN_H, mx, my);
        int bg = primary ? (over ? 0xFFF0F0F0 : Theme.WHITE) : (over ? 0x59FFFFFF : 0x40FFFFFF);
        int fg = primary ? 0xFF7A3FF0 : Theme.WHITE;
        pill(g, x, y, w, Ui.BTN_H, bg);
        glyph(g, icon, x + 8, y + (Ui.BTN_H - icon.h()) / 2, fg);
        text(g, label, x + 12 + icon.w(), Ui.ty(y, Ui.BTN_H), fg, true, 200);
        return w;
    }

    private int[] bannerButtons(Library lib) {
        Track cur = MusicPlayer.current();
        int bx = 124, y = 88;
        if (lib.tracks.isEmpty() && cur == null) return new int[] {bx, bannerButtonWidth(tr("os.retrotech.music.open"), OsAtlas.G_FOLDER), 0, y};
        boolean playingHere = cur != null && MusicPlayer.playing();
        int w1 = bannerButtonWidth(tr(playingHere ? "os.retrotech.music.pause" : "os.retrotech.music.play"), playingHere ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY);
        int w2 = lib.tracks.isEmpty() ? 0 : bannerButtonWidth(tr("os.retrotech.music.shuffle"), OsAtlas.G_SHUFFLE);
        return new int[] {bx, w1, w2, y};
    }

    // ---- grids
    private void cell(GuiGraphics g, int mx, int my, int x, int y, String cover, String title, String sub, boolean round) {
        boolean over = in(x - 2, y - 2, 68, 88, mx, my);
        if (over) rect(g, x - 3, y - 3, 70, 90, 3, Theme.HOVER);
        cover(g, cover, x, y, 64);
        if (round) glyph(g, OsAtlas.G_ROUND64, x, y, over ? Theme.mix(Theme.BG, Theme.dark ? 0xFFFFFFFF : 0xFF000000, Theme.dark ? 0.07F : 0.063F) : Theme.BG);
        else roundCorners(g, x, y, 64, 64, over ? Theme.mix(Theme.BG, Theme.dark ? 0xFFFFFFFF : 0xFF000000, Theme.dark ? 0.07F : 0.063F) : Theme.BG);
        if (round) textCentered(g, title, x + 32, y + 67, Theme.TEXT, true, 70);
        else text(g, title, x, y + 67, Theme.TEXT, true, 66);
        if (round) textCentered(g, sub, x + 32, y + 77, Theme.TEXT2, false, 70);
        else text(g, sub, x, y + 77, Theme.TEXT2, false, 66);
    }

    private void grid(GuiGraphics g, int mx, int my, Library lib, boolean albums) {
        int n = albums ? lib.albums.size() : lib.artists.size();
        textBig(g, tr(albums ? "os.retrotech.music.albums" : "os.retrotech.music.artists"), X0, 38, Theme.TEXT, 2, true, 220);
        textRight(g, String.valueOf(n), X0 + cw(), 44, Theme.TEXT2, false, 60);
        int c = cols(), rows = (n + c - 1) / c;
        int s = scroll.step(rows * ROW - 4 - gridH());
        int top = GRID_Y - 4;
        if (my < top) my = -999;
        clip(g, SIDE, top, w - SIDE, h - top);
        for (int i = s / ROW * c; i < n && i / c * ROW - s < gridH(); i++) {
            int x = X0 + (i % c) * CELL, y = GRID_Y + i / c * ROW - s;
            if (albums) {
                Album a = lib.albums.get(i);
                cell(g, mx, my, x, y, a.cover(), albumName(a.title()), artistName(a.artist()) + (a.year() != null ? " · " + a.year() : ""), false);
            } else {
                Artist a = lib.artists.get(i);
                cell(g, mx, my, x, y, a.cover(), artistName(a.name()), tr("os.retrotech.music.albumsn", a.albums().size()), true);
            }
        }
        unclip(g);
        bar(g, top, h - top - 4, s, rows * ROW - 4, gridH());
        if (n == 0) {
            textCentered(g, tr("os.retrotech.music.empty"), X0 + cw() / 2, 120, Theme.TEXT2, false, cw());
            textCentered(g, tr("os.retrotech.music.empty2"), X0 + cw() / 2, 132, Theme.TEXT3, false, cw());
        }
    }

    // ---- track list
    private void list(GuiGraphics g, int mx, int my) {
        List<Track> list = tracks();
        String kicker, title, sub, meta = "", cov;
        int total = 0;
        for (Track t : list) total += t.seconds();
        String count = tr("os.retrotech.music.tracks", list.size()) + ", " + Library.time(total);
        switch (view) {
            case ALBUM -> {
                kicker = tr("os.retrotech.music.album");
                title = albumName(album.title());
                sub = artistName(album.artist());
                meta = (album.year() != null ? album.year() + " · " : "") + count;
                cov = album.cover();
            }
            case ARTIST -> {
                kicker = tr("os.retrotech.music.artist");
                title = artistName(artist.name());
                sub = tr("os.retrotech.music.albumsn", artist.albums().size());
                meta = count;
                cov = artist.cover();
            }
            case PLAYLIST -> {
                kicker = tr("os.retrotech.music.playlist");
                title = playlist.name();
                sub = tr(playlist.id().equals(Songbook.LIKED) ? "os.retrotech.music.liked_sub" : Songbook.own(playlist) ? "os.retrotech.music.own_sub" : "os.retrotech.music.folder");
                meta = count;
                cov = playlist.cover();
            }
            default -> {
                kicker = tr("os.retrotech.music.library").toUpperCase(Locale.ROOT);
                title = tr("os.retrotech.music.nav3");
                sub = tr("os.retrotech.music.all");
                meta = count;
                cov = null;
            }
        }
        if (view == View.ARTIST) {
            cover(g, cov, X0, 38, 64);
            glyph(g, OsAtlas.G_ROUND64, X0, 38, Theme.BG);
        } else Widgets.coverRounded(g, cov, X0, 38, 64, Theme.BG);
        int tx = X0 + 74, tw = cw() - 74;
        text(g, kicker.toUpperCase(Locale.ROOT), tx, 42, Theme.TEXT2, true, tw);
        textBig(g, title, tx, 52, Theme.TEXT, 2, true, tw);
        text(g, sub, tx, 70, Theme.ACCENT, false, tw);
        text(g, meta, tx, 80, Theme.TEXT2, false, tw);

        int[] b = listButtons();
        boolean thisList = isCurrentList(list);
        Ui.button(g, b[0], 90, tr(picking() ? "os.retrotech.places.set" : thisList && MusicPlayer.playing() ? "os.retrotech.music.pause" : "os.retrotech.music.play"),
                picking() ? OsAtlas.G_PIN : thisList && MusicPlayer.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, true, Theme.ACCENT, in(b[0], 90, b[1], 13, mx, my));
        Ui.button(g, b[2], 90, tr("os.retrotech.music.shuffle"), OsAtlas.G_SHUFFLE, false, 0, in(b[2], 90, b[3], 13, mx, my));
        boolean rep = MusicPlayer.repeat();
        if (rep) rect(g, b[4], 90, 13, 13, 2, Theme.ACCENT_SOFT);
        Ui.iconButton(g, OsAtlas.G_REPEAT, b[4], 90, 13, rep ? Theme.ACCENT : Theme.TEXT2, in(b[4], 90, 13, 13, mx, my));

        boolean album = view == View.ALBUM;
        textRight(g, "#", X0 + 10, 110, Theme.TEXT3, false, 20);
        text(g, tr("os.retrotech.music.col.title"), X0 + 18, 110, Theme.TEXT3, false, 100);
        boolean discs = album && this.album.multiDisc();
        if (!album) text(g, tr("os.retrotech.music.col.artist"), col2(), 110, Theme.TEXT3, false, 90);
        else if (discs) text(g, tr("os.retrotech.music.col.disc"), col2(), 110, Theme.TEXT3, false, 90);
        textRight(g, tr("os.retrotech.music.col.time"), X0 + cw(), 110, Theme.TEXT3, false, 50);
        fill(g, X0 - 4, 119, cw() + 8, 1, Theme.SEP);

        if (list.isEmpty() && view == View.PLAYLIST) {
            boolean liked = playlist.id().equals(Songbook.LIKED);
            glyph(g, liked ? OsAtlas.G_HEART : OsAtlas.G_LIST, X0 + cw() / 2 - 4, 146, Theme.TEXT3);
            textCentered(g, tr(liked ? "os.retrotech.music.liked_empty" : "os.retrotech.music.own_empty"), X0 + cw() / 2, 162, Theme.TEXT3, false, cw());
            return;
        }
        if (list.isEmpty()) {
            textCentered(g, tr("os.retrotech.music.empty"), X0 + cw() / 2, 150, Theme.TEXT2, false, cw());
            textCentered(g, tr("os.retrotech.music.empty2"), X0 + cw() / 2, 162, Theme.TEXT3, false, cw());
            return;
        }
        int s = scroll.step(list.size() * LIST_ROW - listH()), overRow = trackAt(mx, my, list.size());
        boolean cut = list.size() * LIST_ROW > listH();
        if (cut) clip(g, SIDE, LIST_Y, w - SIDE, listH());
        Track cur = MusicPlayer.current();
        for (int i = s / LIST_ROW; i < list.size() && i * LIST_ROW - s < listH(); i++) {
            Track t = list.get(i);
            int y = LIST_Y + i * LIST_ROW - s;
            boolean isCur = cur != null && cur.path().equals(t.path());
            boolean over = i == overRow;
            if (isCur) rect(g, X0 - 4, y, cw() + 8, LIST_ROW, 2, Theme.ACCENT);
            else if (over) rect(g, X0 - 4, y, cw() + 8, LIST_ROW, 2, Theme.HOVER);
            else if (i % 2 == 1) rect(g, X0 - 4, y, cw() + 8, LIST_ROW, 2, Theme.ZEBRA);
            boolean gone = t.missing();
            int fg = gone ? Theme.TEXT3 : isCur ? Theme.WHITE : Theme.TEXT, fg2 = gone ? Theme.TEXT3 : isCur ? 0xD9FFFFFF : Theme.TEXT2;
            if (isCur && MusicPlayer.playing()) eq(g, X0 + 4, y + 2, Theme.WHITE);
            else textRight(g, String.valueOf(album && t.number() > 0 ? t.number() : i + 1), X0 + 10, y + 2, fg2, false, 20);
            text(g, t.title(), X0 + 18, y + 2, fg, isCur, (album && !discs ? X0 + cw() - 50 : col2() - 6) - X0 - 18);
            String second = discs ? tr("os.retrotech.music.disc", Math.max(1, t.disc())) : album ? "" : artistName(t.artist());
            if (gone) second = tr("os.retrotech.music.gone");
            text(g, second, col2(), y + 2, fg2, false, X0 + cw() - 50 - col2());
            boolean liked = Songbook.liked(t);
            if ((liked || over) && t.seconds() < 3600) glyph(g, OsAtlas.G_HEART, heartX(), y + 2, isCur ? Theme.WHITE : liked && !gone ? HEART : over && mx >= heartX() - 2 && mx < heartX() + 11 ? Theme.TEXT : Theme.TEXT3);
            textRight(g, Library.time(t.seconds()), X0 + cw(), y + 2, fg2, false, 40);
        }
        if (cut) unclip(g);
        bar(g, LIST_Y, listH(), s, list.size() * LIST_ROW, listH());
    }

    /** Полоса прокрутки: сдвиг s, всего all пикселей, видно view. */
    private void bar(GuiGraphics g, int y, int len, int s, int all, int view) {
        if (all <= view) return;
        int sh = Math.max(10, len * view / all);
        pill(g, w - 5, y + (len - sh) * s / Math.max(1, all - view), 3, sh, Theme.dark ? 0x59FFFFFF : 0x40000000);
    }

    private static final int HEART = 0xFFFA2D48;

    private int heartX() {
        return X0 + cw() - 42;
    }

    // ---- имя плейлиста
    private String nameOf;
    private final StringBuilder name = new StringBuilder();

    private void startNaming(String id, String now) {
        nameOf = id;
        name.setLength(0);
        name.append(now);
    }

    private void stopNaming(boolean keep) {
        if (nameOf != null && keep) Songbook.rename(nameOf, name.toString());
        nameOf = null;
    }

    /** Новый плейлист: сразу открыт, имя сразу правится. */
    private void newPlaylist(Track first) {
        String n = Songbook.freeName(), id = Songbook.create(n);
        if (id == null) return;
        if (first != null) Songbook.add(id, first);
        List<Playlist> l = Songbook.playlists();
        for (int i = 0; i < l.size(); i++) if (l.get(i).id().equals(id)) {
            plScroll.show(i * PL_STEP, (i + 1) * PL_STEP, plH());
            if (first == null) {
                playlist = l.get(i);
                go(View.PLAYLIST);
            }
        }
        startNaming(id, n);
    }

    @Override
    public boolean rightClick(int mx, int my) {
        stopNaming(true);
        if (view == View.NOW || (view == View.WEB || view == View.PLACES) && mx >= SIDE) return false;
        List<Playlist> pls = Songbook.playlists();
        int at = playlistAt(mx, my, pls.size());
        if (at >= 0) {
            Playlist p = pls.get(at);
            List<MenuItem> m = new java.util.ArrayList<>();
            if (!p.tracks().isEmpty()) m.add(MenuItem.of(tr("os.retrotech.music.play"), OsAtlas.G_PLAY, () -> playList(p.tracks(), false)));
            if (Songbook.own(p)) {
                m.add(MenuItem.of(tr("os.retrotech.music.rename"), OsAtlas.G_PEN, () -> startNaming(p.id(), p.name())));
                m.add(MenuItem.SEP);
                m.add(MenuItem.danger(tr("os.retrotech.music.delete"), OsAtlas.G_TRASH, () -> Songbook.delete(p.id())));
            }
            if (!m.isEmpty()) menu(mx, my, m);
            return true;
        }
        if (view != View.ALBUM && view != View.ARTIST && view != View.PLAYLIST && view != View.SONGS) return false;
        List<Track> list = tracks();
        int row = trackAt(mx, my, list.size());
        if (row >= 0) {
            Track t = list.get(row);
            List<MenuItem> m = new java.util.ArrayList<>();
            m.add(MenuItem.of(tr(Songbook.liked(t) ? "os.retrotech.music.unlike" : "os.retrotech.music.like"), OsAtlas.G_HEART, () -> Songbook.like(t)));
            if (!t.missing()) {
                int n = 0;
                for (Playlist p : pls) if (Songbook.own(p) && (view != View.PLAYLIST || !p.id().equals(playlist.id())) && n++ < 8) m.add(MenuItem.of(tr("os.retrotech.music.add_to", p.name()), OsAtlas.G_LIST, () -> Songbook.add(p.id(), t)));
                m.add(MenuItem.of(tr("os.retrotech.music.new_list"), OsAtlas.G_PLUS, () -> newPlaylist(t)));
            }
            if (view == View.PLAYLIST && Songbook.own(playlist)) {
                String id = playlist.id();
                m.add(MenuItem.SEP);
                m.add(MenuItem.danger(tr("os.retrotech.music.remove"), OsAtlas.G_MINUS, () -> Songbook.remove(id, t)));
            }
            menu(mx, my, m);
            return true;
        }
        return false;
    }

    private void menu(int mx, int my, List<MenuItem> m) {
        os.click();
        int[] at = os.toScreen(this, mx, my);
        os.openContext(at[0], at[1], m);
    }

    static void eq(GuiGraphics g, int x, int y, int color) {
        double s = (System.nanoTime() % 1_000_000_000_000L) / 1e9;
        for (int k = 0; k < 3; k++) {
            int h = 2 + (int) Math.round(2.5 * (1 + Math.sin(s * (7 + 2.3 * k) + k * 1.7)));
            fill(g, x + 3 * k, y + 7 - h, 2, h, color);
        }
    }

    /** Сейчас выбирают музыку для места: песни и альбомы не играют, а ставятся туда. */
    private boolean picking() {
        return places.picking() && view != View.PLACES && view != View.NOW && view != View.WEB && view != View.HOME;
    }

    private boolean isCurrentList(List<Track> list) {
        Track cur = MusicPlayer.current();
        return cur != null && list.contains(cur);
    }

    /** x и ширины кнопок под заголовком: [play x, play w, shuffle x, shuffle w, repeat x]. */
    private int[] listButtons() {
        int x = X0 + 74;
        boolean pause = isCurrentList(tracks()) && MusicPlayer.playing();
        int w1 = picking() ? Ui.buttonWidth(tr("os.retrotech.places.set"), OsAtlas.G_PIN) : Ui.buttonWidth(tr(pause ? "os.retrotech.music.pause" : "os.retrotech.music.play"), pause ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY);
        int w2 = Ui.buttonWidth(tr("os.retrotech.music.shuffle"), OsAtlas.G_SHUFFLE);
        return new int[] {x, w1, x + w1 + 5, w2, x + w1 + 5 + w2 + 5};
    }

    // ------------------------------------------------------------------ input
    private void playList(List<Track> list, boolean shuffle) {
        if (list.isEmpty()) return;
        if (picking()) {
            os.click();
            places.picked(list, shuffle);
            go(View.PLACES);
            return;
        }
        os.click();
        MusicPlayer.setShuffle(shuffle);
        MusicPlayer.play(list, shuffle ? (int) (Math.random() * list.size()) : 0);
    }

    @Override
    public boolean click(int mx, int my) {
        stopNaming(true);
        if (view == View.NOW) return now.click(mx, my);
        if (picking() && places.bannerClick(SIDE, w, h, mx, my)) {
            go(View.PLACES);
            return true;
        }
        if (view == View.PLACES && mx < SIDE) places.leave();
        Library lib = Library.get();
        for (int k = 0; k < NAV; k++) {
            if (in(5, 34 + k * 15, SIDE - 10, 14, mx, my)) {
                go(View.values()[k]);
                return true;
            }
        }
        if (in(SIDE - 17, PL_HEAD - 3, 11, 11, mx, my)) { newPlaylist(null); return true; }
        List<Playlist> pls = Songbook.playlists();
        int at = playlistAt(mx, my, pls.size());
        if (at >= 0) {
            playlist = pls.get(at);
            go(View.PLAYLIST);
            return true;
        }
        // плеер
        if (in(114, 9, 13, 13, mx, my)) { os.click(); MusicPlayer.prev(); return true; }
        if (in(130, 9, 13, 13, mx, my)) { os.click(); MusicPlayer.toggle(); return true; }
        if (in(146, 9, 13, 13, mx, my)) { os.click(); MusicPlayer.next(); return true; }
        if (MusicPlayer.current() != null && in(lcdX() + 20, LCD_Y + 18, LCD_W - 22, 8, mx, my)) {
            dragging = 1;
            drag(mx, my);
            return true;
        }
        if (in(lcdX(), LCD_Y, LCD_W, LCD_H, mx, my)) {        // табло — открыть плеер во всё окно
            if (MusicPlayer.current() != null) { os.click(); showNow(); }
            return true;
        }
        if (in(w - 23, 8, 15, 15, mx, my)) {
            loud(os);
            return true;
        }
        if (in(volX() - 4, 8, VOL_W + 6, 15, mx, my)) {
            dragging = 2;
            drag(mx, my);
            return true;
        }
        switch (view) {
            case WEB -> {
                return web.click(mx, my);
            }
            case PLACES -> {
                return my > 30 && places.click(mx, my);
            }
            case HOME -> {
                int[] b = bannerButtons(lib);
                if (in(b[0], b[3], b[1], 13, mx, my)) {
                    if (MusicPlayer.current() != null) { os.click(); MusicPlayer.toggle(); }
                    else if (lib.tracks.isEmpty()) openFolder();
                    else if (MusicPlayer.current() != null) { os.click(); MusicPlayer.toggle(); }
                    else playList(lib.tracks, false);
                    return true;
                }
                if (b[2] > 0 && !lib.tracks.isEmpty() && in(b[0] + b[1] + 6, b[3], b[2], 13, mx, my)) { playList(lib.tracks, true); return true; }
                if (MusicPlayer.current() != null && in(112 + cw() + 8 - 72, 42, 64, 64, mx, my)) { os.click(); showNow(); return true; }
                if (!lib.albums.isEmpty() && in(X0 + cw() - 70, 118, 70, 11, mx, my)) { go(View.ALBUMS); return true; }
                for (int i = 0; i < cols() && i < lib.albums.size(); i++) {
                    if (in(X0 + i * CELL - 2, 130, 68, 88, mx, my)) { album = lib.albums.get(i); go(View.ALBUM); return true; }
                }
            }
            case ALBUMS, ARTISTS -> {
                int col = Math.floorDiv(mx - X0 + 2, CELL), row = Math.floorDiv(my - GRID_Y + 2 + scroll.now(), ROW);
                if (my < GRID_Y - 4 || col < 0 || col >= cols() || row < 0 || mx - X0 - col * CELL > 66) return false;
                int i = row * cols() + col;
                if (view == View.ALBUMS && i < lib.albums.size()) { album = lib.albums.get(i); go(View.ALBUM); return true; }
                if (view == View.ARTISTS && i < lib.artists.size()) { artist = lib.artists.get(i); go(View.ARTIST); return true; }
            }
            default -> {
                List<Track> list = tracks();
                int[] b = listButtons();
                if (in(b[0], 90, b[1], 13, mx, my)) {
                    if (isCurrentList(list) && !picking()) { os.click(); MusicPlayer.toggle(); }
                    else playList(list, false);
                    return true;
                }
                if (in(b[2], 90, b[3], 13, mx, my)) { playList(list, true); return true; }
                if (in(b[4], 90, 13, 13, mx, my)) { os.click(); MusicPlayer.setRepeat(!MusicPlayer.repeat()); return true; }
                int i = trackAt(mx, my, list.size());
                if (i >= 0) {
                    Track t = list.get(i);
                    os.click();
                    if (t.seconds() < 3600 && mx >= heartX() - 2 && mx < heartX() + 11) Songbook.like(t);
                    else if (picking()) {
                        if (!t.missing()) playList(List.of(t), false);
                    } else if (!t.missing()) MusicPlayer.play(list, i);
                    return true;
                }
            }
        }
        return false;
    }

    /** Что такое колонка, объясняем один раз за игру. */
    private static boolean told;

    /** «Колонка»: музыку слышат те, кто рядом. */
    static void loud(OsScreen os) {
        os.click();
        if (!Loud.available()) {
            os.notifyIcon(OsAtlas.APP_MUSIC, tr("os.retrotech.music.loud"), tr("os.retrotech.music.loud_web"));
            return;
        }
        Loud.toggle();
        if (Loud.on() && !told) os.notifyIcon(OsAtlas.APP_MUSIC, tr("os.retrotech.music.loud"), tr("os.retrotech.music.loud_on"));
        told = true;
    }

    private void openFolder() {
        os.click();
        Library.rescan();
        Util.getPlatform().openFile(Library.folder().toFile());
    }

    @Override
    public void drag(int mx, int my) {
        if (view == View.NOW) {
            now.drag(mx, my);
            return;
        }
        if (view == View.PLACES && places.drag(mx)) return;
        if (dragging == 1) seekFrac = Math.max(0, Math.min(1, (mx - lcdX() - 22) / (double) (LCD_W - 26)));
        else if (dragging == 2) OsConfig.VOLUME.set(Math.round(Ui.sliderValue(volX(), VOL_W, mx) * 100));
    }

    /** Перемотка применяется при отпускании: поток перезапускается один раз. */
    @Override
    public void release() {
        now.release();
        places.release();
        if (dragging == 1) MusicPlayer.seek(seekFrac);
        if (dragging == 2) OsConfig.saveSoon();
        dragging = 0;
    }

    @Override
    public boolean back() {
        if (nameOf != null) {
            stopNaming(false);
            return true;
        }
        if (view == View.NOW) {
            closeNow();
            return true;
        }
        if (view == View.WEB && web.back()) return true;
        if (view == View.PLACES && places.back()) return true;
        if (picking() && (view == View.ALBUMS || view == View.ARTISTS || view == View.SONGS || view == View.PLAYLIST)) {
            places.cancel();
            go(View.PLACES);
            return true;
        }
        View up = switch (view) {
            case ALBUM -> View.ALBUMS;
            case ARTIST -> View.ARTISTS;
            case HOME -> null;
            default -> View.HOME;
        };
        if (up == null) return false;
        go(up);
        return true;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (view == View.NOW) return true;
        if (mx < SIDE) plScroll.by((float) -delta * 20);
        else if (my > 30 && view == View.WEB) return web.scroll(delta);
        else if (my > 30 && view == View.PLACES) return places.scroll(delta);
        else if (my > 30) scroll.by((float) -delta * (view == View.ALBUMS || view == View.ARTISTS ? 40 : 28));
        else return false;
        return true;
    }

    @Override
    public boolean key(int key, int mods) {
        if (nameOf != null) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) stopNaming(true);
            else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE && !name.isEmpty()) name.setLength(name.length() - 1);
            return true;
        }
        if (view == View.WEB) return web.key(key, mods);
        if (view == View.PLACES) return places.key(key);
        return false;
    }

    @Override
    public boolean typed(char c) {
        if (nameOf != null) {
            if (c >= ' ' && c != 127 && name.length() < Songbook.MAX_NAME) name.append(c);
            return true;
        }
        return view == View.WEB && web.typed(c) || view == View.PLACES && places.typed(c);
    }

    @Override
    public boolean grabbing() {
        return dragging != 0 || places.dragging();
    }
}
