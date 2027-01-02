package com.cinematicspawn.client.ui;

import com.cinematicspawn.CinematicSpawn;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Окно из картинок. Всё рисуется и нажимается в одном месте: кнопка — это рисунок плюс вопрос «по ней щёлкнули?».
 * Точка окна всегда целая на экране, поэтому рисунки не мылятся при любом размере интерфейса.
 */
public abstract class Paper extends Screen {
    /** Размер экрана в точках окна. */
    public int W = 640, H = 360;
    public double mx, my;
    protected boolean clicked;
    private boolean pressed;
    private String tip;

    protected Paper() { super(Component.empty()); }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float pt) {}

    protected abstract void paint(GuiGraphics g, float pt);

    public static String tr(String key, Object... a) { return I18n.get(key, a); }
    public static void sound(String s, float pitch) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(CinematicSpawn.sound(s), pitch, 0.5F)); }

    /** Сколько точек экрана в одной точке окна. */
    public static double pixel() {
        var win = Minecraft.getInstance().getWindow();
        double s = Math.min(win.getWidth() / 612.0, win.getHeight() / 330.0);
        return s >= 1 ? Math.floor(s) : Math.max(0.05, s);
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float pt) {
        var win = Minecraft.getInstance().getWindow();
        double pw = win.getWidth(), ph = win.getHeight(), s = pixel();
        float k = (float) (s / win.getGuiScale());
        W = Mth.ceil(pw / s);
        H = Mth.ceil(ph / s);
        mx = minecraft.mouseHandler.xpos() * pw / win.getScreenWidth() / s;
        my = minecraft.mouseHandler.ypos() * ph / win.getScreenHeight() / s;
        clicked = pressed;
        pressed = false;
        tip = null;
        g.pose().pushPose();
        g.pose().scale(k, k, 1);
        paint(g, pt);
        if (tip != null) {
            List<String> l = Ink.wrap(tip, 190);
            int w = 0;
            for (String t : l) w = Math.max(w, Ink.width(t));
            int hh = l.size() * 13 + 7, tx = (int) Math.min(mx + 10, W - w - 16), ty = (int) Math.min(my + 8, H - hh - 4);
            g.pose().translate(0, 0, 300);
            Ink.pic(g, "btn_hot", tx, ty, w + 12, hh);
            for (int i = 0; i < l.size(); i++) Ink.text(g, l.get(i), tx + 6, ty + 5 + i * 13, Ink.INK, 0);
        }
        g.pose().popPose();
    }

    public boolean over(double x, double y, double w, double h) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    public boolean tap(double x, double y, double w, double h) { return clicked && over(x, y, w, h); }
    public void tip(String s, double x, double y, double w, double h) { if (over(x, y, w, h)) tip = s; }

    @Override
    public boolean mouseClicked(double x, double y, int b) {
        if (b == 0) pressed = true;
        return true;
    }

    public boolean btn(GuiGraphics g, String s, int x, int y, int w, int h, boolean on) {
        boolean o = over(x, y, w, h);
        Ink.pic(g, on ? "btn_on" : o ? "btn_hot" : "btn", x, y, w, h);
        Ink.text(g, Ink.fit(s, w - 4), x + w / 2F, y + h / 2F - 4, on || !o ? Ink.INK : Ink.RED, 1);
        if (!tap(x, y, w, h)) return false;
        sound("tick", 1.1F);
        return true;
    }
}
