package com.retrotech.block;

import com.retrotech.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Хранит выбранные обои (их видят все игроки на мониторе в мире) и диск в дисководе. */
public class ComputerBlockEntity extends BlockEntity {
    public static final int WALLPAPERS = 12;
    private int wallpaper;
    private ItemStack disc = ItemStack.EMPTY;
    /** Клиент: когда в щели появился диск (System.nanoTime) — для анимации. */
    public long discAt;

    public ComputerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.COMPUTER.get(), pos, state);
    }

    public int wallpaper() {
        return wallpaper;
    }

    public void setWallpaper(int index) {
        int v = Math.floorMod(index, WALLPAPERS);
        if (v == wallpaper) return;
        wallpaper = v;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Клиентская копия меняется сразу, чтобы выбор обоев не ждал ответа сервера. */
    public void setWallpaperClient(int index) {
        wallpaper = Math.floorMod(index, WALLPAPERS);
    }

    /** Диск в дисководе (пустой стек — нет). Менять — только через {@link #setDisc}. */
    public ItemStack disc() {
        return disc;
    }

    public void setDisc(ItemStack stack) {
        disc = stack.isEmpty() ? ItemStack.EMPTY : stack;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Wallpaper", wallpaper);
        if (!disc.isEmpty()) tag.put("Disc", disc.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wallpaper = Math.floorMod(tag.getInt("Wallpaper"), WALLPAPERS);
        boolean had = !disc.isEmpty();
        disc = tag.contains("Disc") ? ItemStack.parseOptional(registries, tag.getCompound("Disc")) : ItemStack.EMPTY;
        if (!had && !disc.isEmpty()) discAt = System.nanoTime();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
