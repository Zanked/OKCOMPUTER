package com.retrotech.client.phone;

import com.retrotech.client.jigsaw.JigPocket;
import net.minecraft.client.gui.GuiGraphics;

/** «Пазлы» на телефоне: само приложение — в client.jigsaw, здесь только переходник. */
final class PhoneJigsaw implements PhoneApp {
    private final JigPocket k = new JigPocket();

    @Override public void render(GuiGraphics g, int mx, int my) { k.render(g, mx, my); }
    @Override public void press(int x, int y) { k.press(x, y); }
    @Override public void drag(int x, int y) { k.drag(x, y); }
    @Override public void release(int x, int y) { k.release(x, y); }
    @Override public void scroll(double delta) { k.scroll(delta); }
    @Override public boolean back() { return k.back(); }
    @Override public boolean lightStatus() { return k.lightStatus(); }

    void hide() {
        k.hide();
    }

    /** Для проверки в настоящей игре. */
    void show(String pic, int size, int placed) {
        k.show(pic, size, placed);
    }

    void page(String p) {
        k.page(p);
    }
}
