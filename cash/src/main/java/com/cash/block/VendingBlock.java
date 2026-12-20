package com.cash.block;

import com.cash.bank.VendServer;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Торговый автомат в два блока высотой, во всю ширину. ПКМ открывает витрину; товары и цены настраивают админы. */
public class VendingBlock extends TallBlock implements net.minecraft.world.level.block.EntityBlock {
    public static final MapCodec<VendingBlock> CODEC = simpleCodec(VendingBlock::new);
    private static final VoxelShape LOWER_NORTH = Shapes.or(Block.box(1.0, 0, 3.0, 15.0, 0.8, 15.0), Block.box(0.5, 0.8, 2.2, 15.5, 16, 15.5));
    private static final VoxelShape UPPER_NORTH = Block.box(0.5, 0, 2.5, 15.5, 15.6, 15.5);

    public VendingBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape northShape(boolean lower) {
        return lower ? LOWER_NORTH : UPPER_NORTH;
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER ? new VendingBlockEntity(pos, state) : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            BlockPos lower = state.getValue(HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER ? pos.below() : pos;
            level.getBlockEntity(lower);                                          // у старых автоматов создаётся при первом использовании
            VendServer.open(sp, lower);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
