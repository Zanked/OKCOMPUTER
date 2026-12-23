package com.zanked.dancearcade.item;

import com.zanked.dancearcade.block.ArcColor;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** Автомат в руках: в подсказке — цвет и то, что его можно перекрасить. */
public class ArcMachineItem extends BlockItem {
    public ArcMachineItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.dancearcade.color", Component.translatable("color.dancearcade." + ArcColor.of(stack, 0))).withStyle(ChatFormatting.GRAY));
    }
}
