package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.WorldInfo;
import com.retrotech.client.os.gen.OsAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.Level;

/** Виджеты рабочего стола: погода, день и луна, «Сейчас играет». Всегда под окнами. */
public class Widgets {
    static final int[] WEATHER = {12, 22, 96, 80}, DAY = {116, 22, 96, 80}, MUSIC = {12, 110, 200, 80};
    private static final int MP_X = MUSIC[0] + 80, MP_Y = MUSIC[1] + 50;

    private final OsScreen os;

    public Widgets(OsScreen os) {
        this.os = os;
    }

    public void render(GuiGraphics g, int mx, int my, float pt) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        weather(g, level);
        day(g, level);
        music(g, mx, my, pt);
    }

    private static void base(GuiGraphics g, int[] r, int top, int bottom) {
        shadow(g, r[0], r[1], r[2], r[3], 4, Theme.dark ? 0x50 : 0x22);
        for (int y = 0; y < r[3]; y++) {
            int c = Theme.mix(top, bottom, y / (float) (r[3] - 1));
            int[] p = circleCut(y, r[3]);
            fill(g, r[0] + p[0], r[1] + y, r[2] - 2 * p[0], 1, c);
        }
    }

    /** Срез строки y скруглённого прямоугольника высоты h с радиусом 4 (как OsDraw.rect r=4). */
    private static int[] circleCut(int y, int h) {
        int[] prof = {4, 2, 1, 1};
        int i = Math.min(y, h - 1 - y);
        return new int[] {i < prof.length ? prof[i] : 0};
    }

    private void weather(GuiGraphics g, Level level) {
        int[] r = WEATHER;
        WorldInfo.Weather w = WorldInfo.weather(level, os.pos);
        int top, bottom;
        switch (w.sky()) {
            case NIGHT -> { top = 0xFF283A78; bottom = 0xFF121B3E; }
            case RAIN -> { top = 0xFF7C8DA3; bottom = 0xFF4E5D72; }
            case SNOW -> { top = 0xFF9DB4D3; bottom = 0xFF6E89AF; }
            case THUNDER -> { top = 0xFF575C78; bottom = 0xFF2E3146; }
            default -> { top = 0xFF5AB0F7; bottom = 0xFF2F7DE1; }
        }
        base(g, r, top, bottom);
        int x = r[0] + 7, y = r[1] + 6;
        text(g, w.biome(), x, y, Theme.WHITE, true, r[2] - 34);
        sprite(g, w.icon(), r[0] + r[2] - 23, y - 1);
        String deg = WorldInfo.degrees(w.temp());
        textBig(g, deg, x, y + 13, Theme.WHITE, OsDraw.width(deg, false) * 3 <= r[2] - 14 ? 3 : 2, false, r[2] - 14);
        text(g, tr(w.key()), x, y + 44, Theme.WHITE, false, r[2] - 14);
        String hl = tr("os.retrotech.weather.hl", WorldInfo.degrees(w.temp() + 3), WorldInfo.degrees(w.temp() - 5));
        text(g, hl, x, y + 55, 0xCCFFFFFF, false, r[2] - 14);
    }

    private static final String[] MOON = {"full", "waning_gibbous", "third_quarter", "waning_crescent", "new", "waxing_crescent", "first_quarter", "waxing_gibbous"};

    private void day(GuiGraphics g, Level level) {
        int[] r = DAY;
        base(g, r, Theme.CARD, Theme.CARD);
        int x = r[0] + 7, y = r[1] + 6;
        long[] t = WorldInfo.time(level);
        text(g, tr("os.retrotech.widget.day"), x, y, 0xFFFF3B30, true, r[2] - 14);
        String n = String.valueOf(t[2]);
        int scale = width(n, false) * 3 <= r[2] - 14 ? 3 : 2;
        textBig(g, n, x - 1, y + 11, Theme.TEXT, scale, false, r[2] - 12);
        text(g, WorldInfo.clock(level), x, y + 40, Theme.TEXT, true, r[2] - 14);
        int phase = Math.floorMod(level.getMoonPhase(), 8);
        text(g, tr("os.retrotech.moon." + MOON[phase]), x, y + 50, Theme.TEXT2, false, r[2] - 14);
        text(g, tr(WorldInfo.night(level) ? "os.retrotech.widget.night" : "os.retrotech.widget.daytime"), x, y + 60, Theme.TEXT3, false, r[2] - 14);
    }

    private void music(GuiGraphics g, int mx, int my, float pt) {
        int[] r = MUSIC;
        base(g, r, Theme.CARD, Theme.CARD);
        Library.Track cur = MusicPlayer.current();
        coverRounded(g, cur != null ? cur.cover() : null, r[0] + 8, r[1] + 8, 64, Theme.CARD);
        int x = r[0] + 80, w = r[2] - 88;
        text(g, tr(MusicPlayer.playing() ? "os.retrotech.widget.playing" : "os.retrotech.widget.music"), x, r[1] + 9, Theme.ACCENT, true, w);
        if (cur != null) {
            text(g, cur.title(), x, r[1] + 21, Theme.TEXT, true, w);
            text(g, cur.artist() != null ? cur.artist() : tr("os.retrotech.music.unknown"), x, r[1] + 31, Theme.TEXT2, false, w);
        } else {
            text(g, tr("os.retrotech.music.nothing"), x, r[1] + 21, Theme.TEXT, true, w);
            text(g, tr("os.retrotech.widget.tap"), x, r[1] + 31, Theme.TEXT2, false, w);
        }
        Ui.iconButton(g, OsAtlas.G_PREV, MP_X - 1, MP_Y, 13, Theme.TEXT, in(MP_X - 1, MP_Y, 13, 13, mx, my));
        Ui.iconButton(g, MusicPlayer.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, MP_X + 21, MP_Y, 13, Theme.TEXT, in(MP_X + 21, MP_Y, 13, 13, mx, my));
        Ui.iconButton(g, OsAtlas.G_NEXT, MP_X + 43, MP_Y, 13, Theme.TEXT, in(MP_X + 43, MP_Y, 13, 13, mx, my));
        float f = MusicApp.fraction(pt);
        pill(g, x, r[1] + 70, w, 2, Theme.CONTROL);
        if (f > 0) pill(g, x, r[1] + 70, Math.max(2, Math.round(w * f)), 2, Theme.ACCENT);
    }

    /** Обложка size x size со скруглёнными углами: углы закрашиваются цветом фона bg. */
    public static void coverRounded(GuiGraphics g, String cover, int x, int y, int size, int bg) {
        MusicApp.cover(g, cover, x, y, size);
        roundCorners(g, x, y, size, size, bg);
    }

    public boolean click(int mx, int my) {
        int[] r = MUSIC;
        if (in(MP_X - 1, MP_Y, 13, 13, mx, my)) { os.click(); MusicPlayer.prev(); return true; }
        if (in(MP_X + 21, MP_Y, 13, 13, mx, my)) { os.click(); MusicPlayer.toggle(); return true; }
        if (in(MP_X + 43, MP_Y, 13, 13, mx, my)) { os.click(); MusicPlayer.next(); return true; }
        if (in(r[0], r[1], r[2], r[3], mx, my)) {             // виджет музыки открывает плеер во всё окно
            os.openApp(2);
            if (MusicPlayer.current() != null) os.music().showNow();
            return true;
        }
        if (in(DAY[0], DAY[1], DAY[2], DAY[3], mx, my)) { os.openSettings(4); return true; }
        return false;
    }
}
