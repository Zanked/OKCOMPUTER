package com.gruppa.block;

import com.gruppa.Gruppa;
import com.gruppa.Stage;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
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

/** Прожектор, дым-машина, фонтан искр. Сами следят за музыкой рядом; красный камень включает их и без неё. */
public class GearBlock extends BaseEntityBlock {
    public static final int SPOT = 0, FOG = 1, SPARK = 2;
    /** Как далеко слышат музыку. */
    public static final double RANGE = 24;
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty HANGING = BlockStateProperties.HANGING, LIT = BlockStateProperties.LIT, POWERED = BlockStateProperties.POWERED;
    private static final MapCodec<GearBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.INT.fieldOf("kind").forGetter(b -> b.kind), propertiesCodec()).apply(i, GearBlock::new));
    private static final VoxelShape SPOT_SHAPE = Block.box(3, 0, 3, 13, 13, 13), HUNG_SHAPE = Block.box(3, 3, 3, 13, 16, 13), FOG_SHAPE = Block.box(3, 0, 3, 13, 8, 13), SPARK_SHAPE = Block.box(4, 0, 4, 12, 6, 12);
    public final int kind;

    public GearBlock(int kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(HANGING, false).setValue(LIT, false).setValue(POWERED, false));
    }

    @Override protected MapCodec<GearBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, HANGING, LIT, POWERED); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return kind == FOG ? FOG_SHAPE : kind == SPARK ? SPARK_SHAPE : s.getValue(HANGING) ? HUNG_SHAPE : SPOT_SHAPE; }
    @Override protected boolean isPathfindable(BlockState s, net.minecraft.world.level.pathfinder.PathComputationType t) { return false; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new GearBlockEntity(p, s); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction f = c.getClickedFace();
        boolean hang = kind == SPOT && (f == Direction.DOWN || f.getAxis().isHorizontal() && c.getClickLocation().y - c.getClickedPos().getY() > 0.5);
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()).setValue(HANGING, hang).setValue(POWERED, c.getLevel().hasNeighborSignal(c.getClickedPos()));
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        return l.isClientSide ? createTickerHelper(t, Gruppa.GEAR_BE.get(), (w, p, b, e) -> GearBlockEntity.CLIENT_TICK.accept(e)) : kind == SPOT ? createTickerHelper(t, Gruppa.GEAR_BE.get(), GearBlock::tick) : null;
    }

    /** Настоящий свет от прожектора меняется, только когда музыка началась или кончилась: пересчитывать его под каждый удар незачем. */
    private static void tick(Level l, BlockPos p, BlockState s, GearBlockEntity e) {
        if ((l.getGameTime() + p.asLong()) % 10 != 0) return;
        boolean lit = s.getValue(POWERED) || Stage.music((ServerLevel) l, p.getCenter(), RANGE);
        if (lit != s.getValue(LIT)) l.setBlock(p, s.setValue(LIT, lit), 3);
    }

    @Override
    protected void neighborChanged(BlockState s, Level l, BlockPos p, Block b, BlockPos from, boolean moving) {
        boolean now = l.hasNeighborSignal(p);
        if (!l.isClientSide && now != s.getValue(POWERED)) l.setBlock(p, s.setValue(POWERED, now), 3);
    }

    /** ПКМ по прожектору — другой цвет; присев — предыдущий. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (kind != SPOT || !(l.getBlockEntity(p) instanceof GearBlockEntity g)) return InteractionResult.PASS;
        if (!l.isClientSide) {
            g.turn(who.isSecondaryUseActive() ? -1 : 1);
            l.playSound(null, p, Gruppa.KNOB.get(), SoundSource.BLOCKS, 0.7F, 1.1F);
            who.displayClientMessage(g.describe(), true);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
}
