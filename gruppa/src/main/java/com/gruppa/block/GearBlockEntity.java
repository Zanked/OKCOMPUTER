package com.gruppa.block;

import com.gruppa.Gruppa;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Цвет прожектора; всё остальное у сценической техники — дело клиента. */
public class GearBlockEntity extends BlockEntity {
    /** Цвет луча: 0 — сам под песню, дальше краски мода. */
    public static final String[] COLORS = {"auto", "white", "cherry", "honey", "mint", "sky", "sakura", "plum"};
    /** Ставит клиентская часть. */
    public static Consumer<GearBlockEntity> CLIENT_TICK = e -> {};
    private int color;
    /** Память клиента об этом приборе: куда повёрнут, чем занят. */
    public Object show;

    public GearBlockEntity(BlockPos p, BlockState s) { super(Gruppa.GEAR_BE.get(), p, s); }

    public int color() { return color; }
    public int kind() { return getBlockState().getBlock() instanceof GearBlock g ? g.kind : -1; }
    public Component describe() { return Component.translatable("gear.gruppa.color", Component.translatable("color.gruppa." + COLORS[color])); }

    void turn(int dir) {
        color = Math.floorMod(color + dir, COLORS.length);
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putByte("color", (byte) color);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        color = Math.floorMod(t.getByte("color"), COLORS.length);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
