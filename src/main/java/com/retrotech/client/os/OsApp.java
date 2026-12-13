package com.retrotech.client.os;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Приложение Lagoon OS. Все координаты — пиксели холста 480x320. */
public interface OsApp {
    /** Статичный стеклянный слой приложения (рисуется поверх обоев). */
    ResourceLocation overlay();

    void render(GuiGraphics g, int mx, int my, float partialTick);

    boolean click(int mx, int my);

    default boolean scroll(int mx, int my, double delta) {
        return false;
    }

    default void drag(int mx, int my) {}

    default void release() {}

    default void opened() {}
}
