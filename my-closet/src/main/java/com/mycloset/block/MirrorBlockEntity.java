package com.mycloset.block;

import com.mycloset.MyCloset;
import com.mycloset.client.ClientHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Хранить нечего: только то, насколько зеркало проснулось. */
public final class MirrorBlockEntity extends BlockEntity {
    /** 0 — спит, 1 — все лампочки горят и видно отражение. */
    public float wake, wakeO;

    public MirrorBlockEntity(BlockPos pos, BlockState s) { super(MyCloset.MIRROR_BE.get(), pos, s); }

    void clientTick() { ClientHooks.mirror(this); }
}
