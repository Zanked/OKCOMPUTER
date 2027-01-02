package com.cityvehicles.block;

import com.cityvehicles.item.TicketItem;
import com.cityvehicles.world.Kiosks;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Билетный автомат: выбираешь остановку на экране, платишь — внизу вылезает билет, и автобус уже едет. */
public class KioskBlock extends TallBlock implements EntityBlock {
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 1);
    public static final MapCodec<KioskBlock> CODEC = simpleCodec(KioskBlock::new);

    public KioskBlock(Properties props) { super(props); }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override public IntegerProperty level() { return LEVEL; }
    @Override public int height() { return 2; }

    @Override
    protected VoxelShape northShape(int level) {
        return level == 0 ? Shapes.or(Block.box(0.7, 0, 1.5, 15.3, 0.7, 14), Block.box(2, 0.7, 3.2, 14, 16, 13)) : Shapes.or(Block.box(2, 0, 3.2, 14, 7, 8.6), Block.box(2.5, 0, 6, 13.5, 5, 13), Block.box(2, 7, 4.5, 14, 14.8, 8.6));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(LEVEL) == 0 ? new KioskBlockEntity(pos, state) : null;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof TicketItem) || !player.isSecondaryUseActive()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof ServerPlayer sp) Kiosks.refund(sp, base(state, pos), stack);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp) Kiosks.open(sp, base(state, pos));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int arg) {
        BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.triggerEvent(id, arg);
    }
}
