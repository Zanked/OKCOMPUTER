package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.entity.CarEntity;
import com.citygarage.entity.TrunkMenu;
import com.citygarage.item.Paint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Багажник — нарисованный проём в цвет машины, с фонарями и бампером; корзинка — плетёная. Снизу вещи игрока. */
public final class TrunkScreen extends AbstractContainerScreen<TrunkMenu> {
    private static final ResourceLocation TRUNK = tex("trunk"), PAINT = tex("trunk_paint"), BASKET = tex("basket");
    private static final int PAD = 14;
    private final boolean basket;
    private final int paint;

    public TrunkScreen(TrunkMenu m, Inventory inv, Component title) {
        super(m, inv, title);
        basket = m.getRowCount() == 1;
        imageHeight = 114 + m.getRowCount() * 18;
        inventoryLabelY = imageHeight - 93;
        paint = basket ? 0xFFFFFF : nearest(inv);
    }

    private static ResourceLocation tex(String n) { return ResourceLocation.fromNamespaceAndPath(CityGarage.ID, "textures/gui/" + n + ".png"); }

    /** Краска той машины, у которой стоим. */
    private static int nearest(Inventory inv) {
        CarEntity best = null;
        for (CarEntity c : inv.player.level().getEntitiesOfClass(CarEntity.class, inv.player.getBoundingBox().inflate(7)))
            if (best == null || c.flag(CarEntity.TRUNK) && !best.flag(CarEntity.TRUNK) || c.flag(CarEntity.TRUNK) == best.flag(CarEntity.TRUNK) && c.distanceToSqr(inv.player) < best.distanceToSqr(inv.player)) best = c;
        return best == null ? 0xF5BA42 : Paint.body(best.kind(), best.paint());
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = leftPos - PAD, y = topPos - PAD;
        if (!basket) {
            g.setColor(Math.min(1, (paint >> 16 & 255) / 232F), Math.min(1, (paint >> 8 & 255) / 232F), Math.min(1, (paint & 255) / 232F), 1);
            g.blit(PAINT, x, y, 0, 0, 256, 256);
            g.setColor(1, 1, 1, 1);
        }
        g.blit(basket ? BASKET : TRUNK, x, y, 0, 0, 256, 256);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        int from = basket ? 40 : 46, to = basket ? 137 : 136;
        String s = font.plainSubstrByWidth(title.getString(), to - from);
        g.drawString(font, s, (from + to - font.width(s) + 1) / 2, -5, 0xFF3A3642, false);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xFF3A3642, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
    }
}
