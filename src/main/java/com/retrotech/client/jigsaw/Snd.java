package com.retrotech.client.jigsaw;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Звуки «Пазлов» — обычные звуки игры; мелодия победы играется по нотам из {@link #tick()}. */
final class Snd {
    private static final java.util.ArrayDeque<long[]> LATER = new java.util.ArrayDeque<>();
    private static long joinedAt;
    private static int row;

    private static void play(SoundEvent e, float pitch, float vol) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, vol));
    }

    static void click() {
        play(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.2F);
    }

    static void tap() {
        play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.9F, 0.2F);
    }

    static void pick() {
        play(SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.5F, 0.3F);
    }

    static void back() {
        play(SoundEvents.ITEM_FRAME_ADD_ITEM, 1.1F, 0.25F);
    }

    /** Прищёлкнулось; 1 — в картинку: подряд — всё выше. */
    static void join(int home) {
        play(SoundEvents.WOODEN_BUTTON_CLICK_ON, home > 0 ? 1.5F : 1.2F, 0.45F);
        if (home == 0) return;
        long now = System.nanoTime();
        row = now - joinedAt < 8_000_000_000L ? Math.min(12, row + 1) : 0;
        joinedAt = now;
        later(40, 0.9F + row * 0.06F);
    }

    static void win() {
        float[] n = {1, 1.26F, 1.498F, 2, 1.498F, 2};
        for (int i = 0; i < n.length; i++) later(200 + i * 110L, n[i]);
        play(SoundEvents.CAT_PURREOW, 1.2F, 0.5F);
    }

    static void meow() {
        play(SoundEvents.CAT_AMBIENT, 1.4F, 0.4F);
    }

    private static void later(long ms, float pitch) {
        if (LATER.size() < 24) LATER.add(new long[] {System.nanoTime() + ms * 1_000_000L, (long) (pitch * 1000)});
    }

    static void tick() {
        if (LATER.isEmpty()) return;
        long now = System.nanoTime();
        for (var it = LATER.iterator(); it.hasNext(); ) {
            long[] n = it.next();
            if (n[0] > now) continue;
            it.remove();
            if (now - n[0] < 500_000_000L) play(SoundEvents.NOTE_BLOCK_CHIME.value(), n[1] / 1000F, 0.35F);
        }
    }

    private Snd() {}
}
