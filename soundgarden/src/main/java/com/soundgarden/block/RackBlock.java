package com.soundgarden.block;

import com.soundgarden.item.InstrumentItem;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Стойка: гитару ставят и снимают кликом. */
public class RackBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final MapCodec<RackBlock> CODEC = simpleCodec(RackBlock::new);
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 14, 13);

    public RackBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    @Override protected MapCodec<RackBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override protected boolean isPathfindable(BlockState s, PathComputationType t) { return false; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new RackBlockEntity(p, s); }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack s, BlockState st, Level l, BlockPos p, Player who, InteractionHand hand, BlockHitResult hit) {
        // на подставку ложатся гитары; микрофон и клавиши на ней не стоят
        if (InstrumentItem.kind(s) != com.soundgarden.music.Hit.GUITAR && InstrumentItem.kind(s) != com.soundgarden.music.Hit.BASS || !(l.getBlockEntity(p) instanceof RackBlockEntity r)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!l.isClientSide) {
            ItemStack old = r.get();
            r.set(s.copyWithCount(1));
            s.consume(1, who);
            if (!old.isEmpty() && !who.getInventory().add(old)) who.drop(old, false);
            l.playSound(null, p, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 0.9F);
        }
        return ItemInteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState st, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (!(l.getBlockEntity(p) instanceof RackBlockEntity r) || r.get().isEmpty()) return InteractionResult.PASS;
        if (!l.isClientSide) {
            ItemStack s = r.get();
            r.set(ItemStack.EMPTY);
            if (who.getMainHandItem().isEmpty()) who.setItemInHand(InteractionHand.MAIN_HAND, s);
            else if (!who.getInventory().add(s)) who.drop(s, false);
            l.playSound(null, p, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 1);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override
    protected void onRemove(BlockState s, Level l, BlockPos p, BlockState now, boolean moving) {
        if (!s.is(now.getBlock()) && l.getBlockEntity(p) instanceof RackBlockEntity r && !r.get().isEmpty()) {
            Containers.dropItemStack(l, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, r.get());
            r.set(ItemStack.EMPTY);
        }
        super.onRemove(s, l, p, now, moving);
    }
}
