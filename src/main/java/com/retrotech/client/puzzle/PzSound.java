package com.retrotech.client.puzzle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Звуки головоломок — обычные звуки игры, подобранные под темы. Мелодии играются по нотам из {@link #tick()}. */
final class PzSound {
    /** Ноты, которые ещё не прозвучали: {когда (нс), высота ×1000, какой звук}. */
    private static final java.util.ArrayDeque<long[]> LATER = new java.util.ArrayDeque<>();

    static boolean on() {
        return PuzzleStore.on("sound", true);
    }

    private static void play(SoundEvent e, float pitch, float vol) {
        if (on()) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, vol));
    }

    private static float wob(float a) {
        return 1 + ((System.nanoTime() >> 10 & 255) / 255F - 0.5F) * a;
    }

    static void dig(int theme) {
        play(switch (theme) {
            case 0 -> SoundEvents.GRASS_BREAK;
            case 1 -> SoundEvents.SAND_BREAK;
            case 2 -> SoundEvents.CHERRY_LEAVES_BREAK;
            case 3 -> SoundEvents.AMETHYST_BLOCK_STEP;
            default -> SoundEvents.STONE_BUTTON_CLICK_ON;
        }, 1.15F * wob(0.2F), 0.5F);
    }

    /** Открылся большой кусок поля: чем больше, тем длиннее перебор нот. */
    static void sweep(int cells) {
        int n = Math.min(7, cells / 8);
        for (int i = 0; i < n; i++) later(i * 45L, 1.0F + i * 0.12F, 0);
    }

    static void flag(boolean on) {
        play(on ? SoundEvents.WOOL_PLACE : SoundEvents.WOOL_BREAK, on ? 1.5F : 1.2F, 0.7F);
    }

    static void boom() {
        play(SoundEvents.GENERIC_EXPLODE.value(), 1.25F, 0.32F);
    }

    static void pop(int k) {
        play(SoundEvents.FIREWORK_ROCKET_BLAST, 0.9F + k % 5 * 0.09F, 0.25F);
    }

    static void win() {
        float[] n = {1.0F, 1.26F, 1.498F, 2.0F, 1.498F, 2.0F};
        for (int i = 0; i < n.length; i++) later(i * 110L, n[i], 1);
    }

    static void put() {
        play(SoundEvents.BOOK_PAGE_TURN, 1.7F * wob(0.15F), 0.35F);
        play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.7F, 0.25F);
    }

    static void note() {
        play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 2F, 0.2F);
    }

    static void line() {
        for (int i = 0; i < 3; i++) later(i * 70L, 1.2F + i * 0.2F, 1);
    }

    static void wrong() {
        play(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.6F);
    }

    static void hint() {
        play(SoundEvents.CAT_AMBIENT, 1.3F, 0.35F);
    }

    // ---- «2048», «Сладкий ряд», «Котынка»
    private static final float[] SCALE = {0.75F, 0.84F, 0.94F, 1.0F, 1.12F, 1.26F, 1.335F, 1.5F, 1.68F, 1.89F, 2.0F, 2.0F, 2.0F, 2.0F};

    static void slide() {
        play(SoundEvents.WOOL_STEP, 1.6F * wob(0.15F), 0.22F);
    }

    /** Коты слились: чем старше кот, тем выше нота; короли мурлычут. */
    static void merge(int v) {
        play(SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), SCALE[Math.min(v, SCALE.length) - 1], 0.35F);
        if (v >= 8) play(SoundEvents.CAT_PURREOW, 1.1F, 0.4F);
    }

    /** Сладости исчезли; combo — какой это каскад подряд. */
    static void eat(int combo) {
        play(SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), SCALE[Math.min(2 + combo, SCALE.length - 1)], 0.4F);
        play(SoundEvents.GENERIC_EAT, 1.5F * wob(0.1F), 0.18F);
    }

    static void fish() {
        play(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.7F, 0.16F);
        play(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.4F, 0.18F);
    }

    static void cake() {
        play(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.22F);
    }

    static void zap(int k) {
        later(k * 35L, 1.0F + k % 12 * 0.08F, 0);
    }

    static void special() {
        play(SoundEvents.NOTE_BLOCK_BELL.value(), 1.5F, 0.35F);
    }

    static void meow() {
        play(SoundEvents.CAT_AMBIENT, 1.6F * wob(0.2F), 0.45F);
    }

    static void crack() {
        play(SoundEvents.WOOD_BREAK, 1.4F * wob(0.15F), 0.35F);
    }

    static void swap(boolean ok) {
        play(ok ? SoundEvents.WOOL_PLACE : SoundEvents.NOTE_BLOCK_BASS.value(), ok ? 1.5F : 0.9F, ok ? 0.4F : 0.35F);
    }

    static void card() {
        play(SoundEvents.BOOK_PAGE_TURN, 1.5F * wob(0.2F), 0.5F);
    }

    static void home(int rank) {
        play(SoundEvents.BOOK_PAGE_TURN, 1.6F, 0.35F);
        play(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.9F + rank * 0.085F, 0.25F);
    }

    static void shuffle() {
        for (int i = 0; i < 6; i++) later(i * 55L, 1.4F + i * 0.06F, 2);
    }

    static void click() {
        play(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.2F);
    }

    private static void later(long ms, float pitch, int kind) {
        if (LATER.size() < 24) LATER.add(new long[] {System.nanoTime() + ms * 1_000_000L, (long) (pitch * 1000), kind});
    }

    /** Каждый кадр: сыграть ноты, до которых дошло время. */
    static void tick() {
        long now = System.nanoTime();
        for (var it = LATER.iterator(); it.hasNext(); ) {
            long[] n = it.next();
            if (n[0] > now) continue;
            it.remove();
            if (now - n[0] < 500_000_000L) play(n[2] == 2 ? SoundEvents.BOOK_PAGE_TURN : n[2] == 0 ? SoundEvents.NOTE_BLOCK_CHIME.value() : SoundEvents.NOTE_BLOCK_PLING.value(), n[1] / 1000F, n[2] == 0 ? 0.16F : 0.4F);
        }
    }

    private PzSound() {}
}
