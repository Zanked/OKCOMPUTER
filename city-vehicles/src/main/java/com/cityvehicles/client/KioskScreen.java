package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.money.Money;
import com.cityvehicles.net.Net;
import com.cityvehicles.world.Kiosks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Билетный автомат. Это не окно: камера встаёт перед терминалом ({@link KioskCam}), а интерфейс рисуется прямо на его стекле.
 * Сверху живая схема маршрутов, под ней остановки, внизу количество и оплата.
 */
public class KioskScreen extends UiScreen {
    protected static final int W = KioskLayer.W;
    private static final int ROW = 24;
    protected Net.KioskState st;
    protected int sel = -1, qty = 1, top;
    private String toast = "";
    private boolean good, closing, hidden;
    private long toastAt = -10000;

    public KioskScreen(Net.KioskState st) { this(st, "gui.city_vehicles.kiosk", KioskLayer.BUS_H); }

    /** Чем автомат метро отличается от автобусного: экран выше, свой цвет, значок и слова. */
    protected boolean metro() { return false; }
    protected int band() { return 0xFF5EA0D6; }
    protected int mapH() { return 56; }
    protected int rows() { return 3; }
    protected String key(String k) { return "gui.city_vehicles." + k; }
    protected void icon(GuiGraphics g, int x, int y, int color) { Ui.bus(g, x, y, color, 1); }

    protected KioskScreen(Net.KioskState st, String title, int h) {
        super(Component.translatable(title), W, h);
        this.st = st;
        if (!st.dests().isEmpty()) sel = 0;
    }

    public int w() { return w; }
    public int h() { return h; }
    public int picked() { return sel; }
    public int count() { return st.dests().size(); }
    public boolean at(BlockPos p) { return st.pos().equals(p); }

    public void update(Net.KioskState s) {
        int id = sel >= 0 && sel < st.dests().size() ? st.dests().get(sel).id() : 0;
        st = s;
        sel = s.dests().isEmpty() ? -1 : 0;
        for (int i = 0; i < s.dests().size(); i++) if (s.dests().get(i).id() == id) sel = i;
        switch (s.result()) {
            case Net.K_BOUGHT -> {
                say(Ui.tr(key(s.arg() > 1 ? "bought.many" : "bought")), true);
                qty = 1;
                KioskCam.peek();
            }
            case Net.K_POOR -> say(Ui.tr("gui.city_vehicles.poor"), false);
            case Net.K_GONE -> say(Ui.tr("gui.city_vehicles.gone"), false);
            default -> { }
        }
    }

    // ================================================================ жизнь экрана
    @Override
    public void tick() {
        if (closing) {
            if (!KioskCam.active()) minecraft.setScreen(null);
            return;
        }
        if (minecraft.player == null || !(minecraft.level.getBlockState(st.pos()).getBlock() instanceof com.cityvehicles.block.KioskBlock)
                || minecraft.player.distanceToSqr(Vec3.atCenterOf(st.pos())) > 81) onClose();
    }

    /** Сначала отъезжает камера, потом возвращается управление. */
    @Override
    public void onClose() {
        if (closing) return;
        closing = true;
        cursor(false);
        KioskCam.close();
    }

    @Override
    public void removed() {
        cursor(false);
        KioskCam.close();
    }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float pt) {}
    @Override public void render(GuiGraphics g, int x, int y, float pt) {}

    /** Рисует интерфейс в кадр стекла (каждый кадр, до мира). */
    void renderLayer(float pt) {
        var win = minecraft.getWindow();
        double[] m = KioskCam.arrived() ? KioskCam.map(minecraft.mouseHandler.xpos() * win.getGuiScaledWidth() / Math.max(1, win.getScreenWidth()), minecraft.mouseHandler.ypos() * win.getGuiScaledHeight() / Math.max(1, win.getScreenHeight())) : null;
        mx = m == null ? -99 : (int) (m[0] * w);
        my = m == null ? -99 : (int) (m[1] * h);
        cursor(m != null);
        KioskLayer l = KioskLayer.of(metro());
        GuiGraphics g = l.begin();
        try {
            g.fill(0, 0, w, h, Ui.BG);
            paint(g, pt);
            note(g);
            if (m != null) arrow(g, mx, my);
        } finally {
            l.end(g);
        }
    }

    /** Над стеклом обычный курсор спрятан: стрелка нарисована на самом экране. */
    private void cursor(boolean hide) {
        if (hide == hidden) return;
        hidden = hide;
        GLFW.glfwSetInputMode(minecraft.getWindow().getWindow(), GLFW.GLFW_CURSOR, hide ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
    }

    private static final String[] ARROW = {"X", "XX", "XoX", "XooX", "XoooX", "XooooX", "XoooooX", "XooooXXX", "XoXoX", "XX XoX", "X  XoX", "    XX"};

    private static void arrow(GuiGraphics g, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        for (int r = 0; r < ARROW.length; r++) for (int c = 0; c < ARROW[r].length(); c++) {
            char ch = ARROW[r].charAt(c);
            if (ch != ' ') g.fill(x + c, y + r, x + c + 1, y + r + 1, ch == 'X' ? Ui.WHITE : Ui.INK);
        }
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double x, double y, int b) {
        double[] m = b == 0 && !closing && KioskCam.arrived() ? KioskCam.map(x, y) : null;
        if (m != null) press((int) (m[0] * w), (int) (m[1] * h));
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        top -= (int) Math.signum(dy);
        return true;
    }

    @Override
    protected void say(String s, boolean good) {
        toast = s;
        this.good = good;
        toastAt = Util.getMillis();
    }

    /** Ответ терминала: плашка внизу схемы, длинный — в две строки. */
    private void note(GuiGraphics g) {
        long age = Util.getMillis() - toastAt;
        if (toast.isEmpty() || age > 3600) return;
        float a = Math.min(Math.min(1F, age / 150F), age > 3300 ? (3600 - age) / 300F : 1F);
        if (a < 0.05F) return;
        var l = font.split(FormattedText.of(toast), w - 46);
        int n = Math.min(2, l.size()), nh = n * 10 + 8, y = 24 + mapH() - nh - 3;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        Ui.rr(g, 10, y + 1, w - 20, nh, 7, Ui.alpha(0x40000000, a));
        Ui.rr(g, 10, y, w - 20, nh, 7, Ui.alpha(Ui.DARK, a));
        Ui.rr(g, 17, y + nh / 2 - 3, 6, 6, 3, Ui.alpha(good ? 0xFF34C759 : 0xFFFF6961, a));
        for (int i = 0; i < n; i++) g.drawString(font, l.get(i), 29, y + 5 + i * 10, Ui.alpha(0xFFFFFFFF, a), false);
        g.pose().popPose();
    }

    static String price(long v, boolean cash) {
        if (!cash) return String.valueOf(v);
        return v % 100 == 0 ? "$" + v / 100 : String.format(Locale.ROOT, "$%d.%02d", v / 100, v % 100);
    }

    /** Цена с изумрудом, если мода на деньги нет; ширина занятого места. */
    private int cost(GuiGraphics g, long v, int right, int y, int color) {
        if (st.free()) {
            Ui.txt(g, Ui.tr("gui.city_vehicles.free"), right, y, Ui.GOOD, 2, 60);
            return Math.min(60, font.width(Ui.tr("gui.city_vehicles.free")));
        }
        String s = price(v, st.cash());
        int w = font.width(s);
        g.drawString(font, s, right - w - (st.cash() ? 0 : 9), y, color, false);
        if (st.cash()) return w;
        gem(g, right - 7, y);
        return w + 9;
    }

    private static void gem(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 5, y + 8, 0xFF1F8E46);
        g.fill(x, y + 1, x + 6, y + 7, 0xFF1F8E46);
        g.fill(x + 1, y + 1, x + 5, y + 7, 0xFF41D97A);
        g.fill(x + 2, y + 2, x + 4, y + 5, 0xFFB7F5CB);
    }

    @Override
    protected void body(GuiGraphics g, float pt) {
        g.fill(0, 0, w, 20, band());
        icon(g, 7, 5, CityVehicles.COLORS[metro() ? 1 : 0]);
        Ui.head(g, title.getString(), 35, 6, Ui.WHITE, 0, w - 60);
        boolean x = over(w - 20, 0, 20, 20);
        Ui.rr(g, w - 17, 3, 14, 14, 7, x ? 0x66FFFFFF : 0x40FFFFFF);
        for (int i = 0; i < 6; i++) {
            g.fill(w - 13 + i, 7 + i, w - 12 + i, 8 + i, Ui.WHITE);
            g.fill(w - 8 - i, 7 + i, w - 7 - i, 8 + i, Ui.WHITE);
        }
        hit(w - 22, 0, 22, 20, () -> { tap(0.9F); onClose(); });
        if (st.from() == 0) {
            empty(g, key("nostop"));
            return;
        }
        if (st.dests().isEmpty()) {
            empty(g, key("noroute"));
            return;
        }
        map(g, 6, 24, w - 12, mapH());
        list(g, 6, 28 + mapH());
        foot(g, h - 62);
    }

    private void empty(GuiGraphics g, String key) {
        int y = (h - 160) / 2 + 4;
        icon(g, w / 2 - 11, y, 0xC9C9CE);
        Ui.head(g, Ui.tr(key), w / 2, y + 18, Ui.INK, 1, w - 12);
        for (int i = 1; i <= 3; i++) {
            int ry = y + 38 + (i - 1) * 34;
            var l = font.split(FormattedText.of(Ui.tr(key + "." + i)), w - 48);
            Ui.rr(g, 8, ry, w - 16, 30, 7, Ui.KEY);
            Ui.rr(g, 14, ry + 8, 14, 14, 7, tint);
            Ui.head(g, String.valueOf(i), 22, ry + 11, Ui.WHITE, 1, 12);
            for (int k = 0; k < Math.min(2, l.size()); k++) g.drawString(font, l.get(k), 35, ry + (l.size() > 1 ? 6 : 11) + k * 10, Ui.INK, false);
        }
    }

    private static void dash(GuiGraphics g, float x0, float y0, float x1, float y1, int r, int c) {
        float dx = x1 - x0, dy = y1 - y0;
        int n = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy))));
        for (int i = 0; i <= n; i++) {
            int x = Math.round(x0 + dx * i / n), y = Math.round(y0 + dy * i / n);
            g.fill(x - r, y - r, x + r + 1, y + r + 1, c);
        }
    }

    /** Схема: остановки там, где они стоят в мире, путь до выбранной — ярко, по нему едет автобус. */
    protected void map(GuiGraphics g, int x, int y, int w, int h) {
        Ui.rr(g, x, y, w, h, 7, Ui.KEY);
        for (int i = 1; i < 6; i++) g.fill(x + 4, y + i * h / 6, x + w - 4, y + i * h / 6 + 1, 0xFFE8E8EE);
        for (int i = 1; i < 8; i++) g.fill(x + i * w / 8, y + 4, x + i * w / 8 + 1, y + h - 4, 0xFFE8E8EE);
        float x0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, z0 = x0, z1 = x1;
        for (Net.Dot d : st.dots()) {
            x0 = Math.min(x0, d.x());
            x1 = Math.max(x1, d.x());
            z0 = Math.min(z0, d.z());
            z1 = Math.max(z1, d.z());
        }
        boolean lie = z1 - z0 > x1 - x0;                                      // экран низкий: дорогу с севера на юг кладём набок, иначе она сожмётся в точку
        float along = lie ? z1 - z0 : x1 - x0, across = lie ? x1 - x0 : z1 - z0, s = Math.min((w - 40) / Math.max(1F, along), (h - 34) / Math.max(1F, across));
        Map<Integer, float[]> at = new HashMap<>();
        for (Net.Dot d : st.dots()) {
            float a = d.x() - (x0 + x1) / 2, b = d.z() - (z0 + z1) / 2;
            at.put(d.id(), new float[]{x + w / 2F + (lie ? b : a) * s, y + h / 2F + (lie ? -a : b) * s});
        }
        for (Net.Wire v : st.wires()) {
            float[] a = at.get(v.a()), b = at.get(v.b());
            if (a != null && b != null) dash(g, a[0], a[1], b[0], b[1], 1, Ui.mix(Ui.KEY, CityVehicles.color(v.color()), 0.55F));
        }
        Kiosks.Dest d = sel >= 0 ? st.dests().get(sel) : null;
        if (d != null) {
            List<Integer> path = d.path();
            float total = 0;
            for (int i = 1; i < path.size(); i++) {
                float[] a = at.get(path.get(i - 1)), b = at.get(path.get(i));
                if (a == null || b == null) continue;
                dash(g, a[0], a[1], b[0], b[1], 2, Ui.DARK);
                total += (float) Math.hypot(b[0] - a[0], b[1] - a[1]);
            }
            for (int i = 1; i < path.size(); i++) {
                float[] a = at.get(path.get(i - 1)), b = at.get(path.get(i));
                if (a != null && b != null) dash(g, a[0], a[1], b[0], b[1], 1, 0xFF000000 | CityVehicles.color(d.color()));
            }
            dots(g, at);
            float go = (Util.getMillis() % 100000) / 1000F * 26 % (total + 24);
            for (int i = 1; i < path.size() && go >= 0; i++) {
                float[] a = at.get(path.get(i - 1)), b = at.get(path.get(i));
                if (a == null || b == null) continue;
                float l = (float) Math.hypot(b[0] - a[0], b[1] - a[1]);
                if (go <= l) {
                    float t = l < 0.01F ? 0 : go / l;
                    int bx = Math.round(Mth.lerp(t, a[0], b[0])) - Ui.BUS_W / 2, by = Math.round(Mth.lerp(t, a[1], b[1])) - 12;
                    Ui.bus(g, Mth.clamp(bx, x + 1, x + w - Ui.BUS_W - 1), Math.max(y + 1, by), CityVehicles.color(d.color()), 1);
                }
                go -= l;
            }
        } else dots(g, at);
        List<int[]> busy = new ArrayList<>();                                // подписи не ложатся ни на точки пути, ни друг на друга
        for (int id : d == null ? List.of(st.from()) : d.path()) if (at.get(id) instanceof float[] p) busy.add(new int[]{Math.round(p[0]) - 5, Math.round(p[1]) - 5, 11, 11});
        if (d != null) label(g, at.get(d.id()), d.name(), x, y, w, h, busy);
        label(g, at.get(st.from()), st.fromName(), x, y, w, h, busy);
    }

    private void dots(GuiGraphics g, Map<Integer, float[]> at) {
        for (Net.Dot q : st.dots()) {
            float[] p = at.get(q.id());
            int px = Math.round(p[0]), py = Math.round(p[1]);
            Ui.rr(g, px - 4, py - 4, 9, 9, 3, Ui.DARK);
            Ui.rr(g, px - 2, py - 2, 5, 5, 1, q.id() == st.from() ? Ui.AMBER : Ui.WHITE);
        }
    }

    /** Подпись рядом с точкой: снизу, сверху, справа или слева — где свободно; за край схемы не вылезает. */
    private void label(GuiGraphics g, float[] p, String s, int x, int y, int w, int h, List<int[]> busy) {
        if (p == null) return;
        s = Ui.fit(s, w - 14);
        int tw = font.width(s) + 6, px = Math.round(p[0]), py = Math.round(p[1]), least = Integer.MAX_VALUE;
        int[] best = null;
        int[][] at = {{px - tw / 2, py + 7}, {px - tw / 2, py - 17}, {px + 7, py - 5}, {px - 6 - tw, py - 5}, {px + 7, py + 7}, {px - 6 - tw, py + 7}, {px + 7, py - 17}, {px - 6 - tw, py - 17}, {px - tw / 2, py + 19}, {px - tw / 2, py - 29}};
        for (int[] q : at) {
            int lx = Mth.clamp(q[0], x + 3, x + w - tw - 3), ly = Mth.clamp(q[1], y + 3, y + h - 14), over = 0;
            for (int[] r : busy) over += Math.max(0, Math.min(lx + tw + 1, r[0] + r[2]) - Math.max(lx - 1, r[0])) * Math.max(0, Math.min(ly + 12, r[1] + r[3]) - Math.max(ly - 1, r[1]));
            if (over >= least) continue;
            least = over;
            best = new int[]{lx, ly, tw, 11};
        }
        busy.add(best);
        g.pose().pushPose();
        g.pose().translate(0, 0, 10);
        Ui.rr(g, best[0], best[1], tw, 11, 3, 0xF2FFFFFF);
        g.drawString(font, s, best[0] + 3, best[1] + 2, Ui.INK, false);
        g.pose().popPose();
    }

    private void list(GuiGraphics g, int x, int y) {
        int n = st.dests().size(), rows = rows();
        top = Mth.clamp(top, 0, Math.max(0, n - rows));
        int lw = w - x * 2 - (n > rows ? 5 : 0);
        for (int i = top; i < Math.min(n, top + rows); i++) {
            Kiosks.Dest d = st.dests().get(i);
            int ry = y + (i - top) * ROW, k = i;
            boolean on = i == sel, hv = over(x, ry, lw, ROW - 2);
            if (on) Ui.rr(g, x - 1, ry - 1, lw + 2, ROW, 7, tint);
            Ui.rr(g, x, ry, lw, ROW - 2, 6, on ? Ui.WHITE : hv ? Ui.KEY_HV : Ui.KEY);
            int cw = Ui.chip(g, x + 4, ry + 5, d.number(), CityVehicles.color(d.color())), pw = cost(g, d.price(), x + lw - 6, ry + 7, Ui.INK);
            Ui.squeeze(g, d.name(), x + 8 + cw, ry + 2, Ui.INK, 0, lw - cw - pw - 20);
            Ui.squeeze(g, Ui.tr("gui.city_vehicles.trip", d.blocks(), Ui.time(d.seconds())), x + 8 + cw, ry + 12, Ui.SUB, 0, lw - cw - pw - 20);
            hit(x, ry, lw, ROW - 1, () -> { sel = k; tap(1.3F); });
        }
        if (n > rows) {
            int bh = rows * ROW - 2, th = Math.max(12, bh * rows / n), ty = y + (bh - th) * top / (n - rows);
            Ui.rr(g, x + lw + 3, ty, 3, th, 1, 0xFFC7C7CC);
        }
    }

    /** Низ: сколько билетов, итог и чем платить. */
    private void foot(GuiGraphics g, int y) {
        g.fill(6, y, w - 6, y + 1, Ui.LINE);
        Kiosks.Dest d = st.dests().get(Math.max(0, sel));
        step(g, 6, y + 7, "-", qty > 1, () -> qty--);
        Ui.head(g, String.valueOf(qty), 34, y + 11, Ui.INK, 1, 20);
        step(g, 46, y + 7, "+", qty < Kiosks.MAX_QTY, () -> qty++);
        long sum = d.price() * qty;
        int cw = cost(g, sum, w - 8, y + 11, Ui.INK);
        Ui.txt(g, Ui.tr("gui.city_vehicles.total"), w - 13 - cw, y + 11, Ui.SUB, 2, 60);
        int by = y + 27, half = (w - 16) / 2;
        String purse;
        if (st.free()) {
            button(g, 6, by, w - 12, 20, Ui.tr("gui.city_vehicles.take"), true, true, () -> buy(d, Money.FREE));
            purse = Ui.tr("gui.city_vehicles.creative");
        } else if (!st.cash()) {
            button(g, 6, by, w - 12, 20, Ui.tr("gui.city_vehicles.buy"), st.wallet() >= sum, true, () -> buy(d, Money.EMERALD));
            purse = "";
            String n = String.valueOf(st.wallet());
            int nw = font.width(n) + 9;
            Ui.txt(g, n, (w - nw) / 2, y + 51, Ui.SUB, 0, 60);
            gem(g, (w - nw) / 2 + nw - 6, y + 51);
        } else {
            button(g, 6, by, half, 20, Ui.tr("gui.city_vehicles.pay.card"), st.card() >= sum, true, () -> buy(d, Money.CARD));
            button(g, w - 6 - half, by, half, 20, Ui.tr("gui.city_vehicles.pay.cash"), st.wallet() >= sum, st.card() < sum, () -> buy(d, Money.CASH));
            Ui.squeeze(g, st.card() >= 0 ? price(st.card(), true) : Ui.tr("gui.city_vehicles.nocard"), 6 + half / 2, y + 51, Ui.SUB, 1, half);
            Ui.squeeze(g, price(st.wallet(), true), w - 6 - half / 2, y + 51, Ui.SUB, 1, half);
            return;
        }
        Ui.squeeze(g, purse, w / 2, y + 51, Ui.SUB, 1, w - 12);
    }

    private void step(GuiGraphics g, int x, int y, String s, boolean on, Runnable act) { button(g, x, y, 16, 16, s, on, false, () -> { tap(1.5F); act.run(); }); }

    private void buy(Kiosks.Dest d, int pay) {
        tap(1F);
        PacketDistributor.sendToServer(new Net.Buy(st.pos(), d.id(), qty, pay));
    }
}
