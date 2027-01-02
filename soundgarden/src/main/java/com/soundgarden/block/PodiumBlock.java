package com.soundgarden.block;

import com.soundgarden.Orchestra;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Пульт дирижёра. Левая страница — список всех нот, правая — дальше, по самому пульту — начать или остановить. */
public class PodiumBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final MapCodec<PodiumBlock> CODEC = simpleCodec(PodiumBlock::new);
    private static final VoxelShape SHAPE = Block.box(2.5, 0, 2.5, 13.5, 16, 13.5);
    public static final int PLAY = 0, NEXT = 1, BACK = 2;

    public PodiumBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(DeskBlockEntity.ON, false).setValue(BlockStateProperties.POWERED, false));
    }

    @Override protected MapCodec<PodiumBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, DeskBlockEntity.ON, BlockStateProperties.POWERED); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()).setValue(BlockStateProperties.POWERED, c.getLevel().hasNeighborSignal(c.getClickedPos())); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override protected boolean isPathfindable(BlockState s, PathComputationType t) { return false; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new PodiumBlockEntity(p, s); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        return l.isClientSide || !s.getValue(DeskBlockEntity.ON) ? null : createTickerHelper(t, Orchestra.PODIUM_BE.get(), DeskBlockEntity::tick);
    }

    /** Страница под прицелом; ниже нот — сам пульт. */
    public static int part(BlockState s, BlockPos p, BlockHitResult hit) {
        Direction f = s.getValue(FACING);
        Vec3 v = hit.getLocation().subtract(Vec3.atBottomCenterOf(p));
        double x = (v.x * f.getStepZ() - v.z * f.getStepX()) * 16;
        if (v.y * 16 < 9.5 || hit.getDirection() != f && hit.getDirection() != Direction.UP || Math.abs(x) < 1.6) return PLAY;
        return x < 0 ? BACK : NEXT;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (l.getBlockEntity(p) instanceof PodiumBlockEntity a) {
            int part = part(s, p, hit);
            if (part == BACK) {                                            // левая страница — оглавление
                if (l.isClientSide) DeskBlockEntity.OPEN.accept(a);
            } else if (!l.isClientSide) a.use(part, 1, who);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    /** Красный камень тоже начинает концерт: по фронту сигнала. */
    @Override
    protected void neighborChanged(BlockState s, Level l, BlockPos p, Block b, BlockPos from, boolean moving) {
        boolean now = l.hasNeighborSignal(p);
        if (l.isClientSide || now == s.getValue(BlockStateProperties.POWERED)) return;
        l.setBlock(p, s.setValue(BlockStateProperties.POWERED, now), 2);
        if (now && l.getBlockEntity(p) instanceof PodiumBlockEntity a) a.use(PLAY, 1, null);
    }
}
