package com.retrotech.games;

import com.retrotech.api.GameDisc;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Дискета с игрой: вставляется в дисковод компьютера. */
public class DiscItem extends Item implements GameDisc {
    private final String game;
    private final int shell;

    public DiscItem(String game, int shell, Properties properties) {
        super(properties);
        this.game = game;
        this.shell = shell;
    }

    @Override
    public String program(ItemStack stack) {
        return game;
    }

    @Override
    public int shell(ItemStack stack) {
        return shell;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("retrotech_games.disc.hint").withStyle(ChatFormatting.GRAY));
        List<Scores.Entry> top = Scores.of(stack).top();
        if (!top.isEmpty()) lines.add(Component.translatable("retrotech_games.disc.best", top.get(0).coins(), top.get(0).name()).withStyle(ChatFormatting.GOLD));
    }
}
