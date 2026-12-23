package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.DinoDentistBlockEntity;
import com.zanked.dancearcade.network.DinoActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Pure Mouse-Only Transparent Screen for Mini Dino Dentist!
 * - Unlocks mouse cursor so you aim directly at any of the 11 teeth in 3D space!
 * - Strictly 1 physical click = 1 tooth press (holding LMB NEVER presses multiple teeth!).
 * - Zero bottom hints, zero chat clutter, zero dark background!
 */
public class DinoDentistScreen extends Screen {
    private final BlockPos pos;

    public DinoDentistScreen(BlockPos pos) {
        super(Component.empty());
        this.pos = pos.immutable();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        // Completely transparent over the 3D dino!
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !(mc.level.getBlockEntity(pos) instanceof DinoDentistBlockEntity be)) {
            onClose();
            return;
        }

        // Raycast cursor directly onto the 11 lower teeth when it's your turn!
        if (!be.isSnapped() && !be.isWon() && be.isPlayersTurn(mc.player.getUUID())) {
            int hovered = DinoCameraController.pickToothFromScreen(mouseX, mouseY, this.width, this.height, be);
            if (hovered != -1) {
                DinoCameraController.updateHoveredTooth(hovered);
            }
        }

        // Only show ultra-clean top pill when bitten, won, or in multiplayer (zero bottom hints!)
        Component topText = null;
        int topColor = 0x7CF5C8;
        if (be.isSnapped()) {
            topText = Component.translatable("hud.dancearcade.dino_bitten", be.getBittenPlayerName());
            topColor = 0xFF6B7B;
        } else if (be.isWon()) {
            topText = Component.translatable("hud.dancearcade.dino_victory");
            topColor = 0xFFE566;
        } else if (be.getSyncedPlayerCount() > 1) {
            if (be.isPlayersTurn(mc.player.getUUID())) {
                topText = Component.translatable("hud.dancearcade.dino_your_turn");
                topColor = 0x7CF5C8;
            } else {
                topText = Component.translatable("hud.dancearcade.dino_other_turn", be.getTurnPlayerName());
                topColor = 0xFFD97D;
            }
        }

        if (topText != null) {
            int cx = this.width / 2;
            int topY = 12;
            int tw = this.font.width(topText);
            gg.fill(cx - tw / 2 - 12, topY - 4, cx + tw / 2 + 12, topY + 12, 0xA8121620);
            gg.fill(cx - tw / 2 - 12, topY + 11, cx + tw / 2 + 12, topY + 12, 0xFF000000 | topColor);
            gg.drawCenteredString(this.font, topText, cx, topY, topColor);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !(mc.level.getBlockEntity(pos) instanceof DinoDentistBlockEntity be)) {
            onClose();
            return true;
        }

        if (button == 1) {
            // Right-Click -> smooth exit!
            onClose();
            return true;
        }

        if (button == 0) {
            if (be.isSnapped() || be.isWon()) {
                PacketDistributor.sendToServer(new DinoActionPayload(pos, DinoActionPayload.ACTION_RESET, 0));
                return true;
            }
            if (!be.isPlayersTurn(mc.player.getUUID())) {
                return true;
            }
            int tooth = DinoCameraController.pickToothFromScreen(mouseX, mouseY, this.width, this.height, be);
            if (tooth == -1) {
                tooth = DinoCameraController.getSelectedTooth();
            }
            if (tooth >= 0 && tooth < DinoDentistBlockEntity.TOOTH_COUNT && !be.isToothPressed(tooth)) {
                PacketDistributor.sendToServer(new DinoActionPayload(pos, DinoActionPayload.ACTION_PRESS, tooth));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        DinoCameraController.stopFocus(true);
        super.onClose();
    }
}
