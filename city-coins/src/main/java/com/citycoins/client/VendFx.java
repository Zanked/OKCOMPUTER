package com.citycoins.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/** Купленные товары, которые прямо сейчас падают за стеклом автоматов (видят все рядом). Обычно список пуст. */
public final class VendFx {
    /** Сколько секунд товар падает; потом он лежит в лотке. */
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

    private static final java.util.Set<com.citycoins.block.VendingBlockEntity> ASK = new java.util.LinkedHashSet<>();

    /** В автомате есть предмет со своим кодом рисования: снять его в готовые грани при ближайшем тике. */
    static void ask(com.citycoins.block.VendingBlockEntity be) {
        ASK.add(be);
    }

    /** По одному автомату за тик, чтобы не было рывка. */
    static void tick() {
        if (ASK.isEmpty()) return;
        var it = ASK.iterator();
        var be = it.next();
        it.remove();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || be.isRemoved() || be.getLevel() != mc.level) return;
        if (com.citycoins.client.mesh.Goods.capture(be.shelf(), VendingRenderer.sprite())) be.redraw();
    }

    private VendFx() {}
}
