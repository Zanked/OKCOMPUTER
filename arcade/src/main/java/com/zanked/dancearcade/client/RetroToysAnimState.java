package com.zanked.dancearcade.client;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.item.CroissantSquishyItem;
import com.zanked.dancearcade.item.DessertSquishyItem;
import com.zanked.dancearcade.item.KeycapClickerItem;
import com.zanked.dancearcade.item.KineticSandItem;
import com.zanked.dancearcade.item.PlushieToyItem;
import com.zanked.dancearcade.item.WaterRingGameItem;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Random;

@EventBusSubscriber(modid = DanceArcadeMod.MODID, value = Dist.CLIENT)
public class RetroToysAnimState {
    private static final Random RNG = new Random();

    // 1. Water Ring Toss real 2D water-tank ring physics (6 colorful rings!)
    public static final int RING_COUNT = 6;
    public static final int[] RING_COLORS = {0, 1, 2, 0, 3, 2}; // Red, Yellow, Green, Red, Blue, Green
    private static final float[] rX = {-0.068f, 0.000f, -0.095f, -0.020f, 0.032f, 0.068f};
    private static final float[] rY = {-0.005f, 0.012f, -0.038f, -0.045f, -0.042f, -0.008f};
    private static final float[] prevRX = rX.clone();
    private static final float[] prevRY = rY.clone();
    private static final float[] rVx = new float[RING_COUNT];
    private static final float[] rVy = new float[RING_COUNT];
    private static final float[] rTilt = {12f, 28f, -18f, 22f, -15f, -10f};
    private static final float[] prevRTilt = rTilt.clone();
    private static final int[] rHooked = {0, -1, -1, -1, -1, 1}; // -1=free, 0=left peg, 1=right peg
    private static final float[] waterBtnPress = {0f, 0f};
    private static final float[] prevWaterBtnPress = {0f, 0f};
    private static float bubbleBurst = 0f, prevBubbleBurst = 0f;

    // 2. Kinetic Sand slicing cycle (0..1)
    private static final float[] sandSliceProg = {0f, 0f};
    private static final float[] prevSandSliceProg = {0f, 0f};
    private static final boolean[] sandCutting = {false, false};

    // 3. Croissant slow-rising memory foam squish
    private static final float[] croisSquish = {0f, 0f};
    private static final float[] prevCroisSquish = {0f, 0f};
    private static final int[] croisHold = {0, 0};
    private static final float[] dessertSquish = {0f, 0f};
    private static final float[] prevDessertSquish = {0f, 0f};
    private static final int[] dessertHold = {0, 0};

    // 4. 4-Key Mechanical Cat Clicker independent key depression!
    private static final float[][] keyDepress = new float[2][4];
    private static final float[][] prevKeyDepress = new float[2][4];
    private static final int[] nextKeyIdx = {0, 0};

    // 5. Collectible Plushie bouncy squish
    private static final float[] plushSquish = {0f, 0f};
    private static final float[] prevPlushSquish = {0f, 0f};
    private static final float[] plushVel = {0f, 0f};

    public static void triggerWaterJet(InteractionHand hand) {
        int h = hand.ordinal();
        waterBtnPress[h] = 1.0f;
        bubbleBurst = 1.0f;
        for (int i = 0; i < RING_COUNT; i++) {
            if (rHooked[i] >= 0) continue; // Hooked rings stay neatly on the peg!
            // Upward & swirling underwater jet impulse from bottom corners!
            float sidePush = (rX[i] < 0f) ? 0.011f : -0.011f;
            rVx[i] += sidePush + (RNG.nextFloat() - 0.5f) * 0.016f;
            rVy[i] += 0.022f + RNG.nextFloat() * 0.016f;
        }
    }

    public static void resetWaterRings() {
        for (int i = 0; i < RING_COUNT; i++) {
            rHooked[i] = -1;
            rX[i] = -0.09f + i * 0.036f;
            rY[i] = -0.048f + (i % 2) * 0.012f;
            rVx[i] = (RNG.nextFloat() - 0.5f) * 0.012f;
            rVy[i] = 0.015f;
        }
        bubbleBurst = 1.0f;
    }

    public static void triggerSandCut(InteractionHand hand) {
        int h = hand.ordinal();
        sandCutting[h] = true;
        sandSliceProg[h] = 0.02f;
        prevSandSliceProg[h] = 0.0f;
    }

    public static void triggerCroissantPress(InteractionHand hand) {
        croisHold[hand.ordinal()] = 7;
    }
    public static void triggerDessertPress(InteractionHand hand) {
        dessertHold[hand.ordinal()] = 7;
    }

    public static void triggerKeycapClick(InteractionHand hand) {
        int h = hand.ordinal();
        int k = nextKeyIdx[h];
        keyDepress[h][k] = 1.0f;
        nextKeyIdx[h] = (k + 1) % 4;
    }

    public static void triggerPlushSquish(InteractionHand hand) {
        int h = hand.ordinal();
        plushVel[h] += 0.44f;
        plushSquish[h] = Math.max(plushSquish[h], 0.35f);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // 1. Update 2D Water Ring Toss physics
        prevBubbleBurst = bubbleBurst;
        bubbleBurst *= 0.84f;
        if (bubbleBurst < 0.01f) bubbleBurst = 0f;

        int[] pegStack = {0, 0};
        for (int i = 0; i < RING_COUNT; i++) {
            if (rHooked[i] >= 0) pegStack[rHooked[i]]++;
        }

        int[] seenOnPeg = {0, 0};
        for (int i = 0; i < RING_COUNT; i++) {
            prevRX[i] = rX[i];
            prevRY[i] = rY[i];
            prevRTilt[i] = rTilt[i];

            if (rHooked[i] >= 0) {
                int p = rHooked[i];
                float pegX = (p == 0) ? -0.068f : 0.068f;
                float stackY = -0.042f + seenOnPeg[p] * 0.0105f;
                seenOnPeg[p]++;
                rX[i] += (pegX - rX[i]) * 0.35f;
                rY[i] += (stackY - rY[i]) * 0.30f;
                rTilt[i] += (0f - rTilt[i]) * 0.25f;
                continue;
            }

            // Soft underwater gravity + fluid drag
            rVy[i] -= 0.0024f;
            rVx[i] *= 0.90f;
            rVy[i] *= 0.90f;
            rX[i] += rVx[i];
            rY[i] += rVy[i];
            rTilt[i] = Mth.clamp(rTilt[i] + rVx[i] * 480f, -35f, 35f);

            // Tank boundary collisions (mathematically keeps tilted rings strictly inside walls!)
            if (rX[i] < -0.100f) { rX[i] = -0.100f; rVx[i] = Math.abs(rVx[i]) * 0.5f; }
            if (rX[i] >  0.100f) { rX[i] =  0.100f; rVx[i] = -Math.abs(rVx[i]) * 0.5f; }
            if (rY[i] >  0.066f) { rY[i] =  0.066f; rVy[i] = -Math.abs(rVy[i]) * 0.4f; }
            if (rY[i] < -0.044f) { rY[i] = -0.044f; rVy[i] = 0f; rVx[i] *= 0.7f; rTilt[i] *= 0.85f; }

            // Check peg catch when falling past peg tip!
            if (rVy[i] < 0f && rY[i] > 0.025f && rY[i] < 0.062f) {
                for (int p = 0; p < 2; p++) {
                    float pegX = (p == 0) ? -0.068f : 0.068f;
                    if (Math.abs(rX[i] - pegX) < 0.024f && pegStack[p] < 4) {
                        rHooked[i] = p;
                        pegStack[p]++;
                        rVx[i] = 0f; rVy[i] = 0f;
                        mc.player.playSound(DanceArcadeMod.WATER_GAME_SCORE.get(), 0.55f, 1.0f + pegStack[p] * 0.08f);
                        break;
                    }
                }
            }
        }

        // 2. Per-hand animations
        for (InteractionHand hand : InteractionHand.values()) {
            int h = hand.ordinal();
            ItemStack stack = mc.player.getItemInHand(hand);
            boolean holding = mc.player.isUsingItem() && mc.player.getUsedItemHand() == hand;

            // Water button press
            prevWaterBtnPress[h] = waterBtnPress[h];
            float targetWb = (holding && stack.getItem() instanceof WaterRingGameItem) ? 1.0f : 0.0f;
            waterBtnPress[h] += (targetWb - waterBtnPress[h]) * 0.45f;

            // Kinetic sand smooth slice progression
            prevSandSliceProg[h] = sandSliceProg[h];
            if (sandCutting[h]) {
                sandSliceProg[h] += 0.09f;      // один разрез — 11 тиков, как и звук
                if (sandSliceProg[h] >= 1.0f) {
                    if (holding && stack.getItem() instanceof KineticSandItem) {
                        sandSliceProg[h] = 0.02f;
                        prevSandSliceProg[h] = 0.0f;
                    } else {
                        sandSliceProg[h] = 0f;
                        sandCutting[h] = false;
                    }
                }
            } else {
                sandSliceProg[h] = 0f;
            }

            // Dessert squishies (Macarons, Oreo, Cheese) slow-rising memory foam
            prevDessertSquish[h] = dessertSquish[h];
            if (holding && stack.getItem() instanceof DessertSquishyItem) {
                dessertHold[h] = 4;
                dessertSquish[h] += (1.0f - dessertSquish[h]) * 0.24f;
            } else if (dessertHold[h] > 0) {
                dessertHold[h]--;
                dessertSquish[h] += (0.88f - dessertSquish[h]) * 0.26f;
            } else {
                dessertSquish[h] *= 0.935f;
            }
            if (dessertSquish[h] < 0.004f) dessertSquish[h] = 0f;

            // Croissant slow-rising memory foam
            prevCroisSquish[h] = croisSquish[h];
            if (holding && stack.getItem() instanceof CroissantSquishyItem) {
                croisHold[h] = 4;
                croisSquish[h] += (1.0f - croisSquish[h]) * 0.24f;
            } else if (croisHold[h] > 0) {
                croisHold[h]--;
                croisSquish[h] += (0.88f - croisSquish[h]) * 0.26f;
            } else {
                croisSquish[h] *= 0.935f;
            }
            if (croisSquish[h] < 0.004f) croisSquish[h] = 0f;

            // 4-Key Mechanical Clicker spring rebound
            for (int k = 0; k < 4; k++) {
                prevKeyDepress[h][k] = keyDepress[h][k];
                keyDepress[h][k] *= 0.62f;
                if (keyDepress[h][k] < 0.005f) keyDepress[h][k] = 0f;
            }

            // Collectible Plushie bouncy squish
            prevPlushSquish[h] = plushSquish[h];
            float targetP = (holding && stack.getItem() instanceof PlushieToyItem) ? 1.0f : 0.0f;
            float pf = (targetP - plushSquish[h]) * 0.34f;
            plushVel[h] = (plushVel[h] + pf) * 0.70f;
            plushSquish[h] = Mth.clamp(plushSquish[h] + plushVel[h], -0.32f, 1.25f);
            if (!holding && Math.abs(plushSquish[h]) < 0.004f && Math.abs(plushVel[h]) < 0.004f) {
                plushSquish[h] = 0f; plushVel[h] = 0f;
            }
        }
    }

    public static float getRingX(int i, float pt) { return Mth.lerp(pt, prevRX[i], rX[i]); }
    public static float getRingY(int i, float pt) { return Mth.lerp(pt, prevRY[i], rY[i]); }
    public static float getRingTilt(int i, float pt) { return Mth.lerp(pt, prevRTilt[i], rTilt[i]); }
    public static boolean isRingHooked(int i) { return rHooked[i] >= 0; }
    public static float getWaterBtn(InteractionHand h, float pt) { return Mth.lerp(pt, prevWaterBtnPress[h.ordinal()], waterBtnPress[h.ordinal()]); }
    public static float getBubbleBurst(float pt) { return Mth.lerp(pt, prevBubbleBurst, bubbleBurst); }
    public static float getSandSlice(InteractionHand h, float pt) { return Mth.lerp(pt, prevSandSliceProg[h.ordinal()], sandSliceProg[h.ordinal()]); }
    public static float getCroissantSquish(InteractionHand h, float pt) { return Mth.lerp(pt, prevCroisSquish[h.ordinal()], croisSquish[h.ordinal()]); }
    public static float getDessertSquish(InteractionHand h, float pt) { return Mth.lerp(pt, prevDessertSquish[h.ordinal()], dessertSquish[h.ordinal()]); }
    public static float getKeyDepress(InteractionHand h, int k, float pt) { return Mth.lerp(pt, prevKeyDepress[h.ordinal()][k], keyDepress[h.ordinal()][k]); }
    public static float getPlushSquish(InteractionHand h, float pt) { return Mth.lerp(pt, prevPlushSquish[h.ordinal()], plushSquish[h.ordinal()]); }
}
