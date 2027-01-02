package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;

/** Окно мода, как на компьютере: белое, с полосой заголовка и тремя кружками (красный закрывает), кнопки-области, всплывающая строка. На маленьком экране окно уменьшается целиком. */
abstract class UiScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable act) {}

    protected final int w, h;
    protected int mx, my, tint = Ui.BLUE;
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

    /** Высота полосы заголовка и значок перед названием. */
    protected int bar() { return 20; }
    protected void emblem(GuiGraphics g, int x, int y) {}
    protected boolean hasEmblem() { return false; }

    /** Содержимое без рамки — для экрана, который нарисован прямо на модели. */
    protected final void paint(GuiGraphics g, float pt) {
        hits.clear();
        body(g, pt);
    }

    private void chrome(GuiGraphics g) {
        int b = bar(), y = b / 2 - 4;
        for (int i = 6; i > 0; i--) Ui.rr(g, -i, -i + 3, w + i * 2, h + i * 2, 8 + i, 0x0B000000);
        Ui.rr(g, 0, 0, w, h, 8, Ui.BAR);
        Ui.rr(g, 0, b, w, h - b, 8, Ui.BG);
        g.fill(0, b, w, b + 8, Ui.BG);
        g.fill(0, b, w, b + 1, Ui.LINE);
        boolean over = over(6, 0, 34, b);
        int[] c = {0xFFFF5F57, 0xFFFEBC2E, 0xFF28C840};
        for (int i = 0; i < 3; i++) Ui.rr(g, 8 + i * 11, y, 8, 8, 4, c[i]);
        if (over) for (int i = 0; i < 4; i++) {
            g.fill(10 + i, y + 2 + i, 11 + i, y + 3 + i, 0x99000000);
            g.fill(13 - i, y + 2 + i, 14 - i, y + 3 + i, 0x99000000);
        }
        hit(6, 0, 12, b, () -> { tap(0.9F); onClose(); });
    }

    /** Название по центру полосы, значок — перед ним. */
    protected void heading(GuiGraphics g) {
        int e = hasEmblem() ? Ui.BUS_W + 6 : 0, tw = Math.min(w - 90 - e, font.width(Ui.bold(title.getString()))), x = (w - tw - e) / 2;
        if (e > 0) emblem(g, x, bar() / 2 - 5);
        Ui.head(g, title.getString(), x + e, bar() / 2 - 4, Ui.INK, 0, w - 90 - e);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float pt) { g.fill(0, 0, width, height, Ui.alpha(0x73000000, (Util.getMillis() - openedAt) / 160F)); }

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
        chrome(g);
        heading(g);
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
        Ui.rr(g, x, y + 1, tw, 18, 9, Ui.alpha(0x40000000, a));
        Ui.rr(g, x, y, tw, 18, 9, Ui.alpha(Ui.DARK, a));
        Ui.rr(g, x + 7, y + 6, 6, 6, 3, Ui.alpha(good ? 0xFF34C759 : 0xFFFF6961, a));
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

    protected void tap(float pitch) { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(CityVehicles.TAP.get(), pitch, 0.6F)); }

    protected void button(GuiGraphics g, int x, int y, int w, int h, String label, boolean on, boolean main, Runnable act) {
        boolean hv = on && over(x, y, w, h);
        int c = main ? tint : Ui.KEY_HV, r = Math.min(h / 2, 7);
        Ui.rr(g, x, y, w, h, r, !on ? Ui.KEY : hv ? Ui.shade(c, 0.08F) : c);
        if (on && main) Ui.head(g, label, x + w / 2, y + (h - 8) / 2 + (h % 2 == 0 ? 0 : 1), Ui.WHITE, 1, w - 4);
        else Ui.squeeze(g, label, x + w / 2, y + (h - 8) / 2 + (h % 2 == 0 ? 0 : 1), on ? Ui.INK : 0xFFA1A1A6, 1, w - 6);
        if (on) hit(x, y, w, h + 1, act);
    }

    protected void swatches(GuiGraphics g, int x, int y, int now, java.util.function.IntConsumer pick) {
        for (int i = 0; i < CityVehicles.COLORS.length; i++) {
            int cx = x + i * 21, c = 0xFF000000 | CityVehicles.color(i), n = i;
            if (i == now) {
                Ui.rr(g, cx - 2, y - 2, 20, 20, 10, Ui.BLUE);
                Ui.rr(g, cx - 1, y - 1, 18, 18, 9, Ui.BG);
            }
            Ui.rr(g, cx, y, 16, 16, 8, over(cx, y, 16, 16) ? Ui.shade(c, 0.1F) : c);
            hit(cx - 2, y - 2, 20, 20, () -> { tap(1.2F + n * 0.05F); pick.accept(n); });
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int b) {
        return press((int) Math.floor((x - ox) / k), (int) Math.floor((y - oy) / k)) || super.mouseClicked(x, y, b);
    }

    /** Нажатие в точку самого интерфейса. */
    protected final boolean press(int px, int py) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit t = hits.get(i);
            if (px >= t.x && px < t.x + t.w && py >= t.y && py < t.y + t.h) {
                t.act.run();
                return true;
            }
        }
        return false;
    }
}
