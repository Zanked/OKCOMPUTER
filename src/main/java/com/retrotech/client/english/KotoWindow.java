package com.retrotech.client.english;

import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import net.minecraft.client.gui.GuiGraphics;

/** «Котоглиш» в окне на компьютере. */
public final class KotoWindow implements OsApp {
    private final Koto k = new Koto();
    private int w = 436, h = 266;

    @Override public String title() { return OsDraw.tr("os.retrotech.app.english"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 436; }
    @Override public int defaultHeight() { return 266; }
    @Override public int minWidth() { return 424; }
    @Override public int minHeight() { return 256; }
    @Override public void opened() { k.open(); }
    @Override public void closed() { k.close(); }
    @Override public void render(GuiGraphics g, int mx, int my, float pt) { k.render(g, w, h, mx, my, false); }
    @Override public boolean click(int mx, int my) { return k.press(mx, my); }
    @Override public void drag(int mx, int my) { k.move(mx, my); }
    @Override public void release() { k.release(k.mx, k.my); }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        k.scroll(delta);
        return true;
    }

    @Override public boolean key(int key, int mods) { return k.key(key); }
    @Override public boolean typed(char c) { return k.typed(c); }
    @Override public boolean back() { return k.back(); }

    /** Для проверки в игре. */
    Koto koto() {
        return k;
    }
}
