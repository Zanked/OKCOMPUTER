package com.cityvehicles.block;

import java.util.HashMap;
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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Высокий блок из нескольких этажей: нижний главный, остальные ставятся и ломаются вместе с ним. */
public abstract class TallBlock extends HorizontalDirectionalBlock {
    private final Map<Integer, VoxelShape> own = new HashMap<>(), frame = new HashMap<>();

    /** Этаж: 0 — низ. У каждого блока своё число этажей. */
    public abstract IntegerProperty level();

    public abstract int height();

    /** Форма этажа для модели, которая смотрит на север. */
    protected abstract VoxelShape northShape(int level);

    protected TallBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(level(), 0));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            VoxelShape all = Shapes.empty();
            for (int i = 0; i < height(); i++) {
                VoxelShape s = rotate(northShape(i), d);
                own.put(key(d, i), s);
                all = Shapes.or(all, s.move(0, i, 0));
            }
            for (int i = 0; i < height(); i++) frame.put(key(d, i), all.move(0, -i, 0));
        }
    }

    private static int key(Direction d, int level) { return d.get2DDataValue() * 8 + level; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, level());
    }

    public BlockPos base(BlockState state, BlockPos pos) { return pos.below(state.getValue(level())); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        Level level = ctx.getLevel();
        if (pos.getY() + height() > level.getMaxBuildHeight()) return null;
        for (int i = 1; i < height(); i++) if (!level.getBlockState(pos.above(i)).canBeReplaced(ctx)) return null;
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        for (int i = 1; i < height(); i++) level.setBlock(pos.above(i), state.setValue(level(), i), Block.UPDATE_ALL);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        int l = state.getValue(level());
        BlockPos below = pos.below();
        BlockState b = level.getBlockState(below);
        if (l == 0) return b.isFaceSturdy(level, below, Direction.UP, net.minecraft.world.level.block.SupportType.CENTER);
        return b.is(this) && b.getValue(level()) == l - 1;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState near, LevelAccessor level, BlockPos pos, BlockPos nearPos) {
        int l = state.getValue(level());
        if (dir == Direction.UP && l < height() - 1 && !(near.is(this) && near.getValue(level()) == l + 1)) return Blocks.AIR.defaultBlockState();
        if (dir == Direction.DOWN && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, dir, near, level, pos, nearPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        int l = state.getValue(level());
        if (!level.isClientSide && l > 0 && (player.isCreative() || !player.hasCorrectToolForDrops(state, level, pos))) {   // в творческом ничего не выпадает
            BlockPos base = pos.below(l);
            BlockState bs = level.getBlockState(base);
            if (bs.is(this) && bs.getValue(level()) == 0) {
                level.setBlock(base, Blocks.AIR.defaultBlockState(), Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_ALL);
                level.levelEvent(player, 2001, base, Block.getId(bs));
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return frame.get(key(state.getValue(FACING), state.getValue(level())));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return own.get(key(state.getValue(FACING), state.getValue(level())));
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) { return false; }

    public static VoxelShape rotate(VoxelShape shape, Direction to) {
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
