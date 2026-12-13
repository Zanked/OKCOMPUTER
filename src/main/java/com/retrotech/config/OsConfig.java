package com.retrotech.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Клиентские настройки Lagoon OS (меняются в приложении «Настройки»). */
public final class OsConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue CRT;
    public static final ModConfigSpec.IntValue BRIGHTNESS;
    public static final ModConfigSpec.BooleanValue CAMERA;
    public static final ModConfigSpec.IntValue VOLUME;
    public static final ModConfigSpec.BooleanValue CLICKS;
    public static final ModConfigSpec.BooleanValue CLOCK_24H;
    public static final ModConfigSpec.BooleanValue BUBBLES;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("lagoon_os");
        CRT = b.comment("Scanlines and the CRT power-on animation").define("crt", true);
        BRIGHTNESS = b.comment("Screen brightness, percent").defineInRange("brightness", 100, 40, 100);
        CAMERA = b.comment("Cinematic camera move towards the monitor").define("camera", true);
        VOLUME = b.comment("Music volume, percent").defineInRange("volume", 80, 0, 100);
        CLICKS = b.comment("Soft click sounds in the OS").define("clicks", true);
        CLOCK_24H = b.comment("24-hour clock").define("clock24h", true);
        BUBBLES = b.comment("Floating bubbles on the wallpaper").define("bubbles", true);
        b.pop();
        SPEC = b.build();
    }

    private OsConfig() {}
}
