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

/** Прилавок с продавщицей. Она не моб, а часть прилавка: ни искусственного интеллекта, ни лишних пакетов. */
public class CounterBlock extends WideBlock implements EntityBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 1);
    public static final MapCodec<CounterBlock> CODEC = simpleCodec(CounterBlock::new);

    public CounterBlock(Properties p) { super(p); }
    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override public IntegerProperty part() { return PART; }
    @Override public int parts() { return 2; }
    @Override protected VoxelShape southShape(int i) { return Block.box(0, 0, 1.2, 16, 15.3, 14.8); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return s.getValue(PART) == 0 ? new CounterBlockEntity(pos, s) : null; }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        return level.isClientSide && type == Garderob.COUNTER_BE.get() ? (BlockEntityTicker<T>) (BlockEntityTicker<CounterBlockEntity>) (l, p, st, be) -> be.clientTick() : null;
    }

    @Override
    protected boolean triggerEvent(BlockState s, Level level, BlockPos pos, int id, int arg) {
        BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.triggerEvent(id, arg);
    }
}
