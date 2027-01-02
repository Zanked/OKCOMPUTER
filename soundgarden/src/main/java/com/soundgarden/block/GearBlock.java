package com.soundgarden.block;

import com.soundgarden.Soundgarden;
import com.soundgarden.Stage;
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

/** Прожектор, дым-машина, фонтан искр, лазер, пушка конфетти, огонь, светодиодная панель и пульт, который всем этим управляет. Сами следят за музыкой рядом; красный камень включает их и без неё. */
public class GearBlock extends BaseEntityBlock {
    public static final int SPOT = 0, FOG = 1, SPARK = 2, LASER = 3, CONFETTI = 4, FLAME = 5, LED = 6, CONSOLE = 7;
    /** Как далеко слышат музыку. */
    public static final double RANGE = 24;
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty HANGING = BlockStateProperties.HANGING, LIT = BlockStateProperties.LIT, POWERED = BlockStateProperties.POWERED,
        /** Висит сбоку: опора за спиной (напротив FACING). */
        WALL = BooleanProperty.create("wall");
    private static final MapCodec<GearBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.INT.fieldOf("kind").forGetter(b -> b.kind), propertiesCodec()).apply(i, GearBlock::new));
    private static final VoxelShape SPOT_SHAPE = Block.box(3, 0, 3, 13, 13, 13), HUNG_SHAPE = Block.box(3, 3, 3, 13, 16, 13), FOG_SHAPE = Block.box(3, 0, 3, 13, 8, 13), SPARK_SHAPE = Block.box(4, 0, 4, 12, 6, 12),
        LASER_SHAPE = Block.box(3, 0, 3, 13, 7, 13), LASER_HUNG = Block.box(3, 9, 3, 13, 16, 13), CONFETTI_SHAPE = Block.box(3, 0, 3, 13, 12, 13), FLAME_SHAPE = Block.box(3.5, 0, 3.5, 12.5, 7, 12.5), CONSOLE_SHAPE = Block.box(1, 0, 1, 15, 13, 15);
    private static final VoxelShape[] LED_SHAPE = {Block.box(0, 0, 13.5, 16, 16, 16), Block.box(0, 0, 0, 16, 16, 2.5), Block.box(13.5, 0, 0, 16, 16, 16), Block.box(0, 0, 0, 2.5, 16, 16)};
    public final int kind;

    public GearBlock(int kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(HANGING, false).setValue(WALL, false).setValue(LIT, false).setValue(POWERED, false));
    }

    @Override protected MapCodec<GearBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, HANGING, WALL, LIT, POWERED); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (kind) {
            case FOG -> FOG_SHAPE;
            case SPARK -> SPARK_SHAPE;
            case LASER -> s.getValue(HANGING) ? LASER_HUNG : LASER_SHAPE;
            case CONFETTI -> CONFETTI_SHAPE;
            case FLAME -> FLAME_SHAPE;
            case CONSOLE -> CONSOLE_SHAPE;
            case LED -> LED_SHAPE[s.getValue(FACING).get3DDataValue() - 2];
            default -> s.getValue(HANGING) ? HUNG_SHAPE : SPOT_SHAPE;
        };
    }
    @Override protected boolean isPathfindable(BlockState s, net.minecraft.world.level.pathfinder.PathComputationType t) { return false; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new GearBlockEntity(p, s); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction f = c.getClickedFace();
        boolean side = f.getAxis().isHorizontal(), wall = kind == SPOT && side, hang = wall || (kind == SPOT || kind == LASER) && (f == Direction.DOWN || side && c.getClickLocation().y - c.getClickedPos().getY() > 0.5);
        Direction to = c.getHorizontalDirection().getOpposite();
        if (wall) to = f;
        else if (kind == LED) {                                            // новая панель продолжает стену, к которой её приставили
            BlockState by = c.getLevel().getBlockState(c.getClickedPos().relative(f.getOpposite()));
            to = by.getBlock() == this && f.getAxis() != by.getValue(FACING).getAxis() ? by.getValue(FACING) : side ? f : to;
        }
        return defaultBlockState().setValue(FACING, to).setValue(WALL, wall).setValue(HANGING, hang).setValue(POWERED, c.getLevel().hasNeighborSignal(c.getClickedPos()));
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        return l.isClientSide ? createTickerHelper(t, Soundgarden.GEAR_BE.get(), (w, p, b, e) -> GearBlockEntity.CLIENT_TICK.accept(e)) : kind == SPOT || kind == LED ? createTickerHelper(t, Soundgarden.GEAR_BE.get(), GearBlock::tick) : null;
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

    private boolean fires() { return kind == CONFETTI || kind == FLAME || kind == SPARK; }

    @Override
    protected boolean triggerEvent(BlockState s, Level l, BlockPos p, int id, int what) {
        if (id != 1) return super.triggerEvent(s, l, p, id, what);
        if (l.isClientSide && l.getBlockEntity(p) instanceof GearBlockEntity g) g.fire = true;
        return true;
    }

    /** ПКМ: прожектору и лазеру — другой цвет, панели — другая картинка, пульту — другая программа; присев — предыдущая. Пушка и огонь стреляют. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (!(l.getBlockEntity(p) instanceof GearBlockEntity g) || g.options() == 0 && !fires()) return InteractionResult.PASS;
        if (!l.isClientSide && fires()) l.blockEvent(p, this, 1, 0);       // нажал — выстрелило, у всех вокруг
        else if (!l.isClientSide) {
            g.turn(who.isSecondaryUseActive() ? -1 : 1);
            l.playSound(null, p, Soundgarden.KNOB.get(), SoundSource.BLOCKS, 0.7F, 1.1F);
            who.displayClientMessage(g.describe(), true);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
}
