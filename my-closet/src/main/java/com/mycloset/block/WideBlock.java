package com.mycloset.block;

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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Мебель шириной в два блока, в один или два этажа. Часть 0 — главная: +1 — правая половина для покупателя, +2 — верх. */
public abstract class WideBlock extends HorizontalDirectionalBlock {
    private final Map<Integer, VoxelShape> shapes = new HashMap<>();

    public abstract IntegerProperty part();
    /** 2 или 4 части. */
    public abstract int parts();
    /** Форма части, когда лицо смотрит на юг. */
    protected abstract VoxelShape southShape(int part);

    protected WideBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(part(), 0));
        for (Direction d : Direction.Plane.HORIZONTAL) for (int i = 0; i < parts(); i++) shapes.put(d.get2DDataValue() * 4 + i, turn(southShape(i), d));
    }

    private static VoxelShape turn(VoxelShape s, Direction to) {
        VoxelShape[] out = {s};
        for (int i = 0; i < to.get2DDataValue(); i++) {
            VoxelShape[] next = {Shapes.empty()};
            out[0].forAllBoxes((x0, y0, z0, x1, y1, z1) -> next[0] = Shapes.or(next[0], Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1)));
            out[0] = next[0];
        }
        return out[0];
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, part()); }

    /** Где стоит часть: ось x мебели — вправо для того, кто стоит перед ней. */
    private static BlockPos at(BlockPos main, Direction facing, int part) {
        BlockPos p = (part & 1) != 0 ? main.relative(facing.getCounterClockWise()) : main;
        return (part & 2) != 0 ? p.above() : p;
    }

    public BlockPos main(BlockState s, BlockPos pos) {
        int i = s.getValue(part());
        BlockPos p = (i & 2) != 0 ? pos.below() : pos;
        return (i & 1) != 0 ? p.relative(s.getValue(FACING).getClockWise()) : p;
    }

    /** Точка мира в осях мебели: x — вправо от середины, y — вверх, z — к покупателю; в блоках. */
    public static Vec3 local(BlockState s, BlockPos main, Vec3 v) {
        Direction f = s.getValue(FACING), r = f.getCounterClockWise();
        double x = v.x - main.getX() - 0.5, z = v.z - main.getZ() - 0.5;
        return new Vec3(x * r.getStepX() + z * r.getStepZ() - 0.5, v.y - main.getY(), x * f.getStepX() + z * f.getStepZ());
    }

    public static Vec3 world(BlockState s, BlockPos main, double x, double y, double z) {
        Direction f = s.getValue(FACING), r = f.getCounterClockWise();
        x += 0.5;
        return new Vec3(main.getX() + 0.5 + x * r.getStepX() + z * f.getStepX(), main.getY() + y, main.getZ() + 0.5 + x * r.getStepZ() + z * f.getStepZ());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction f = ctx.getHorizontalDirection().getOpposite();
        BlockPos pos = ctx.getClickedPos();
        if (fits(ctx, pos, f)) return defaultBlockState().setValue(FACING, f);
        // справа занято — ставим на блок левее, а этот станет правой половиной
        return fits(ctx, pos.relative(f.getClockWise()), f) ? defaultBlockState().setValue(FACING, f).setValue(part(), 1) : null;
    }

    private boolean fits(BlockPlaceContext ctx, BlockPos main, Direction f) {
        Level l = ctx.getLevel();
        for (int i = 0; i < parts(); i++) {
            BlockPos p = at(main, f, i);
            if (l.isOutsideBuildHeight(p) || !l.getWorldBorder().isWithinBounds(p) || !l.getBlockState(p).canBeReplaced(ctx)) return false;
        }
        return true;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        BlockPos main = main(state, pos);
        Direction f = state.getValue(FACING);
        for (int i = 0; i < parts(); i++) if (!at(main, f, i).equals(pos)) level.setBlock(at(main, f, i), state.setValue(part(), i), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        for (int i = 0; i < parts(); i++) level.blockUpdated(at(main, f, i), this);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction dir, BlockState near, LevelAccessor level, BlockPos pos, BlockPos nearPos) {
        int i = s.getValue(part());
        Direction f = s.getValue(FACING), side = (i & 1) != 0 ? f.getClockWise() : f.getCounterClockWise();
        int want = dir == side ? i ^ 1 : parts() > 2 && dir == ((i & 2) != 0 ? Direction.DOWN : Direction.UP) ? i ^ 2 : -1;
        if (want >= 0 && !(near.is(this) && near.getValue(part()) == want && near.getValue(FACING) == f)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(s, dir, near, level, pos, nearPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(part()) != 0) {          // в творческом ничего не выпадает
            BlockPos m = main(state, pos);
            if (level.getBlockState(m).is(this)) level.setBlock(m, Blocks.AIR.defaultBlockState(), Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_ALL);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return shapes.get(s.getValue(FACING).get2DDataValue() * 4 + s.getValue(part())); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected boolean isPathfindable(BlockState s, PathComputationType t) { return false; }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }
}
