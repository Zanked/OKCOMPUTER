package com.retrotech.client.os;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Приложение Lagoon OS — одно окно. Координаты в методах — пиксели окна (0,0 — его левый верхний угол),
 * 1 пиксель окна = 1 пиксель холста 480x320. Рамку, тень и кнопки-светофоры рисует {@link OsScreen}.
 */
public interface OsApp {
    /** Название для строки меню и подсказки в доке. */
    String title();

    int width();

    int height();

    void render(GuiGraphics g, int mx, int my, float partialTick);

    /** true — клик обработан; иначе клик в верхних 22 px окна начинает перетаскивание окна. */
    boolean click(int mx, int my);

    default boolean scroll(int mx, int my, double delta) {
        return false;
    }

    default void drag(int mx, int my) {}

    default void release() {}

    default void opened() {}

    /** Esc внутри приложения: true — обработано (например, шаг назад), иначе окно сворачивается. */
    default boolean back() {
        return false;
    }
}
