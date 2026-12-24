package com.zanked.dancearcade.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Расцветки автоматов: 0 — сакура, 1 — голубой, 2 — медовый, 3 — кремовый, 4 — мятный. Перекрашиваются красителем. */
public final class ArcColor {
    public static final IntegerProperty COLOR = IntegerProperty.create("color", 0, 4);
    /** Подсказка чанку: подвижные части замерли, рисуй их вместе с корпусом (только на клиенте). */
    public static final net.neoforged.neoforge.client.model.data.ModelProperty<Boolean> STILL = new net.neoforged.neoforge.client.model.data.ModelProperty<>();

    private ArcColor() {}

    public static int of(BlockState state) {
        if (state.getBlock() instanceof ArcadeMachineBlock b) return b.variant;
        if (state.getBlock() instanceof DinoDentistBlock b) return b.variant;
        return state.hasProperty(COLOR) ? state.getValue(COLOR) : 0;
    }

    public static int of(ItemStack stack, int fallback) {
        BlockItemStateProperties p = stack.get(DataComponents.BLOCK_STATE);
        Integer c = p == null ? null : p.get(COLOR);
        return c == null ? fallback : c;
    }

    /** Предмет такого же цвета, как блок; у сакуры лишних данных нет, чтобы предметы складывались в стопку. */
    public static ItemStack stack(Block block, int color) {
        ItemStack s = new ItemStack(block);
        if (color != 0) s.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(COLOR, color));
        return s;
    }

    /** Щелчок красителем. */
    public static ItemInteractionResult dye(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) {
        if (!(stack.getItem() instanceof DyeItem d) || !state.hasProperty(COLOR) || !player.mayBuild()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int c = switch (d.getDyeColor()) {
            case PINK, MAGENTA, RED -> 0;
            case LIGHT_BLUE, BLUE, CYAN -> 1;
            case YELLOW, ORANGE -> 2;
            case WHITE, LIGHT_GRAY, BROWN -> 3;
            case LIME, GREEN -> 4;
            default -> -1;
        };
        if (c < 0 || state.getValue(COLOR) == c) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(COLOR, c), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
            stack.consume(1, player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
