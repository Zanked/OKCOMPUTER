package com.soundgarden.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Ферма для сцены: ставится вдоль и поперёк, лучи прожекторов проходят насквозь. */
public class TrussBlock extends RotatedPillarBlock {
    private static final MapCodec<TrussBlock> CODEC = simpleCodec(TrussBlock::new);
    private static final VoxelShape X = box(0, 2, 2, 16, 14, 14), Y = box(2, 0, 2, 14, 16, 14), Z = box(2, 2, 0, 14, 14, 16);

    public TrussBlock(Properties p) { super(p); }

    @Override public MapCodec<TrussBlock> codec() { return CODEC; }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (s.getValue(AXIS)) {
            case X -> X;
            case Y -> Y;
            case Z -> Z;
        };
    }

    @Override protected VoxelShape getVisualShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }
    @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
}
