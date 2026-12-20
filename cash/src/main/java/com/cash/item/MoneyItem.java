package com.cash.item;

import com.cash.Cash;
import com.cash.bank.CardData;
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

    public boolean isCard() {
        return cents == 0;
    }

    /** «$12.50» — для баланса, всегда с центами. */
    public static String usd(long cents) {
        return String.format(Locale.ROOT, "$%d.%02d", cents / 100, cents % 100);
    }

    /** «25¢», «$5», «$12.50». */
    public static String format(long cents) {
        if (cents < 100) return cents + "¢";
        if (cents % 100 == 0) return "$" + cents / 100;
        return String.format(Locale.ROOT, "$%d.%02d", cents / 100, cents % 100);
    }

    /** Привязанная карта называется по владельцу: «Классическая карта · Rohan». */
    @Override
    public Component getName(ItemStack stack) {
        Component base = super.getName(stack);
        CardData d = cents == 0 ? stack.get(Cash.CARD_DATA.get()) : null;
        return d == null ? base : Component.translatable("item.cash.card_owned", base, d.name());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        if (cents == 0) {
            CardData d = stack.get(Cash.CARD_DATA.get());
            if (d == null) {
                tip.add(Component.translatable("tooltip.cash.card_free").withStyle(ChatFormatting.GRAY));
            } else {
                tip.add(Component.translatable("tooltip.cash.card_owner", d.name()).withStyle(ChatFormatting.AQUA));
                tip.add(Component.literal("•••• " + d.last4()).withStyle(ChatFormatting.DARK_GRAY));
            }
            return;
        }
        tip.add(Component.translatable("tooltip.cash.value", format(cents)).withStyle(ChatFormatting.GREEN));
        if (stack.getCount() > 1) tip.add(Component.translatable("tooltip.cash.total", format(cents * stack.getCount())).withStyle(ChatFormatting.DARK_GRAY));
    }
}
