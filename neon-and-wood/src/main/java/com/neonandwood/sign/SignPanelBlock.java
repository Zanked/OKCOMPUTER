package com.neonandwood.sign;

import com.mojang.serialization.MapCodec;
import com.neonandwood.block.LitLetterBlock;
import com.neonandwood.block.Shapes4;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Клетка вывески вплотную к стене. Вывеска занимает несколько клеток, дизайн хранит одна из них (главная).
 * Каждая клетка рисует свой кусок обычной запечённой моделью. Ломается вывеска целиком.
 * GLOWS — в дизайне есть свет; такие сами загораются в темноте, как неоновые буквы.
 */
public class SignPanelBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT, GLOWS = BooleanProperty.create("glows");
    public static final MapCodec<SignPanelBlock> CODEC = simpleCodec(SignPanelBlock::new);
    private static final Map<Direction, VoxelShape> SHAPE = Shapes4.of(Block.box(0, 0, 14, 16, 16, 16));

    public SignPanelBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, true).setValue(GLOWS, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, GLOWS);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SignPanelBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE.get(state.getValue(FACING));
    }

    // ------------------------------------------------------------------ целиком
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof SignPanelBlockEntity be && !be.leaving()) SignPlacement.remove(level, be);
        super.onRemove(state, level, pos, next, moved);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof SignPanelBlockEntity be ? SignStudioItem.of(be.design()) : ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------ свет
    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(GLOWS);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof SignPanelBlockEntity be) || !(be.main() instanceof SignPanelBlockEntity main) || main.manual()) return;
        boolean want = LitLetterBlock.dark(level, pos, state.getValue(LIT));
        if (want != state.getValue(LIT)) SignPlacement.light(level, be, want);
    }

    /** Пустой рукой: включить/выключить; Shift — снова сам. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!state.getValue(GLOWS)) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof SignPanelBlockEntity be && be.main() instanceof SignPanelBlockEntity main) {
            boolean auto = player.isSecondaryUseActive();
            boolean on = auto ? LitLetterBlock.dark(level, pos, state.getValue(LIT)) : !state.getValue(LIT);
            main.setManual(!auto);
            SignPlacement.light(level, be, on);
            level.playSound(null, pos, on ? SoundEvents.COPPER_BULB_TURN_ON : SoundEvents.COPPER_BULB_TURN_OFF, SoundSource.BLOCKS, 0.7F, 1.2F);
            player.displayClientMessage(Component.translatable(auto ? "msg.neon_and_wood.light.auto" : on ? "msg.neon_and_wood.light.on" : "msg.neon_and_wood.light.off"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
