package com.retrotech.client.english;

import com.retrotech.client.os.Theme;
import net.minecraft.client.gui.GuiGraphics;

/** «Котоглиш» на телефоне: экран 124x160. */
public final class KotoPocket {
    private final Koto k = new Koto();
    private boolean on;

    public void render(GuiGraphics g, int mx, int my) {
        if (!on) k.open();
        on = true;
        k.render(g, 124, 160, mx, my, true);
    }

    public void hide() {
        on = false;
        k.close();
    }

    public void press(int x, int y) { k.press(x, y); }
    public void drag(int x, int y) { k.move(x, y); }
    public void release(int x, int y) { k.release(x, y); }
    public void scroll(double d) { k.scroll(d); }
    public boolean key(int key) { return k.key(key); }
    public void typed(char c) { k.typed(c); }
    public boolean wantsText() { return k.wantsText(); }
    public boolean back() { return k.back(); }
    public boolean lightStatus() { return !Theme.dark; }
}
