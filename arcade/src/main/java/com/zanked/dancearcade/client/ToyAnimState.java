package com.zanked.dancearcade.client;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.item.BubbleWandItem;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = DanceArcadeMod.MODID, value = Dist.CLIENT)
public class ToyAnimState {
    private static final float[] wandLift = new float[2];
    private static final float[] prevWandLift = new float[2];

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        for (InteractionHand hand : InteractionHand.values()) {
            int i = hand.ordinal();
            prevWandLift[i] = wandLift[i];
            ItemStack stack = mc.player.getItemInHand(hand);
            boolean blowing = stack.getItem() instanceof BubbleWandItem
                    && mc.player.isUsingItem()
                    && mc.player.getUsedItemHand() == hand;
            float target = blowing ? 1.0f : 0.0f;
            wandLift[i] += (target - wandLift[i]) * 0.25f;
        }
    }

    public static float getWandLift(InteractionHand hand, float pt) {
        int i = hand.ordinal();
        return Mth.lerp(pt, prevWandLift[i], wandLift[i]);
    }
}
