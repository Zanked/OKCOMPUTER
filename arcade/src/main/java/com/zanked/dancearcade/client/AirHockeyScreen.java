package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.AirHockeyBlockEntity;
import com.zanked.dancearcade.network.AirHockeyActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Pure Mouse-Only Transparent Screen for Mini Air Hockey!
 * - Move mouse smoothly across your half of the ice rink -> mallet follows 1:1 with zero latency!
 * - Left-Click when match finishes -> instant rematch!
 * - Right-Click / ESC -> smooth exit!
 * - Zero control hints, zero chat clutter, zero dark blur!
 */
public class AirHockeyScreen extends Screen {
    private final BlockPos pos;

    public AirHockeyScreen(BlockPos pos) {
        super(Component.empty());
        this.pos = pos.immutable();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        // Completely transparent over the glowing neon 3D air hockey table!
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(pos) instanceof AirHockeyBlockEntity be)) {
            onClose();
            return;
        }

        // Continuously raycast cursor onto the ice playfield -> updates local mallet immediately!
        AirHockeyCameraController.updateCursorFromScreen(mouseX, mouseY, this.width, this.height, be);

        // Sleek minimal top neon score pill ONLY (zero bottom hints!)
        int cx = this.width / 2;
        int topY = 12;
        int win = be.getWinner();
        if (win != 0) {
            boolean iWon = (win == AirHockeyCameraController.getLocalSide());
            Component text = Component.translatable(
                    iWon ? "hud.dancearcade.hockey_win" : "hud.dancearcade.hockey_lose",
                    be.getScore1(), be.getScore2()
            );
            int col = iWon ? 0x66FFCC : 0xFF6B9E;
            int tw = this.font.width(text);
            gg.fill(cx - tw / 2 - 14, topY - 4, cx + tw / 2 + 14, topY + 12, 0xB4121424);
            gg.fill(cx - tw / 2 - 14, topY + 11, cx + tw / 2 + 14, topY + 12, 0xFF000000 | col);
            gg.drawCenteredString(this.font, text, cx, topY, col);
        } else {
            String scoreTxt = "§c" + be.getScore1() + "  §7:  §b" + be.getScore2();
            int tw = this.font.width(scoreTxt);
            gg.fill(cx - tw / 2 - 14, topY - 4, cx + tw / 2 + 14, topY + 12, 0xA8121424);
            gg.fill(cx - tw / 2 - 14, topY + 11, cx + tw / 2 + 14, topY + 12, 0xFFFF5CE0);
            gg.drawCenteredString(this.font, scoreTxt, cx, topY, 0xFFFFFF);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(pos) instanceof AirHockeyBlockEntity be)) {
            onClose();
            return true;
        }

        if (button == 1) {
            onClose();
            return true;
        }
        if (button == 0 && be.getWinner() != 0) {
            PacketDistributor.sendToServer(new AirHockeyActionPayload(pos, AirHockeyActionPayload.ACTION_RESTART, 0f, 0f));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        AirHockeyCameraController.stopFocus(true);
        super.onClose();
    }
}
