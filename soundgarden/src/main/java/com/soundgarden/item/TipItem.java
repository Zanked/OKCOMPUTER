package com.soundgarden.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Предмет с короткой подсказкой. */
public class TipItem extends Item {
    private final String[] tips;

    public TipItem(Properties p, String... tips) {
        super(p);
        this.tips = tips;
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> out, TooltipFlag f) {
        for (String t : tips) out.add(Component.translatable(t).withStyle(ChatFormatting.GRAY));
    }
}
