package com.retrotech.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Клиентские настройки ParanoidOS (меняются в приложении «Настройки»). */
public final class OsConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue CRT;
    public static final ModConfigSpec.IntValue BRIGHTNESS;
    public static final ModConfigSpec.BooleanValue CAMERA;
    public static final ModConfigSpec.IntValue VOLUME;
    public static final ModConfigSpec.BooleanValue CLICKS;
    public static final ModConfigSpec.BooleanValue CLOCK_24H;
    public static final ModConfigSpec.IntValue APPEARANCE;
    public static final ModConfigSpec.IntValue ACCENT;
    public static final ModConfigSpec.BooleanValue GLASS;
    public static final ModConfigSpec.IntValue GLASS_TINT;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("lagoon_os");
        CRT = b.comment("Scanlines and the CRT power-on animation").define("crt", true);
        BRIGHTNESS = b.comment("Screen brightness, percent").defineInRange("brightness", 100, 40, 100);
        CAMERA = b.comment("Cinematic camera move towards the monitor").define("camera", true);
        VOLUME = b.comment("Music volume, percent").defineInRange("volume", 80, 0, 100);
        CLICKS = b.comment("Soft click sounds in the OS").define("clicks", true);
        CLOCK_24H = b.comment("24-hour clock").define("clock24h", true);
        APPEARANCE = b.comment("Appearance: 0 light, 1 dark, 2 auto (dark at night in the world)").defineInRange("appearance", 0, 0, 2);
        ACCENT = b.comment("Accent colour: 0 blue, 1 purple, 2 pink, 3 red, 4 orange, 5 yellow, 6 green, 7 graphite").defineInRange("accent", 0, 0, 7);
        GLASS = b.comment("Liquid Glass: translucent widgets, dock, icons and sidebars").define("glass", false);
        GLASS_TINT = b.comment("Glass tint: 0 clear, 1 blue, 2 purple, 3 pink, 4 orange, 5 yellow, 6 green, 7 graphite").defineInRange("glassTint", 0, 0, 7);
        b.pop();
        SPEC = b.build();
    }

    private OsConfig() {}
}
