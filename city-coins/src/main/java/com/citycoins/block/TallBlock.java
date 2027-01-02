package com.citycoins.block;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Двойной по высоте блок (как дверь): нижняя половина главная, верхняя ставится и ломается вместе с ней. */
public abstract class TallBlock extends HorizontalDirectionalBlock {
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    /** Форма половины для модели, смотрящей на север (повернётся сама). */
    protected abstract VoxelShape northShape(boolean lower);

    private final Map<Direction, VoxelShape> lowerShapes = new EnumMap<>(Direction.class), upperShapes = new EnumMap<>(Direction.class);
    /** Обе половины сразу: рамка выделения обводит автомат целиком и не режет его пополам. */
    private final Map<Direction, VoxelShape> lowerFrame = new EnumMap<>(Direction.class), upperFrame = new EnumMap<>(Direction.class);

    protected TallBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
        for (Direction d : Direction.Plane.HORIZONTAL) {                       // формы считаются один раз
            lowerShapes.put(d, rotateFromNorth(northShape(true), d));
            upperShapes.put(d, rotateFromNorth(northShape(false), d));
            lowerFrame.put(d, Shapes.or(lowerShapes.get(d), upperShapes.get(d).move(0, 1, 0)));
            upperFrame.put(d, Shapes.or(lowerShapes.get(d).move(0, -1, 0), upperShapes.get(d)));
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        Level level = ctx.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos.above()).canBeReplaced(ctx)) return null;
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite()).setValue(HALF, DoubleBlockHalf.LOWER);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        BlockState b = level.getBlockState(below);
        if (state.getValue(HALF) == DoubleBlockHalf.LOWER) return b.isFaceSturdy(level, below, Direction.UP);
        return b.is(this) && b.getValue(HALF) == DoubleBlockHalf.LOWER;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        if (dir.getAxis() == Direction.Axis.Y && (half == DoubleBlockHalf.LOWER) == (dir == Direction.UP)) {
            return neighbor.is(this) && neighbor.getValue(HALF) != half ? state : Blocks.AIR.defaultBlockState();
        }
        if (half == DoubleBlockHalf.LOWER && dir == Direction.DOWN && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            BlockPos below = pos.below();
            BlockState bs = level.getBlockState(below);
            if (bs.is(state.getBlock()) && bs.getValue(HALF) == DoubleBlockHalf.LOWER) {
                level.setBlock(below, Blocks.AIR.defaultBlockState(), Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_ALL);
                level.levelEvent(player, 2001, below, Block.getId(bs));
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return (state.getValue(HALF) == DoubleBlockHalf.LOWER ? lowerFrame : upperFrame).get(state.getValue(FACING));
    }

    /** Столкновения — у каждой половины только свои. */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return (state.getValue(HALF) == DoubleBlockHalf.LOWER ? lowerShapes : upperShapes).get(state.getValue(FACING));
    }

    public static VoxelShape rotateFromNorth(VoxelShape shape, Direction to) {
        int times = Math.floorMod(to.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);
        VoxelShape[] buf = {shape, Shapes.empty()};
        for (int i = 0; i < times; i++) {
            buf[0].forAllBoxes((x1, y1, z1, x2, y2, z2) -> buf[1] = Shapes.or(buf[1], Shapes.box(1 - z2, y1, x1, 1 - z1, y2, x2)));
            buf[0] = buf[1];
            buf[1] = Shapes.empty();
        }
        return buf[0];
    }
}
