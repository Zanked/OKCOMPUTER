package com.zanked.dancearcade.item;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.game.Tickets;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Билет, моток из пятидесяти и золотой билет. ПКМ скручивает билеты в моток и разматывает его обратно. */
public class TicketItem extends Item {
    public enum Kind { SINGLE, ROLL, GOLD }

    public final Kind kind;

    public TicketItem(Kind kind, Properties properties) {
        super(kind == Kind.GOLD ? properties.rarity(Rarity.RARE) : properties);
        this.kind = kind;
    }

    @Override public boolean isFoil(ItemStack stack) { return kind == Kind.GOLD || super.isFoil(stack); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (kind == Kind.GOLD) return InteractionResultHolder.pass(held);
        ItemStack one = new ItemStack(DanceArcadeMod.TICKET.get());
        if (kind == Kind.SINGLE) {
            int have = 0;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack s = player.getInventory().getItem(i);
                if (s.is(one.getItem())) have += s.getCount();
            }
            if (have < Tickets.PACK) {
                if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.dancearcade.roll_need", Tickets.PACK, have), true);
                return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
            }
            if (!level.isClientSide) {
                Tickets.take(player, one, Tickets.PACK);
                Tickets.give(player, new ItemStack(DanceArcadeMod.TICKET_ROLL.get()));
            }
        } else if (!level.isClientSide) {
            held.shrink(1);
            Tickets.give(player, new ItemStack(one.getItem(), Tickets.PACK));
        }
        if (!level.isClientSide) level.playSound(null, player.getX(), player.getY(), player.getZ(), DanceArcadeMod.TICKET_EAT.get(), SoundSource.PLAYERS, 0.5f, kind == Kind.ROLL ? 0.9f : 1.25f);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.dancearcade.ticket_" + kind.name().toLowerCase(java.util.Locale.ROOT), Tickets.PACK).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
