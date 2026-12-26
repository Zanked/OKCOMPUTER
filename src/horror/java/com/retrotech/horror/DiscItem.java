package com.retrotech.horror;

import com.retrotech.api.GameDisc;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Диск без подписи. Кто прошёл игру до конца — находит на нём своё имя. */
public class DiscItem extends Item implements GameDisc {
    public DiscItem(Properties properties) {
        super(properties);
    }

    @Override
    public String program(ItemStack stack) {
        return HorrorMod.GAME;
    }

    @Override
    public int shell(ItemStack stack) {
        return 0x2A2A30;
    }

    public static String owner(ItemStack stack) {
        return stack.getOrDefault(HorrorMod.OWNER.get(), "");
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        String owner = owner(stack);
        lines.add((owner.isEmpty() ? Component.translatable("retrotech_horror.disc.hint") : Component.translatable("retrotech_horror.disc.signed", owner)).withStyle(owner.isEmpty() ? ChatFormatting.DARK_GRAY : ChatFormatting.DARK_RED));
    }
}
