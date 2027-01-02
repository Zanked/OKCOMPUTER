package com.cityvehicles.block;

import com.cityvehicles.CityVehicles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Название и значок на табличке; само место записано в {@link com.cityvehicles.world.TaxiData}. */
public final class PlaceSignBlockEntity extends BlockEntity {
    private String name = "";
    private int icon;

    public PlaceSignBlockEntity(BlockPos pos, BlockState state) { super(CityVehicles.PLACE_BE.get(), pos, state); }

    public String name() { return name; }
    public int icon() { return icon; }

    public void set(String name, int icon) {
        if (name.equals(this.name) && icon == this.icon) return;
        this.name = name;
        this.icon = icon;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putString("name", name);
        t.putInt("icon", icon);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        name = t.getString("name");
        icon = t.getInt("icon");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
