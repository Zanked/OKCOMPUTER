package com.soundgarden.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

/** Блок с короткой подсказкой. */
public class TipBlockItem extends BlockItem {
    private final String[] tips;

    public TipBlockItem(Block b, String... tips) {
        super(b, new Properties());
        this.tips = tips;
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> out, TooltipFlag f) {
        super.appendHoverText(s, c, out, f);
        for (String t : tips) out.add(Component.translatable(t).withStyle(ChatFormatting.GRAY));
    }
}
