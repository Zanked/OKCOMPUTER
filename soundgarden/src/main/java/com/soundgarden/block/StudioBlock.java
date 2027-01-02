package com.soundgarden.block;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Портастудия: пять дорожек, по одной на инструмент. Кассета — пуск и стоп, квадрат дорожки — слышно или нет, красная кнопка — запись. */
public class StudioBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Что под прицелом: пуск, запись или дорожка (TRACK + номер). */
    public static final int PLAY = 0, REC = 1, TRACK = 2;
    /** Где дорожки по ширине (пиксели от середины) и чьи они: гитара, бас, барабаны, голос, клавиши. */
    public static final double[] PADS = {-0.4, 1.3, 3.0, 4.7, 6.4};
    private static final MapCodec<StudioBlock> CODEC = simpleCodec(StudioBlock::new);
    private static final VoxelShape NS = Block.box(0, 0, 3, 16, 4.5, 13), WE = Block.box(3, 0, 0, 13, 4.5, 16);

    public StudioBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    @Override protected MapCodec<StudioBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(FACING).getAxis() == Direction.Axis.Z ? NS : WE; }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override protected boolean isPathfindable(BlockState s, net.minecraft.world.level.pathfinder.PathComputationType t) { return false; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new StudioBlockEntity(p, s); }

    /** Что под точкой попадания: правая половина крышки — дорожки, слева внизу — запись, остальное — пуск. */
    public static int part(BlockState s, BlockPos p, BlockHitResult hit) {
        Direction f = s.getValue(FACING);
        Vec3 v = hit.getLocation().subtract(Vec3.atBottomCenterOf(p));
        double x = (v.x * f.getStepZ() - v.z * f.getStepX()) * 16, z = (v.x * f.getStepX() + v.z * f.getStepZ()) * 16;
        if (hit.getDirection() != Direction.UP) return PLAY;
        if (x < -1.3) return z > 1.6 ? REC : PLAY;
        int best = 0;
        for (int i = 1; i < PADS.length; i++) if (Math.abs(x - PADS[i]) < Math.abs(x - PADS[best])) best = i;
        return TRACK + best;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (!l.isClientSide && l.getBlockEntity(p) instanceof StudioBlockEntity t) t.use(part(s, p, hit), who);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    /** Сломанная портастудия уносит записи с собой. */
    @Override
    protected List<ItemStack> getDrops(BlockState s, LootParams.Builder b) {
        ItemStack i = new ItemStack(this);
        if (b.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof StudioBlockEntity t && t.any()) t.rolled().saveToItem(i, b.getLevel().registryAccess());
        return List.of(i);
    }
}
