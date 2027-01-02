package com.citycoins.block;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Неизменяемый снимок витрины: 4 полки по 4 места, счёт слева направо и сверху вниз. По нему автомат рисуется и покупается. */
public final class Shelf {
    public static final int COLS = 4, ROWS = 4, SIZE = COLS * ROWS;
    /** Настоящих товаров нет: в автомате видны нарисованные. */
    public static final Shelf NONE = new Shelf(List.of());

    private final VendingBlockEntity.Offer[] at = new VendingBlockEntity.Offer[SIZE];
    private final int count;
    /** Готовые грани для рисования; заполняет и читает только клиент. */
    public volatile Object pieces, lower, upper;

    public Shelf(List<VendingBlockEntity.Offer> offers) {
        int n = 0;
        for (VendingBlockEntity.Offer o : offers) {
            if (o.slot() < 0 || o.slot() >= SIZE || at[o.slot()] != null) continue;
            at[o.slot()] = o;
            n++;
        }
        count = n;
    }

    @Nullable
    public VendingBlockEntity.Offer at(int slot) {
        return slot < 0 || slot >= SIZE ? null : at[slot];
    }

    public ItemStack stack(int slot) {
        VendingBlockEntity.Offer o = at(slot);
        return o == null ? ItemStack.EMPTY : o.stack();
    }

    public boolean isEmpty() {
        return count == 0;
    }
}
