package com.cityvehicles.block;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.item.RouteSheetItem;
import com.cityvehicles.item.TicketItem;
import com.cityvehicles.net.Net;
import com.cityvehicles.ride.Rides;
import com.cityvehicles.world.Network;
import com.cityvehicles.world.Recorder;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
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

/** Знак остановки: столбик с названием. Маршрутным листом по нему записывают путь, билетом вызывают автобус. */
public class StopSignBlock extends TallBlock implements EntityBlock {
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 2);
    public static final MapCodec<StopSignBlock> CODEC = simpleCodec(StopSignBlock::new);

    public StopSignBlock(Properties props) { super(props); }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override public IntegerProperty level() { return LEVEL; }
    @Override public int height() { return 3; }

    @Override
    protected VoxelShape northShape(int level) {
        return switch (level) {
            case 0 -> Shapes.or(Block.box(5, 0, 5, 11, 1.2, 11), Block.box(7.2, 1.2, 7.2, 8.8, 16, 8.8));
            case 1 -> Shapes.or(Block.box(7.2, 0, 7.2, 8.8, 16, 8.8), Block.box(0, 10.5, 7.2, 16, 15.3, 8.8));
            default -> Shapes.or(Block.box(7.2, 0, 7.2, 8.8, 11, 8.8), Block.box(3, 0.5, 7, 13, 10.5, 9));
        };
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(LEVEL) == 0 ? new StopSignBlockEntity(pos, state) : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof StopSignBlockEntity be) {
            Network.get(sl.getServer()).adopt(sl, be);
            if (placer instanceof ServerPlayer sp) Net.openStop(sp, be);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        boolean sheet = stack.getItem() instanceof RouteSheetItem, ticket = stack.getItem() instanceof TicketItem;
        if (!sheet && !ticket) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof ServerPlayer sp && sp.serverLevel().getBlockEntity(base(state, pos)) instanceof StopSignBlockEntity be) {
            Network.get(sp.server).adopt(sp.serverLevel(), be);
            if (sheet && this instanceof MetroSignBlock) sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.city_vehicles.rail.sheet"), true);
            else if (sheet) Recorder.click(sp, be);
            else Rides.callByTicket(sp, stack, be);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && sp.serverLevel().getBlockEntity(base(state, pos)) instanceof StopSignBlockEntity be) {
            Network.get(sp.server).adopt(sp.serverLevel(), be);
            Net.openStop(sp, be);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this) && state.getValue(LEVEL) == 0 && level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof StopSignBlockEntity be)
            Network.get(sl.getServer()).removeStop(sl, be.stopId(), pos);
        super.onRemove(state, level, pos, now, moved);
    }

    /** Цвет щита: берётся у нижнего этажа. */
    public static int tint(BlockState state, net.minecraft.world.level.BlockAndTintGetter level, BlockPos pos) {
        return level != null && pos != null && level.getBlockEntity(pos.below(state.getValue(LEVEL))) instanceof StopSignBlockEntity be ? CityVehicles.color(be.color()) : CityVehicles.COLORS[0];
    }
}
