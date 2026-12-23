package com.cash.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/** Купленные товары, которые прямо сейчас падают за стеклом автоматов (видят все рядом). Обычно список пуст. */
public final class VendFx {
    /** Сколько секунд товар падает; столько же сервер ждёт, прежде чем выкатить его из лотка. */
    public static final float FALL = 0.45F, GAP = 0.09F;

    record Fall(BlockPos pos, ItemStack stack, int index, int count, long at) {}

    private static final List<Fall> LIST = new ArrayList<>();

    public static void drop(BlockPos pos, ItemStack stack, int index, int count) {
        clean();
        if (LIST.size() < 32 && !stack.isEmpty()) LIST.add(new Fall(pos.immutable(), stack.copyWithCount(1), index, Math.max(1, Math.min(4, count)), System.nanoTime()));
    }

    private static void clean() {
        LIST.removeIf(f -> since(f) > FALL + GAP * 4);
    }

    static float since(Fall f) {
        return (System.nanoTime() - f.at()) / 1e9F;
    }

    static boolean any(BlockPos pos) {
        if (LIST.isEmpty()) return false;
        for (Fall f : LIST) if (f.pos().equals(pos)) return true;
        return false;
    }

    static List<Fall> all() {
        clean();
        return LIST;
    }

    private VendFx() {}
}
