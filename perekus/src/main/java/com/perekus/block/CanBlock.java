package com.perekus.block;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Банки на столе: до 4 в блоке (ставятся Shift+ПКМ банкой), пустой рукой — забрать одну. */
public class CanBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<CanBlock> CODEC = simpleCodec(CanBlock::new);
    public static final IntegerProperty COUNT = IntegerProperty.create("count", 1, 4);
    private static final double[][][] POS = {
            {{8, 8}}, {{4.75, 8}, {11.25, 8}}, {{4.75, 5}, {11.25, 5}, {8, 11.25}},
            {{4.75, 4.75}, {11.25, 4.75}, {4.75, 11.25}, {11.25, 11.25}}};
    /** Хитбоксы по высоте тары (банка, бутылка, пакет) — считаются один раз на высоту. */
    private static final Map<Double, Map<Direction, VoxelShape>[]> CACHE = new java.util.HashMap<>();
    private final Map<Direction, VoxelShape>[] shapes;

    @SuppressWarnings("unchecked")
    private static synchronized Map<Direction, VoxelShape>[] shapes(double height) {
        return CACHE.computeIfAbsent(height, hh -> {
        Map<Direction, VoxelShape>[] SHAPES = new Map[4];
        for (int n = 0; n < 4; n++) {
            Map<Direction, VoxelShape> m = new EnumMap<>(Direction.class);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                VoxelShape s = Shapes.empty();
                for (double[] p : POS[n]) {
                    double x = p[0] - 8, z = p[1] - 8;                               // поворот как у y в blockstate
                    for (int r = 0; r < Math.floorMod(d.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4); r++) {
                        double t = x; x = -z; z = t;
                    }
                    s = Shapes.or(s, Block.box(x + 8 - 3, 0, z + 8 - 3, x + 8 + 3, hh, z + 8 + 3));
                }
                m.put(d, s.optimize());
            }
            SHAPES[n] = m;
        }
        return SHAPES;
        });
    }

    public CanBlock(Properties props) {
        this(props, 11.5);
    }

    public CanBlock(Properties props, double height) {
        super(props);
        this.shapes = shapes(height);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(COUNT, 1));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COUNT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState here = ctx.getLevel().getBlockState(ctx.getClickedPos());
        if (here.is(this)) return here.setValue(COUNT, Math.min(4, here.getValue(COUNT) + 1));
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        return ctx.getItemInHand().is(asItem()) && state.getValue(COUNT) < 4 || super.canBeReplaced(state, ctx);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shapes[state.getValue(COUNT) - 1].get(state.getValue(FACING));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return Block.canSupportCenter(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return dir == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : super.updateShape(state, dir, other, level, pos, otherPos);
    }

    /** Пустой рукой — забрать одну банку. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            int n = state.getValue(COUNT);
            if (n > 1) level.setBlock(pos, state.setValue(COUNT, n - 1), Block.UPDATE_ALL);
            else level.removeBlock(pos, false);
            ItemStack stack = new ItemStack(asItem());
            if (!player.getInventory().add(stack)) player.drop(stack, false);
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.4F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
