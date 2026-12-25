package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.BoxingMachineBlockEntity;
import com.zanked.dancearcade.block.CatSlapBlockEntity;
import com.zanked.dancearcade.block.DuckPartyBlockEntity;
import com.zanked.dancearcade.block.FeedCapybaraBlockEntity;
import com.zanked.dancearcade.block.KingHammerBlockEntity;
import com.zanked.dancearcade.network.ArcadeMiniActionPayload;
import com.zanked.dancearcade.network.ArcadeMiniFocusPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public class MiniArcadeScreen extends Screen {
    private final BlockPos pos;
    private final int kind;

    public MiniArcadeScreen(BlockPos pos, int kind) {
        super(Component.empty());
        this.pos = pos.immutable();
        this.kind = kind;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float pt) {}

    private float getMeterPosition(float time) {
        float speed = (kind == ArcadeMiniFocusPayload.KIND_BOXING) ? 0.22f : 0.19f;
        return 0.5f + 0.5f * Mth.sin(time * speed);
    }

    private float computePowerFromMeter(float m) {
        float dist = Math.abs(m - 0.5f) * 2.0f;
        return Mth.clamp(1.0f - dist * dist * 0.90f, 0.12f, 1.0f);
    }

    private static String scoreRank(int sc) {
        if (sc >= 920) return "KING!";
        if (sc >= 800) return "S";
        if (sc >= 620) return "A";
        if (sc >= 420) return "B";
        return "C";
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float frame) {
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
        if (mc.level == null) { onClose(); return; }
        BlockEntity be = mc.level.getBlockEntity(pos);
        if (be == null) { onClose(); return; }
        float time = mc.level.getGameTime() + pt;

        if (kind == ArcadeMiniFocusPayload.KIND_DUCK && be instanceof DuckPartyBlockEntity dp) {
            if (dp.isPlaying()) drawTopPill(gg, Component.translatable("hud.dancearcade.duck_score", dp.getScore(), dp.getTimeLeftSeconds()), dp.getTimeLeftSeconds() <= 5 ? 0xFF6B7B : 0xFFE866);
            else if (dp.isFinished()) drawTopPill(gg, Component.translatable("hud.dancearcade.duck_finished", dp.getScore(), dp.getBestScore()), 0x70E8FF);
            MiniArcadeCameraController.updateAim(mouseX, mouseY, this.width, this.height);
            drawCrosshair(gg, mouseX, mouseY, MiniArcadeCameraController.pickDuck(dp, mouseX, mouseY, this.width, this.height, pt) >= 0 ? 0xFFFF5E64 : 0xFFFFEE55);
        } else if (kind == ArcadeMiniFocusPayload.KIND_HAMMER && be instanceof KingHammerBlockEntity kh) {
            Component txt = kh.getLastScore() > 0
                    ? Component.translatable("hud.dancearcade.hammer_score", kh.getLastScore() + " [" + scoreRank(kh.getLastScore()) + "]", kh.getHighScore())
                    : Component.translatable("hud.dancearcade.hammer_ready", kh.getHighScore());
            if (kh.getHitsLeft() > 0) txt = Component.empty().append(txt).append(Component.translatable("hud.dancearcade.hits_left", kh.getHitsLeft()));
            drawTopPill(gg, txt, kh.getLastScore() >= 880 ? 0xFFE55A : 0x72D6FF);
            if (!kh.isBusy()) drawTimingBar(gg, getMeterPosition(time), 0xFF42A5FF);
        } else if (kind == ArcadeMiniFocusPayload.KIND_BOXING && be instanceof BoxingMachineBlockEntity bx) {
            Component txt = bx.getLastScore() > 0
                    ? Component.translatable("hud.dancearcade.boxing_score", bx.getLastScore() + " [" + scoreRank(bx.getLastScore()) + "]", bx.getHighScore())
                    : Component.translatable("hud.dancearcade.boxing_ready", bx.getHighScore());
            if (bx.getHitsLeft() > 0) txt = Component.empty().append(txt).append(Component.translatable("hud.dancearcade.hits_left", bx.getHitsLeft()));
            drawTopPill(gg, txt, bx.getLastScore() >= 880 ? 0xFFE55A : 0xFF666E);
            if (!bx.isBusy()) drawTimingBar(gg, getMeterPosition(time), 0xFFFF4A52);
        } else if (kind == ArcadeMiniFocusPayload.KIND_CAT_SLAP && be instanceof CatSlapBlockEntity cs) {
            if (cs.isPlaying()) {
                int ev = cs.getEventBanner();
                if (ev != 0) {
                    String k = switch (ev) { case 1 -> "hud.dancearcade.cat_parry"; case 2 -> "hud.dancearcade.cat_chili_trap"; default -> "hud.dancearcade.cat_ouch"; };
                    drawTopPill(gg, Component.translatable(k), ev == 3 ? 0xFF5E64 : 0xFFEE66);
                } else {
                    drawTopPill(gg, Component.translatable("hud.dancearcade.cat_slap_score", cs.getScore(), cs.getCombo(), cs.getTimeLeftSeconds()), cs.getTimeLeftSeconds() <= 5 ? 0xFF6B7B : 0x7DF2C4);
                }
            } else if (cs.isFinished()) {
                drawTopPill(gg, Component.translatable("hud.dancearcade.cat_slap_finished", cs.getScore(), cs.getBestScore()), 0xFFE866);
            }
            drawCrosshair(gg, mouseX, mouseY, 0xFF7DF2C4);
        } else if (kind == ArcadeMiniFocusPayload.KIND_FEED_CAPY && be instanceof FeedCapybaraBlockEntity cp) {
            if (cp.isPlaying()) {
                Component want = Component.translatable("snack.dancearcade." + cp.getCraving());
                drawTopPill(gg, Component.translatable("hud.dancearcade.capy_score", cp.getScore(), want, cp.getTimeLeftSeconds()), cp.getTimeLeftSeconds() <= 5 ? 0xFF6B7B : 0xFFBE72);
            } else if (cp.isFinished()) {
                drawTopPill(gg, Component.translatable("hud.dancearcade.capy_finished", cp.getScore(), cp.getBestScore()), 0x8EF2B2);
            }
        }
    }

    private void drawCrosshair(GuiGraphics gg, int mx, int my, int argb) {
        gg.fill(mx - 6, my, mx - 2, my + 1, argb);
        gg.fill(mx + 3, my, mx + 7, my + 1, argb);
        gg.fill(mx, my - 6, mx + 1, my - 2, argb);
        gg.fill(mx, my + 3, mx + 1, my + 7, argb);
    }

    private void drawTopPill(GuiGraphics gg, Component text, int color) {
        int cx = this.width / 2, topY = 12;
        int maxW = Math.max(100, this.width - 36);
        int rawW = this.font.width(text);
        float sc = rawW > maxW ? (maxW / (float) rawW) : 1.0f;
        int drawW = Math.round(rawW * sc);
        gg.fill(cx - drawW / 2 - 14, topY - 4, cx + drawW / 2 + 14, topY + 12, 0xB8121622);
        gg.fill(cx - drawW / 2 - 14, topY + 11, cx + drawW / 2 + 14, topY + 12, 0xFF000000 | color);
        gg.pose().pushPose();
        gg.pose().translate(cx, topY, 0);
        gg.pose().scale(sc, sc, 1.0f);
        gg.drawCenteredString(this.font, text, 0, 0, color);
        gg.pose().popPose();
    }

    private void drawTimingBar(GuiGraphics gg, float meter01, int accentColor) {
        int cx = this.width / 2, barW = 148, barH = 8, x0 = cx - barW / 2, y0 = 32;
        gg.fill(x0 - 2, y0 - 2, x0 + barW + 2, y0 + barH + 2, 0xC8101420);
        gg.fill(x0, y0, x0 + barW, y0 + barH, 0xFF2B3246);
        gg.fill(cx - 28, y0, cx + 28, y0 + barH, 0xFFDF9E2A);
        gg.fill(cx - 10, y0, cx + 10, y0 + barH, 0xFFFFEE55);
        int markerX = x0 + Math.round(meter01 * (barW - 4));
        gg.fill(markerX - 1, y0 - 3, markerX + 5, y0 + barH + 3, 0xFFFFFFFF);
        gg.fill(markerX, y0 - 2, markerX + 4, y0 + barH + 2, accentColor);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_SPACE && kind == ArcadeMiniFocusPayload.KIND_FEED_CAPY) {
            PacketDistributor.sendToServer(new ArcadeMiniActionPayload(pos, ArcadeMiniActionPayload.ACTION_SECONDARY, 0f, 0f));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { onClose(); return true; }
        if (button == 1) { onClose(); return true; }
        if (button == 0) {
            float time = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(true);
            BlockEntity be = mc.level.getBlockEntity(pos);
            if (kind == ArcadeMiniFocusPayload.KIND_DUCK) {
                if (be instanceof DuckPartyBlockEntity dp && !dp.isPlaying()) {
                    PacketDistributor.sendToServer(new ArcadeMiniActionPayload(pos, ArcadeMiniActionPayload.ACTION_RESTART, 0f, 0f));
                    return true;
                }
                if (be instanceof DuckPartyBlockEntity dp) {
                    float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
                    int d = MiniArcadeCameraController.pickDuck(dp, mouseX, mouseY, this.width, this.height, pt);
                    PacketDistributor.sendToServer(new ArcadeMiniActionPayload(pos, ArcadeMiniActionPayload.ACTION_PRIMARY, d < 0 ? 9f : dp.getDuckX(d, pt), d < 0 ? 9f : dp.getDuckZ(d, pt)));
                }
                return true;
            } else if (kind == ArcadeMiniFocusPayload.KIND_CAT_SLAP) {
                if (be instanceof CatSlapBlockEntity cs && !cs.isPlaying()) {
                    PacketDistributor.sendToServer(new ArcadeMiniActionPayload(pos, ArcadeMiniActionPayload.ACTION_RESTART, 0f, 0f));
                    return true;
                }
                Float hit = MiniArcadeCameraController.pickBelt(mouseX, mouseY, this.width, this.height);
                float lx = hit != null ? hit : (float) ((mouseX / Math.max(1, this.width) - 0.5) * 0.9);
                PacketDistributor.sendToServer(new ArcadeMiniActionPayload(pos, ArcadeMiniActionPayload.ACTION_PRIMARY, lx, 0f));
                return true;
            } else if (kind == ArcadeMiniFocusPayload.KIND_FEED_CAPY) {
                PacketDistributor.sendToServer(new ArcadeMiniActionPayload(pos, ArcadeMiniActionPayload.ACTION_PRIMARY, 1.0f, 0f));
                return true;
            } else {
                float power = computePowerFromMeter(getMeterPosition(time));
                PacketDistributor.sendToServer(new ArcadeMiniActionPayload(pos, ArcadeMiniActionPayload.ACTION_PRIMARY, power, 0f));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        MiniArcadeCameraController.stopFocus(true);
        super.onClose();
    }
}
