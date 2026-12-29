package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.Library.Track;
import com.retrotech.client.music.Meter;
import com.retrotech.client.music.Loud;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.music.Songbook;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/**
 * «Сейчас играет» во всё окно: переливающийся фон из цветов обложки (дышит на басах), крупная обложка, которая
 * на паузе чуть уменьшается, большие кнопки, перемотка, громкость, «Далее» и визуализатор по реальному звуку.
 */
final class NowPlaying {
    private final OsScreen os;
    private final Runnable close;
    private final Flow flow = new Flow(8, 0.36F);
    private final float[] bands = new float[3], smooth = new float[3];
    private float[] bars = new float[0];
    /** Что сейчас тянут: 1 — перемотка, 2 — громкость. */
    private int dragging;
    private double seekFrac;
    private int w, h;
    // раскладка (считается в render, нужна кликам)
    private int size, coverX, coverY, rx, rw, y0;

    NowPlaying(OsScreen os, Runnable close) {
        this.os = os;
        this.close = close;
    }

    private void layout(int w, int h) {
        this.w = w;
        this.h = h;
        size = h >= 230 && w >= 380 ? 128 : h >= 180 && w >= 300 ? 96 : 64;
        rx = 20 + size + 24;
        rw = Math.max(80, w - rx - 18);
        y0 = Math.max(30, (h - 128) / 2 - 4);
        coverX = 20;
        coverY = Math.max(28, (h - size) / 2 - 4);
    }

    /** Место справа от громкости под значок «колонки». */
    private static final int BOOM = 18;

    void render(GuiGraphics g, int w, int h, int mx, int my, float pt) {
        layout(w, h);
        Track cur = MusicPlayer.current();
        boolean playing = MusicPlayer.playing();
        long pos = MusicPlayer.positionMs(pt);
        if (playing) Meter.at(pos, bands);
        else bands[0] = bands[1] = bands[2] = 0;
        for (int i = 0; i < 3; i++) smooth[i] += (bands[i] - smooth[i]) * (bands[i] > smooth[i] ? 0.55F : 0.14F);

        int[] palette = Library.palette(cur != null ? cur.cover() : null);
        flow.render(g, 0, 0, w, h, palette, smooth[0], playing ? 1 : 0);
        fill(g, 0, 0, w, 24, 0x1F000000);

        // свернуть обратно в медиатеку
        boolean overClose = in(w - 24, 4, 17, 15, mx, my);
        float hc = Anim.hover(w - 24, 4, 31, overClose);
        if (hc > 0.02F) rect(g, w - 24, 4, 17, 15, 3, (int) (0x33 * hc) << 24 | 0xFFFFFF);
        glyph(g, OsAtlas.G_CHEV_D, w - 19, 9, 0xE6FFFFFF);

        cover(g, cur, playing, mx, my);
        info(g, cur, playing, pos, mx, my);
        visualizer(g, playing);
    }

    private void cover(GuiGraphics g, Track cur, boolean playing, int mx, int my) {
        // на паузе обложка отъезжает назад, при игре — «дышит» на басах
        float k = Anim.value(Anim.key(90, 90, 90), playing ? 1 : 0.86F, 0.5F) + 0.025F * smooth[0];
        float cx = coverX + size / 2F, cy = coverY + size / 2F;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(k, k, 1);
        g.pose().translate(-size / 2F, -size / 2F, 0);
        int[] sh = {0x10, 0x14, 0x1A, 0x22};
        for (int i = 0; i < sh.length; i++) {
            int d = sh.length - i;
            rect(g, -d + 1, -d + 4 + 2, size + 2 * d - 2, size + 2 * d - 2, Math.min(5, d + 2), sh[i] << 24);
        }
        MusicApp.cover(g, cur != null ? cur.cover() : null, 0, 0, size);
        outline(g, 0, 0, size, size, 3, 0x26FFFFFF);
        g.pose().popPose();
    }

    private void info(GuiGraphics g, Track cur, boolean playing, long pos, int mx, int my) {
        int y = y0;
        text(g, tr(playing ? "os.retrotech.music.now" : "os.retrotech.music.paused"), rx, y, 0xB3FFFFFF, true, rw);
        if (cur == null) {
            textBig(g, tr("os.retrotech.music.nothing"), rx, y + 11, 0xFFFFFFFF, 2, true, rw);
            text(g, tr("os.retrotech.music.empty2"), rx, y + 31, 0xCCFFFFFF, false, rw);
            return;
        }
        textBig(g, cur.title(), rx, y + 11, 0xFFFFFFFF, 2, true, rw);
        text(g, cur.artist() != null ? cur.artist() : tr("os.retrotech.music.unknown"), rx, y + 31, 0xE6FFFFFF, false, rw - 18);
        if (!cur.stream()) {
            boolean liked = Songbook.liked(cur), overHeart = in(rx + rw - 14, y + 27, 15, 15, mx, my);
            glyph(g, OsAtlas.G_HEART, rx + rw - 10, y + 31, liked ? 0xFFFF5C74 : overHeart ? 0xE6FFFFFF : 0x80FFFFFF);
        }
        String album = cur.album() != null ? cur.album() : tr("os.retrotech.music.singles");
        text(g, album + (cur.year() != null ? " · " + cur.year() : ""), rx, y + 41, 0x99FFFFFF, false, rw);

        // перемотка
        int by = y + 58;
        boolean overBar = in(rx - 2, by - 4, rw + 4, 11, mx, my) || dragging == 1;
        float hb = Anim.hover(rx, by, 32, overBar);
        float f = dragging == 1 ? (float) seekFrac : cur.seconds() > 0 ? Math.min(1, pos / (cur.seconds() * 1000F)) : 0;
        int bh = 3 + Math.round(hb);
        pill(g, rx, by - (bh - 3) / 2, rw, bh, 0x40FFFFFF);
        int fw = Math.round(rw * f);
        if (fw > 0) pill(g, rx, by - (bh - 3) / 2, Math.max(bh, fw), bh, 0xE6FFFFFF);
        if (hb > 0.05F) disc(g, rx + fw - 3, by - 2, 7, (int) (255 * hb) << 24 | 0xFFFFFF);
        long ms = dragging == 1 ? (long) (seekFrac * cur.seconds() * 1000) : pos;
        text(g, Library.time((int) (ms / 1000)), rx, by + 7, 0x99FFFFFF, false, 50);
        textRight(g, "-" + Library.time(Math.max(0, cur.seconds() - (int) (ms / 1000))), rx + rw, by + 7, 0x99FFFFFF, false, 50);

        // кнопки
        int cy = y + 86, cx = rx + rw / 2;
        bigButton(g, OsAtlas.G_PREV, cx - 40, cy, 2, mx, my, 33);
        bigButton(g, playing ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, cx, cy, 2, mx, my, 34);
        bigButton(g, OsAtlas.G_NEXT, cx + 40, cy, 2, mx, my, 35);
        toggleIcon(g, OsAtlas.G_SHUFFLE, rx + 5, cy, MusicPlayer.shuffle(), mx, my, 36);
        toggleIcon(g, OsAtlas.G_REPEAT, rx + rw - 5, cy, MusicPlayer.repeat(), mx, my, 37);

        // громкость
        int vy = y + 110;
        glyph(g, OsAtlas.G_SPEAKER_S, rx, vy - 2, 0x99FFFFFF);
        int sx = rx + 10, sw = rw - 22 - BOOM;
        float v = OsConfig.VOLUME.get() / 100F;
        pill(g, sx, vy, sw, 3, 0x40FFFFFF);
        pill(g, sx, vy, Math.max(3, Math.round(sw * v)), 3, 0xCCFFFFFF);
        boolean overVol = in(sx - 4, vy - 5, sw + 8, 13, mx, my) || dragging == 2;
        float hv = Anim.hover(sx, vy, 38, overVol);
        if (hv > 0.05F) disc(g, sx + Math.round(sw * v) - 3, vy - 2, 7, (int) (255 * hv) << 24 | 0xFFFFFF);
        glyph(g, OsAtlas.G_SPEAKER, rx + rw - 9 - BOOM, vy - 2, 0x99FFFFFF);
        toggleIcon(g, OsAtlas.G_BOOM, rx + rw - 5, vy + 1, Loud.on() && Loud.available(), mx, my, 39);        // «колонка»

        // далее
        if (h >= 280 && w >= 400) {
            List<Track> next = MusicPlayer.upNext(2);
            if (!next.isEmpty()) {
                int ny = y + 128;
                text(g, tr("os.retrotech.music.upnext"), rx, ny, 0xCCFFFFFF, true, rw);
                for (int i = 0; i < next.size(); i++) {
                    Track t = next.get(i);
                    int ry = ny + 13 + i * 22;
                    MusicApp.cover(g, t.cover(), rx, ry, 18);
                    text(g, t.title(), rx + 24, ry, 0xE6FFFFFF, false, rw - 60);
                    text(g, t.artist() != null ? t.artist() : tr("os.retrotech.music.unknown"), rx + 24, ry + 11, 0x80FFFFFF, false, rw - 60);
                    textRight(g, Library.time(t.seconds()), rx + rw, ry + 5, 0x80FFFFFF, false, 40);
                }
            }
        }
    }

    /** Большая белая кнопка: значок вдвое крупнее, кружок подсветки, лёгкое «нажатие» при наведении. */
    private static void bigButton(GuiGraphics g, Sprite icon, int cx, int cy, int scale, int mx, int my, int salt) {
        boolean over = in(cx - 12, cy - 12, 24, 24, mx, my);
        float hv = Anim.hover(cx, cy, salt, over);
        if (hv > 0.02F) disc(g, cx - 12, cy - 12, 24, (int) (0x2E * hv) << 24 | 0xFFFFFF);
        int iw = icon.w() * scale, ih = icon.h() * scale;
        glyph(g, icon, cx - iw / 2, cy - ih / 2, 0xFFFFFFFF, scale);
    }

    private static void toggleIcon(GuiGraphics g, Sprite icon, int cx, int cy, boolean on, int mx, int my, int salt) {
        boolean over = in(cx - 8, cy - 7, 16, 14, mx, my);
        float hv = Anim.hover(cx, cy, salt, over);
        if (on) rect(g, cx - 8, cy - 7, 16, 14, 3, 0x40FFFFFF);
        else if (hv > 0.02F) rect(g, cx - 8, cy - 7, 16, 14, 3, (int) (0x26 * hv) << 24 | 0xFFFFFF);
        glyph(g, icon, cx - icon.w() / 2, cy - icon.h() / 2, on ? 0xFFFFFFFF : 0x99FFFFFF);
    }

    /** Полоски по низу окна: низы слева, верха справа, каждая со своим «характером». */
    private void visualizer(GuiGraphics g, boolean playing) {
        int x0 = 12, bw = 3, gap = 2, n = Math.max(1, (w - 24 + gap) / (bw + gap));
        if (bars.length != n) bars = new float[n];
        double t = System.nanoTime() / 1e9;
        int maxH = 14, base = h - 6;
        for (int i = 0; i < n; i++) {
            float p = i / (float) Math.max(1, n - 1);
            float band = p < 0.5F ? smooth[0] * (1 - p * 2) + smooth[1] * p * 2 : smooth[1] * (2 - p * 2) + smooth[2] * (p * 2 - 1);
            float wobble = 0.55F + 0.45F * (float) Math.sin(t * (3.1 + (i * 7 % 5)) + i * 1.7);
            float target = playing ? Math.min(1, band * (0.6F + 0.7F * wobble)) : 0;
            bars[i] += (target - bars[i]) * (target > bars[i] ? 0.5F : 0.12F);
            int bh = Math.max(1, Math.round(bars[i] * maxH));
            fill(g, x0 + i * (bw + gap), base - bh, bw, bh, 0x38FFFFFF);
        }
    }

    // ------------------------------------------------------------------ input
    boolean click(int mx, int my) {
        Track cur = MusicPlayer.current();
        if (in(w - 24, 4, 17, 15, mx, my)) {
            os.click();
            close.run();
            return true;
        }
        if (in(coverX, coverY, size, size, mx, my)) {
            os.click();
            MusicPlayer.toggle();
            return true;
        }
        if (cur == null) return my > 24;
        int by = y0 + 58;
        if (in(rx - 2, by - 4, rw + 4, 11, mx, my)) {
            dragging = 1;
            drag(mx, my);
            return true;
        }
        int cy = y0 + 86, cx = rx + rw / 2;
        if (in(cx - 52, cy - 12, 24, 24, mx, my)) { os.click(); MusicPlayer.prev(); return true; }
        if (in(cx - 12, cy - 12, 24, 24, mx, my)) { os.click(); MusicPlayer.toggle(); return true; }
        if (in(cx + 28, cy - 12, 24, 24, mx, my)) { os.click(); MusicPlayer.next(); return true; }
        if (in(rx - 3, cy - 7, 16, 14, mx, my)) { os.click(); MusicPlayer.setShuffle(!MusicPlayer.shuffle()); return true; }
        if (in(rx + rw - 13, cy - 7, 16, 14, mx, my)) { os.click(); MusicPlayer.setRepeat(!MusicPlayer.repeat()); return true; }
        int vy = y0 + 110, sx = rx + 10, sw = rw - 22 - BOOM;
        if (in(rx + rw - 13, vy - 6, 16, 14, mx, my)) { MusicApp.loud(os); return true; }
        if (!cur.stream() && in(rx + rw - 14, y0 + 27, 15, 15, mx, my)) { os.click(); Songbook.like(cur); return true; }
        if (in(sx - 4, vy - 5, sw + 8, 13, mx, my)) {
            dragging = 2;
            drag(mx, my);
            return true;
        }
        return my > 24;
    }

    void drag(int mx, int my) {
        if (dragging == 1) seekFrac = Math.max(0, Math.min(1, (mx - rx) / (double) rw));
        else if (dragging == 2) OsConfig.VOLUME.set(Math.round(Math.max(0, Math.min(1, (mx - rx - 10) / (float) (rw - 22 - BOOM))) * 100));
    }

    void release() {
        if (dragging == 1) MusicPlayer.seek(seekFrac);
        if (dragging == 2) OsConfig.saveSoon();
        dragging = 0;
    }

    void dispose() {
        flow.release();
    }
}
