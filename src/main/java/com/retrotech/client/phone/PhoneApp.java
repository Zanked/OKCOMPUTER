package com.retrotech.client.phone;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Приложение телефона: рисует весь экран (124x160) под строкой состояния. Касание — это нажатие, перетаскивание
 * и отпускание: короткое касание без сдвига — «тап», со сдвигом — прокрутка.
 */
interface PhoneApp {
    void render(GuiGraphics g, int mx, int my);

    void press(int x, int y);

    void drag(int x, int y);

    void release(int x, int y);

    default void scroll(double delta) {}

    /** Esc/Backspace-назад: true — приложение само обработало (закрыло экран внутри себя). */
    default boolean back() {
        return false;
    }

    default boolean key(int key) {
        return false;
    }

    default void typed(char c) {}

    /** Сейчас набирается текст (клавиши не должны закрывать телефон). */
    default boolean wantsText() {
        return false;
    }

    /** Светлый фон под строкой состояния (значки рисуются тёмными). */
    default boolean lightStatus() {
        return false;
    }
}
