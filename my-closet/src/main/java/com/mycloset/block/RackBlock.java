package com.mycloset.block;

import com.mycloset.MyCloset;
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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Вешалка: шесть вещей на плечиках и три шапки на полочке. */
public class RackBlock extends WideBlock implements EntityBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 3);
    public static final MapCodec<RackBlock> CODEC = simpleCodec(RackBlock::new);

    public RackBlock(Properties p) { super(p); }
    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override public IntegerProperty part() { return PART; }
    @Override public int parts() { return 4; }

    @Override
    protected VoxelShape southShape(int i) {
        double a = (i & 1) == 0 ? 0.6 : 0, b = (i & 1) == 0 ? 16 : 15.4;
        return (i & 2) == 0 ? Shapes.or(Block.box(a, 0, 1.4, b, 4, 14.6), Block.box(a, 4, 3, b, 16, 13)) : Block.box(a, 0, 3, b, 15, 13);
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return s.getValue(PART) == 0 ? new RackBlockEntity(pos, s) : null; }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        return level.isClientSide && type == MyCloset.RACK_BE.get() ? (BlockEntityTicker<T>) (BlockEntityTicker<RackBlockEntity>) (l, p, st, be) -> be.clientTick() : null;
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!s.is(next.getBlock()) && level.getBlockEntity(pos) instanceof RackBlockEntity r) r.drop();
        super.onRemove(s, level, pos, next, moved);
    }
}
