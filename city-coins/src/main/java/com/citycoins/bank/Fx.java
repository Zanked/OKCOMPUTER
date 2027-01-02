package com.citycoins.bank;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Звуки автоматов и банкоматов в несколько шагов: монетка, щелчок кнопки, мотор, лоток. Отложенные дела идут по тикам сервера.
 * Купленный товар выкатывается, когда долетел до лотка; если мир закрывают раньше, {@link #finish} выкладывает его сразу — ничего не теряется.
 */
public final class Fx {
    private record Task(ServerLevel level, long at, Runnable run, boolean must) {}

    private static final List<Task> TASKS = new ArrayList<>();

    public static void tick(ServerTickEvent.Post e) {
        if (TASKS.isEmpty()) return;
        long now = e.getServer().getTickCount();
        for (int i = TASKS.size() - 1; i >= 0; i--) {
            Task t = TASKS.get(i);
            if (t.at() <= now) {
                TASKS.remove(i);
                try { t.run().run(); } catch (RuntimeException ignored) { }
            }
        }
    }

    /** Перед сохранением и закрытием мира: всё важное доводится до конца. */
    public static void finish() {
        List<Task> left = new ArrayList<>(TASKS);
        TASKS.clear();
        for (Task t : left) if (t.must()) t.run().run();
    }

    /** Отложить важное дело: оно случится, даже если мир закроют раньше срока. */
    public static void must(ServerLevel level, int ticks, Runnable r) {
        TASKS.add(new Task(level, level.getServer().getTickCount() + Math.max(1, ticks), r, true));
    }

    public static void clear() {
        TASKS.clear();
    }

    private static void later(ServerLevel level, int ticks, Runnable r) {
        TASKS.add(new Task(level, level.getServer().getTickCount() + Math.max(1, ticks), r, false));
    }

    private static void snd(ServerLevel level, BlockPos pos, SoundEvent ev, float vol, float pitch, int delay) {
        if (delay <= 0) level.playSound(null, pos, ev, SoundSource.BLOCKS, vol, pitch);
        else later(level, delay, () -> level.playSound(null, pos, ev, SoundSource.BLOCKS, vol, pitch));
    }

    /** Покупка в автомате: монета -> кнопка -> мотор -> товар падает -> откидывается лоток. */
    public static void vendBuy(ServerLevel level, BlockPos pos) {
        snd(level, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.45F, 1.9F, 0);
        snd(level, pos, SoundEvents.STONE_BUTTON_CLICK_ON, 0.5F, 1.5F, 3);
        snd(level, pos, SoundEvents.PISTON_EXTEND, 0.12F, 2.0F, 5);
        snd(level, pos, SoundEvents.DISPENSER_DISPENSE, 0.6F, 1.35F, 8);
        snd(level, pos, SoundEvents.CHAIN_FALL, 0.5F, 1.6F, 9);
        snd(level, pos, SoundEvents.IRON_TRAPDOOR_OPEN, 0.25F, 1.8F, 11);
        snd(level, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, 0.25F, 1.8F, 24);
    }

    /** Карта в картридере: щелчок и два писка. */
    public static void cardIn(ServerLevel level, BlockPos pos) {
        snd(level, pos, SoundEvents.COMPARATOR_CLICK, 0.6F, 0.9F, 0);
        snd(level, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.35F, 1.6F, 3);
        snd(level, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.35F, 1.9F, 6);
    }

    /** Банкомат считает купюры: шелест страниц. */
    public static void billsCount(ServerLevel level, BlockPos pos, int n) {
        for (int i = 0; i < n; i++) snd(level, pos, SoundEvents.BOOK_PAGE_TURN, 0.5F, 1.6F + (i % 3) * 0.1F, 2 + i * 2);
    }

    /** Отказ: два низких щелчка. */
    public static void deny(ServerLevel level, BlockPos pos) {
        snd(level, pos, SoundEvents.COMPARATOR_CLICK, 0.6F, 0.6F, 0);
        snd(level, pos, SoundEvents.COMPARATOR_CLICK, 0.6F, 0.6F, 4);
    }

    private Fx() {}
}
