package com.soundgarden.item;

import com.soundgarden.Stage;
import com.soundgarden.entity.Furniture;
import com.soundgarden.music.Hit;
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

/** Всё, на чём играют с руками: от гитары до тубы. ПКМ — встать в стойку; дальше всем управляет client.Jam. */
public class InstrumentItem extends Item {
    public final int kind;
    /** Ставит клиентская часть: на выделенном сервере остаётся пустой. */
    public static Runnable pickUp = () -> {};

    public InstrumentItem(int kind) {
        super(new Properties().stacksTo(1));
        this.kind = kind;
    }

    /** Чем это звучит (Hit) или -1. */
    public static int kind(ItemStack s) { return s.getItem() instanceof InstrumentItem i ? i.kind : -1; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || p.isPassenger() && p.getVehicle() instanceof Furniture) return InteractionResultHolder.pass(s);
        if (p instanceof ServerPlayer sp) Stage.stance(sp, true, false);
        else if (p.isLocalPlayer()) pickUp.run();
        return InteractionResultHolder.consume(s);
    }

    /** Рука не дёргается, когда меняются только данные предмета. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack a, ItemStack b, boolean slot) { return slot || a.getItem() != b.getItem(); }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> out, TooltipFlag f) {
        String n = kind == Hit.VOICE ? "mic" : kind == Hit.KEYS ? "keys" : kind == Hit.BATON ? "baton" : kind == Hit.OPERA ? "rose" : Hit.orchestra(kind) ? "orch" : "guitar";
        out.add(Component.translatable("tip.soundgarden." + n).withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable("tip.soundgarden." + n + "2").withStyle(ChatFormatting.GRAY));
    }

}
