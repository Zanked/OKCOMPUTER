package com.citygarage.block;

import com.citygarage.CityGarage;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Бензоколонка в два блока высотой. Главный — нижний, рисует её PumpRenderer. */
public final class PumpBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    private static final VoxelShape LOW = Shapes.or(Block.box(1.7, 0, 3, 14.3, 1.4, 13), Block.box(2.8, 1.4, 4.1, 13.2, 16, 11.9)), TOP = Shapes.or(Block.box(2.8, 0, 4.1, 13.2, 7.2, 11.9), Block.box(4.2, 7.2, 6.4, 11.8, 15.6, 9.6)),
            LOW_X = Shapes.or(Block.box(3, 0, 1.7, 13, 1.4, 14.3), Block.box(4.1, 1.4, 2.8, 11.9, 16, 13.2)), TOP_X = Shapes.or(Block.box(4.1, 0, 2.8, 11.9, 7.2, 13.2), Block.box(6.4, 7.2, 4.2, 9.6, 15.6, 11.8));
    private final MapCodec<PumpBlock> codec;
    /** Набор красок модели. */
    public final int paint;

    public PumpBlock(Properties p, int paint) {
        super(p);
        this.paint = paint;
        codec = simpleCodec(q -> new PumpBlock(q, paint));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return codec; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, HALF); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
    @Override protected boolean isPathfindable(BlockState s, PathComputationType t) { return false; }

    private static boolean low(BlockState s) { return s.getValue(HALF) == DoubleBlockHalf.LOWER; }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        boolean x = s.getValue(FACING).getAxis() == Direction.Axis.X;
        return low(s) ? x ? LOW_X : LOW : x ? TOP_X : TOP;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockPos p = c.getClickedPos();
        Level l = c.getLevel();
        if (p.getY() + 2 > l.getMaxBuildHeight() || !l.getBlockState(p.above()).canBeReplaced(c)) return null;
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level l, BlockPos p, BlockState s, LivingEntity who, ItemStack stack) { l.setBlock(p.above(), s.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL); }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) {
        BlockState b = l.getBlockState(p.below());
        return low(s) ? b.isFaceSturdy(l, p.below(), Direction.UP, SupportType.CENTER) : b.is(this) && low(b);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState near, LevelAccessor l, BlockPos p, BlockPos np) {
        if (d == Direction.UP && low(s) && !(near.is(this) && !low(near))) return Blocks.AIR.defaultBlockState();
        if (d == Direction.DOWN && !s.canSurvive(l, p)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(s, d, near, l, p, np);
    }

    @Override
    public BlockState playerWillDestroy(Level l, BlockPos p, BlockState s, Player who) {
        if (!l.isClientSide && !low(s) && (who.isCreative() || !who.hasCorrectToolForDrops(s, l, p))) {      // в творческом ничего не выпадает
            BlockState b = l.getBlockState(p.below());
            if (b.is(this) && low(b)) {
                l.setBlock(p.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_ALL);
                l.levelEvent(who, 2001, p.below(), Block.getId(b));
            }
        }
        return super.playerWillDestroy(l, p, s, who);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (who instanceof ServerPlayer sp && l.getBlockEntity(low(s) ? p : p.below()) instanceof PumpBlockEntity b) b.use(sp);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return low(s) ? new PumpBlockEntity(p, s) : null; }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        if (t != CityGarage.PUMP_ENTITY.get()) return null;
        BlockEntityTicker<PumpBlockEntity> tick = l.isClientSide ? PumpBlockEntity::client : PumpBlockEntity::server;
        return (BlockEntityTicker<T>) tick;
    }
}
