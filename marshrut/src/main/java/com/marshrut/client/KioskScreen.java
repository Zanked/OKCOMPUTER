package com.marshrut.client;

import com.marshrut.Marshrut;
import com.marshrut.money.Money;
import com.marshrut.net.Net;
import com.marshrut.world.Kiosks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Экран билетного автомата: слева живая схема маршрутов, справа остановки, внизу количество и оплата. */
public class KioskScreen extends UiScreen {
    private static final int W = 320, H = 204, ROWS = 4, ROW = 28;
    protected Net.KioskState st;
    protected int sel = -1, qty = 1, top;

    public KioskScreen(Net.KioskState st) { this(st, "gui.marshrut.kiosk"); }

    /** Чем автомат метро отличается от автобусного: цвет, значок и свои слова. */
    protected int theme() { return Ui.BLUE; }
    protected String key(String k) { return "gui.marshrut." + k; }
    protected void icon(GuiGraphics g, int x, int y, int color) { Ui.bus(g, x, y, color, 1); }

    protected KioskScreen(Net.KioskState st, String title) {
        super(Component.translatable(title), W, H);
        this.st = st;
        if (!st.dests().isEmpty()) sel = 0;
    }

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
            }
            case Net.K_POOR -> say(Ui.tr("gui.marshrut.poor"), false);
            case Net.K_GONE -> say(Ui.tr("gui.marshrut.gone"), false);
            default -> { }
        }
    }

    @Override
    public void tick() {
        if (minecraft.player == null || minecraft.player.distanceToSqr(Vec3.atCenterOf(st.pos())) > 81) onClose();
    }

    static String price(long v, boolean cash) {
        if (!cash) return String.valueOf(v);
        return v % 100 == 0 ? "$" + v / 100 : String.format(Locale.ROOT, "$%d.%02d", v / 100, v % 100);
    }

    /** Цена с изумрудом, если мода на деньги нет; ширина занятого места. */
    private int cost(GuiGraphics g, long v, int right, int y, int color) {
        if (st.free()) {
            Ui.txt(g, Ui.tr("gui.marshrut.free"), right, y, Ui.GOOD, 2, 60);
            return Math.min(60, font.width(Ui.tr("gui.marshrut.free")));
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
        accent = theme();
        Ui.rr(g, 0, 0, W, 26, 4, accent);
        g.fill(0, 20, W, 26, accent);
        g.fill(0, 26, W, 27, Ui.shade(accent, 0.22F));
        icon(g, 9, 8, Marshrut.COLORS[4]);
        String purse = st.free() ? Ui.tr("gui.marshrut.creative") : st.cash() ? Ui.tr("gui.marshrut.cash", price(st.wallet(), true)) : "";
        String card = !st.free() && st.cash() ? st.card() >= 0 ? Ui.tr("gui.marshrut.card", price(st.card(), true)) : Ui.tr("gui.marshrut.nocard") : "";
        int pw = Math.min(130, Math.max(font.width(purse), font.width(card)));
        if (!st.free() && !st.cash()) {
            String n = String.valueOf(st.wallet());
            Ui.txt(g, n, W - 18, 9, Ui.WHITE, 2, 60);
            gem(g, W - 15, 9);
            pw = font.width(n) + 12;
        } else if (card.isEmpty()) Ui.txt(g, purse, W - 9, 9, Ui.WHITE, 2, 130);
        else {
            Ui.txt(g, purse, W - 9, 4, Ui.WHITE, 2, 130);
            Ui.txt(g, card, W - 9, 14, 0xFFDCEBF7, 2, 130);
        }
        Ui.txt(g, title.getString(), 38, 9, Ui.WHITE, 0, W - 56 - pw);
        if (st.from() == 0) {
            empty(g, key("nostop"));
            return;
        }
        if (st.dests().isEmpty()) {
            empty(g, key("noroute"));
            return;
        }
        map(g, 8, 34, 146, 108);
        list(g, 162, 34);
        foot(g);
    }

    @Override protected int toastY() { return 129; }

    private void empty(GuiGraphics g, String key) {
        icon(g, W / 2 - 11, 52, 0xC9C2B4);
        Ui.wrap(g, Ui.tr(key), W / 2, 74, W - 60, Ui.INK, 1, 2);
        for (int i = 1; i <= 3; i++) {
            int y = 102 + (i - 1) * 24;
            Ui.rr(g, 34, y, W - 68, 21, 4, Ui.KEY);
            Ui.rr(g, 38, y + 4, 13, 13, 6, accent);
            Ui.txt(g, String.valueOf(i), 45, y + 7, Ui.WHITE, 1, 12);
            Ui.squeeze(g, Ui.tr(key + "." + i), 57, y + 7, Ui.INK, 0, W - 98);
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
        Ui.rr(g, x, y, w, h, 5, 0xFFE3ECE6);
        for (int i = 1; i < 6; i++) g.fill(x + 4, y + i * h / 6, x + w - 4, y + i * h / 6 + 1, 0xFFD8E4DD);
        for (int i = 1; i < 8; i++) g.fill(x + i * w / 8, y + 4, x + i * w / 8 + 1, y + h - 4, 0xFFD8E4DD);
        float x0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, z0 = x0, z1 = x1;
        for (Net.Dot d : st.dots()) {
            x0 = Math.min(x0, d.x());
            x1 = Math.max(x1, d.x());
            z0 = Math.min(z0, d.z());
            z1 = Math.max(z1, d.z());
        }
        float s = Math.min((w - 40) / Math.max(1F, x1 - x0), (h - 44) / Math.max(1F, z1 - z0));
        Map<Integer, float[]> at = new HashMap<>();
        for (Net.Dot d : st.dots()) at.put(d.id(), new float[]{x + w / 2F + (d.x() - (x0 + x1) / 2) * s, y + h / 2F + (d.z() - (z0 + z1) / 2) * s});
        for (Net.Wire v : st.wires()) {
            float[] a = at.get(v.a()), b = at.get(v.b());
            if (a != null && b != null) dash(g, a[0], a[1], b[0], b[1], 1, Ui.mix(0xFFE3ECE6, Marshrut.color(v.color()), 0.55F));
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
                if (a != null && b != null) dash(g, a[0], a[1], b[0], b[1], 1, 0xFF000000 | Marshrut.color(d.color()));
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
                    Ui.bus(g, Mth.clamp(bx, x + 1, x + w - Ui.BUS_W - 1), Math.max(y + 1, by), Marshrut.color(d.color()), 1);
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
        Ui.rr(g, best[0], best[1], tw, 11, 3, 0xF0FFFDF7);
        g.drawString(font, s, best[0] + 3, best[1] + 2, Ui.INK, false);
        g.pose().popPose();
    }

    private void list(GuiGraphics g, int x, int y) {
        int n = st.dests().size(), w = 150;
        top = Mth.clamp(top, 0, Math.max(0, n - ROWS));
        for (int i = top; i < Math.min(n, top + ROWS); i++) {
            Kiosks.Dest d = st.dests().get(i);
            int ry = y + (i - top) * ROW, k = i;
            boolean on = i == sel, hv = over(x, ry, w, ROW - 2);
            if (on) Ui.rr(g, x - 1, ry - 1, w + 2, ROW, 4, 0xFF000000 | Marshrut.color(d.color()));
            Ui.rr(g, x, ry, w, ROW - 2, 4, on ? Ui.WHITE : hv ? Ui.KEY_HV : Ui.KEY);
            int cw = Ui.chip(g, x + 4, ry + 3, d.number(), Marshrut.color(d.color())), pw = cost(g, d.price(), x + w - 6, ry + 15, Ui.INK);
            Ui.squeeze(g, d.name(), x + 8 + cw, ry + 5, Ui.INK, 0, w - cw - 14);
            Ui.txt(g, Ui.tr("gui.marshrut.blocks", d.blocks()), x + 8 + cw, ry + 15, Ui.SUB, 0, w - cw - pw - 20);
            hit(x, ry, w, ROW - 1, () -> { sel = k; tap(1.3F); });
        }
        if (n > ROWS) {
            int bh = ROWS * ROW - 2, th = Math.max(12, bh * ROWS / n);
            g.fill(x + w + 3, y, x + w + 5, y + bh, Ui.LINE);
            int ty = y + (bh - th) * top / (n - ROWS);
            g.fill(x + w + 3, ty, x + w + 5, ty + th, Ui.SUB);
        }
    }

    private void foot(GuiGraphics g) {
        g.fill(8, 151, W - 8, 152, Ui.LINE);
        Kiosks.Dest d = st.dests().get(Math.max(0, sel));
        Ui.squeeze(g, d.name(), 10, 158, Ui.INK, 0, 142);
        Ui.squeeze(g, Ui.tr("gui.marshrut.trip", d.blocks(), Ui.time(d.seconds())), 10, 169, Ui.SUB, 0, 142);
        int y = 180;                                                         // сколько билетов
        Ui.txt(g, Ui.tr("gui.marshrut.count"), 10, y + 4, Ui.SUB, 0, 62);
        step(g, 78, y, "-", qty > 1, () -> qty--);
        Ui.rr(g, 95, y, 22, 16, 3, Ui.WHITE);
        Ui.txt(g, String.valueOf(qty), 106, y + 4, Ui.INK, 1, 20);
        step(g, 119, y, "+", qty < Kiosks.MAX_QTY, () -> qty++);
        long sum = d.price() * qty;
        Ui.txt(g, Ui.tr("gui.marshrut.total"), 164, 158, Ui.SUB, 0, 80);
        cost(g, sum, W - 10, 158, Ui.INK);
        if (st.free()) button(g, 162, 172, 150, 22, Ui.tr("gui.marshrut.take"), true, true, () -> buy(d, Money.FREE));
        else if (!st.cash()) button(g, 162, 172, 150, 22, Ui.tr("gui.marshrut.buy"), st.wallet() >= sum, true, () -> buy(d, Money.EMERALD));
        else {
            button(g, 162, 172, 73, 22, Ui.tr("gui.marshrut.pay.card"), st.card() >= sum, true, () -> buy(d, Money.CARD));
            button(g, 239, 172, 73, 22, Ui.tr("gui.marshrut.pay.cash"), st.wallet() >= sum, st.card() < sum, () -> buy(d, Money.CASH));
        }
    }

    private void step(GuiGraphics g, int x, int y, String s, boolean on, Runnable act) { button(g, x, y, 15, 15, s, on, false, () -> { tap(1.5F); act.run(); }); }

    private void buy(Kiosks.Dest d, int pay) {
        tap(1F);
        PacketDistributor.sendToServer(new Net.Buy(st.pos(), d.id(), qty, pay));
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        top -= (int) Math.signum(dy);
        return true;
    }
}
