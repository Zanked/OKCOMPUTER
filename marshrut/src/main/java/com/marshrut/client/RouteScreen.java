package com.marshrut.client;

import com.marshrut.Marshrut;
import com.marshrut.net.Net;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Маршрут записан: длина, время, номер и цвет автобуса. Уже сохранён — здесь его только наряжают. */
public final class RouteScreen extends UiScreen {
    private static final int W = 226, H = 164;
    private final Net.RouteInfo st;
    private int number, color;
    private boolean dirty;

    public RouteScreen(Net.RouteInfo v) {
        super(Component.translatable("gui.marshrut.route"), W, H);
        st = v;
        number = v.number();
        color = v.color();
    }

    @Override
    public void removed() {
        if (dirty) PacketDistributor.sendToServer(new Net.RouteEdit(st.id(), number, color));
        dirty = false;
    }

    @Override
    protected void body(GuiGraphics g, float pt) {
        accent = 0xFF000000 | Marshrut.color(color);
        Ui.txt(g, Ui.tr("gui.marshrut.route"), W / 2, 9, Ui.INK, 1, W - 20);
        // дорога, по которой едет автобус
        Ui.rr(g, 10, 22, W - 20, 40, 5, 0xFFCFE3C2);
        g.fill(10, 46, W - 10, 57, 0xFF6C6C7A);
        for (int x = 12 - (int) (Util.getMillis() / 40 % 14); x < W - 12; x += 14) g.fill(Math.max(11, x), 51, Math.min(W - 11, x + 7), 52, 0xFFF6ECD0);
        g.pose().pushPose();
        g.pose().translate(W / 2F - 22, 31 + (Util.getMillis() / 160 % 2 == 0 ? 0 : 0.5F), 0);
        g.pose().scale(2, 2, 1);
        Ui.bus(g, 0, 0, Marshrut.color(color), 1);
        g.pose().popPose();
        Ui.squeeze(g, st.from() + " - " + st.to(), W / 2, 68, Ui.INK, 1, W - 20);
        Ui.squeeze(g, Ui.tr("gui.marshrut.trip", st.blocks(), Ui.time(st.seconds())), W / 2, 80, Ui.SUB, 1, W - 20);
        Ui.txt(g, Ui.tr("gui.marshrut.route.number"), 14, 100, Ui.SUB, 0, 90);
        button(g, W - 70, 96, 15, 15, "-", number > 1, false, () -> set(number - 1));
        Ui.rr(g, W - 53, 96, 22, 16, 3, Ui.WHITE);
        Ui.txt(g, String.valueOf(number), W - 42, 100, Ui.INK, 1, 20);
        button(g, W - 29, 96, 15, 15, "+", number < 99, false, () -> set(number + 1));
        Ui.txt(g, Ui.tr("gui.marshrut.route.color"), 14, 122, Ui.SUB, 0, 60);
        swatches(g, W - 14 - 6 * 21 + 5, 118, color, i -> { color = i; dirty = true; });
        button(g, W / 2 - 45, H - 21, 90, 15, Ui.tr("gui.marshrut.done"), true, true, () -> { tap(1.2F); onClose(); });
    }

    private void set(int n) {
        tap(1.4F);
        number = n;
        dirty = true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int n = Math.clamp(number + (int) Math.signum(dy), 1, 99);
        if (n != number) set(n);
        return true;
    }
}
