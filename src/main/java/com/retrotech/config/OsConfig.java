package com.retrotech.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Клиентские настройки ParanoidOS (меняются в приложении «Настройки»). */
public final class OsConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue CRT;
    public static final ModConfigSpec.IntValue BRIGHTNESS;
    public static final ModConfigSpec.BooleanValue CAMERA;
    public static final ModConfigSpec.IntValue VOLUME;
    public static final ModConfigSpec.IntValue PLACES;
    public static final ModConfigSpec.BooleanValue CLICKS;
    public static final ModConfigSpec.BooleanValue CLOCK_24H;
    public static final ModConfigSpec.IntValue APPEARANCE;
    public static final ModConfigSpec.IntValue ACCENT;
    public static final ModConfigSpec.BooleanValue GLASS;
    public static final ModConfigSpec.IntValue GLASS_TINT;
    public static final ModConfigSpec.BooleanValue LOCK_ON_OPEN;
    public static final ModConfigSpec.IntValue LOCK_IDLE;
    public static final ModConfigSpec.ConfigValue<String> LOCK_PIN;
    public static final ModConfigSpec.BooleanValue LOCK_NOTES;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("lagoon_os");
        CRT = b.comment("Scanlines and the CRT power-on animation").define("crt", true);
        BRIGHTNESS = b.comment("Screen brightness, percent").defineInRange("brightness", 100, 40, 100);
        CAMERA = b.comment("Cinematic camera move towards the monitor").define("camera", true);
        VOLUME = b.comment("Music volume, percent").defineInRange("volume", 80, 0, 100);
        PLACES = b.comment("How loud the music of places is for me, percent (0 = off)").defineInRange("places", 100, 0, 100);
        CLICKS = b.comment("Soft click sounds in the OS").define("clicks", true);
        CLOCK_24H = b.comment("24-hour clock").define("clock24h", true);
        APPEARANCE = b.comment("Appearance: 0 light, 1 dark, 2 auto (dark at night in the world)").defineInRange("appearance", 0, 0, 2);
        ACCENT = b.comment("Accent colour: 0 blue, 1 purple, 2 pink, 3 red, 4 orange, 5 yellow, 6 green, 7 graphite").defineInRange("accent", 0, 0, 7);
        GLASS = b.comment("Liquid Glass: translucent widgets, dock, icons and sidebars").define("glass", false);
        GLASS_TINT = b.comment("Glass tint: 0 clear, 1 blue, 2 purple, 3 pink, 4 orange, 5 yellow, 6 green, 7 graphite").defineInRange("glassTint", 0, 0, 7);
        LOCK_ON_OPEN = b.comment("Show the lock screen when you sit down at the computer").define("lockOnOpen", true);
        LOCK_IDLE = b.comment("Lock after this many minutes without input (0 = never)").defineInRange("lockIdle", 0, 0, 60);
        LOCK_PIN = b.comment("Lock screen passcode (hashed), empty = none").define("lockPin", "");
        LOCK_NOTES = b.comment("Show notifications on the lock screen").define("lockNotes", true);
        b.pop();
        SPEC = b.build();
    }

    private OsConfig() {}

    private static final java.util.concurrent.ScheduledExecutorService SAVER =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "RetroTech-config");
                t.setDaemon(true);
                return t;
            });
    private static java.util.concurrent.ScheduledFuture<?> pending;
    /** Последние значения, которые поставил игрок: если чтение файла (слежка за конфигом) откатит их — вернём. */
    private static final java.util.Map<ModConfigSpec.ConfigValue<?>, Object> LAST = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile long guardUntil;

    private static java.util.List<ModConfigSpec.ConfigValue<?>> all() {
        return java.util.List.of(CRT, BRIGHTNESS, CAMERA, VOLUME, PLACES, CLICKS, CLOCK_24H, APPEARANCE, ACCENT, GLASS, GLASS_TINT, LOCK_ON_OPEN,
                LOCK_IDLE, LOCK_PIN, LOCK_NOTES);
    }

    /** Записать настройки на диск в фоне (через 0,3 с, несколько изменений подряд — одной записью): без подвисаний. */
    public static void saveSoon() {
        for (ModConfigSpec.ConfigValue<?> v : all()) LAST.put(v, v.get());
        guardUntil = System.currentTimeMillis() + 5000;
        schedule(300);
    }

    private static synchronized void schedule(long delayMs) {
        if (pending != null) pending.cancel(false);
        pending = SAVER.schedule(() -> {
            try {
                SPEC.save();
            } catch (Throwable ignored) {
                // не записалось — запишется при следующем изменении
            }
        }, delayMs, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    /**
     * NeoForge перечитывает файл конфига, как только он изменился. Если чтение попало на недописанный или старый файл,
     * значения откатывались к прежним или к умолчаниям: «ЭЛТ» и тема сами возвращались. Пока идёт запись (5 с после
     * последнего изменения), после перечитывания возвращаем то, что выбрал игрок.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onReload(net.neoforged.fml.event.config.ModConfigEvent.Reloading e) {
        if (e.getConfig().getSpec() != SPEC || System.currentTimeMillis() > guardUntil) return;
        boolean changed = false;
        for (java.util.Map.Entry<ModConfigSpec.ConfigValue<?>, Object> en : LAST.entrySet()) {
            try {
                ModConfigSpec.ConfigValue v = en.getKey();
                if (!java.util.Objects.equals(v.get(), en.getValue())) {
                    v.set(en.getValue());
                    changed = true;
                }
            } catch (Throwable ignored) {
                // значение не подошло — оставляем как прочитано
            }
        }
        if (changed) schedule(600);
    }
}
