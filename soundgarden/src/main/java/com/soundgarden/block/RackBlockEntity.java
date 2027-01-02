package com.soundgarden.block;

import com.soundgarden.Soundgarden;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Что стоит на стойке. */
public class RackBlockEntity extends BlockEntity {
    private ItemStack item = ItemStack.EMPTY;

    public RackBlockEntity(BlockPos p, BlockState s) { super(Soundgarden.RACK_BE.get(), p, s); }

    public ItemStack get() { return item; }

    public void set(ItemStack s) {
        item = s;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        if (!item.isEmpty()) t.put("item", item.save(r));
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        item = t.contains("item") ? ItemStack.parse(r, t.getCompound("item")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
