package com.cityvehicles.block;

import com.cityvehicles.CityVehicles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Название и цвет остановки на знаке; настоящая запись — в {@link com.cityvehicles.world.Network}. */
public final class StopSignBlockEntity extends BlockEntity {
    private int stopId, color;
    private String name = "";
    /** Когда приедет автобус (время мира) и какой маршрут; 0 — никто не едет. Не сохраняется. */
    private long eta;
    private int etaNumber;

    public StopSignBlockEntity(BlockPos pos, BlockState state) { super(CityVehicles.STOP_BE.get(), pos, state); }

    public int stopId() { return stopId; }
    public int color() { return color; }
    public String name() { return name; }
    public long eta() { return eta; }
    public int etaNumber() { return etaNumber; }

    public void set(int id, String name, int color) {
        if (id == stopId && color == this.color && name.equals(this.name)) return;
        this.stopId = id;
        this.name = name;
        this.color = color;
        setChanged();
        sync();
    }

    public void setEta(long time, int number) {
        if (eta == time && etaNumber == number) return;
        eta = time;
        etaNumber = number;
        sync();
    }

    private void sync() {
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putInt("stop", stopId);
        t.putString("name", name);
        t.putInt("color", color);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        int before = color;
        stopId = t.getInt("stop");
        name = t.getString("name");
        color = t.getInt("color");
        eta = t.getLong("eta");
        etaNumber = t.getInt("eta_n");
        if (level != null && level.isClientSide && before != color)          // щит на втором и третьем этаже может лежать в другом участке мира
            for (int i = 0; i < 3; i++) level.sendBlockUpdated(worldPosition.above(i), level.getBlockState(worldPosition.above(i)), level.getBlockState(worldPosition.above(i)), 8);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = saveWithoutMetadata(r);
        t.putLong("eta", eta);
        t.putInt("eta_n", etaNumber);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider r) {
        loadAdditional(pkt.getTag(), r);
    }
}
