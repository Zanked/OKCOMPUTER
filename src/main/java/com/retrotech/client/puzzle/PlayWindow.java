package com.retrotech.client.puzzle;

import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import net.minecraft.client.gui.GuiGraphics;

/** Окно простой игры на компьютере; сама игра — {@link Play}. */
public final class PlayWindow implements OsApp {
    static final int W = 436, H = 262;
    final Play play;
    private int w = W, h = H, mx, my;

    private PlayWindow(Play p) {
        play = p;
    }

    public static PlayWindow tiles() {
        return new PlayWindow(Tiles.get());
    }

    public static PlayWindow sweets() {
        return new PlayWindow(Sweets.get());
    }

    public static PlayWindow cards() {
        return new PlayWindow(Cards.get());
    }

    @Override public String title() { return OsDraw.tr("os.retrotech.app." + play.id); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return W; }
    @Override public int defaultHeight() { return H; }
    @Override public int minWidth() { return 424; }
    @Override public int minHeight() { return 256; }

    @Override
    public void opened() {
        play.show();
    }

    @Override
    public void closed() {
        play.hide();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        play.render(g, w, h, mx, my, false);
    }

    @Override
    public boolean click(int mx, int my) {
        this.mx = mx;
        this.my = my;
        return play.press(mx, my);
    }

    @Override
    public boolean rightClick(int mx, int my) {
        return play.right(mx, my);
    }

    @Override
    public void drag(int mx, int my) {
        this.mx = mx;
        this.my = my;
        play.move(mx, my);
    }

    @Override
    public void release() {
        play.release(mx, my);
    }

    @Override
    public boolean grabbing() {
        return play.holding();
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        play.scrolled(delta);
        return true;
    }

    @Override
    public boolean key(int key, int mods) {
        return play.key(key, mods);
    }

    @Override
    public boolean ownSounds() {
        return true;
    }

    @Override
    public boolean back() {
        return play.back();
    }
}
