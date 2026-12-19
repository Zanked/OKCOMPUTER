package com.vyveski.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Светящаяся буква (неон, лампочки): пустой рукой — включить/выключить всё слово. Свет задаётся в Properties по LIT. */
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

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            boolean on = !state.getValue(LIT);
            level.setBlock(pos, state.setValue(LIT, on), Block.UPDATE_ALL);
            Direction right = state.getValue(FACING).getCounterClockWise();
            for (Direction d : new Direction[] {right, right.getOpposite()}) {       // соседние буквы того же слова (через один пробел)
                BlockPos p = pos;
                int gap = 0;
                for (int i = 0; i < 40 && gap < 2; i++) {
                    p = p.relative(d);
                    BlockState s = level.getBlockState(p);
                    if (s.getBlock() instanceof LitLetterBlock && s.getValue(FACING) == state.getValue(FACING) && s.getValue(WALL) == state.getValue(WALL)) {
                        gap = 0;
                        if (s.getValue(LIT) != on) level.setBlock(p, s.setValue(LIT, on), Block.UPDATE_ALL);
                    } else if (s.isAir()) gap++;
                    else break;
                }
            }
            level.playSound(null, pos, on ? SoundEvents.COPPER_BULB_TURN_ON : SoundEvents.COPPER_BULB_TURN_OFF, SoundSource.BLOCKS, 0.7F, 1.2F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
