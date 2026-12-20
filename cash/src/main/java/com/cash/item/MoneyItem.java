package com.cash.item;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Деньги или карточка. {@code cents} — номинал в центах (0 у карточек): подсказка показывает номинал и сумму всей стопки. */
public class MoneyItem extends Item {
    private final long cents;

    public MoneyItem(Properties props, long cents) {
        super(props);
        this.cents = cents;
    }

    public long cents() {
        return cents;
    }

    /** «25¢», «$5», «$12.50». */
    public static String format(long cents) {
        if (cents < 100) return cents + "¢";
        if (cents % 100 == 0) return "$" + cents / 100;
        return String.format(Locale.ROOT, "$%d.%02d", cents / 100, cents % 100);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        if (cents == 0) {
            tip.add(Component.translatable("tooltip.cash.card").withStyle(ChatFormatting.GRAY));
            return;
        }
        tip.add(Component.translatable("tooltip.cash.value", format(cents)).withStyle(ChatFormatting.GREEN));
        if (stack.getCount() > 1) tip.add(Component.translatable("tooltip.cash.total", format(cents * stack.getCount())).withStyle(ChatFormatting.DARK_GRAY));
    }
}
