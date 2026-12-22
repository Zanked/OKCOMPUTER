package com.retrotech.client.phone;

import com.retrotech.client.puzzle.PocketGame;
import net.minecraft.client.gui.GuiGraphics;

/** «Сапёр», «Судоку», «2048», «Сладкий ряд» и «Котынка» на телефоне: сами игры — в client.puzzle, здесь только переходник к оболочке. */
record PhonePuzzle(PocketGame game) implements PhoneApp {
    @Override
    public void render(GuiGraphics g, int mx, int my) {
        game.render(g, mx, my);
    }

    @Override
    public void press(int x, int y) {
        game.press(x, y);
    }

    @Override
    public void drag(int x, int y) {
        game.drag(x, y);
    }

    @Override
    public void release(int x, int y) {
        game.release(x, y);
    }

    @Override
    public void scroll(double delta) {
        game.scroll(delta);
    }

    @Override
    public boolean back() {
        return game.back();
    }

    @Override
    public boolean key(int key) {
        return game.key(key, 0);
    }

    @Override
    public boolean lightStatus() {
        return game.lightStatus();
    }
}
