package com.cityvehicles.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Терминал метро: свой автомат с большим экраном, продаёт билеты только на поезд. */
public final class MetroKioskBlock extends KioskBlock {
    public static final MapCodec<MetroKioskBlock> CODEC = simpleCodec(MetroKioskBlock::new);

    public MetroKioskBlock(Properties props) { super(props); }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override
    protected VoxelShape northShape(int level) {
        return level == 0 ? Shapes.or(Block.box(0.5, 0, 3, 15.5, 0.7, 12.5), Block.box(1.5, 0.7, 5.5, 14.5, 16, 10.5)) : Block.box(1.5, 0, 5.5, 14.5, 14.5, 10.5);
    }
}
