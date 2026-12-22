package com.retrotech.client.english;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Звуки «Котоглиша» — обычные звуки игры; мелодии играются по нотам из {@link #tick()}. */
final class Snd {
    private static final java.util.ArrayDeque<long[]> LATER = new java.util.ArrayDeque<>();

    private static void play(SoundEvent e, float pitch, float vol) {
        if (Progress.on("sound")) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, vol));
    }

    static void click() {
        play(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.2F);
    }

    static void tap() {
        play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.9F, 0.2F);
    }

    static void right(int combo) {
        float k = 1 + Math.min(8, combo - 1) * 0.05F;
        later(0, k);
        later(90, k * 1.335F);
    }

    static void wrong() {
        play(SoundEvents.NOTE_BLOCK_BASS.value(), 0.75F, 0.5F);
    }

    static void note(int n) {
        later(0, 0.9F + n * 0.13F);
    }

    static void win() {
        float[] n = {1, 1.26F, 1.498F, 2, 1.498F, 2};
        for (int i = 0; i < n.length; i++) later(200 + i * 110L, n[i]);
        play(SoundEvents.CAT_PURREOW, 1.2F, 0.5F);
    }

    static void lose() {
        play(SoundEvents.CAT_AMBIENT, 0.8F, 0.4F);
    }

    static void meow() {
        play(SoundEvents.CAT_AMBIENT, 1.4F, 0.4F);
    }

    private static void later(long ms, float pitch) {
        if (LATER.size() < 24) LATER.add(new long[] {System.nanoTime() + ms * 1_000_000L, (long) (pitch * 1000)});
    }

    static void tick() {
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
