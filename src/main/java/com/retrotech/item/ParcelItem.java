package com.retrotech.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;

/** Посылка в инвентаре: в подсказке — кому она и что внутри. */
public class ParcelItem extends BlockItem {
    public ParcelItem(Block block, Item.Properties props) {
        super(block, props);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, ctx, tooltip, flag);
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null && !data.copyTag().getString("OwnerName").isEmpty()) {
            tooltip.add(Component.translatable("tooltip.retrotech.parcel.for", data.copyTag().getString("OwnerName")).withStyle(ChatFormatting.GRAY));
        }
        if (data != null && !data.copyTag().getString("Sender").isEmpty()) {
            tooltip.add(Component.translatable("tooltip.retrotech.parcel.from", data.copyTag().getString("Sender")).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        int shown = 0, more = 0;
        for (ItemStack s : contents.nonEmptyItems()) {
            if (shown < 4) {
                tooltip.add(Component.literal("• ").append(s.getHoverName()).append(" ×" + s.getCount()).withStyle(ChatFormatting.DARK_GRAY));
                shown++;
            } else more++;
        }
        if (more > 0) tooltip.add(Component.translatable("tooltip.retrotech.parcel.more", more).withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.retrotech.parcel.hint").withStyle(ChatFormatting.BLUE));
    }
}
