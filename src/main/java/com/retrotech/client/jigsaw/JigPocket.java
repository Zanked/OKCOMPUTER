package com.retrotech.client.jigsaw;

import com.retrotech.client.os.Theme;
import net.minecraft.client.gui.GuiGraphics;

/** «Пазлы» на телефоне: экран 124x160. */
public final class JigPocket {
    private final Jig k = new Jig();
    private boolean on;

    public void render(GuiGraphics g, int mx, int my) {
        if (!on) k.open();
        on = true;
        k.render(g, 124, 160, mx, my, true);
    }

    public void hide() {
        if (!on) return;
        on = false;
        k.close();
    }

    public void press(int x, int y) { k.press(x, y); }
    public void drag(int x, int y) { k.move(x, y); }
    public void release(int x, int y) { k.release(x, y); }
    public void scroll(double d) { k.scroll(d); }
    public boolean back() { return k.back(); }
    public boolean lightStatus() { return !Theme.dark; }

    /** Для проверки в настоящей игре. */
    public void show(String pic, int size, int placed) {
        k.play(pic, JigSave.title(pic), size);
        k.table.demo(placed, 0, 5);
    }

    public void page(String p) {
        k.close();
        k.open();
        k.go(Jig.Page.valueOf(p));
    }
}
