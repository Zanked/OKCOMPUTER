package com.zanked.dancearcade.item;

import com.zanked.dancearcade.game.Plays;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Аркадная карточка: лежит в инвентаре, автоматы сами списывают с неё игры. */
public class ArcadeCardItem extends Item {
    public ArcadeCardItem(Properties properties) { super(properties.stacksTo(1)); }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int n = Plays.of(stack);
        tooltip.add(Component.translatable("tooltip.dancearcade.card_left", n).withStyle(n > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
        tooltip.add(Component.translatable("tooltip.dancearcade.card").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
