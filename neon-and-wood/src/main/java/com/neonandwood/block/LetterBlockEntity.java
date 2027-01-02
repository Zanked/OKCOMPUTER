package com.neonandwood.block;

import com.neonandwood.NeonAndWood;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Цвет буквы и режим света — в маленьком блок-энтити, а не в состояниях блока: иначе 16 цветов × режимы
 * давали десятки тысяч состояний и десятки мегабайт памяти. Не тикает.
 */
public class LetterBlockEntity extends BlockEntity {
    private int color;
    private boolean manual;

    public LetterBlockEntity(BlockPos pos, BlockState state) {
        super(NeonAndWood.LETTER_BE.get(), pos, state);
        color = state.getBlock() instanceof LetterBlock lb ? lb.defColor : 0;
    }

    public int color() {
        return color;
    }

    /** Свет включён вручную (авто не трогает). */
    public boolean manual() {
        return manual;
    }

    public void setColor(int c) {
        c = Math.max(0, Math.min(15, c));
        if (c == color) return;
        color = c;
        changed();
    }

    public void setManual(boolean m) {
        if (m == manual) return;
        manual = m;
        setChanged();
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putByte("color", (byte) color);
        if (manual) tag.putBoolean("manual", true);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int old = color;
        if (tag.contains("color")) color = Math.max(0, Math.min(15, tag.getByte("color")));
        manual = tag.getBoolean("manual");
        if (level != null && level.isClientSide && old != color)                    // перерисовать с новым цветом
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putByte("color", (byte) color);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
