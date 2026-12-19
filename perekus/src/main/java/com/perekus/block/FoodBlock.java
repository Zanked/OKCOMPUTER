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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Блюдо на столе: стоит лицом к игроку, пустой рукой — забрать. Хитбокс — по модели. */
public class FoodBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<FoodBlock> CODEC = simpleCodec(p -> new FoodBlock(p, new double[] {2, 0, 2, 14, 8, 14}));
    protected final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

    public FoodBlock(Properties props, double[] box) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        for (Direction d : Direction.Plane.HORIZONTAL) shapes.put(d, rotated(box, d));
    }

    /** Коробка, заданная для north, повёрнутая как y в blockstate. */
    public static VoxelShape rotated(double[] b, Direction d) {
        double x0 = b[0], z0 = b[2], x1 = b[3], z1 = b[5];
        for (int r = 0; r < Math.floorMod(d.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4); r++) {
            double nx0 = 16 - z1, nx1 = 16 - z0;
            z0 = x0; z1 = x1; x0 = nx0; x1 = nx1;
        }
        return Block.box(Math.min(x0, x1), b[1], Math.min(z0, z1), Math.max(x0, x1), Math.max(b[4], b[1] + 1), Math.max(z0, z1));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shapes.getOrDefault(state.getValue(FACING), Shapes.block());
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return Block.canSupportCenter(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return dir == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : super.updateShape(state, dir, other, level, pos, otherPos);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            level.removeBlock(pos, false);
            ItemStack stack = new ItemStack(asItem());
            if (!player.getInventory().add(stack)) player.drop(stack, false);
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.2F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
