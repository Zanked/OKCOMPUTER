package com.zanked.dancearcade.client;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.item.FidgetToyItem;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = DanceArcadeMod.MODID, value = Dist.CLIENT)
public class FidgetAnimState {
    private static final float[] squish = new float[2];
    private static final float[] prevSquish = new float[2];
    private static final float[] vel = new float[2];
    private static final int[] butterHoldTicks = new int[2];
    private static final float[] flip = new float[2];
    private static final float[] prevFlip = new float[2];
    private static final int[] prevPopMask = new int[2];

    public static void triggerPress(InteractionHand hand, FidgetToyItem.FidgetType type) {
        int i = hand.ordinal();
        switch (type) {
            case MESH_SLIME -> {
                vel[i] += 0.40f;
                squish[i] = Math.max(squish[i], 0.35f);
            }
            case POP_IT -> {
                vel[i] += 0.30f;
                squish[i] = Math.max(squish[i], 0.25f);
            }
            case TABA_PAW -> {
                vel[i] += 0.45f;
                squish[i] = Math.max(squish[i], 0.40f);
            }
            case BUTTER_SQUISHY, CHOCOLATE_SQUISHY -> {
                // Smooth memory-foam tap press: sinks gently, holds briefly, then slowly rises back!
                butterHoldTicks[i] = 7;
                vel[i] = 0f;
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        for (InteractionHand hand : InteractionHand.values()) {
            int i = hand.ordinal();
            prevSquish[i] = squish[i];
            prevFlip[i] = flip[i];

            ItemStack stack = mc.player.getItemInHand(hand);
            if (!(stack.getItem() instanceof FidgetToyItem fItem)) {
                squish[i] = 0f;
                vel[i] = 0f;
                butterHoldTicks[i] = 0;
                flip[i] = 0f;
                prevPopMask[i] = 0;
                continue;
            }

            if (fItem.fidgetType == FidgetToyItem.FidgetType.POP_IT) {
                int mask = stack.getOrDefault(DanceArcadeMod.POP_MASK.get(), 0);
                if (Integer.bitCount(prevPopMask[i]) >= 14 && mask == 0) {
                    flip[i] = 1.0f;
                    prevFlip[i] = 1.0f;
                }
                prevPopMask[i] = mask;
            } else {
                prevPopMask[i] = 0;
            }

            boolean holding = mc.player.isUsingItem() && mc.player.getUsedItemHand() == hand;
            float target = holding ? 1.0f : 0.0f;

            switch (fItem.fidgetType) {
                case BUTTER_SQUISHY, CHOCOLATE_SQUISHY -> {
                    if (holding) {
                        butterHoldTicks[i] = 4; // Brief plush memory-foam hold right after release!
                        squish[i] += (1.0f - squish[i]) * 0.24f;
                    } else if (butterHoldTicks[i] > 0) {
                        butterHoldTicks[i]--;
                        squish[i] += (0.88f - squish[i]) * 0.26f;
                    } else {
                        // Authentic silky slow-rising PU memory foam!
                        squish[i] *= 0.935f;
                    }
                    vel[i] = 0f;
                    squish[i] = Mth.clamp(squish[i], 0.0f, 1.05f);
                }
                case TABA_PAW -> {
                    float force = (target - squish[i]) * 0.32f;
                    vel[i] = (vel[i] + force) * 0.72f;
                    squish[i] = Mth.clamp(squish[i] + vel[i], -0.30f, 1.25f);
                }
                case MESH_SLIME -> {
                    float force = (target - squish[i]) * 0.38f;
                    vel[i] = (vel[i] + force) * 0.70f;
                    squish[i] = Mth.clamp(squish[i] + vel[i], -0.30f, 1.25f);
                }
                case POP_IT -> {
                    float force = (0.0f - squish[i]) * 0.40f;
                    vel[i] = (vel[i] + force) * 0.64f;
                    squish[i] = Mth.clamp(squish[i] + vel[i], -0.25f, 1.20f);
                }
            }

            if (!holding && butterHoldTicks[i] == 0 && Math.abs(squish[i]) < 0.004f && Math.abs(vel[i]) < 0.004f) {
                squish[i] = 0f;
                vel[i] = 0f;
            }

            if (flip[i] > 0f) {
                flip[i] = Math.max(0f, flip[i] - 0.10f);
            }
        }
    }

    public static float getSquish(InteractionHand hand, float pt) {
        int i = hand.ordinal();
        return Mth.lerp(pt, prevSquish[i], squish[i]);
    }

    public static float getFlip(InteractionHand hand, float pt) {
        int i = hand.ordinal();
        return Mth.lerp(pt, prevFlip[i], flip[i]);
    }
}
