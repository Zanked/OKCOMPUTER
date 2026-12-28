package com.garderob.block;

import com.garderob.Garderob;
import com.garderob.client.ClientHooks;
import com.garderob.wear.Shops;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Прилавок: отмечает, что вокруг магазин, и помнит, куда смотрит продавщица. */
public final class CounterBlockEntity extends BlockEntity {
    // ---- только на клиенте
    public float yaw, yawO, pitch, pitchO, paper, paperO;
    /** Такты с начала приветствия и благодарности. */
    public int wave = 1000, thanks = 1000;
    public boolean guest;

    public CounterBlockEntity(BlockPos pos, BlockState s) { super(Garderob.COUNTER_BE.get(), pos, s); }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null) Shops.add(level, worldPosition);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null) Shops.remove(level, worldPosition);
    }

    void clientTick() { ClientHooks.counter(this); }

    @Override
    public boolean triggerEvent(int id, int arg) {
        if (id != 1) return false;
        thanks = 0;
        return true;
    }
}
