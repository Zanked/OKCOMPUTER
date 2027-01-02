package com.neonandwood.block;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

/** Предмет буквы: подсказка про краситель (и про включение у светящихся). */
public class LetterItem extends BlockItem {
    public LetterItem(Block block, Properties props) {
        super(block, props);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, ctx, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.neon_and_wood.dye").withStyle(ChatFormatting.GRAY));
        if (getBlock() instanceof LitLetterBlock) tooltip.add(Component.translatable("tooltip.neon_and_wood.light").withStyle(ChatFormatting.GRAY));
    }
}
