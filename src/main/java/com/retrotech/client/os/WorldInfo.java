package com.retrotech.client.os;

import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

/** Время, день, луна и погода мира — для строки меню, виджетов и монитора в мире. */
public final class WorldInfo {
    /** Время суток мира: [часы, минуты, день]. */
    public static long[] time(Level level) {
        long t = level.getDayTime();
        long day = t / 24000L + 1;
        long tod = Math.floorMod(t, 24000L);
        long h = (tod / 1000L + 6) % 24;
        long m = (tod % 1000L) * 60 / 1000;
        return new long[] {h, m, day};
    }

    public static String clock(Level level) {
        long[] w = time(level);
        if (OsConfig.CLOCK_24H.get()) return String.format(Locale.ROOT, "%02d:%02d", w[0], w[1]);
        long h = w[0] % 12 == 0 ? 12 : w[0] % 12;
        return String.format(Locale.ROOT, "%d:%02d %s", h, w[1], w[0] < 12 ? "AM" : "PM");
    }

    public static boolean night(Level level) {
        long tod = Math.floorMod(level.getDayTime(), 24000L);
        return tod >= 13000 && tod < 23000;
    }

    public enum Sky { CLEAR, NIGHT, RAIN, SNOW, THUNDER }

    public record Weather(Sky sky, String biome, int temp) {
        public Sprite icon() {
            return switch (sky) {
                case CLEAR -> OsAtlas.WX_CLEAR;
                case NIGHT -> OsAtlas.WX_NIGHT;
                case RAIN -> OsAtlas.WX_RAIN;
                case SNOW -> OsAtlas.WX_SNOW;
                case THUNDER -> OsAtlas.WX_THUNDER;
            };
        }

        public String key() {
            return "os.retrotech.weather." + sky.name().toLowerCase(Locale.ROOT);
        }
    }

    /** Погода там, где стоит игрок. Температура — игровая «базовая» температура биома, пересчитанная в градусы. */
    public static Weather weather(Level level, BlockPos fallback) {
        var player = Minecraft.getInstance().player;
        BlockPos at = player != null ? player.blockPosition() : fallback;
        Holder<Biome> biome = level.getBiome(at);
        Biome.Precipitation pr = biome.value().getPrecipitationAt(at);
        Sky sky;
        if (level.isThundering() && pr != Biome.Precipitation.NONE) sky = Sky.THUNDER;
        else if (level.isRaining() && pr == Biome.Precipitation.SNOW) sky = Sky.SNOW;
        else if (level.isRaining() && pr == Biome.Precipitation.RAIN) sky = Sky.RAIN;
        else if (night(level)) sky = Sky.NIGHT;
        else sky = Sky.CLEAR;
        boolean wet = sky == Sky.RAIN || sky == Sky.THUNDER || sky == Sky.SNOW;
        int temp = WeatherModel.temp(biome.value().getBaseTemperature(), level.getDayTime(), wet, sky == Sky.THUNDER, at.getY());
        String name = biome.unwrapKey().map(k -> OsDraw.tr(Util.makeDescriptionId("biome", k.location()))).orElse("");
        return new Weather(sky, name, temp);
    }

    public static String degrees(int t) {
        return (t > 0 ? "+" : "") + t + "°";
    }

    private WorldInfo() {}
}
