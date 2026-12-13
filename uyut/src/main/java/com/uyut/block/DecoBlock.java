package com.uyut.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.uyut.gen.DecoShapes;
import java.util.EnumMap;
import java.util.HashMap;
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
 * Декоративный блок с поворотом. Напольные предметы смотрят на игрока; настенные (телевизор на стену,
 * кондиционер) ставятся спиной к стене, по которой кликнули. Хитбоксы берутся из сгенерированного DecoShapes
 * и поворачиваются один раз на каждый тип предмета.
 */
public class DecoBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<DecoBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            propertiesCodec(), Codec.STRING.fieldOf("kind").forGetter(b -> b.kind)).apply(i, DecoBlock::new));

    private static final Map<String, Map<Direction, VoxelShape>> SHAPES = new HashMap<>();

    private final String kind;
    private final boolean wall;
    private final Map<Direction, VoxelShape> shapes;

    public DecoBlock(Properties props, String kind) {
        super(props);
        this.kind = kind;
        DecoShapes.Spec spec = DecoShapes.ITEMS.stream().filter(s -> s.name().equals(kind)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown decor kind " + kind));
        this.wall = spec.wall();
        this.shapes = SHAPES.computeIfAbsent(kind, k -> shapesFor(spec));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private static Map<Direction, VoxelShape> shapesFor(DecoShapes.Spec spec) {
        VoxelShape north = Shapes.empty();
        for (double[] b : spec.boxes()) north = Shapes.or(north, Block.box(b[0], b[1], b[2], b[3], b[4], b[5]));
        Map<Direction, VoxelShape> m = new EnumMap<>(Direction.class);
        for (Direction d : Direction.Plane.HORIZONTAL) m.put(d, rotateFromNorth(north, d));
        return m;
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
        Direction clicked = ctx.getClickedFace();
        if (wall && clicked.getAxis().isHorizontal()) return defaultBlockState().setValue(FACING, clicked);
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shapes.get(state.getValue(FACING));
    }

    /** Поворот по часовой, как y-rotation в blockstate: north -> east -> south -> west. */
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
