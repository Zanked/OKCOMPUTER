package com.zanked.dancearcade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.ArcadeMachineBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import com.zanked.dancearcade.game.SongRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Dance Live: горящие стрелки на помосте и живой экран. */
public class ArcadeMachineRenderer extends ArcRenderer<ArcadeMachineBlockEntity> {
    private static final ResourceLocation ARROWS_TEX = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/gui/arrows_4_32x.png");
    private static final ResourceLocation WHITE_TEX  = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "textures/gui/white_px.png");

    private final ArcMesh.Part[] pad = {mesh.part("pad0"), mesh.part("pad1"), mesh.part("pad2"), mesh.part("pad3")};

    public ArcadeMachineRenderer(BlockEntityRendererProvider.Context ctx) {
        super("dance", 0.82f, 1.7, 2.6);
    }

    private static final float[] SLOT = {0f, 9.8f, 2.6f, 6.8f, 5.6f};

    @Override protected float[] slot() { return SLOT; }

    @Override
    protected void moving(ArcadeMachineBlockEntity be) {
        for (int i = 0; i < 4; i++) {
            float glow = be.getPadGlow(i) - pt;
            if (glow > 0) part(pad[i], mix(0x808090, 0xFFFFFF, Math.min(1f, glow / 6f)));
        }
        if (!near) return;
        SongRegistry.Song song = SongRegistry.get(be.getSongIndex());
        float beat = be.isPlaying() ? be.getCurrentBeat() + pt / 20f * (song.bpm() / 60f) : 0f;
        ps.pushPose();
        at(0, 59.14f, 1.36f);
        ps.scale(0.88f, 0.94f, 0.88f);
        renderScreen(be, beat, time, ps, buffer);
        ps.popPose();
        solid();
    }

    private void renderScreen(ArcadeMachineBlockEntity be, float beat, float time, PoseStack poseStack, MultiBufferSource buffer) {
        SongRegistry.Song song = SongRegistry.get(be.getSongIndex());
        Matrix4f mat = poseStack.last().pose();

        // Screen usable area: x in [-0.46, +0.46], y in [-0.28, +0.28]
        VertexConsumer uiVc = buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));
        // Top header bar
        drawRect(uiVc, mat, -0.448f, 0.205f, 0.448f, 0.272f, 0.001f, 64, 28, 128, 225);
        drawRect(uiVc, mat, -0.448f, 0.202f, 0.448f, 0.207f, 0.002f, 110, 220, 255, 220);

        // Live animated side equalizer bars!
        float eqAmp = be.isPlaying() ? 1.0f : 0.45f;
        for (int b = 0; b < 5; b++) {
            float y0 = -0.22f + b * 0.082f;
            float hL = (0.03f + 0.04f * Math.abs(Mth.sin(time * 0.22f + b * 0.9f))) * eqAmp;
            float hR = (0.03f + 0.04f * Math.abs(Mth.cos(time * 0.24f + b * 1.1f))) * eqAmp;
            int r = b >= 3 ? 255 : 92, g = b >= 3 ? 96 : 210, bl = 255;
            drawRect(uiVc, mat, -0.445f, y0, -0.445f + hL, y0 + 0.052f, 0.002f, r, g, bl, 195);
            drawRect(uiVc, mat,  0.445f - hR, y0,  0.445f, y0 + 0.052f, 0.002f, r, g, bl, 195);
        }

        if (be.isPlaying()) {
            // Subtle 4-lane guides + receptor bar
            for (int i = -1; i <= 1; i++) {
                float lx = i * 0.175f;
                drawRect(uiVc, mat, lx - 0.003f, -0.23f, lx + 0.003f, 0.19f, 0.001f, 185, 130, 255, 55);
            }
            drawRect(uiVc, mat, -0.36f, 0.120f, 0.36f, 0.132f, 0.002f, 235, 110, 255, 145);

            // Song progress bar at bottom
            float prog = Mth.clamp(beat / song.totalBeats(), 0f, 1f);
            drawRect(uiVc, mat, -0.38f, -0.265f, 0.38f, -0.240f, 0.002f, 34, 26, 68, 220);
            drawRect(uiVc, mat, -0.38f, -0.265f, -0.38f + 0.76f * prog, -0.240f, 0.003f, 76, 224, 255, 245);

            // 4 Receptor Arrows + Smooth Slow-Scrolling Notes (4.2 beats visible ahead -> super easy to read!)
            VertexConsumer arrowVc = buffer.getBuffer(RenderType.entityTranslucentEmissive(ARROWS_TEX));
            float laneSpacing = 0.175f, receptorY = 0.126f, arrowHalf = 0.068f;
            float beatPulse = 0.06f * Math.abs(Mth.sin(beat * (float) Math.PI));
            for (int lane = 0; lane < 4; lane++) {
                float x = (lane - 1.5f) * laneSpacing;
                float scale = (be.getPadGlow(lane) > 0 ? 1.22f : 0.94f) + beatPulse;
                int alpha = be.getPadGlow(lane) > 0 ? 255 : 145;
                drawArrowQuad(arrowVc, mat, x, receptorY, 0.004f, arrowHalf * scale, lane, alpha);
            }
            for (SongRegistry.Note note : song.notes()) {
                float deltaBeats = note.beat() - beat;
                if (deltaBeats < -0.55f || deltaBeats > 4.2f) continue;
                float x = (note.lane() - 1.5f) * laneSpacing;
                float y = receptorY - (deltaBeats * 0.088f);
                if (y < -0.22f || y > 0.20f) continue;
                drawArrowQuad(arrowVc, mat, x, y, 0.006f, arrowHalf, note.lane(), 255);
            }
        } else {
            // Idle Attract Mode: cute pixel dancer silhouette flanked by glowing left/right arrows (like image_fecb81.jpg!)
            float bob = Mth.sin(time * 0.22f) * 0.015f;
            float armY = 0.03f + Mth.sin(time * 0.22f) * 0.03f;
            drawRect(uiVc, mat, -0.045f, 0.065f + bob, 0.045f, 0.135f + bob, 0.003f, 242, 162, 255, 245); // Head
            drawRect(uiVc, mat, -0.055f, -0.045f + bob, 0.055f, 0.060f + bob, 0.003f, 224, 130, 255, 245); // Torso
            drawRect(uiVc, mat, -0.145f, armY, -0.058f, armY + 0.035f, 0.003f, 126, 228, 255, 245); // Left arm
            drawRect(uiVc, mat,  0.058f, armY,  0.145f, armY + 0.035f, 0.003f, 126, 228, 255, 245); // Right arm
            drawRect(uiVc, mat, -0.085f, -0.125f, -0.025f, -0.048f + bob, 0.003f, 182, 206, 255, 245); // Left leg
            drawRect(uiVc, mat,  0.025f, -0.125f,  0.085f, -0.048f + bob, 0.003f, 182, 206, 255, 245); // Right leg

            VertexConsumer arrowVc = buffer.getBuffer(RenderType.entityTranslucentEmissive(ARROWS_TEX));
            drawArrowQuad(arrowVc, mat, -0.27f, 0.02f, 0.004f, 0.068f, 0, 235);
            drawArrowQuad(arrowVc, mat,  0.27f, 0.02f, 0.004f, 0.068f, 3, 235);
        }

        // Auto-fitted 3D text — mathematically clamped to maxW = 0.78f so NO text EVER overflows!
        Font font = Minecraft.getInstance().font;
        if (!be.isPlaying()) {
            drawFittedText(font, poseStack, buffer, song.name() + "  [" + song.difficulty() + "]", 0.240f, 0.0058f, 0.80f, 0xFFF2FA);
            drawFittedText(font, poseStack, buffer, song.bpm() + " BPM", -0.165f, 0.0054f, 0.76f, 0x70E6FF);
            drawFittedText(font, poseStack, buffer, Component.translatable("screen.dancearcade.dance_hint").getString(), -0.235f, 0.0048f, 0.78f, 0xFF96DA);
        } else {
            drawFittedText(font, poseStack, buffer, "SCORE " + be.getScore(), 0.240f, 0.0058f, 0.80f, 0xFFFFFF);
            if (be.getJudgmentTimer() > 0) {
                String jTxt = switch (be.getLastJudgment()) { case 1 -> "PERFECT!"; case 2 -> "GREAT!"; case 3 -> "GOOD"; case 4 -> "MISS"; default -> ""; };
                int jCol = switch (be.getLastJudgment()) { case 1 -> 0x66FFFF; case 2 -> 0xB8FF99; case 3 -> 0xFFE680; case 4 -> 0xFF5588; default -> 0xFFFFFF; };
                drawFittedText(font, poseStack, buffer, jTxt, -0.020f, 0.0070f, 0.76f, jCol);
            }
            if (be.getCombo() >= 2) {
                drawFittedText(font, poseStack, buffer, be.getCombo() + " COMBO", -0.125f, 0.0058f, 0.76f, 0xFF99FF);
            }
        }
    }

    private void drawFittedText(Font font, PoseStack ps, MultiBufferSource buf, String text, float y, float baseScale, float maxW, int color) {
        if (text.isEmpty()) return;
        int w = font.width(text);
        float sc = (w > 0 && w * baseScale > maxW) ? (maxW / w) : baseScale;
        ps.pushPose();
        ps.translate(0.0, y, 0.009);
        ps.scale(sc, -sc, sc);
        font.drawInBatch(text, -w / 2f, -4f, color, false, ps.last().pose(), buf, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        ps.popPose();
    }

    private void drawRect(VertexConsumer vc, Matrix4f mat, float x0, float y0, float x1, float y1, float z, int r, int g, int b, int a) {
        vc.addVertex(mat, x0, y1, z).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        vc.addVertex(mat, x0, y0, z).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        vc.addVertex(mat, x1, y0, z).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        vc.addVertex(mat, x1, y1, z).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
    }

    private void drawArrowQuad(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz, float r, int lane, int alpha) {
        float u0 = lane * 0.25f, u1 = (lane + 1) * 0.25f;
        vc.addVertex(mat, cx - r, cy + r, cz).setColor(255, 255, 255, alpha).setUv(u0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        vc.addVertex(mat, cx - r, cy - r, cz).setColor(255, 255, 255, alpha).setUv(u0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        vc.addVertex(mat, cx + r, cy - r, cz).setColor(255, 255, 255, alpha).setUv(u1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        vc.addVertex(mat, cx + r, cy + r, cz).setColor(255, 255, 255, alpha).setUv(u1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
    }
}
