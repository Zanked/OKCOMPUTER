package com.retrotech.client.os.apps;

import static com.retrotech.client.os.gen.OsLayout.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.Library.Album;
import com.retrotech.client.music.Library.Artist;
import com.retrotech.client.music.Library.Playlist;
import com.retrotech.client.music.Library.Track;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** «Музыка»: .ogg из папки lagoon/music, альбомы и исполнители по тегам, подпапки = плейлисты. */
public class MusicApp implements OsApp {
    private static final ResourceLocation OVERLAY = OsDraw.tex("ov_music");
    private enum View { HOME, ALBUMS, ARTISTS, ALBUM, ARTIST, PLAYLIST }

    private final OsScreen os;
    private View view = View.HOME;
    private Album album;
    private Artist artist;
    private Playlist playlist;
    private int scroll, plScroll;
    private boolean seeking;
    private double seekFrac;
    private int barX0 = M_P_TIME_L[0] + 60, barX1 = M_P_TIME_R[0] - 60;

    public MusicApp(OsScreen os) {
        this.os = os;
    }

    @Override
    public ResourceLocation overlay() {
        return OVERLAY;
    }

    @Override
    public void opened() {
        if (Library.get().tracks.isEmpty()) Library.rescan();
    }

    // ------------------------------------------------------------------ data of the current view
    private List<Track> tracks() {
        Library lib = Library.get();
        return switch (view) {
            case ALBUM -> album.tracks();
            case ARTIST -> artist.tracks();
            case PLAYLIST -> playlist.tracks();
            default -> lib.tracks;
        };
    }

    private String artistName(String a) {
        return a != null ? a : OsDraw.tr("os.retrotech.music.unknown");
    }

    private String albumName(String a) {
        return a != null ? a : OsDraw.tr("os.retrotech.music.singles");
    }

    private void go(View v) {
        view = v;
        scroll = 0;
        os.click();
    }

    /** Сброс выбранного альбома/плейлиста, если после пересканирования его больше нет. */
    private void validate() {
        Library lib = Library.get();
        if (view == View.ALBUM && !lib.albums.contains(album)) view = View.ALBUMS;
        if (view == View.ARTIST && !lib.artists.contains(artist)) view = View.ARTISTS;
        if (view == View.PLAYLIST && !lib.playlists.contains(playlist)) view = View.HOME;
        plScroll = Math.max(0, Math.min(plScroll, lib.playlists.size() - M_PL_ROWS));
    }

    // ------------------------------------------------------------------ render
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        validate();
        Library lib = Library.get();
        OsDraw.text(g, OsDraw.tr("os.retrotech.app.music"), M_TITLE[0], M_TITLE[1], OsDraw.WHITE, true, 96);
        if (OsDraw.near(M_CLOSE, 9, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, M_CLOSE[0] - 9, M_CLOSE[1] - 9, 18, 18);

        int[][] nav = {M_NAV_0, M_NAV_1, M_NAV_2, M_NAV_3};
        int[][] navT = {M_NAV_T_0, M_NAV_T_1, M_NAV_T_2, M_NAV_T_3};
        int active = switch (view) {
            case HOME -> 0;
            case ALBUMS, ALBUM -> 1;
            case ARTISTS, ARTIST -> 2;
            default -> -1;
        };
        for (int k = 0; k < 4; k++) {
            if (k == active) OsDraw.nine(g, OsAtlas.PILL_HL, nav[k]);
            else if (OsDraw.in(nav[k], mx, my)) OsDraw.nine(g, OsAtlas.HOVER, nav[k]);
            OsDraw.text(g, OsDraw.tr("os.retrotech.music.nav" + k), navT[k][0], navT[k][1], OsDraw.WHITE, false, M_NAV_MAX);
        }
        OsDraw.text(g, OsDraw.tr("os.retrotech.music.playlists"), M_PL_HEAD[0], M_PL_HEAD[1], OsDraw.LIGHT, false, 124);
        if (OsDraw.near(M_PL_PLUS, 9, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, M_PL_PLUS[0] - 9, M_PL_PLUS[1] - 9, 18, 18);
        for (int i = 0; i < M_PL_ROWS && plScroll + i < lib.playlists.size(); i++) {
            Playlist p = lib.playlists.get(plScroll + i);
            int y = M_PL_Y0 + i * M_PL_STEP;
            if (view == View.PLAYLIST && p == playlist) OsDraw.nine(g, OsAtlas.PILL_HL, 14, y, 154, 26);
            else if (OsDraw.in(14, y, 154, 26, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, 14, y, 154, 26);
            DesktopApp.drawCover(g, Library.cover(p.cover()), M_PL_THUMB_X, y + 3, 20);
            OsDraw.text(g, p.name(), M_PL_TEXT_X, y + 5, OsDraw.WHITE, false, M_PL_MAX);
        }

        if (view == View.ALBUMS) albumGrid(g, mx, my, lib);
        else if (view == View.ARTISTS) artistGrid(g, mx, my, lib);
        else trackView(g, mx, my, lib);
        player(g, mx, my, pt);
    }

    private void trackView(GuiGraphics g, int mx, int my, Library lib) {
        List<Track> list = tracks();
        String kicker, title, info, cover;
        switch (view) {
            case ALBUM -> {
                kicker = OsDraw.tr("os.retrotech.music.album");
                title = albumName(album.title());
                info = artistName(album.artist()) + (album.year() != null ? " · " + album.year() : "");
                cover = album.cover();
            }
            case ARTIST -> {
                kicker = OsDraw.tr("os.retrotech.music.artist");
                title = artistName(artist.name());
                info = OsDraw.tr("os.retrotech.music.albumsn", artist.albums().size());
                cover = artist.cover();
            }
            case PLAYLIST -> {
                kicker = OsDraw.tr("os.retrotech.music.playlist");
                title = playlist.name();
                info = "";
                cover = playlist.cover();
            }
            default -> {
                kicker = OsDraw.tr("os.retrotech.music.nav0");
                title = OsDraw.tr("os.retrotech.music.all");
                info = "";
                cover = null;
            }
        }
        String count = OsDraw.tr("os.retrotech.music.tracks", list.size());
        info = info.isEmpty() ? count : info + " · " + count;
        DesktopApp.drawCover(g, Library.cover(cover), M_COVER[0], M_COVER[1], M_COVER[2]);
        OsDraw.text(g, kicker, M_KICKER[0], M_KICKER[1], OsDraw.LIGHT, false, M_HEAD_MAX);
        OsDraw.text(g, title, M_HTITLE[0], M_HTITLE[1], OsDraw.WHITE, true, M_HEAD_MAX);
        OsDraw.text(g, info, M_INFO[0], M_INFO[1], OsDraw.LIGHT, false, M_HEAD_MAX);

        boolean thisList = !list.isEmpty() && MusicPlayer.current() != null && list.contains(MusicPlayer.current());
        OsDraw.spriteCentered(g, thisList && MusicPlayer.playing() ? OsAtlas.PAUSE_BIG : OsAtlas.PLAY_BIG, M_BTN_PLAY[0], M_BTN_PLAY[1]);
        if (MusicPlayer.shuffle()) OsDraw.spriteCentered(g, OsAtlas.RING_ON, M_BTN_SHUFFLE[0], M_BTN_SHUFFLE[1]);
        OsDraw.spriteCentered(g, OsAtlas.RING_SHUFFLE, M_BTN_SHUFFLE[0], M_BTN_SHUFFLE[1]);
        if (MusicPlayer.repeat()) OsDraw.spriteCentered(g, OsAtlas.RING_ON, M_BTN_REPEAT[0], M_BTN_REPEAT[1]);
        OsDraw.spriteCentered(g, OsAtlas.RING_REPEAT, M_BTN_REPEAT[0], M_BTN_REPEAT[1]);
        OsDraw.spriteCentered(g, OsAtlas.RING_FOLDER, M_BTN_FOLDER[0], M_BTN_FOLDER[1]);
        int total = 0;
        for (Track t : list) total += t.seconds();
        OsDraw.textRight(g, Library.time(total), M_BTN_INFO_R[0], M_BTN_INFO_R[1], OsDraw.LIGHT, false, 120);

        if (list.isEmpty()) {
            int cx = M_LIST_X + M_LIST_W / 2;
            OsDraw.textCentered(g, OsDraw.tr("os.retrotech.music.empty"), cx, M_LIST_Y + 22, OsDraw.WHITE, false, M_LIST_W);
            OsDraw.textCentered(g, OsDraw.tr("os.retrotech.music.empty2"), cx, M_LIST_Y + 42, OsDraw.LIGHT, false, M_LIST_W);
            return;
        }
        scroll = Math.max(0, Math.min(scroll, list.size() - M_ROWS));
        Track cur = MusicPlayer.current();
        for (int i = 0; i < M_ROWS && scroll + i < list.size(); i++) {
            Track t = list.get(scroll + i);
            int y = M_LIST_Y + i * M_ROW_H;
            boolean isCur = cur != null && cur.path().equals(t.path());
            if (isCur) OsDraw.nine(g, OsAtlas.ROW_HL, M_LIST_X, y, M_LIST_W, M_ROW_H - 2);
            else if (OsDraw.in(M_LIST_X, y, M_LIST_W, M_ROW_H - 2, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, M_LIST_X, y, M_LIST_W, M_ROW_H - 2);
            if (isCur && MusicPlayer.playing()) OsDraw.sprite(g, OsAtlas.I_EQ, M_LIST_X + 12, y + 3);
            else OsDraw.textCentered(g, String.valueOf(scroll + i + 1), M_LIST_X + 20, y + 4, OsDraw.LIGHT, false, 36);
            String time = Library.time(t.seconds());
            int timeW = OsDraw.width(time, false);
            OsDraw.textRight(g, time, M_LIST_X + M_LIST_W - 8, y + 4, OsDraw.LIGHT, false, 64);
            int tx = M_LIST_X + 42, room = M_LIST_W - 42 - 8 - timeW - 10;
            int used = OsDraw.text(g, t.title(), tx, y + 4, OsDraw.WHITE, false, room);
            if (view != View.ALBUM && view != View.ARTIST && room - used > 40) {
                OsDraw.text(g, " · " + artistName(t.artist()), tx + used, y + 4, OsDraw.LIGHT, false, room - used);
            }
        }
    }

    private int gridX0() {
        return M_MAIN[0] + (M_MAIN[2] - 3 * M_CELL) / 2;
    }

    private void albumGrid(GuiGraphics g, int mx, int my, Library lib) {
        OsDraw.text(g, OsDraw.tr("os.retrotech.music.albums"), M_GRID_TITLE[0], M_GRID_TITLE[1], OsDraw.WHITE, true, 180);
        OsDraw.textRight(g, String.valueOf(lib.albums.size()), M_GRID_COUNT_R[0], M_GRID_TITLE[1], OsDraw.LIGHT, false, 80);
        int rows = (lib.albums.size() + 2) / 3;
        scroll = Math.max(0, Math.min(scroll, rows - 2));
        for (int i = scroll * 3; i < lib.albums.size() && i < (scroll + 2) * 3; i++) {
            Album a = lib.albums.get(i);
            int x = gridX0() + (i % 3) * M_CELL, y = M_GRID_Y0 + (i / 3 - scroll) * M_GROUP_H;
            cell(g, mx, my, x, y, a.cover(), albumName(a.title()),
                    artistName(a.artist()) + (a.year() != null ? " · " + a.year() : ""));
        }
        if (lib.albums.isEmpty()) emptyHint(g);
    }

    private void artistGrid(GuiGraphics g, int mx, int my, Library lib) {
        OsDraw.text(g, OsDraw.tr("os.retrotech.music.artists"), M_GRID_TITLE[0], M_GRID_TITLE[1], OsDraw.WHITE, true, 180);
        OsDraw.textRight(g, String.valueOf(lib.artists.size()), M_GRID_COUNT_R[0], M_GRID_TITLE[1], OsDraw.LIGHT, false, 80);
        int rows = (lib.artists.size() + 2) / 3;
        scroll = Math.max(0, Math.min(scroll, rows - 2));
        for (int i = scroll * 3; i < lib.artists.size() && i < (scroll + 2) * 3; i++) {
            Artist a = lib.artists.get(i);
            int x = gridX0() + (i % 3) * M_CELL, y = M_GRID_Y0 + (i / 3 - scroll) * M_GROUP_H;
            cell(g, mx, my, x, y, a.cover(), artistName(a.name()), OsDraw.tr("os.retrotech.music.albumsn", a.albums().size()));
        }
        if (lib.artists.isEmpty()) emptyHint(g);
    }

    private void emptyHint(GuiGraphics g) {
        int cx = M_MAIN[0] + M_MAIN[2] / 2;
        OsDraw.textCentered(g, OsDraw.tr("os.retrotech.music.empty"), cx, 110, OsDraw.WHITE, false, M_LIST_W);
        OsDraw.textCentered(g, OsDraw.tr("os.retrotech.music.empty2"), cx, 130, OsDraw.LIGHT, false, M_LIST_W);
    }

    private void cell(GuiGraphics g, int mx, int my, int x, int y, String cover, String title, String sub) {
        int cx = x + M_CELL / 2, coverX = cx - M_COV / 2;
        if (OsDraw.in(x + 2, y - 4, M_CELL - 4, M_GROUP_H - 2, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, x + 2, y - 4, M_CELL - 4, M_GROUP_H - 2);
        DesktopApp.drawCover(g, Library.cover(cover), coverX, y, M_COV);
        OsDraw.textCentered(g, title, cx, y + 56, OsDraw.WHITE, false, M_CELL - 8);
        OsDraw.textCentered(g, sub, cx, y + 72, OsDraw.LIGHT, false, M_CELL - 8);
    }

    private void player(GuiGraphics g, int mx, int my, float pt) {
        Track cur = MusicPlayer.current();
        DesktopApp.drawCover(g, cur != null ? Library.cover(cur.cover()) : null, M_P_COVER[0], M_P_COVER[1], M_P_COVER[2]);
        float frac = seeking ? (float) seekFrac : DesktopApp.fraction(pt);
        if (cur != null) {
            OsDraw.text(g, cur.title(), M_P_TITLE[0], M_P_TITLE[1], OsDraw.WHITE, true, M_P_TEXT_MAX);
            OsDraw.text(g, artistName(cur.artist()), M_P_ARTIST[0], M_P_ARTIST[1], OsDraw.LIGHT, false, M_P_TEXT_MAX);
            long ms = seeking ? (long) (seekFrac * cur.seconds() * 1000) : MusicPlayer.positionMs(pt);
            String left = Library.time((int) (ms / 1000)), right = Library.time(cur.seconds());
            OsDraw.text(g, left, M_P_TIME_L[0], M_P_TIME_L[1], OsDraw.LIGHT, false, 90);
            OsDraw.textRight(g, right, M_P_TIME_R[0], M_P_TIME_R[1], OsDraw.LIGHT, false, 90);
            barX0 = M_P_TIME_L[0] + Math.max(52, OsDraw.width(left, false)) + 8;
            barX1 = M_P_TIME_R[0] - Math.max(52, OsDraw.width(right, false)) - 8;
        } else {
            OsDraw.text(g, OsDraw.tr("os.retrotech.music.nothing"), M_P_TITLE[0], M_P_TITLE[1], OsDraw.WHITE, true, M_P_TEXT_MAX);
        }
        DesktopApp.progress(g, barX0, M_P_BAR_Y, barX1 - barX0, frac, cur != null);
        OsDraw.spriteCentered(g, MusicPlayer.playing() ? OsAtlas.PAUSE_WHITE : OsAtlas.PLAY_WHITE, M_P_PLAY[0], M_P_PLAY[1]);
        for (int[] p : new int[][] {M_P_PREV, M_P_NEXT}) {
            if (OsDraw.near(p, 12, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, p[0] - 12, p[1] - 12, 24, 24);
        }
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean click(int mx, int my) {
        Library lib = Library.get();
        if (OsDraw.near(M_CLOSE, 9, mx, my)) { os.openDesktop(); return true; }
        int[][] nav = {M_NAV_0, M_NAV_1, M_NAV_2, M_NAV_3};
        for (int k = 0; k < 4; k++) {
            if (!OsDraw.in(nav[k], mx, my)) continue;
            if (k == 3) openFolder();
            else go(k == 0 ? View.HOME : k == 1 ? View.ALBUMS : View.ARTISTS);
            return true;
        }
        if (OsDraw.near(M_PL_PLUS, 9, mx, my)) { openFolder(); return true; }
        for (int i = 0; i < M_PL_ROWS && plScroll + i < lib.playlists.size(); i++) {
            if (OsDraw.in(14, M_PL_Y0 + i * M_PL_STEP, 154, 26, mx, my)) {
                playlist = lib.playlists.get(plScroll + i);
                go(View.PLAYLIST);
                return true;
            }
        }
        // плеер
        if (OsDraw.near(M_P_PLAY, 17, mx, my)) { os.click(); MusicPlayer.toggle(); return true; }
        if (OsDraw.near(M_P_PREV, 12, mx, my)) { os.click(); MusicPlayer.prev(); return true; }
        if (OsDraw.near(M_P_NEXT, 12, mx, my)) { os.click(); MusicPlayer.next(); return true; }
        if (MusicPlayer.current() != null && OsDraw.in(barX0 - 4, M_P_BAR_Y - 8, barX1 - barX0 + 8, 18, mx, my)) {
            seeking = true;
            drag(mx, my);
            return true;
        }
        // сетки
        if (view == View.ALBUMS || view == View.ARTISTS) {
            int col = (mx - gridX0()) / M_CELL, row = Math.floorDiv(my - M_GRID_Y0 + 4, M_GROUP_H);
            if (mx < gridX0() || col > 2 || row < 0 || row > 1) return false;
            int i = (scroll + row) * 3 + col;
            if (view == View.ALBUMS && i < lib.albums.size()) { album = lib.albums.get(i); go(View.ALBUM); return true; }
            if (view == View.ARTISTS && i < lib.artists.size()) { artist = lib.artists.get(i); go(View.ARTIST); return true; }
            return false;
        }
        // треки
        List<Track> list = tracks();
        if (OsDraw.near(M_BTN_PLAY, 17, mx, my)) {
            os.click();
            Track cur = MusicPlayer.current();
            if (cur != null && list.contains(cur)) MusicPlayer.toggle();
            else MusicPlayer.play(list, MusicPlayer.shuffle() ? (int) (Math.random() * list.size()) : 0);
            return true;
        }
        if (OsDraw.near(M_BTN_SHUFFLE, 12, mx, my)) { os.click(); MusicPlayer.setShuffle(!MusicPlayer.shuffle()); return true; }
        if (OsDraw.near(M_BTN_REPEAT, 12, mx, my)) { os.click(); MusicPlayer.setRepeat(!MusicPlayer.repeat()); return true; }
        if (OsDraw.near(M_BTN_FOLDER, 12, mx, my)) { openFolder(); return true; }
        for (int i = 0; i < M_ROWS && scroll + i < list.size(); i++) {
            if (OsDraw.in(M_LIST_X, M_LIST_Y + i * M_ROW_H, M_LIST_W, M_ROW_H - 2, mx, my)) {
                os.click();
                MusicPlayer.play(list, scroll + i);
                return true;
            }
        }
        return false;
    }

    private void openFolder() {
        os.click();
        Library.rescan();
        Util.getPlatform().openFile(Library.folder().toFile());
    }

    @Override
    public void drag(int mx, int my) {
        if (seeking) seekFrac = Math.max(0, Math.min(1, (mx - barX0) / (double) Math.max(1, barX1 - barX0)));
    }

    /** Перемотка применяется при отпускании: поток перезапускается один раз. */
    @Override
    public void release() {
        if (seeking) {
            seeking = false;
            MusicPlayer.seek(seekFrac);
        }
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        int d = delta > 0 ? -1 : delta < 0 ? 1 : 0;
        if (OsDraw.in(M_SIDE, mx, my)) plScroll = Math.max(0, plScroll + d);
        else if (OsDraw.in(M_MAIN, mx, my)) scroll = Math.max(0, scroll + d);
        else return false;
        return true;
    }
}
