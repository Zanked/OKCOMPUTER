package com.soundgarden.block;

import com.soundgarden.Soundgarden;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Усилитель. Всё управление — на его передней панели: лампа и четыре ручки, прямо кликом. */
public class AmpBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty ON = DeskBlockEntity.ON;
    public static final MapCodec<AmpBlock> CODEC = simpleCodec(AmpBlock::new);
    private static final VoxelShape NS = Block.box(0, 0, 3.5, 16, 15, 12.5), WE = Block.box(3.5, 0, 0, 12.5, 15, 16);
    /** Что под прицелом: лампа, песня, звук, тональность, громкость. */
    public static final int LAMP = 0, SONG = 1, TONE = 2, KEY = 3, VOLUME = 4;
    private static final double[] KNOBS = {-5.3, -2.6, -0.2, 2.2, 4.6};

    public AmpBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(ON, false).setValue(BlockStateProperties.POWERED, false));
    }

    @Override protected MapCodec<AmpBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, ON, BlockStateProperties.POWERED); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()).setValue(BlockStateProperties.POWERED, c.getLevel().hasNeighborSignal(c.getClickedPos())); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(FACING).getAxis() == Direction.Axis.Z ? NS : WE; }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override protected boolean isPathfindable(BlockState s, PathComputationType t) { return false; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new AmpBlockEntity(p, s); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        return l.isClientSide || !s.getValue(ON) ? null : createTickerHelper(t, Soundgarden.AMP_BE.get(), DeskBlockEntity::tick);
    }

    /** Ручка под точкой попадания; мимо ручек — лампа: самое нужное нажимается, даже если не целиться. */
    public static int part(BlockState s, BlockPos p, BlockHitResult hit) {
        Direction f = s.getValue(FACING);
        if (hit.getDirection() != f) return LAMP;
        Vec3 v = hit.getLocation().subtract(Vec3.atBottomCenterOf(p));
        double x = (v.x * f.getStepZ() - v.z * f.getStepX()) * 16, y = v.y * 16;
        if (y < 9.8 || y > 14) return LAMP;
        int best = 0;
        for (int i = 1; i < KNOBS.length; i++) if (Math.abs(x - KNOBS[i]) < Math.abs(x - KNOBS[best])) best = i;
        return best;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (l.getBlockEntity(p) instanceof AmpBlockEntity a) {
            int part = part(s, p, hit);
            if (part == SONG && !who.isSecondaryUseActive()) {              // ручка песен открывает список, у себя на экране
                if (l.isClientSide) DeskBlockEntity.OPEN.accept(a);
            } else if (!l.isClientSide) a.use(part, who.isSecondaryUseActive() ? -1 : 1, who);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    /** Красный камень тоже включает группу: по фронту сигнала. */
    @Override
    protected void neighborChanged(BlockState s, Level l, BlockPos p, Block b, BlockPos from, boolean moving) {
        boolean now = l.hasNeighborSignal(p);
        if (l.isClientSide || now == s.getValue(BlockStateProperties.POWERED)) return;
        l.setBlock(p, s.setValue(BlockStateProperties.POWERED, now), 2);
        if (now && l.getBlockEntity(p) instanceof AmpBlockEntity a) a.use(LAMP, 1, null);
    }
}
