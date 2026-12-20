package com.cash.block;

import com.cash.bank.VendServer;
import com.mojang.serialization.MapCodec;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Торговый автомат в один блок (модель 1.5 блока). ПКМ открывает витрину; товары и цены настраивают админы. */
public class VendingBlock extends HorizontalDirectionalBlock implements net.minecraft.world.level.block.EntityBlock {
    public static final MapCodec<VendingBlock> CODEC = simpleCodec(VendingBlock::new);
    /** Модель выше блока (1.5, как забор): форма тоже 24 px — через верх не пройти, выделение по модели. */
    private static final VoxelShape NORTH = Shapes.or(Block.box(0.6, 0, 2.2, 15.4, 1.2, 13.8), Block.box(1.0, 1.2, 2.2, 15.0, 21.0, 13.4),
            Block.box(2.0, 21.0, 2.8, 14.0, 22.4, 13.4));
    private static final Map<Direction, VoxelShape> SHAPES = new java.util.EnumMap<>(Direction.class);
    static {
        for (Direction d : Direction.Plane.HORIZONTAL) SHAPES.put(d, TallBlock.rotateFromNorth(NORTH, d));
    }

    public VendingBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext ctx) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VendingBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            level.getBlockEntity(pos);                                            // у старых автоматов создаётся при первом использовании
            VendServer.open(sp, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
