package com.marshrut.item;

import com.marshrut.world.Recorder;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Маршрутный лист: клик по одной остановке, прогулка по дороге, клик по другой — путь записан. */
public final class RouteSheetItem extends Item {
    public RouteSheetItem(Properties props) { super(props); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) Recorder.inAir(sp);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) tip.add(Component.translatable("tooltip.marshrut.sheet." + i).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.marshrut.sheet.4").withStyle(ChatFormatting.DARK_GRAY));
    }
}
