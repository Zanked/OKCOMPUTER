package com.retrotech.block;

import com.mojang.serialization.MapCodec;
import com.retrotech.client.ClientAccess;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Ретро-компьютер 80-х: ЭЛТ-монитор на плоском системном блоке, компактная клавиатура и мышь.
 * ПКМ включает его и открывает ParanoidOS; включённый экран рисует {@code ComputerRenderer}.
 */
public class ComputerBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<ComputerBlock> CODEC = simpleCodec(ComputerBlock::new);
    public static final BooleanProperty ON = BlockStateProperties.LIT;

    private static final VoxelShape SHAPE_NORTH = Shapes.or(
            Block.box(2, 0, 3.5, 14, 13, 14),          // системный блок + монитор
            Block.box(4, 0, 0.25, 15, 1.5, 3.25),      // клавиатура
            Block.box(1.25, 0, 0.25, 3.75, 1, 3.75)    // мышь на коврике
    );
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);
    static {
        for (Direction d : Direction.Plane.HORIZONTAL) SHAPES.put(d, rotateFromNorth(SHAPE_NORTH, d));
    }

    public ComputerBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ON, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ON);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            ClientAccess.openComputer(pos, !state.getValue(ON));
        } else if (!state.getValue(ON)) {
            level.setBlock(pos, state.setValue(ON, true), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.35F, 1.6F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ComputerBlockEntity(pos, state);
    }

    /** Центр стекла экрана в мировых координатах (для камеры). */
    public static double[] screenCenter(BlockPos pos, Direction facing) {
        double[] p = rotatePoint(0.5, 9.0 / 16.0, 4.95 / 16.0, facing);
        return new double[] {pos.getX() + p[0], pos.getY() + p[1], pos.getZ() + p[2]};
    }

    /** Поворот точки блока (модель смотрит на север) так же, как y-rotation в blockstate. */
    public static double[] rotatePoint(double x, double y, double z, Direction to) {
        int times = Math.floorMod(to.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);
        for (int i = 0; i < times; i++) {
            double nx = 1 - z;
            z = x;
            x = nx;
        }
        return new double[] {x, y, z};
    }

    private static VoxelShape rotateFromNorth(VoxelShape shape, Direction to) {
        int times = Math.floorMod(to.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);
        VoxelShape[] buf = {shape, Shapes.empty()};
        for (int i = 0; i < times; i++) {
            buf[0].forAllBoxes((x1, y1, z1, x2, y2, z2) ->
                    buf[1] = Shapes.or(buf[1], Shapes.box(1 - z2, y1, x1, 1 - z1, y2, x2)));
            buf[0] = buf[1];
            buf[1] = Shapes.empty();
        }
        return buf[0];
    }
}
