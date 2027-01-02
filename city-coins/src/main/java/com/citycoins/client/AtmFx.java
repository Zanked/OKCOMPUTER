package com.citycoins.client;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/** Анимации у банкомата (только у своего игрока): карта въезжает в картридер и выезжает, купюра выезжает из щели. */
public final class AtmFx {
    public static final float CARD_IN = 0.45F, CARD_OUT = 0.4F, CASH_OUT = 0.3F, CASH_HOLD = 1.6F;
    static BlockPos pos;
    static ItemStack card = ItemStack.EMPTY;
    /** До трёх верхних купюр из выданной суммы, нижняя первой. */
    static List<ItemStack> bills = List.of();
    static long cardAt, ejectAt, cashAt;

    public static void cardIn(BlockPos p, ItemStack stack) {
        if (p.equals(pos) && !card.isEmpty() && ejectAt == 0) return;
        pos = p.immutable();
        card = stack.copyWithCount(1);
        cardAt = System.nanoTime();
        ejectAt = 0;
    }

    public static void eject() {
        if (!card.isEmpty() && ejectAt == 0) ejectAt = System.nanoTime();
    }

    public static void cash(BlockPos p, List<ItemStack> stacks) {
        pos = p.immutable();
        bills = List.copyOf(stacks);
        cashAt = System.nanoTime();
    }

    static float since(long at) {
        return (System.nanoTime() - at) / 1e9F;
    }

    /** Насколько карта выдвинута наружу: 1 — у щели снаружи, 0 — вставлена; -1 — карты нет. */
    static float cardOut() {
        if (card.isEmpty()) return -1;
        if (ejectAt != 0) {
            float s = since(ejectAt);
            if (s > CARD_OUT + 0.6F) { card = ItemStack.EMPTY; return -1; }
            float t = Math.min(1, s / CARD_OUT);
            return t * t * (3 - 2 * t);
        }
        float t = Math.min(1, since(cardAt) / CARD_IN);
        t = t * t * (3 - 2 * t);
        return 1 - t;
    }

    /** Насколько купюра высунулась из щели (0..1), -1 — нет. */
    static float cashOut() {
        if (bills.isEmpty()) return -1;
        float s = since(cashAt);
        if (s > CASH_OUT + CASH_HOLD + 0.25F) { bills = List.of(); return -1; }
        if (s < CASH_OUT) { float t = s / CASH_OUT; return t * t * (3 - 2 * t); }
        if (s < CASH_OUT + CASH_HOLD) return 1;
        float t = (s - CASH_OUT - CASH_HOLD) / 0.25F;
        return 1 - t * t;
    }

    static boolean at(BlockPos p) {
        return pos != null && pos.equals(p) && (!card.isEmpty() || !bills.isEmpty());
    }

    private AtmFx() {}
}
