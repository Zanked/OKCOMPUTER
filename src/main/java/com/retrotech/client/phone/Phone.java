package com.retrotech.client.phone;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Состояние телефона в руке: подъём к лицу, раскрытие крышки (кривая из анимации модели: рывок с лёгким перелётом
 * и пружинкой), включение экрана; закрытие — в обратном порядке. Всё по часам, без тиков: плавно на любом FPS.
 */
public final class Phone {
    /** Ключи угла крышки (секунды, радианы): открытие и закрытие — как в Blender, только чуть быстрее. */
    private static final float[][] OPEN_KEYS = {{0, 0}, {0.12F, 0}, {0.5F, 2.67F}, {0.62F, PhoneMesh.OPEN}};
    private static final float[][] CLOSE_KEYS = {{0, PhoneMesh.OPEN}, {0.36F, 0}, {0.42F, 0.044F}, {0.48F, 0}};
    private static final float RAISE_S = 0.38F, LOWER_S = 0.32F, LOWER_DELAY = 0.3F;

    private static InteractionHand hand = InteractionHand.MAIN_HAND;
    private static long openAt, closeAt;
    private static boolean opened, closing, clacked;

    public static void open(InteractionHand h) {
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof PhoneScreen || mc.player == null) return;
        hand = h;
        long now = System.nanoTime();
        openAt = now;
        opened = true;
        closing = false;
        clacked = false;
        mc.setScreen(new PhoneScreen());
        PhonePrefs.get(key());
        PhonePrefs.touch(key());
        play(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.4F, 0.6F);
    }

    /** Начать закрытие (крышка, потом телефон опускается). Экран уйдёт сам, когда анимация кончится. */
    public static void close() {
        if (!opened || closing) return;
        closing = true;
        clacked = false;
        Tunes.putAway();
        closeAt = System.nanoTime();
    }

    /** Сбросить без анимации (экран закрыли чем-то другим). */
    static void reset() {
        Tunes.putAway();
        opened = closing = false;
    }

    /** Чьи это данные: «цвет@номер» (номер у каждого телефона свой, хранится в самом предмете). */
    public static String key() {
        var p = Minecraft.getInstance().player;
        if (p == null) return "sakura";
        ItemStack s = p.getItemInHand(hand);
        if (!(s.getItem() instanceof com.retrotech.item.PhoneItem ph)) return "sakura";
        Integer id = s.get(com.retrotech.registry.ModComponents.PHONE_ID.get());
        return id == null || id == 0 ? ph.color : ph.color + "@" + Integer.toUnsignedString(id, 36);
    }

    /** Смена мира: дописать файлы телефона в папку прежнего мира. */
    public static void flushForSwitch() {
        PhoneNotes.flush();
        PhonePrefs.flush();
    }

    public static void reloadForSwitch() {
        PhoneNotes.reload();
        PhonePrefs.reload();
        PhoneScreen.clearSystems();
    }

    /** Расцветка телефона в руке. */
    public static String color() {
        var p = Minecraft.getInstance().player;
        if (p == null) return "sakura";
        return p.getItemInHand(hand).getItem() instanceof com.retrotech.item.PhoneItem ph ? ph.color : "sakura";
    }

    public static InteractionHand hand() {
        return hand;
    }

    /** Телефон в руке игрока (нужной руки)? */
    public static boolean holding() {
        var p = Minecraft.getInstance().player;
        if (p == null) return false;
        ItemStack s = p.getItemInHand(hand);
        return s.getItem() instanceof com.retrotech.item.PhoneItem;
    }

    /** Телефон поднят/открыт или ещё доигрывает анимацию. */
    public static boolean active() {
        return opened;
    }

    public static boolean closing() {
        return closing;
    }

    /** Анимация закрытия доиграна — можно убирать экран. */
    public static boolean closed() {
        if (!closing) return false;
        boolean done = sinceClose() > LOWER_DELAY + LOWER_S;
        if (done) opened = closing = false;
        return done;
    }

    private static float sinceOpen() {
        return (System.nanoTime() - openAt) / 1e9F;
    }

    private static float sinceClose() {
        return (System.nanoTime() - closeAt) / 1e9F;
    }

    private static float raiseRaw() {
        if (!opened) return 0;
        if (closing) return 1 - Mth.clamp((sinceClose() - LOWER_DELAY) / LOWER_S, 0, 1);
        return Mth.clamp(sinceOpen() / RAISE_S, 0, 1);
    }

    /** 0 — телефон в руке, 1 — у лица (со сглаживанием). */
    public static float raise() {
        float t = raiseRaw();
        return closing ? t * t * (3 - 2 * t) : 1 - (1 - t) * (1 - t) * (1 - t);
    }

    /** Угол раскрытия крышки, рад. */
    public static float lid() {
        if (!opened) return 0;
        if (closing) {
            float a = curve(CLOSE_KEYS, sinceClose());
            if (!clacked && sinceClose() > 0.34F) {                       // щелчок, когда крышка легла
                clacked = true;
                play(SoundEvents.WOODEN_TRAPDOOR_CLOSE, 2.0F, 0.35F);
            }
            return a;
        }
        float t = sinceOpen();
        if (!clacked && t > 0.45F) {
            clacked = true;
            play(SoundEvents.WOODEN_TRAPDOOR_OPEN, 2.0F, 0.3F);
        }
        return curve(OPEN_KEYS, t);
    }

    /** Яркость экрана 0..1: загорается, когда крышка почти раскрыта; при закрытии гаснет сразу. */
    public static float glow() {
        if (!opened) return 0;
        if (closing) return Mth.clamp(1 - sinceClose() / 0.12F, 0, 1);
        return Mth.clamp((sinceOpen() - 0.3F) / 0.3F, 0, 1);
    }

    /** Между ключами — гладкий переход (как Безье с авто-ручками у Blender). */
    private static float curve(float[][] k, float t) {
        if (t <= k[0][0]) return k[0][1];
        for (int i = 1; i < k.length; i++) {
            if (t <= k[i][0]) {
                float u = (t - k[i - 1][0]) / (k[i][0] - k[i - 1][0]);
                u = u * u * (3 - 2 * u);
                return k[i - 1][1] + (k[i][1] - k[i - 1][1]) * u;
            }
        }
        return k[k.length - 1][1];
    }

    private static void play(net.minecraft.sounds.SoundEvent s, float pitch, float vol) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, vol));
    }

    private Phone() {}
}
