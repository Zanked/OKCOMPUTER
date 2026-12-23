package com.zanked.dancearcade.client;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.item.GummyBearItem;
import com.zanked.dancearcade.item.SlimeJarItem;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = DanceArcadeMod.MODID, value = Dist.CLIENT)
public class SweetToysAnimState {
    // Tamagotchi button press & LCD animation pose
    private static final int[] tamaBtn = {-1, -1};
    private static final int[] tamaBtnTimer = {0, 0};
    private static final int[] tamaLcdPose = {0, 0};
    private static final int[] tamaLcdTimer = {0, 0};

    // Slime Jar lid open & slime stretch
    private static final float[] slimeOpen = {0f, 0f};
    private static final float[] prevSlimeOpen = {0f, 0f};

    // Gummy Bear elastic jelly wobble
    private static final float[] gummySquish = {0f, 0f};
    private static final float[] prevGummySquish = {0f, 0f};
    private static final float[] gummyVel = {0f, 0f};

    public static void triggerTamaButton(InteractionHand hand, int btn, int lcdPose) {
        int i = hand.ordinal();
        tamaBtn[i] = Math.floorMod(btn, 3);
        tamaBtnTimer[i] = 6;
        tamaLcdPose[i] = lcdPose;
        tamaLcdTimer[i] = 28;
    }

    public static void triggerSlimePull(InteractionHand hand) {
        int i = hand.ordinal();
        slimeOpen[i] = Math.max(slimeOpen[i], 0.45f);
    }

    public static void triggerGummyBoing(InteractionHand hand) {
        int i = hand.ordinal();
        gummyVel[i] += 0.45f;
        gummySquish[i] = Math.max(gummySquish[i], 0.35f);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        for (InteractionHand hand : InteractionHand.values()) {
            int i = hand.ordinal();
            if (tamaBtnTimer[i] > 0) {
                tamaBtnTimer[i]--;
                if (tamaBtnTimer[i] == 0) tamaBtn[i] = -1;
            }
            if (tamaLcdTimer[i] > 0) {
                tamaLcdTimer[i]--;
                if (tamaLcdTimer[i] == 0) tamaLcdPose[i] = 0;
            }

            ItemStack stack = mc.player.getItemInHand(hand);
            boolean using = mc.player.isUsingItem() && mc.player.getUsedItemHand() == hand;

            // Slime Jar
            prevSlimeOpen[i] = slimeOpen[i];
            float targetSlime = (using && stack.getItem() instanceof SlimeJarItem) ? 1.0f : 0.0f;
            slimeOpen[i] += (targetSlime - slimeOpen[i]) * 0.28f;
            if (slimeOpen[i] < 0.005f && targetSlime == 0f) slimeOpen[i] = 0f;

            // Gummy Bear spring jelly wobble
            prevGummySquish[i] = gummySquish[i];
            float targetGummy = (using && stack.getItem() instanceof GummyBearItem) ? 1.0f : 0.0f;
            float force = (targetGummy - gummySquish[i]) * 0.34f;
            gummyVel[i] = (gummyVel[i] + force) * 0.72f;
            gummySquish[i] = Mth.clamp(gummySquish[i] + gummyVel[i], -0.35f, 1.30f);
            if (!using && Math.abs(gummySquish[i]) < 0.004f && Math.abs(gummyVel[i]) < 0.004f) {
                gummySquish[i] = 0f;
                gummyVel[i] = 0f;
            }
        }
    }

    public static int getPressedTamaBtn(InteractionHand hand) { return tamaBtn[hand.ordinal()]; }
    public static int getTamaLcdPose(InteractionHand hand) { return tamaLcdTimer[hand.ordinal()] > 0 ? tamaLcdPose[hand.ordinal()] : -1; }
    public static float getSlimeOpen(InteractionHand hand, float pt) { return Mth.lerp(pt, prevSlimeOpen[hand.ordinal()], slimeOpen[hand.ordinal()]); }
    public static float getGummySquish(InteractionHand hand, float pt) { return Mth.lerp(pt, prevGummySquish[hand.ordinal()], gummySquish[hand.ordinal()]); }
}
