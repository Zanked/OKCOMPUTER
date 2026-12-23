package com.retrotech.block;

import com.mojang.serialization.MapCodec;
import com.retrotech.api.GameDisc;
import com.retrotech.client.ClientAccess;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
 * ПКМ диском — вставить его в дисковод, крадучись пустой рукой — вынуть.
 */
public class ComputerBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<ComputerBlock> CODEC = simpleCodec(ComputerBlock::new);
    public static final BooleanProperty ON = BlockStateProperties.LIT;

    /** Низ и верх стекла монитора в 1/16 блока: те же числа, что в модели (tools/tech/models.py, comp3). */
    public static final double SCREEN_Y0 = 7.2917, SCREEN_Y1 = 13.4583;

    private static final VoxelShape SHAPE_NORTH = Shapes.or(
            Block.box(2, 0, 4.2, 14, 4.5, 14),         // системный блок
            Block.box(2, 4.5, 4.9, 14, 14.75, 13.4),   // монитор
            Block.box(4.2, 0, 0.15, 15.2, 1.6, 3.8),   // клавиатура
            Block.box(0.4, 0, 0.15, 3.65, 0.9, 3.65)   // мышь на коврике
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
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof GameDisc) || !(level.getBlockEntity(pos) instanceof ComputerBlockEntity be))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) {
            ClientAccess.openComputer(pos, !state.getValue(ON), true);
        } else {
            ItemStack old = be.disc();
            be.setDisc(stack.copyWithCount(1));
            if (!player.getAbilities().instabuild) stack.shrink(1);
            if (!old.isEmpty() && !player.getInventory().add(old)) player.drop(old, false);
            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.35F, 1.9F);
            turnOn(state, level, pos);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void turnOn(BlockState state, Level level, BlockPos pos) {
        if (state.getValue(ON)) return;
        level.setBlock(pos, state.setValue(ON, true), Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.35F, 1.6F);
    }

    /** Вынуть диск и отдать игроку (сервер); false — дисковод пуст. */
    public static boolean ejectDisc(Level level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof ComputerBlockEntity be) || be.disc().isEmpty()) return false;
        ItemStack disc = be.disc();
        be.setDisc(ItemStack.EMPTY);
        if (!player.getInventory().add(disc) && !disc.isEmpty()) player.drop(disc, false);
        level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.35F, 1.8F);
        return true;
    }

    /** Сломали компьютер — диск выпадает. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ComputerBlockEntity be && !be.disc().isEmpty()) {
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), be.disc());
            be.setDisc(ItemStack.EMPTY);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSecondaryUseActive() && level.getBlockEntity(pos) instanceof ComputerBlockEntity be && !be.disc().isEmpty()) {
            if (!level.isClientSide) ejectDisc(level, pos, player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) {
            ClientAccess.openComputer(pos, !state.getValue(ON), false);
        } else turnOn(state, level, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ComputerBlockEntity(pos, state);
    }

    /** Центр стекла экрана в мировых координатах (для камеры). */
    public static double[] screenCenter(BlockPos pos, Direction facing) {
        double[] p = rotatePoint(0.5, (SCREEN_Y0 + SCREEN_Y1) / 32.0, 5.5 / 16.0, facing);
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
