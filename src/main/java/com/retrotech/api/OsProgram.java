package com.retrotech.api;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Программа с диска. Пока запущена, занимает весь экран монитора (480x320): рабочий стол под ней не рисуется, а мышь и
 * клавиши идут только ей. Координаты — пиксели экрана ОС, с долями; {@code -999} — мышь мимо стекла.
 */
public interface OsProgram {
    /** Кадр. Рисовать можно и плоско (через {@code g}), и в свои буферы. */
    void render(GuiGraphics g, double mx, double my);

    default void press(double x, double y, int button) {}

    default void drag(double x, double y) {}

    default void release(double x, double y) {}

    default void scroll(double x, double y, double delta) {}

    /** Клавиша (коды GLFW); true — обработано. */
    default boolean key(int key, int mods) {
        return false;
    }

    default void keyUp(int key) {}

    /** Esc. false — программу пора закрыть. */
    default boolean escape() {
        return false;
    }

    /** true — программа сама рисует курсор. */
    default boolean ownCursor() {
        return false;
    }

    /**
     * true — мышь нужна программе для осмотра: курсор спрятан и не упирается в край окна, движение приходит в
     * {@link #look}, щелчки — в {@link #press} с координатами середины экрана.
     */
    default boolean grabs() {
        return false;
    }

    /** Мышь сдвинулась (пиксели окна), пока {@link #grabs}. */
    default void look(double dx, double dy) {}

    /** Программа закончила сама (выбрали «Выход»). */
    default boolean finished() {
        return false;
    }

    /** Закрыта (вышли, вынули диск, отошли от компьютера): остановить звук, отпустить буферы. */
    default void stop() {}
}
