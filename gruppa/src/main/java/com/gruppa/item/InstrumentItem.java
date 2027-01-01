package com.gruppa.item;

import com.gruppa.Stage;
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

/** Гитара, бас, микрофон или клавиши. ПКМ — встать в стойку; дальше всем управляет client.Jam. */
public class InstrumentItem extends Item {
    public final int kind;
    /** Ставит клиентская часть: на выделенном сервере остаётся пустой. */
    public static Runnable pickUp = () -> {};

    public InstrumentItem(int kind) {
        super(new Properties().stacksTo(1));
        this.kind = kind;
    }

    /** Hit.GUITAR, Hit.BASS, Hit.VOICE, Hit.KEYS или -1. */
    public static int kind(ItemStack s) { return s.getItem() instanceof InstrumentItem i ? i.kind : -1; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || p.isPassenger() && p.getVehicle() instanceof com.gruppa.entity.DrumKit) return InteractionResultHolder.pass(s);
        if (p instanceof ServerPlayer sp) Stage.stance(sp, true, false);
        else if (p.isLocalPlayer()) pickUp.run();
        return InteractionResultHolder.consume(s);
    }

    /** Рука не дёргается, когда меняются только данные предмета. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack a, ItemStack b, boolean slot) { return slot || a.getItem() != b.getItem(); }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> out, TooltipFlag f) {
        out.add(Component.translatable(kind == com.gruppa.music.Hit.VOICE ? "tip.gruppa.mic" : kind == com.gruppa.music.Hit.KEYS ? "tip.gruppa.keys" : "tip.gruppa.guitar").withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable(kind == com.gruppa.music.Hit.VOICE ? "tip.gruppa.mic2" : kind == com.gruppa.music.Hit.KEYS ? "tip.gruppa.keys2" : "tip.gruppa.guitar2").withStyle(ChatFormatting.GRAY));
    }

}
