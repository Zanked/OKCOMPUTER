package com.perekus.block;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Коробка пиццы: ПКМ — открыть, дальше каждый клик — кусок в руки; Shift+ПКМ по полной — закрыть. Пустая — исчезает. */
public class PizzaBlock extends FoodBlock {
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    public static final IntegerProperty SLICES = IntegerProperty.create("slices", 0, 4);
    private final Supplier<? extends Item> slice;
    private final java.util.Map<Direction, VoxelShape> openShapes = new java.util.EnumMap<>(Direction.class);

    public PizzaBlock(Properties props, Supplier<? extends Item> slice) {
        super(props, new double[] {2.5, 0, 2.5, 13.5, 2.0, 13.5});
        this.slice = slice;
        registerDefaultState(defaultBlockState().setValue(OPEN, false).setValue(SLICES, 4));
        for (Direction d : Direction.Plane.HORIZONTAL)
            openShapes.put(d, Shapes.or(rotated(new double[] {2.5, 0, 2.5, 13.5, 1.6, 13.5}, d), rotated(new double[] {2.5, 0, 13.0, 13.5, 11.8, 13.5}, d)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN, SLICES);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(OPEN) ? openShapes.get(state.getValue(FACING)) : super.getShape(state, level, pos, ctx);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            int n = state.getValue(SLICES);
            if (!state.getValue(OPEN)) {
                level.setBlock(pos, state.setValue(OPEN, true), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 0.8F);
            } else if (player.isSecondaryUseActive() && n == 4) {
                level.setBlock(pos, state.setValue(OPEN, false), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.1F);
            } else if (n > 0) {
                level.setBlock(pos, state.setValue(SLICES, n - 1), Block.UPDATE_ALL);
                ItemStack s = new ItemStack(slice.get());
                if (!player.getInventory().add(s)) player.drop(s, false);
                level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.3F);
            } else {
                level.removeBlock(pos, false);                                    // пустую коробку — выбросить
                level.playSound(null, pos, SoundEvents.WOOL_BREAK, SoundSource.BLOCKS, 0.6F, 1.2F);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
