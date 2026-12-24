package com.retrotech.client.os;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Приложение ParanoidOS — одно окно. Координаты в методах — пиксели окна (0,0 — его левый верхний угол),
 * 1 пиксель окна = 1 пиксель экрана 480x320. Рамку, тень, кнопки окна, перетаскивание и изменение размера делает
 * {@link Windows}; приложение раскладывает содержимое под текущие {@link #width()} x {@link #height()}.
 */
public interface OsApp {
    /** Название для подсказки в доке и уведомлений. */
    String title();

    int width();

    int height();

    /** Новый размер окна (при растягивании или разворачивании). */
    void setSize(int w, int h);

    default int defaultWidth() {
        return width();
    }

    default int defaultHeight() {
        return height();
    }

    default int minWidth() {
        return 260;
    }

    default int minHeight() {
        return 170;
    }

    void render(GuiGraphics g, int mx, int my, float partialTick);

    /** true — клик обработан; иначе клик в верхних 22 px окна начинает перетаскивание окна. */
    boolean click(int mx, int my);

    /** Правая кнопка мыши; true — обработано приложением. */
    default boolean rightClick(int mx, int my) {
        return false;
    }

    default boolean scroll(int mx, int my, double delta) {
        return false;
    }

    default void drag(int mx, int my) {}

    default void release() {}

    default void opened() {}

    /** Клавиша (коды GLFW); true — обработано приложением. */
    default boolean key(int key, int mods) {
        return false;
    }

    /** Введённый символ (для полей ввода); true — обработано. */
    default boolean typed(char c) {
        return false;
    }

    /** Окно приложения закрыли (не свернули). */
    default void closed() {}

    /** Esc внутри приложения: true — обработано (например, шаг назад), иначе окно сворачивается. */
    default boolean back() {
        return false;
    }

    /**
     * Кнопки приложения щёлкают своим звуком, а не {@link OsScreen#click()}: нажали ли на кнопку в заголовке, окно узнаёт
     * по ответу {@link #click}. Иначе двойное нажатие по кнопке звука разворачивало бы окно.
     */
    default boolean ownSounds() {
        return false;
    }

    /** Приложение тянет свой ползунок (громкость, перемотка): окно в этот момент не двигаем. */
    default boolean grabbing() {
        return false;
    }
}
