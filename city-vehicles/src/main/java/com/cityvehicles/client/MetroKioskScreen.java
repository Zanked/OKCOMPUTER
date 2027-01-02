package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.net.Net;
import com.cityvehicles.world.Kiosks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Экран терминала метро: сверху схема линии станция за станцией, по ней едет поезд до выбранной. */
public final class MetroKioskScreen extends KioskScreen {
    private static final int SHOW = 6;

    public MetroKioskScreen(Net.KioskState st) {
        super(st, "gui.city_vehicles.metro", KioskLayer.METRO_H);
        tint = 0xFF12A08C;
    }

    @Override protected boolean metro() { return true; }
    @Override protected int band() { return 0xFF40B0AC; }
    @Override protected int mapH() { return 94; }
    @Override protected int rows() { return 4; }
    @Override protected String key(String k) { return "gui.city_vehicles.metro." + k; }
    @Override protected void icon(GuiGraphics g, int x, int y, int color) { Ui.train(g, x, y, color, 1); }

    private String name(int id) {
        if (id == st.from()) return st.fromName();
        for (Kiosks.Dest d : st.dests()) if (d.id() == id) return d.name();
        return "";
    }

    private int color(int a, int b, int or) {
        for (Net.Wire w : st.wires()) if (w.a() == a && w.b() == b || w.a() == b && w.b() == a) return 0xFF000000 | CityVehicles.color(w.color());
        return or;
    }

    @Override
    protected void map(GuiGraphics g, int x, int y, int w, int h) {
        Ui.rr(g, x, y, w, h, 7, Ui.KEY);
        if (sel < 0 || sel >= st.dests().size()) return;
        Kiosks.Dest d = st.dests().get(sel);
        List<Integer> path = d.path(), show = new ArrayList<>();             // длинный путь: начало, «ещё столько-то», конец
        int gap = path.size() > SHOW ? path.size() - SHOW + 1 : 0;
        for (int i = 0; i < path.size(); i++) if (gap == 0 || i < SHOW - 2 || i == path.size() - 1) show.add(i);
        if (gap > 0) show.add(SHOW - 2, -1);
        int n = show.size(), lx = x + 17, base = 0xFF000000 | CityVehicles.color(d.color());
        float step = Math.min(26, (h - 26) / (float) Math.max(1, n - 1)), y0 = y + (h - step * (n - 1)) / 2F;
        for (int i = 1; i < n; i++) {
            int ya = Math.round(y0 + step * (i - 1)), yb = Math.round(y0 + step * i), a = show.get(i - 1), b = show.get(i);
            int c = a < 0 || b < 0 ? base : color(path.get(a), path.get(b), base);
            if (a < 0 || b < 0) for (int q = ya; q < yb; q += 4) g.fill(lx - 2, q, lx + 2, Math.min(yb, q + 2), c);
            else g.fill(lx - 2, ya, lx + 2, yb, c);
        }
        for (int i = 0; i < n; i++) {
            int py = Math.round(y0 + step * i), k = show.get(i);
            if (k < 0) {
                Ui.squeeze(g, Ui.tr("gui.city_vehicles.metro.skip", gap), lx + 14, py - 4, Ui.SUB, 0, w - 38);
                continue;
            }
            boolean end = i == 0 || i == n - 1;
            int r = end ? 5 : 4;
            Ui.rr(g, lx - r, py - r, r * 2, r * 2, r, Ui.DARK);
            Ui.rr(g, lx - r + 1, py - r + 1, r * 2 - 2, r * 2 - 2, r - 1, i == 0 ? Ui.AMBER : Ui.WHITE);
            Ui.squeeze(g, name(path.get(k)), lx + 14, py - 4, end ? Ui.INK : Ui.SUB, 0, w - 38);
        }
        float t = Util.getMillis() % 100000 / 1000F * 16 % (step * (n - 1) + 22);      // поезд едет вниз по линии, на конечной ждёт
        int ty = Math.round(y0 + Math.min(t, step * (n - 1)));
        Ui.rr(g, lx - 5, ty - 6, 10, 13, 3, Ui.DARK);
        Ui.rr(g, lx - 4, ty - 5, 8, 11, 2, 0xFFFFFFFF);
        g.fill(lx - 4, ty - 2, lx + 4, ty + 3, base);
        g.fill(lx - 3, ty + 3, lx - 1, ty + 5, 0xFFFFC24A);
        g.fill(lx + 1, ty + 3, lx + 3, ty + 5, 0xFFFFC24A);
    }
}
