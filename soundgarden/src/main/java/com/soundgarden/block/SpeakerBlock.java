package com.soundgarden.block;

import com.soundgarden.Soundgarden;
import com.soundgarden.Stage;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Колонка: большая, сабвуфер или полочная. Стоит на полу и друг на друге, висит под фермой, большая и полочная — ещё и на стене. */
public class SpeakerBlock extends BaseEntityBlock {
    public static final int BIG = 0, SUB = 1, SMALL = 2;
    /** LIT — звучит: сама или вместе с усилителем рядом. ON — играет сама. */
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty ON = DeskBlockEntity.ON, LIT = BlockStateProperties.LIT, HANGING = BlockStateProperties.HANGING, WALL = GearBlock.WALL, POWERED = BlockStateProperties.POWERED;
    private static final MapCodec<SpeakerBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.INT.fieldOf("kind").forGetter(b -> b.kind), propertiesCodec()).apply(i, SpeakerBlock::new));
    /** Ширина, высота и глубина корпуса — как у моделей. */
    private static final double[][] SIZE = {{11.6, 16, 11}, {15.6, 16, 13}, {8.4, 12.4, 7.6}};
    private static final VoxelShape[][][] SHAPE = new VoxelShape[3][2][4];

    static {
        for (int k = 0; k < 3; k++) for (int w = 0; w < 2; w++) for (Direction d : Direction.Plane.HORIZONTAL) {
            double x = SIZE[k][0] / 2, back = w == 1 ? 0 : 8 - SIZE[k][2] / 2, front = w == 1 ? SIZE[k][2] + 1.4 : 8.3 + SIZE[k][2] / 2, lo = w == 1 && k == SMALL ? 1.6 : 0, hi = Math.min(16, lo + SIZE[k][1]);
            SHAPE[k][w][d.get2DDataValue()] = switch (d) {
                case NORTH -> Block.box(8 - x, lo, 16 - front, 8 + x, hi, 16 - back);
                case WEST -> Block.box(16 - front, lo, 8 - x, 16 - back, hi, 8 + x);
                case EAST -> Block.box(back, lo, 8 - x, front, hi, 8 + x);
                default -> Block.box(8 - x, lo, back, 8 + x, hi, front);
            };
        }
    }

    public final int kind;

    public SpeakerBlock(int kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(ON, false).setValue(LIT, false).setValue(HANGING, false).setValue(WALL, false).setValue(POWERED, false));
    }

    @Override protected MapCodec<SpeakerBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, ON, LIT, HANGING, WALL, POWERED); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE[kind][s.getValue(WALL) ? 1 : 0][s.getValue(FACING).get2DDataValue()]; }
    @Override protected boolean isPathfindable(BlockState s, net.minecraft.world.level.pathfinder.PathComputationType t) { return false; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new SpeakerBlockEntity(p, s); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction f = c.getClickedFace(), to = c.getHorizontalDirection().getOpposite();
        BlockState by = c.getLevel().getBlockState(c.getClickedPos().relative(f.getOpposite()));
        boolean mate = by.getBlock() instanceof SpeakerBlock;              // к другой колонке — в ту же сторону, стопкой или в ряд
        boolean wall = f.getAxis().isHorizontal() && kind != SUB && !mate, hang = f == Direction.DOWN;
        if (mate) to = by.getValue(FACING);
        else if (wall) to = f;
        return defaultBlockState().setValue(FACING, to).setValue(WALL, wall).setValue(HANGING, hang).setValue(POWERED, c.getLevel().hasNeighborSignal(c.getClickedPos()));
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide ? null : createTickerHelper(t, Soundgarden.SPEAKER_BE.get(), SpeakerBlock::tick); }

    private static void tick(Level l, BlockPos p, BlockState s, SpeakerBlockEntity e) {
        if (s.getValue(ON)) DeskBlockEntity.tick(l, p, s, e);
        if ((l.getGameTime() + p.asLong()) % 10 != 0) return;
        if (e.playing() && !(e.host() instanceof SpeakerBlockEntity)) e.hush();   // рядом заиграла группа: своя музыка уступает
        BlockState now = e.getBlockState();
        boolean lit = Stage.sounding((ServerLevel) l, p.getCenter(), SpeakerBlockEntity.LINK);
        if (lit != now.getValue(LIT)) l.setBlock(p, now.setValue(LIT, lit), 2);
    }

    /** С колонкой в руке — поставить её сверху или рядом, а не открывать список. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack i, BlockState s, Level l, BlockPos p, Player who, net.minecraft.world.InteractionHand h, BlockHitResult hit) {
        return i.getItem() instanceof net.minecraft.world.item.BlockItem b && b.getBlock() instanceof SpeakerBlock ? net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : super.useItemOn(i, s, l, p, who, h, hit);
    }

    /** ПКМ — полка с музыкой, присев — пуск и стоп. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (l.getBlockEntity(p) instanceof SpeakerBlockEntity e) {
            if (!who.isSecondaryUseActive()) {
                if (l.isClientSide) DeskBlockEntity.OPEN.accept(e);
            } else if (!l.isClientSide) e.press(who);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    /** Красный камень — пуск и стоп, по фронту сигнала. */
    @Override
    protected void neighborChanged(BlockState s, Level l, BlockPos p, Block b, BlockPos from, boolean moving) {
        boolean now = l.hasNeighborSignal(p);
        if (l.isClientSide || now == s.getValue(POWERED)) return;
        l.setBlock(p, s.setValue(POWERED, now), 2);
        if (now && l.getBlockEntity(p) instanceof SpeakerBlockEntity e) e.press(null);
    }
}
