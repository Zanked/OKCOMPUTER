package com.zanked.dancearcade.block;

import net.minecraft.world.level.LevelReader;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.ItemInteractionResult;
import com.mojang.serialization.MapCodec;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.network.ArcadeMiniFocusPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public class FeedCapybaraBlock extends BaseEntityBlock {
    public static final MapCodec<FeedCapybaraBlock> CODEC = simpleCodec(FeedCapybaraBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE = Block.box(-1.0, 0.0, -1.0, 17.0, 32.0, 17.0);
    private static final VoxelShape COLLISION = Block.box(0.0, 0.0, 0.0, 16.0, 30.0, 16.0);

    public FeedCapybaraBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(ArcColor.COLOR, 0));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }
    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return COLLISION; }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) { return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite()); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, ArcColor.COLOR); }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new FeedCapybaraBlockEntity(pos, state); }
    @Nullable @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level lvl, BlockState st, BlockEntityType<T> type) {
        return createTickerHelper(type, DanceArcadeMod.FEED_CAPYBARA_BE.get(), FeedCapybaraBlockEntity::tick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FeedCapybaraBlockEntity be) {
            if (be.joinPlayer(player) && player instanceof ServerPlayer sp) {
                PacketDistributor.sendToPlayer(sp, new ArcadeMiniFocusPayload(pos, ArcadeMiniFocusPayload.KIND_FEED_CAPY, true));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Краситель перекрашивает автомат. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return ArcColor.dye(stack, state, level, pos, player);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return ArcColor.stack(this, state.getValue(ArcColor.COLOR));
    }
}
