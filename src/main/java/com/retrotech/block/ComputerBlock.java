package com.retrotech.block;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Ретро-компьютер 80-х: ЭЛТ-монитор стоит на плоском системном блоке, спереди полноразмерная клавиатура.
 * Уютный декор: стикер на рамке, кружка какао и жестяной робот на мониторе.
 * Пока декоративный: экран выключен (чёрное стекло). Рабочий стол добавим позже.
 */
public class ComputerBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<ComputerBlock> CODEC = simpleCodec(ComputerBlock::new);

    // Хитбокс из 3 коробок (для facing=north), повёрнутые варианты кэшируются один раз.
    private static final VoxelShape SHAPE_NORTH = Shapes.or(
            Block.box(2, 0, 3.5, 14, 13, 14),          // системный блок + монитор
            Block.box(4, 13, 5.75, 6.5, 16, 7.25),     // робот-фигурка
            Block.box(0.75, 0, 0.25, 15.25, 1.5, 3.25),// клавиатура
            Block.box(0, 0, 4.75, 1.75, 1.75, 6.25)    // кружка
    );
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);
    static {
        for (Direction d : Direction.Plane.HORIZONTAL) SHAPES.put(d, rotateFromNorth(SHAPE_NORTH, d));
    }

    public ComputerBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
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
        return SHAPES.get(state.getValue(FACING));
    }

    /** Поворот по часовой (как y-rotation в blockstate): north -> east -> south -> west. */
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
