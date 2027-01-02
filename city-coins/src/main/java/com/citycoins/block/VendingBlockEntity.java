package com.citycoins.block;

import com.citycoins.CityCoins;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Витрина торгового автомата: до {@link #MAX} товаров (предмет с количеством за одну покупку и цена в центах).
 * Новый автомат пуст, пока админ не выставит товары. Запас бесконечный; выручка идёт на счёт
 * админа, который настраивал автомат последним.
 */
public class VendingBlockEntity extends BlockEntity {
    public static final int MAX = Shelf.SIZE;
    public static final long MAX_PRICE = 100_000_000L;                 // $1 000 000

    /** Товар: предмет с количеством за одну покупку, цена в центах и место на витрине (0..15). */
    public record Offer(ItemStack stack, long price, int slot) {}

    private final List<Offer> offers = new ArrayList<>();
    private boolean configured;
    private UUID owner;
    private volatile Shelf shelf = Shelf.NONE;
    /** Только на клиенте: админ настраивает пустой автомат, и нарисованные товары убраны с полок. */
    public volatile boolean bare;

    public VendingBlockEntity(BlockPos pos, BlockState state) {
        super(CityCoins.VENDING_BE.get(), pos, state);
    }

    public List<Offer> offers() {
        return offers;
    }

    public Shelf shelf() {
        return shelf;
    }

    public UUID owner() {
        return owner;
    }

    private void edited(UUID by) {
        configured = true;
        owner = by;
        shelf = new Shelf(offers);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Первое свободное место или -1. */
    public int free() {
        for (int i = 0; i < MAX; i++) if (shelf.at(i) == null) return i;
        return -1;
    }

    public boolean add(ItemStack stack, long price, UUID by) {
        return add(stack, price, by, free());
    }

    public boolean add(ItemStack stack, long price, UUID by, int slot) {
        if (slot < 0 || slot >= MAX || shelf.at(slot) != null || stack.isEmpty()) return false;
        offers.add(new Offer(stack.copy(), clampPrice(price), slot));
        edited(by);
        return true;
    }

    public boolean remove(int slot, UUID by) {
        if (!offers.removeIf(o -> o.slot() == slot)) return false;
        edited(by);
        return true;
    }

    public boolean setPrice(int slot, long price, UUID by) {
        for (int i = 0; i < offers.size(); i++) {
            if (offers.get(i).slot() != slot) continue;
            offers.set(i, new Offer(offers.get(i).stack(), clampPrice(price), slot));
            edited(by);
            return true;
        }
        return false;
    }

    public static long clampPrice(long p) {
        return Math.max(1, Math.min(MAX_PRICE, p));
    }

    private ListTag list(HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (Offer o : offers) {
            if (o.stack().isEmpty()) continue;
            CompoundTag t = new CompoundTag();
            t.put("item", o.stack().save(lookup));
            t.putLong("price", o.price());
            t.putInt("slot", o.slot());
            list.add(t);
        }
        return list;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        tag.putBoolean("configured", configured);
        if (owner != null) tag.put("owner", NbtUtils.createUUID(owner));
        tag.put("offers", list(lookup));
    }

    /** Клиенту уходят только товары и цены, без владельца. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag tag = new CompoundTag();
        tag.put("offers", list(lookup));
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider lookup) {
        super.onDataPacket(net, packet, lookup);
        redraw();
    }

    /** Клиент: пересобрать автомат в мире. */
    public void redraw() {
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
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
            // в старых мирах мест не было: товары стоят по порядку
            int slot = t.contains("slot") ? t.getInt("slot") : offers.size();
            if (slot < 0 || slot >= MAX || offers.stream().anyMatch(o -> o.slot() == slot)) continue;
            ItemStack.parse(lookup, t.getCompound("item")).ifPresent(s -> offers.add(new Offer(s, clampPrice(t.getLong("price")), slot)));
        }
        shelf = offers.isEmpty() ? Shelf.NONE : new Shelf(offers);
    }
}
