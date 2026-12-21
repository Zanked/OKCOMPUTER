package com.retrotech.block;

import com.mojang.serialization.MapCodec;
import com.retrotech.registry.ModBlockEntities;
import com.retrotech.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Посылка от курьера. Ставится куда угодно; ПКМ (только получатель) — коробка подпрыгивает, створки раскрываются,
 * вылетает конфетти, товары по одному выпрыгивают к игроку, пустая коробка складывается и исчезает.
 * Пока коробка закрыта, это обычная статичная модель; анимацию рисует {@code ParcelRenderer} только во время открытия.
 */
public class ParcelBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<ParcelBlock> CODEC = simpleCodec(ParcelBlock::new);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 9, 13);

    public ParcelBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    /** Чья это коробка (магазин из {@link com.retrotech.delivery.Order}). */
    public int shop() {
        return this == ModBlocks.PARCEL_TOOLS.get() ? com.retrotech.delivery.Order.TOOLS
                : this == ModBlocks.PARCEL_GAMES.get() ? com.retrotech.delivery.Order.GAMES : com.retrotech.delivery.Order.FOOD;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (state.getValue(OPEN) || !(level.getBlockEntity(pos) instanceof ParcelBlockEntity box)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (box.owner() != null && !box.owner().equals(player.getUUID()) && !player.getAbilities().instabuild) {
            if (player instanceof ServerPlayer sp) sp.displayClientMessage(Component.translatable("msg.retrotech.parcel.notyou", box.ownerName()), true);
            return InteractionResult.CONSUME;
        }
        box.open(state);
        return InteractionResult.CONSUME;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ParcelBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!state.getValue(OPEN) || type != ModBlockEntities.PARCEL.get()) return null;   // закрытые коробки не тикают
        return (BlockEntityTicker<T>) (BlockEntityTicker<ParcelBlockEntity>) (l, p, s, be) -> be.tick(l, p, s);
    }
}
