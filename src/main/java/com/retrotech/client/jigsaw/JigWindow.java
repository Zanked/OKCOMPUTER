package com.retrotech.client.jigsaw;

import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import net.minecraft.client.gui.GuiGraphics;

/** «Пазлы» в окне на компьютере. */
public final class JigWindow implements OsApp {
    private final Jig k = new Jig();
    private int w = 452, h = 272;

    @Override public String title() { return OsDraw.tr("os.retrotech.app.jigsaw"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 452; }
    @Override public int defaultHeight() { return 272; }
    @Override public int minWidth() { return 436; }
    @Override public int minHeight() { return 262; }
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

    @Override public boolean back() { return k.back(); }

    // ------------------------------------------------------------------ для проверки в настоящей игре (src/shots)
    void page(String p) {
        k.close();
        k.open();
        k.go(Jig.Page.valueOf(p));
    }

    void play(String pic, int size, int placed, int loose) {
        k.play(pic, JigSave.title(pic), size);
        k.table.demo(placed, loose, 5);
    }

    void scroll(int y) {
        k.scroll = k.target = y;
    }

    void murr() {
        k.table.steal();
    }

    void invite() {
        k.friends(k.table);
    }

    boolean joinFirst() {
        k.go(Jig.Page.FRIENDS);
        JigNet.list();
        if (JigNet.rooms().isEmpty()) return false;
        JigNet.join(JigNet.rooms().get(0).id());
        return true;
    }

    /** Поставить на место один кусочек так, как это сделала бы рука. */
    boolean step() {
        return k.table != null && k.table.step();
    }

    /** Повесить собранное. */
    void hang() {
        k.table.hang();
    }

    String state() {
        return k.table == null ? "page " + k.page : "table " + k.table.b.placed() + "/" + k.table.b.n + " ready " + k.table.ready() + " net " + k.table.net + " who " + k.table.who.size();
    }
}
