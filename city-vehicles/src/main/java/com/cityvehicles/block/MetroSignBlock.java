package com.cityvehicles.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Знак станции метро: ставится у рельсов, цвет и номер у него общие со всей линией. */
public final class MetroSignBlock extends StopSignBlock {
    public static final MapCodec<MetroSignBlock> CODEC = simpleCodec(MetroSignBlock::new);

    public MetroSignBlock(Properties props) { super(props); }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override
    protected VoxelShape northShape(int level) {
        VoxelShape legs = Shapes.or(Block.box(5.1, 0, 7.4, 6.3, 16, 8.6), Block.box(9.7, 0, 7.4, 10.9, 16, 8.6));
        return switch (level) {
            case 0 -> Shapes.or(Block.box(4, 0, 6, 12, 0.8, 10), legs);
            case 1 -> Shapes.or(legs, Block.box(0, 10.5, 7.2, 16, 15.3, 8.8));
            default -> Block.box(2.8, 0.5, 7, 13.2, 11, 9);
        };
    }
}
