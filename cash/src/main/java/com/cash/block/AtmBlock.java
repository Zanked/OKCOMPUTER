package com.cash.block;

import com.cash.bank.AtmServer;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Банкомат: двойной по высоте блок. ПКМ открывает экран терминала; карта берётся из руки или инвентаря. */
public class AtmBlock extends TallBlock implements EntityBlock {
    public static final MapCodec<AtmBlock> CODEC = simpleCodec(AtmBlock::new);
    private static final VoxelShape LOWER_NORTH = Shapes.or(Block.box(0.6, 0, 4.1, 15.4, 11.6, 15.0), Block.box(0.8, 11.2, 0.7, 15.2, 12.6, 15.0),
            Block.box(0.8, 12.6, 3.6, 15.2, 14.2, 15.0), Block.box(0.8, 14.2, 6.2, 15.2, 16, 15.0));
    private static final VoxelShape UPPER_NORTH = Shapes.or(Block.box(1.0, 0, 6.2, 15.0, 10.4, 14.4), Block.box(0.6, 10.2, 6.2, 15.4, 15, 12.7));

    public AtmBlock(Properties props) {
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

    public static boolean isLowerAtm(BlockState s) {
        return s.getBlock() instanceof AtmBlock && s.getValue(HALF) == DoubleBlockHalf.LOWER;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new AtmBlockEntity(pos, state) : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
            level.getBlockEntity(lower);                                            // у старых банкоматов создаётся при первом использовании
            AtmServer.open(sp, lower);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
