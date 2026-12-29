package com.garage.client;

import com.garage.entity.TrunkMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Багажник и корзинка в том же виде, что остальные окна. */
public final class TrunkScreen extends AbstractContainerScreen<TrunkMenu> {
    public TrunkScreen(TrunkMenu m, Inventory inv, Component title) {
        super(m, inv, title);
        imageHeight = 114 + m.getRowCount() * 18;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = leftPos, y = topPos, w = imageWidth, h = imageHeight;
        for (int i = 5; i > 0; i--) Ui.rr(g, x - i, y - i + 3, w + i * 2, h + i * 2, 8 + i, 0x0B000000);
        Ui.rr(g, x, y, w, h, 8, Ui.BG);
        Ui.rr(g, x, y, w, 24, 8, Ui.WARM);
        g.fill(x, y + 15, x + w, y + 24, Ui.BG);
        g.fill(x, y + 14, x + w, y + 15, Ui.DARK);
        for (Slot s : menu.slots) {
            Ui.rr(g, x + s.x - 1, y + s.y - 1, 18, 18, 2, 0xFFDADADF);
            g.fill(x + s.x, y + s.y, x + s.x + 16, y + s.y + 16, 0xFFEFEFF3);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        Ui.head(g, title.getString(), 8, 4, Ui.INK, 0, 150);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, Ui.SUB, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
    }
}
