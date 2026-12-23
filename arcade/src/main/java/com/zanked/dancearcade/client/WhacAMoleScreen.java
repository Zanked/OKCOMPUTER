package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.WhacAMoleBlockEntity;
import com.zanked.dancearcade.network.MoleActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Pure Mouse-Only Transparent Screen for Crazy Hamster (Whac-A-Mole)!
 * - Unlocks the mouse cursor so you aim directly at moles in 3D space!
 * - Left-Click = instant bonk (or restart when finished).
 * - Right-Click / ESC = smooth exit.
 * - Zero control hints, zero chat clutter, zero dark blur background!
 */
public class WhacAMoleScreen extends Screen {
    private final BlockPos pos;

    public WhacAMoleScreen(BlockPos pos) {
        super(Component.empty());
        this.pos = pos.immutable();
    }

    @Override
    public boolean isPauseScreen() {
        return false; // Keep integrated server & moles ticking in singleplayer!
    }

    @Override
    public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        // Transparent! No dark blur or dimming over our 3D arcade machine.
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(pos) instanceof WhacAMoleBlockEntity be)) {
            onClose();
            return;
        }

        // Continuously raycast mouse cursor onto the 3D playfield holes!
        int hovered = MoleCameraController.pickHoleFromScreen(mouseX, mouseY, this.width, this.height);
        if (hovered != -1) {
            MoleCameraController.updateHoveredHole(hovered);
        }

        // Minimal, sleek top scoreboard pill ONLY (zero bottom hints!)
        int cx = this.width / 2;
        int topY = 12;
        if (be.isPlaying()) {
            Component text = Component.translatable("hud.dancearcade.mole_score", be.getScore(), be.getTimeLeftSeconds());
            int col = be.getTimeLeftSeconds() <= 5 ? 0xFF6B7B : 0x8CF57A;
            int tw = this.font.width(text);
            int padX = 12;
            if (be.getCombo() >= 2) {
                Component comboTxt = Component.translatable("hud.dancearcade.mole_combo", be.getCombo());
                String joined = text.getString() + "  •  " + comboTxt.getString();
                tw = this.font.width(joined);
                gg.fill(cx - tw / 2 - padX, topY - 4, cx + tw / 2 + padX, topY + 12, 0xA8121620);
                gg.fill(cx - tw / 2 - padX, topY + 11, cx + tw / 2 + padX, topY + 12, 0xFF000000 | col);
                gg.drawCenteredString(this.font, joined, cx, topY, col);
            } else {
                gg.fill(cx - tw / 2 - padX, topY - 4, cx + tw / 2 + padX, topY + 12, 0xA8121620);
                gg.fill(cx - tw / 2 - padX, topY + 11, cx + tw / 2 + padX, topY + 12, 0xFF000000 | col);
                gg.drawCenteredString(this.font, text, cx, topY, col);
            }
        } else if (be.isFinished()) {
            Component text = Component.translatable("hud.dancearcade.mole_finished", be.getScore(), be.getBestScore());
            int tw = this.font.width(text);
            gg.fill(cx - tw / 2 - 14, topY - 4, cx + tw / 2 + 14, topY + 12, 0xB4121620);
            gg.fill(cx - tw / 2 - 14, topY + 11, cx + tw / 2 + 14, topY + 12, 0xFFFFE566);
            gg.drawCenteredString(this.font, text, cx, topY, 0xFFE566);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(pos) instanceof WhacAMoleBlockEntity be)) {
            onClose();
            return true;
        }

        if (button == 1) {
            // Right-Click -> smooth exit!
            onClose();
            return true;
        }

        if (button == 0) {
            if (!be.isPlaying()) {
                PacketDistributor.sendToServer(new MoleActionPayload(pos, MoleActionPayload.ACTION_START, 0));
                return true;
            }
            int hole = MoleCameraController.pickHoleFromScreen(mouseX, mouseY, this.width, this.height);
            if (hole == -1) {
                hole = MoleCameraController.getSelectedHole();
            }
            if (hole >= 0 && hole < WhacAMoleBlockEntity.HOLE_COUNT) {
                MoleCameraController.triggerLocalStrike(hole);
                PacketDistributor.sendToServer(new MoleActionPayload(pos, MoleActionPayload.ACTION_WHACK, hole));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        MoleCameraController.stopFocus(true);
        super.onClose();
    }
}
