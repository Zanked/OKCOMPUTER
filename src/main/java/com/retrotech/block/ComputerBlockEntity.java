package com.retrotech.block;

import com.retrotech.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Хранит выбранные обои: их видят все игроки на мониторе в мире. */
public class ComputerBlockEntity extends BlockEntity {
    public static final int WALLPAPERS = 12;
    private int wallpaper;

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

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Wallpaper", wallpaper);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wallpaper = Math.floorMod(tag.getInt("Wallpaper"), WALLPAPERS);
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
