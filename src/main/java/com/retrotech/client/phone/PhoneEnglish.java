package com.retrotech.client.phone;

import com.retrotech.client.english.KotoPocket;
import net.minecraft.client.gui.GuiGraphics;

/** «Котоглиш» на телефоне: само приложение — в client.english, здесь только переходник. */
final class PhoneEnglish implements PhoneApp {
    private final KotoPocket k = new KotoPocket();

    @Override public void render(GuiGraphics g, int mx, int my) { k.render(g, mx, my); }
    @Override public void press(int x, int y) { k.press(x, y); }
    @Override public void drag(int x, int y) { k.drag(x, y); }
    @Override public void release(int x, int y) { k.release(x, y); }
    @Override public void scroll(double delta) { k.scroll(delta); }
    @Override public boolean back() { return k.back(); }
    @Override public boolean key(int key) { return k.key(key); }
    @Override public void typed(char c) { k.typed(c); }
    @Override public boolean wantsText() { return k.wantsText(); }
    @Override public boolean lightStatus() { return k.lightStatus(); }

    void hide() {
        k.hide();
    }
}
