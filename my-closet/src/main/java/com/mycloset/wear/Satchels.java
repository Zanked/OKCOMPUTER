package com.mycloset.wear;

import com.mycloset.MyCloset;
import com.mycloset.net.Net;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.network.PacketDistributor;

/** Что лежит в рюкзаке. Вещи хранятся в самом предмете, перекладывает только сервер. */
public final class Satchels {
    public static final int SIZE = 18;

    /** Рюкзак в рюкзак и шалкер в рюкзак не кладём. */
    public static boolean fits(ItemStack s) { return !s.isEmpty() && s.canFitInsideContainerItems(); }

    static NonNullList<ItemStack> load(ItemStack bag) {
        NonNullList<ItemStack> l = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        bag.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(l);
        return l;
    }

    private static void save(ItemStack bag, NonNullList<ItemStack> l) {
        if (l.stream().allMatch(ItemStack::isEmpty)) bag.remove(DataComponents.CONTAINER);
        else bag.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(l));
    }

    private static ItemStack worn(ServerPlayer p) {
        Outfit o = Wardrobe.of(p);
        return o.trial[Cloth.BACK] == Outfit.NONE ? o.worn[Cloth.BACK] : ItemStack.EMPTY;
    }

    static void send(ServerPlayer p) {
        ItemStack bag = worn(p);
        if (!bag.isEmpty()) PacketDistributor.sendToPlayer(p, new Net.Bag(load(bag)));
    }

    /** @param slot 0..17 — из рюкзака, 18..53 — место в сумке игрока */
    static void move(ServerPlayer p, int slot, boolean one) {
        ItemStack bag = worn(p);
        if (bag.isEmpty() || slot < 0 || slot >= SIZE + 36) return;
        NonNullList<ItemStack> l = load(bag);
        Inventory inv = p.getInventory();
        ItemStack from = slot < SIZE ? l.get(slot) : inv.getItem(slot - SIZE);
        if (from.isEmpty() || slot >= SIZE && !fits(from)) return;
        ItemStack part = from.copyWithCount(one ? 1 : from.getCount());
        int had = part.getCount();
        for (int pass = 0; pass < 2 && !part.isEmpty(); pass++) for (int i = 0; i < (slot < SIZE ? 36 : SIZE) && !part.isEmpty(); i++) {
            int q = slot < SIZE ? (i + 9) % 36 : i;                          // сначала большая сумка, потом быстрые места
            ItemStack t = slot < SIZE ? inv.getItem(q) : l.get(q);
            if (pass == 0 ? !t.isEmpty() && ItemStack.isSameItemSameComponents(t, part) : t.isEmpty()) {
                int n = Math.min(part.getCount(), part.getMaxStackSize() - t.getCount());
                if (n <= 0) continue;
                ItemStack put = part.copyWithCount(t.getCount() + n);
                if (slot < SIZE) inv.setItem(q, put);
                else l.set(q, put);
                part.shrink(n);
            }
        }
        int moved = had - part.getCount();
        if (moved == 0) return;
        ItemStack left = from.copyWithCount(from.getCount() - moved);
        if (slot < SIZE) l.set(slot, left);
        else inv.setItem(slot - SIZE, left);
        save(bag, l);
        inv.setChanged();
        send(p);
    }

    private Satchels() {}
}
