package com.citycoins.block;

import com.citycoins.bank.AtmServer;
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
    private static final VoxelShape LOWER_NORTH = Shapes.or(Block.box(0.5, 0, 2.7, 15.5, 0.9, 14.5), Block.box(1, 0.9, 3.5, 15, 16, 14), Block.box(0.5, 14.2, 0.2, 15.5, 15.2, 3.5));
    private static final VoxelShape UPPER_NORTH = Shapes.or(Block.box(1, 0, 3.8, 15, 4.8, 14), Block.box(1, 4.8, 5.4, 15, 9.8, 14), Block.box(1, 9.8, 6.9, 15, 15.3, 14));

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

    /** Игрок стоит перед экраном, а не сбоку и не за банкоматом. */
    static boolean inFront(Player p, BlockPos pos, net.minecraft.core.Direction f) {
        double dx = p.getX() - pos.getX() - 0.5, dz = p.getZ() - pos.getZ() - 0.5;
        double ahead = dx * f.getStepX() + dz * f.getStepZ(), side = Math.abs(dx * f.getStepZ()) + Math.abs(dz * f.getStepX());
        return ahead > 0.4 && side < ahead * 2.5;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new AtmBlockEntity(pos, state) : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
            if (!inFront(player, lower, state.getValue(FACING))) {                  // сзади и сбоку экрана не видно
                sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("chat.city_coins.atm_front"), true);
                return InteractionResult.CONSUME;
            }
            level.getBlockEntity(lower);                                            // у старых банкоматов создаётся при первом использовании
            AtmServer.open(sp, lower);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
