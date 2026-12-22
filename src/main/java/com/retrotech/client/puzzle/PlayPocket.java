package com.retrotech.client.puzzle;

import net.minecraft.client.gui.GuiGraphics;

/** Та же простая игра на экране телефона: партия общая с компьютером. */
public record PlayPocket(String id) implements PocketGame {
    private Play play() {
        return switch (id) {
            case "tiles" -> Tiles.get();
            case "sweets" -> Sweets.get();
            default -> Cards.get();
        };
    }

    @Override public void render(GuiGraphics g, int mx, int my) { play().render(g, 124, 160, mx, my, true); }
    @Override public void press(int x, int y) { play().press(x, y); }
    @Override public void drag(int x, int y) { play().move(x, y); }
    @Override public void release(int x, int y) { play().release(x, y); }
    @Override public void scroll(double d) { play().scrolled(d); }
    @Override public boolean key(int key, int mods) { return play().key(key, mods); }
    @Override public boolean back() { return play().back(); }
    @Override public boolean lightStatus() { return id.equals("sweets"); }
}
