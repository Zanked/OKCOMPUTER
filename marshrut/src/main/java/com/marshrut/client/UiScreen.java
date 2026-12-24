package com.marshrut.client;

import com.marshrut.Marshrut;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;

/** Окно мода: своя рамка, кнопки-области, всплывающая строка. На маленьком экране окно уменьшается целиком. */
abstract class UiScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable act) {}

    protected final int w, h;
    protected int mx, my, accent = Ui.BLUE;
    private final List<Hit> hits = new ArrayList<>();
    private float k = 1;
    private double ox, oy;
    private String toast = "";
    private boolean good;
    private long toastAt = -10000;
    private final long openedAt = Util.getMillis();

    protected UiScreen(Component title, int w, int h) {
        super(title);
        this.w = w;
        this.h = h;
    }

    protected abstract void body(GuiGraphics g, float pt);

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float pt) { g.fill(0, 0, width, height, Ui.alpha(0x8A1A1822, (Util.getMillis() - openedAt) / 160F)); }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        renderBackground(g, mouseX, mouseY, pt);
        k = Math.min(1F, Math.min((width - 12) / (float) (w + 8), (height - 12) / (float) (h + 8)));
        float t = Math.min(1F, (Util.getMillis() - openedAt) / 160F), up = (1 - t) * (1 - t) * 14;      // окно чуть подъезжает снизу
        ox = Math.round((width - w * k) / 2);
        oy = Math.round((height - h * k) / 2);
        mx = (int) Math.floor((mouseX - ox) / k);
        my = (int) Math.floor((mouseY - oy) / k);
        hits.clear();
        g.pose().pushPose();
        g.pose().translate(ox, oy + up, 0);
        g.pose().scale(k, k, 1);
        Ui.rr(g, -4, -2, w + 8, h + 8, 7, 0x40000000);
        Ui.rr(g, -4, -4, w + 8, h + 8, 7, Ui.shade(accent, 0.28F));
        Ui.rr(g, -4, -4, w + 8, h + 6, 7, accent);
        Ui.rr(g, 0, 0, w, h, 4, Ui.BG);
        body(g, pt);
        toast(g);
        g.pose().popPose();
    }

    private void toast(GuiGraphics g) {
        long age = Util.getMillis() - toastAt;
        if (toast.isEmpty() || age > 2800) return;
        float a = Math.min(Math.min(1F, age / 150F), age > 2500 ? (2800 - age) / 300F : 1F);
        if (a < 0.03F) return;
        String s = Ui.fit(toast, w - 40);
        int tw = font.width(s) + 24, x = (w - tw) / 2, y = toastY();
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        Ui.rr(g, x, y, tw, 18, 4, Ui.alpha(Ui.DARK, a));
        Ui.rr(g, x + 7, y + 6, 6, 6, 3, Ui.alpha(good ? 0xFF7ED08A : 0xFFF07A6A, a));
        g.drawString(font, s, x + 18, y + 5, Ui.alpha(0xFFFFFFFF, Math.max(a, 0.05F)), false);
        g.pose().popPose();
    }

    /** Где всплывает строка: там, где не закроет кнопки. */
    protected int toastY() { return h - 24; }

    protected void say(String s, boolean good) {
        toast = s;
        this.good = good;
        toastAt = Util.getMillis();
    }

    protected boolean over(int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    protected void hit(int x, int y, int w, int h, Runnable act) { hits.add(new Hit(x, y, w, h, act)); }

    protected void tap(float pitch) { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(Marshrut.TAP.get(), pitch, 0.6F)); }

    protected void button(GuiGraphics g, int x, int y, int w, int h, String label, boolean on, boolean main, Runnable act) {
        boolean hv = on && over(x, y, w, h);
        int c = main ? Ui.AMBER : Ui.KEY;
        Ui.rr(g, x, y + 1, w, h, 4, !on ? Ui.LINE : Ui.shade(c, 0.2F));
        Ui.rr(g, x, y, w, h, 4, !on ? Ui.KEY : hv ? main ? Ui.shade(c, 0.07F) : Ui.KEY_HV : c);
        Ui.squeeze(g, label, x + w / 2, y + (h - 8) / 2, on ? Ui.INK : Ui.SUB, 1, w - 6);
        if (on) hit(x, y, w, h + 1, act);
    }

    protected void swatches(GuiGraphics g, int x, int y, int now, java.util.function.IntConsumer pick) {
        for (int i = 0; i < Marshrut.COLORS.length; i++) {
            int cx = x + i * 21, c = 0xFF000000 | Marshrut.color(i), n = i;
            if (i == now) Ui.rr(g, cx - 2, y - 2, 20, 20, 5, Ui.INK);
            Ui.rr(g, cx, y, 16, 16, 4, over(cx, y, 16, 16) ? Ui.shade(c, 0.1F) : c);
            g.fill(cx + 3, y + 2, cx + 13, y + 3, 0x66FFFFFF);
            hit(cx - 2, y - 2, 20, 20, () -> { tap(1.2F + n * 0.05F); pick.accept(n); });
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int b) {
        int px = (int) Math.floor((x - ox) / k), py = (int) Math.floor((y - oy) / k);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit t = hits.get(i);
            if (px >= t.x && px < t.x + t.w && py >= t.y && py < t.y + t.h) {
                t.act.run();
                return true;
            }
        }
        return super.mouseClicked(x, y, b);
    }
}
