package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.ClawMachineBlockEntity;
import com.zanked.dancearcade.network.ClawActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public class ClawMachineScreen extends Screen {
    private final BlockPos pos;

    public ClawMachineScreen(BlockPos pos) {
        super(Component.empty());
        this.pos = pos.immutable();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(pos) instanceof ClawMachineBlockEntity be)) {
            onClose();
            return;
        }

        if (be.getPhase() == 0) {
            ClawCameraController.updateCursor(mouseX, mouseY, this.width, this.height);
        }

        int res = be.getLastResult();
        if (res != 0) {
            Component text = switch (res) {
                case 1 -> Component.translatable("hud.dancearcade.claw_win", be.getWinsCount());
                case 4 -> Component.translatable("hud.dancearcade.claw_jackpot");
                case 2 -> Component.translatable("hud.dancearcade.claw_slip");
                default -> Component.translatable("hud.dancearcade.claw_miss");
            };
            int col = switch (res) {
                case 1 -> 0xFF9DE6;
                case 4 -> 0xFFE566;
                case 2 -> 0xFFE57A;
                default -> 0xC8D4E6;
            };
            drawFittedTopPill(gg, text, col);
        }
    }

    private void drawFittedTopPill(GuiGraphics gg, Component text, int color) {
        int cx = this.width / 2;
        int topY = 12;
        int maxW = Math.max(80, this.width - 32);
        int rawW = this.font.width(text);
        float sc = rawW > maxW ? (maxW / (float) rawW) : 1.0f;
        int drawW = Math.round(rawW * sc);
        gg.fill(cx - drawW / 2 - 12, topY - 4, cx + drawW / 2 + 12, topY + 12, 0xB0181224);
        gg.fill(cx - drawW / 2 - 12, topY + 11, cx + drawW / 2 + 12, topY + 12, 0xFF000000 | color);
        gg.pose().pushPose();
        gg.pose().translate(cx, topY, 0);
        gg.pose().scale(sc, sc, 1.0f);
        gg.drawCenteredString(this.font, text, 0, 0, color);
        gg.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(pos) instanceof ClawMachineBlockEntity be)) {
            onClose();
            return true;
        }
        if (button == 1) {
            onClose();
            return true;
        }
        if (button == 0 && be.getPhase() == 0) {
            ClawCameraController.updateCursor(mouseX, mouseY, this.width, this.height);
            float tx = ClawCameraController.getPredictedX(1.0f);
            float tz = ClawCameraController.getPredictedZ(1.0f);
            be.seedClientPos(tx, tz);
            PacketDistributor.sendToServer(new ClawActionPayload(pos, ClawActionPayload.ACTION_MOVE, tx, tz));
            PacketDistributor.sendToServer(new ClawActionPayload(pos, ClawActionPayload.ACTION_DROP, tx, tz));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        ClawCameraController.stopFocus(true);
        super.onClose();
    }
}
