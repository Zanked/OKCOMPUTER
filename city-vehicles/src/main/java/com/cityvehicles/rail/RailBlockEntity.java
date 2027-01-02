package com.cityvehicles.rail;

import com.cityvehicles.CityVehicles;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Какие куски пути рисует эта клетка. Не тикает и отдельно не рисуется: рельсы запекаются в мир, как обычные блоки. */
public final class RailBlockEntity extends BlockEntity {
    private volatile List<RailPiece> pieces = List.of();

    public RailBlockEntity(BlockPos pos, BlockState state) { super(CityVehicles.RAIL_BE.get(), pos, state); }

    public List<RailPiece> pieces() { return pieces; }

    void set(List<RailPiece> p) {
        pieces = List.copyOf(p);
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        ListTag l = new ListTag();
        for (RailPiece p : pieces) l.add(p.save());
        t.put("rails", l);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        List<RailPiece> o = new ArrayList<>();
        ListTag l = t.getList("rails", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size() && i < 32; i++) {
            RailPiece p = RailPiece.load(l.getCompound(i));
            if (p != null) o.add(p);
        }
        pieces = List.copyOf(o);
        if (level != null && level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider r) { loadAdditional(pkt.getTag(), r); }
}
