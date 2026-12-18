package com.retrotech.client.os;

import com.retrotech.apps.AppData;

/**
 * Прогноз погоды мира. Minecraft не придумывает погоду наугад каждую минуту: у сервера есть таймеры — через
 * сколько тиков переключится дождь и гроза. Мы знаем их точно, а после переключения знаем ещё и то, что новая
 * погода продержится не меньше полудня (12000 тиков — наименьшая длительность в игре). Дальше — вероятность.
 */
public final class WeatherModel {
    /** Наименьшая длительность дождя и ясной погоды в игре (полдня). */
    private static final int MIN_SPELL = 12000;
    /** Средняя доля дождливого времени в игре: дождь 12000–24000 тиков, ясно 12000–180000. */
    private static final float P_RAIN = 18000F / (18000F + 96000F);
    /** Доля грозового времени: гроза 3600–15600, перерыв 12000–180000. */
    private static final float P_THUNDER = 9600F / (9600F + 96000F);

    /** Состояние в момент через dt тиков: идёт ли дождь/гроза и вероятность, если точно не известно. */
    public record At(boolean rain, boolean thunder, boolean sure, float pRain, float pThunder) {}

    private final AppData.Sky sky;
    private final boolean nowRain, nowThunder;

    /** sky == null — таймеров ещё нет (берём только то, что видно сейчас). */
    public WeatherModel(AppData.Sky sky, boolean raining, boolean thundering) {
        this.sky = sky;
        this.nowRain = sky != null ? sky.raining() : raining;
        this.nowThunder = sky != null ? sky.thundering() : thundering;
    }

    public boolean known() {
        return sky != null;
    }

    public boolean frozen() {
        return sky != null && !sky.cycle();
    }

    /** Через сколько тиков переключится дождь (−1 — неизвестно). */
    public int rainFlipIn() {
        if (sky == null || !sky.cycle() || sky.clear() > 0 || sky.rain() <= 0) return -1;
        return sky.rain();
    }

    public int thunderFlipIn() {
        if (sky == null || !sky.cycle() || sky.clear() > 0 || sky.thunder() <= 0) return -1;
        return sky.thunder();
    }

    /** Сколько ещё точно ясно после /weather clear (0 — нет такого). */
    public int clearFor() {
        return sky != null && sky.cycle() ? sky.clear() : 0;
    }

    public At at(int dt) {
        if (sky == null) return new At(nowRain, nowThunder, dt <= 0, nowRain ? 1 : 0, nowThunder ? 1 : 0);
        if (!sky.cycle()) return new At(nowRain, nowThunder, true, nowRain ? 1 : 0, nowThunder ? 1 : 0);
        if (sky.clear() > 0) {
            if (dt < sky.clear()) return new At(false, false, true, 0, 0);
            return new At(false, false, false, P_RAIN, P_THUNDER);
        }
        float[] r = flag(nowRain, sky.rain(), dt, P_RAIN, 12000F);
        float[] t = flag(nowThunder, sky.thunder(), dt, P_THUNDER, 9000F);
        boolean sure = r[1] > 0 && (r[0] < 0.5F || t[1] > 0);       // гроза важна, только когда дождь
        return new At(r[0] >= 0.5F, r[0] >= 0.5F && t[0] >= 0.5F, sure, r[0], r[0] * t[0]);
    }

    /** [вероятность «включено», точно ли] для флага, который переключится через flip тиков. */
    private static float[] flag(boolean now, int flip, int dt, float stationary, float fade) {
        if (flip > 0 && dt < flip) return new float[] {now ? 1 : 0, 1};
        boolean after = flip > 0 ? !now : now;
        int since = flip > 0 ? dt - flip : dt;
        if (since < MIN_SPELL) return new float[] {after ? 1 : 0, 1};
        float x = since - MIN_SPELL;
        float p = after ? Math.max(stationary, 1 - x / fade) : Math.min(stationary, x / 40000F);
        return new float[] {p, 0};
    }

    // ------------------------------------------------------------------ температура и ветер
    /** Температура: biomeBase — базовая температура биома в игре (пустыня 2.0, равнины 0.8, тайга 0.25). */
    public static int temp(float biomeBase, long dayTime, boolean rain, boolean thunder, int y) {
        float base = biomeBase * 22 - 2;
        float hour = Math.floorMod(dayTime, 24000L) / 1000F + 6;
        float daily = (float) Math.sin((hour - 9) / 24.0 * Math.PI * 2) * 4.5F;      // теплее всего в 15:00
        float t = base + daily;
        if (rain) t -= 3;
        if (thunder) t -= 2;
        if (y > 80) t -= (y - 80) / 12F;                                               // в горах холоднее
        return Math.round(t);
    }

    /** Ветер (км/ч и направление в градусах, 0 — с севера): плавный, одинаковый для всех игроков мира. */
    public static int[] wind(long dayTime, boolean thunder, int y) {
        float h = dayTime / 1000F;
        int i = (int) Math.floor(h);
        float f = h - i, s = f * f * (3 - 2 * f);
        float speed = lerp(noise(i), noise(i + 1), s) * 20 + 4;
        float dir = lerp(noise(i * 7 + 3), noise(i * 7 + 10), s) * 360;
        if (thunder) speed *= 1.8F;
        if (y > 90) speed += (y - 90) / 6F;
        float gust = speed * (1.3F + noise(i * 13 + 5) * 0.4F);
        return new int[] {Math.round(speed), Math.round(dir) % 360, Math.round(gust)};
    }

    private static float noise(long n) {
        long x = n * 0x9E3779B97F4A7C15L;
        x ^= x >>> 31;
        x *= 0xBF58476D1CE4E5B9L;
        x ^= x >>> 29;
        return (x >>> 40) / (float) (1L << 24);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    // ------------------------------------------------------------------ время
    /** Игровые часы «ЧЧ:ММ» через dt тиков. */
    public static String clockAt(long dayTime) {
        long tod = Math.floorMod(dayTime, 24000L);
        long h = (tod / 1000L + 6) % 24, m = (tod % 1000L) * 60 / 1000;
        if (com.retrotech.config.OsConfig.CLOCK_24H.get()) return String.format(java.util.Locale.ROOT, "%02d:%02d", h, m);
        long h12 = h % 12 == 0 ? 12 : h % 12;
        return String.format(java.util.Locale.ROOT, "%d:%02d %s", h12, m, h < 12 ? "AM" : "PM");
    }

    /** Час без минут («15», «3PM»). */
    public static String hourAt(long dayTime) {
        long h = (Math.floorMod(dayTime, 24000L) / 1000L + 6) % 24;
        if (com.retrotech.config.OsConfig.CLOCK_24H.get()) return String.valueOf(h);
        return (h % 12 == 0 ? 12 : h % 12) + (h < 12 ? "AM" : "PM");
    }

    public static long day(long dayTime) {
        return dayTime / 24000L + 1;
    }

    /** 0 — ночь, 1 — день; плавно на рассвете и закате. */
    public static float daylight(long dayTime) {
        float t = Math.floorMod(dayTime, 24000L);
        if (t < 11500) return t < 500 ? 0.5F + t / 1000F : 1;
        if (t < 13500) return 1 - (t - 11500) / 2000F;
        if (t < 22500) return 0;
        return (t - 22500) / 2000F;
    }

    /** Сила «закатного» оттенка 0..1. */
    public static float dusk(long dayTime) {
        float t = Math.floorMod(dayTime, 24000L);
        float a = Math.max(0, 1 - Math.abs(t - 12300) / 1300F), b = Math.max(0, 1 - Math.abs((t < 12000 ? t + 24000 : t) - 23600) / 1300F);
        return Math.max(a, b);
    }

    private WeatherModel() {
        this(null, false, false);
    }
}
