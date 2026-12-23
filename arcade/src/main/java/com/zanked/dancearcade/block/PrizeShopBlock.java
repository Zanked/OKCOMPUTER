package com.zanked.dancearcade.block;

import com.mojang.serialization.MapCodec;
import com.zanked.dancearcade.DanceArcadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** Лавка призов шириной в два блока. Главная половина — левая для покупателя: в ней модель и сущность блока. */
public class PrizeShopBlock extends BaseEntityBlock {
    public enum Part implements StringRepresentable {
        LEFT, RIGHT;
        @Override public String getSerializedName() { return this == LEFT ? "left" : "right"; }
    }

    public static final MapCodec<PrizeShopBlock> CODEC = simpleCodec(PrizeShopBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 32, 16), COLLISION = Block.box(0, 0, 0, 16, 30, 16);

    /** Открывает витрину; ставит клиент, сервер об экранах не знает. */
    public static Consumer<BlockPos> open = p -> {};

    public PrizeShopBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(PART, Part.LEFT).setValue(ArcColor.COLOR, 0));
    }

    /** Где вторая половина этой лавки. */
    private static Direction toOther(BlockState s) {
        Direction right = s.getValue(FACING).getCounterClockWise();
        return s.getValue(PART) == Part.LEFT ? right : right.getOpposite();
    }

    private static BlockPos main(BlockState s, BlockPos pos) { return s.getValue(PART) == Part.LEFT ? pos : pos.relative(toOther(s)); }

    private boolean pair(BlockState a, BlockState b) {
        return b.is(this) && b.getValue(PART) != a.getValue(PART) && b.getValue(FACING) == a.getValue(FACING);
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }
    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return COLLISION; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, PART, ArcColor.COLOR); }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return state.getValue(PART) == Part.LEFT ? new PrizeShopBlockEntity(pos, state) : null; }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? createTickerHelper(type, DanceArcadeMod.PRIZE_SHOP_BE.get(), PrizeShopBlockEntity::clientTick) : null;
    }

    /** Половина под курсором — левая; если справа занято, пробуем поставить её правой. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState s = defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
        for (Part p : Part.values()) {
            BlockState t = s.setValue(PART, p);
            BlockPos other = ctx.getClickedPos().relative(toOther(t));
            if (ctx.getLevel().getBlockState(other).canBeReplaced(ctx) && ctx.getLevel().getWorldBorder().isWithinBounds(other) && ctx.getLevel().isUnobstructed(t, other, CollisionContext.empty())) return t;
        }
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;
        level.setBlock(pos.relative(toOther(state)), state.setValue(PART, state.getValue(PART) == Part.LEFT ? Part.RIGHT : Part.LEFT), Block.UPDATE_ALL);
        level.blockUpdated(pos, Blocks.AIR);
        state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
    }

    /** Одна половина без другой не живёт. */
    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return dir == toOther(state) && !pair(state, neighbor) ? Blocks.AIR.defaultBlockState() : super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }

    /** В творческом режиме предмет не выпадает, какую бы половину ни сломали. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(PART) == Part.RIGHT) {
            BlockPos m = main(state, pos);
            BlockState o = level.getBlockState(m);
            if (pair(state, o)) {
                level.setBlock(m, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                level.levelEvent(player, 2001, m, Block.getId(o));
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide && !player.isSpectator()) open.accept(main(state, pos));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Краситель перекрашивает лавку целиком. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemInteractionResult r = ArcColor.dye(stack, state, level, pos, player);
        if (!level.isClientSide && r.consumesAction()) {
            BlockPos p = pos.relative(toOther(state));
            BlockState o = level.getBlockState(p);
            if (pair(state, o)) level.setBlock(p, o.setValue(ArcColor.COLOR, level.getBlockState(pos).getValue(ArcColor.COLOR)), Block.UPDATE_ALL);
        }
        return r;
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return ArcColor.stack(this, state.getValue(ArcColor.COLOR));
    }
}
