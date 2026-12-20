package com.cash.block;

import com.cash.Cash;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Витрина торгового автомата: до {@link #MAX} товаров (предмет с количеством за одну покупку и цена в центах).
 * Пока админ ничего не настроил, автомат продаёт четыре газировки по $1. Запас бесконечный; выручка идёт на счёт
 * админа, который настраивал автомат последним.
 */
public class VendingBlockEntity extends BlockEntity {
    public static final int MAX = 12;
    public static final long MAX_PRICE = 100_000_000L;                 // $1 000 000

    public record Offer(ItemStack stack, long price) {}

    private final List<Offer> offers = new ArrayList<>();
    private boolean configured;
    private UUID owner;

    public VendingBlockEntity(BlockPos pos, BlockState state) {
        super(Cash.VENDING_BE.get(), pos, state);
    }

    public static List<Offer> defaults() {
        List<Offer> out = new ArrayList<>();
        for (var h : Cash.SODAS) out.add(new Offer(new ItemStack(h.get()), 100));
        return out;
    }

    public List<Offer> offers() {
        return configured ? offers : defaults();
    }

    public UUID owner() {
        return owner;
    }

    private void edit(UUID by) {
        if (!configured) {
            offers.clear();
            offers.addAll(defaults());
            configured = true;
        }
        owner = by;
    }

    public boolean add(ItemStack stack, long price, UUID by) {
        edit(by);
        if (offers.size() >= MAX || stack.isEmpty()) return false;
        offers.add(new Offer(stack.copy(), clampPrice(price)));
        setChanged();
        return true;
    }

    public boolean remove(int i, UUID by) {
        edit(by);
        if (i < 0 || i >= offers.size()) return false;
        offers.remove(i);
        setChanged();
        return true;
    }

    public boolean setPrice(int i, long price, UUID by) {
        edit(by);
        if (i < 0 || i >= offers.size()) return false;
        offers.set(i, new Offer(offers.get(i).stack(), clampPrice(price)));
        setChanged();
        return true;
    }

    public static long clampPrice(long p) {
        return Math.max(1, Math.min(MAX_PRICE, p));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        tag.putBoolean("configured", configured);
        if (owner != null) tag.put("owner", NbtUtils.createUUID(owner));
        ListTag list = new ListTag();
        for (Offer o : offers) {
            if (o.stack().isEmpty()) continue;
            CompoundTag t = new CompoundTag();
            t.put("item", o.stack().save(lookup));
            t.putLong("price", o.price());
            list.add(t);
        }
        tag.put("offers", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        configured = tag.getBoolean("configured");
        owner = tag.contains("owner") ? NbtUtils.loadUUID(tag.get("owner")) : null;
        offers.clear();
        ListTag list = tag.getList("offers", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && offers.size() < MAX; i++) {
            CompoundTag t = list.getCompound(i);
            ItemStack.parse(lookup, t.getCompound("item")).ifPresent(s -> offers.add(new Offer(s, clampPrice(t.getLong("price")))));
        }
    }
}
