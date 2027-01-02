package com.cityvehicles.item;

import com.cityvehicles.CityVehicles;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Билет на автобус: куда, откуда и какой маршрут. */
public final class TicketItem extends Item {
    public TicketItem(Properties props) { super(props); }

    public static TicketData data(ItemStack s) { return s.get(CityVehicles.TICKET_DATA.get()); }

    @Override
    public Component getName(ItemStack stack) {
        TicketData d = data(stack);
        return d == null ? super.getName(stack) : Component.translatable("item.city_vehicles.ticket.to", d.toName());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        TicketData d = data(stack);
        if (d == null) {
            tip.add(Component.translatable("tooltip.city_vehicles.ticket.blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        tip.add(Component.translatable("tooltip.city_vehicles.ticket.route", d.number()).withColor(CityVehicles.color(d.color())));
        tip.add(Component.translatable("tooltip.city_vehicles.ticket.from", d.fromName()).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.city_vehicles.ticket.use").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        TicketData d = data(s);
        if (d == null) return InteractionResultHolder.pass(s);
        if (!level.isClientSide) player.displayClientMessage(Component.translatable("msg.city_vehicles.ticket.hint", d.fromName()), true);
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }
}
