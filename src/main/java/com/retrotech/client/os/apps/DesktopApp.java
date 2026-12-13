package com.retrotech.client.os.apps;

import static com.retrotech.client.os.gen.OsLayout.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

/** Рабочий стол: статус-бар, виджеты музыки, часов и погоды, док с четырьмя приложениями. */
public class DesktopApp implements OsApp {
    private static final ResourceLocation OVERLAY = OsDraw.tex("ov_desktop");
    private final OsScreen os;

    public DesktopApp(OsScreen os) {
        this.os = os;
    }

    @Override
    public ResourceLocation overlay() {
        return OVERLAY;
    }

    /** Время суток мира: [часы, минуты, день]. */
    public static long[] worldTime(Level level) {
        long t = level.getDayTime();
        long day = t / 24000L + 1;
        long tod = Math.floorMod(t, 24000L);
        long h = (tod / 1000L + 6) % 24;
        long m = (tod % 1000L) * 60 / 1000;
        return new long[] {h, m, day};
    }

    public static String clock(Level level) {
        long[] w = worldTime(level);
        long h = w[0];
        if (!OsConfig.CLOCK_24H.get()) h = h % 12 == 0 ? 12 : h % 12;
        return String.format(Locale.ROOT, OsConfig.CLOCK_24H.get() ? "%02d:%02d" : "%d:%02d", h, w[1]);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        // статус-бар
        OsDraw.text(g, OsDraw.tr("os.retrotech.name"), D_OSNAME[0], D_OSNAME[1], OsDraw.WHITE, true, 200);
        String time = clock(level);
        int tw = OsDraw.width(time, false);
        OsDraw.textRight(g, time, D_CLOCK_R[0], D_CLOCK_R[1], OsDraw.WHITE, false, 120);
        OsDraw.sprite(g, OsAtlas.I_SPEAKER, D_CLOCK_R[0] - tw - 24, 9);
        OsDraw.sprite(g, OsAtlas.I_SIGNAL, D_CLOCK_R[0] - tw - 44, 9);
        if (OsDraw.in(D_POWER, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, D_POWER[0] - 2, D_POWER[1] - 2, 20, 20);

        // музыка
        Library.Track cur = MusicPlayer.current();
        ResourceLocation cover = cur != null ? Library.cover(cur.cover()) : null;
        drawCover(g, cover, D_MW_COVER[0], D_MW_COVER[1], D_MW_COVER[2]);
        String title = cur != null ? cur.title() : OsDraw.tr("os.retrotech.music.nothing");
        OsDraw.text(g, title, D_MW_TITLE[0], D_MW_TITLE[1], OsDraw.WHITE, false, D_MW_TITLE_MAX);
        progress(g, D_MW_PROG[0], D_MW_PROG[1], D_MW_PROG[2], fraction(pt), false);
        Sprite play = MusicPlayer.playing() ? OsAtlas.MINI_PAUSE : OsAtlas.MINI_PLAY;
        OsDraw.sprite(g, play, D_MW_PLAY[0], D_MW_PLAY[1]);
        hover(g, mx, my, D_MW_PREV, 2);
        hover(g, mx, my, D_MW_NEXT, 2);

        // часы
        long[] w = worldTime(level);
        OsDraw.textBig(g, time, D_CLOCK_C[0], D_CLOCK_C[1], OsDraw.WHITE, 2);
        String day = OsDraw.tr("os.retrotech.day", w[2]);
        if (!OsConfig.CLOCK_24H.get()) day += w[0] < 12 ? " · AM" : " · PM";
        OsDraw.textCentered(g, day, D_DAY_C[0], D_DAY_C[1], OsDraw.LIGHT, false, D_W_CLOCK[2] - 12);

        // погода
        BlockPos at = Minecraft.getInstance().player != null ? Minecraft.getInstance().player.blockPosition() : os.pos;
        Holder<Biome> biome = level.getBiome(at);
        Biome.Precipitation pr = biome.value().getPrecipitationAt(at);
        long tod = Math.floorMod(level.getDayTime(), 24000L);
        String wx;
        Sprite icon;
        if (level.isThundering() && pr != Biome.Precipitation.NONE) { wx = "thunder"; icon = OsAtlas.WX_THUNDER; }
        else if (level.isRaining() && pr == Biome.Precipitation.SNOW) { wx = "snow"; icon = OsAtlas.WX_SNOW; }
        else if (level.isRaining() && pr == Biome.Precipitation.RAIN) { wx = "rain"; icon = OsAtlas.WX_RAIN; }
        else if (tod >= 13000 && tod < 23000) { wx = "night"; icon = OsAtlas.WX_NIGHT; }
        else { wx = "clear"; icon = OsAtlas.WX_CLEAR; }
        OsDraw.sprite(g, icon, D_WX_ICON[0], D_WX_ICON[1]);
        OsDraw.text(g, OsDraw.tr("os.retrotech.weather." + wx), D_WX_L1[0], D_WX_L1[1], OsDraw.WHITE, false, D_WX_L12_MAX);
        float temp = biome.value().getBaseTemperature();
        String tk = temp > 1.0F ? "hot" : temp > 0.5F ? "warm" : temp > 0.15F ? "cool" : "cold";
        OsDraw.text(g, OsDraw.tr("os.retrotech.temp." + tk), D_WX_L2[0], D_WX_L2[1], OsDraw.LIGHT, false, D_WX_L12_MAX);
        String biomeName = biome.unwrapKey().map(k -> OsDraw.tr(Util.makeDescriptionId("biome", k.location()))).orElse("");
        OsDraw.text(g, biomeName, D_WX_L3[0], D_WX_L3[1], OsDraw.LIGHT, false, D_WX_L3_MAX);

        // док
        for (int k = 0; k < 4; k++) {
            int[] r = k == 0 ? D_APP_0 : k == 1 ? D_APP_1 : k == 2 ? D_APP_2 : D_APP_3;
            if (OsDraw.in(r, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, r[0] - 3, r[1] - 3, r[2] + 6, r[3] + 6);
        }
    }

    private static void hover(GuiGraphics g, int mx, int my, int[] r, int pad) {
        if (OsDraw.in(r, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, r[0] - pad, r[1] - pad, r[2] + 2 * pad, r[3] + 2 * pad);
    }

    public static float fraction(float pt) {
        Library.Track cur = MusicPlayer.current();
        if (cur == null || cur.seconds() <= 0) return 0;
        return Math.min(1F, MusicPlayer.positionMs(pt) / (cur.seconds() * 1000F));
    }

    /** Полоса прогресса высотой 6 px (или тоньше), с бегунком при knob. */
    public static void progress(GuiGraphics g, int x, int y, int w, float f, boolean knob) {
        OsDraw.nine(g, OsAtlas.TRACK, x, y - 1, w, 6);
        int fw = (int) (w * f);
        if (fw >= 6) OsDraw.nine(g, OsAtlas.FILL, x, y - 1, fw, 6);
        if (knob) OsDraw.spriteCentered(g, OsAtlas.KNOB, x + fw, y + 2);
    }

    public static void drawCover(GuiGraphics g, ResourceLocation cover, int x, int y, int size) {
        if (cover != null) OsDraw.blit(g, cover, x, y, size, size, 0, 0, Library.COVER, Library.COVER, Library.COVER, Library.COVER);
        else OsDraw.blit(g, OsDraw.ATLAS, x, y, size, size, OsAtlas.COVER_DEFAULT.u(), OsAtlas.COVER_DEFAULT.v(),
                OsAtlas.COVER_DEFAULT.w(), OsAtlas.COVER_DEFAULT.h(), OsAtlas.SIZE, OsAtlas.SIZE);
    }

    @Override
    public boolean click(int mx, int my) {
        if (OsDraw.in(D_POWER, mx, my)) { os.shutdown(); return true; }
        if (OsDraw.in(D_MW_PLAY, mx, my)) { os.click(); MusicPlayer.toggle(); return true; }
        if (OsDraw.in(D_MW_PREV, mx, my)) { os.click(); MusicPlayer.prev(); return true; }
        if (OsDraw.in(D_MW_NEXT, mx, my)) { os.click(); MusicPlayer.next(); return true; }
        if (OsDraw.in(D_MW_COVER, mx, my)) { os.openApp(2); return true; }
        int[][] apps = {D_APP_0, D_APP_1, D_APP_2, D_APP_3};
        for (int k = 0; k < 4; k++) if (OsDraw.in(apps[k], mx, my)) { os.openApp(k); return true; }
        return false;
    }
}
