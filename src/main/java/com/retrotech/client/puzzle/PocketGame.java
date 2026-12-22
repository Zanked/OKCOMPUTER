package com.retrotech.client.puzzle;

import net.minecraft.client.gui.GuiGraphics;

/** Игра на экране телефона (124x160): так её видит оболочка. */
public interface PocketGame {
    void render(GuiGraphics g, int mx, int my);

    void press(int x, int y);

    void drag(int x, int y);

    void release(int x, int y);

    void scroll(double d);

    boolean key(int key, int mods);

    boolean back();

    boolean lightStatus();
}
