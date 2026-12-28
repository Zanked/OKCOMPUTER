package com.garderob.block;

import com.garderob.Garderob;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Зеркало с лампочками: стоит у стены, в магазине рядом с тобой в нём ещё двое в других нарядах. */
public class MirrorBlock extends WideBlock implements EntityBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 3);
    public static final MapCodec<MirrorBlock> CODEC = simpleCodec(MirrorBlock::new);

    public MirrorBlock(Properties p) { super(p); }
    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override public IntegerProperty part() { return PART; }
    @Override public int parts() { return 4; }
    @Override protected VoxelShape southShape(int i) { return Block.box((i & 1) == 0 ? 0.3 : 0, 0, 0, (i & 1) == 0 ? 16 : 15.7, 16, 2.5); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return s.getValue(PART) == 0 ? new MirrorBlockEntity(pos, s) : null; }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        return level.isClientSide && type == Garderob.MIRROR_BE.get() ? (BlockEntityTicker<T>) (BlockEntityTicker<MirrorBlockEntity>) (l, p, st, be) -> be.clientTick() : null;
    }
}
