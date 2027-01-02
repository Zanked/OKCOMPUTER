package com.citycoins.block;

import com.citycoins.bank.VendServer;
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
import net.minecraft.world.phys.shapes.VoxelShape;

/** Торговый автомат в два блока высотой, во всю ширину. ПКМ открывает витрину; товары и цены настраивают админы. */
public class VendingBlock extends TallBlock implements net.minecraft.world.level.block.EntityBlock {
    public static final MapCodec<VendingBlock> CODEC = simpleCodec(VendingBlock::new);
    private static final VoxelShape LOWER_NORTH = Block.box(-3.5, 0, 1.6, 19.5, 16, 15);
    private static final VoxelShape UPPER_NORTH = Block.box(-3.5, 0, 1.6, 19.5, 15, 15);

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

    /** Изредка в автомате щёлкает компрессор: слышно, только когда рядом. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (state.getValue(HALF) != net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) return;
        if (random.nextInt(40) != 0) return;
        level.playLocalSound(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, net.minecraft.sounds.SoundEvents.COMPARATOR_CLICK,
                net.minecraft.sounds.SoundSource.BLOCKS, 0.12F, 0.5F, false);
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER ? new VendingBlockEntity(pos, state) : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            BlockPos lower = state.getValue(HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER ? pos.below() : pos;
            if (!AtmBlock.inFront(player, lower, state.getValue(FACING))) {
                sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("chat.city_coins.vend_front"), true);
                return InteractionResult.CONSUME;
            }
            level.getBlockEntity(lower);                                          // у старых автоматов создаётся при первом использовании
            VendServer.open(sp, lower);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
