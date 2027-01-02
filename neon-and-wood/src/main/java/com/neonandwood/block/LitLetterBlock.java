package com.neonandwood.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Светящаяся буква (неон, лампочки). В режиме «авто» сама загорается в темноте (вечер, ночь, без окон) и гаснет днём:
 * проверка идёт по редким случайным тикам, и переключается сразу всё слово. Режим (авто/вручную) хранится в блок-энтити.
 * ПКМ пустой рукой — включить/выключить вручную (авто выключается), Shift+ПКМ — снова авто.
 */
public class LitLetterBlock extends LetterBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final MapCodec<LitLetterBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            propertiesCodec(), Codec.INT.fieldOf("color").forGetter(b -> b.defColor)).apply(i, LitLetterBlock::new));

    public LitLetterBlock(Properties props, int defColor) {
        super(props, defColor);
        registerDefaultState(defaultBlockState().setValue(LIT, true));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    /** Темно ли у буквы: свет неба с учётом времени суток и погоды. С запасом, чтобы в сумерках не мигало. */
    public static boolean dark(Level level, BlockPos pos, boolean litNow) {
        if (level.dimensionType().hasFixedTime()) return true;                       // Незер, Энд — всегда горит
        int sky = level.getBrightness(LightLayer.SKY, pos) - level.getSkyDarken();
        return litNow ? sky < 10 : sky < 8;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState s = super.getStateForPlacement(ctx);
        return s == null ? null : s.setValue(LIT, dark(ctx.getLevel(), ctx.getClickedPos(), false));
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    private static boolean manual(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LetterBlockEntity be && be.manual();
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (manual(level, pos)) return;
        boolean want = dark(level, pos, state.getValue(LIT));
        if (want != state.getValue(LIT)) setWord(level, pos, state, want, true, true);
    }

    /** Применить ко всему слову (соседние буквы того же стиля и стороны, через один пробел). */
    private static void setWord(Level level, BlockPos pos, BlockState state, boolean lit, boolean auto, boolean onlyAuto) {
        set(level, pos, state, lit, auto);
        Direction right = state.getValue(FACING).getCounterClockWise();
        for (Direction d : new Direction[] {right, right.getOpposite()}) {
            BlockPos p = pos;
            int gap = 0;
            for (int i = 0; i < 40 && gap < 2; i++) {
                p = p.relative(d);
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof LitLetterBlock && s.getValue(FACING) == state.getValue(FACING) && s.getValue(WALL) == state.getValue(WALL)) {
                    gap = 0;
                    if (onlyAuto && manual(level, p)) continue;                    // буквы, включённые вручную, авто не трогает
                    set(level, p, s, lit, auto);
                } else if (s.isAir()) gap++;
                else break;
            }
        }
    }

    private static void set(Level level, BlockPos p, BlockState s, boolean lit, boolean auto) {
        if (s.getValue(LIT) != lit) level.setBlock(p, s.setValue(LIT, lit), Block.UPDATE_ALL);
        if (level.getBlockEntity(p) instanceof LetterBlockEntity be) be.setManual(!auto);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            boolean auto = player.isSecondaryUseActive();
            boolean on = auto ? dark(level, pos, state.getValue(LIT)) : !state.getValue(LIT);
            setWord(level, pos, state, on, auto, false);
            level.playSound(null, pos, on ? SoundEvents.COPPER_BULB_TURN_ON : SoundEvents.COPPER_BULB_TURN_OFF, SoundSource.BLOCKS, 0.7F, 1.2F);
            player.displayClientMessage(Component.translatable(auto ? "msg.neon_and_wood.light.auto" : on ? "msg.neon_and_wood.light.on" : "msg.neon_and_wood.light.off"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
