package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.net.Net;
import com.cityvehicles.world.Network;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Остановка: название, цвет и список её маршрутов. Всё сохраняется при закрытии. */
public final class StopScreen extends UiScreen {
    private static final int W = 226, H = 186, ROWS = 3;
    private Net.StopInfo st;
    private EditBox box;
    private String name;
    private int color, top, ask = -1;
    private boolean dirty;

    public StopScreen(Net.StopInfo v) {
        super(Component.translatable("gui.city_vehicles.stop"), W, H);
        st = v;
        name = v.name();
        color = v.color();
    }

    public boolean at(BlockPos p) { return st.pos().equals(p); }

    public void update(Net.StopInfo v) {
        st = v;
        ask = -1;
    }

    @Override
    protected void init() {
        box = new EditBox(font, 16, 49, W - 32, 12, Component.translatable("gui.city_vehicles.stop.name"));
        box.setMaxLength(Network.NAME_MAX);
        box.setBordered(false);
        box.setTextColor(Ui.INK & 0xFFFFFF);
        box.setTextShadow(false);
        box.setValue(name);
        box.setFocused(true);
        box.setResponder(s -> { name = s; dirty = true; });
    }

    @Override
    public void tick() {
        if (minecraft.player == null || minecraft.player.distanceToSqr(Vec3.atCenterOf(st.pos())) > 100) onClose();
    }

    @Override
    public void removed() {
        if (dirty) PacketDistributor.sendToServer(new Net.StopEdit(st.pos(), name, color, 0, 0));
        dirty = false;
    }

    @Override protected boolean hasEmblem() { return true; }
    @Override protected void emblem(GuiGraphics g, int x, int y) { Ui.bus(g, x, y, CityVehicles.color(color), 1); }

    @Override
    protected void body(GuiGraphics g, float pt) {
        Ui.txt(g, Ui.tr("gui.city_vehicles.stop.name"), 10, 31, Ui.SUB, 0, W - 20);
        Ui.rr(g, 10, 42, W - 20, 20, 6, Ui.BLUE);
        Ui.rr(g, 11, 43, W - 22, 18, 5, Ui.WHITE);
        box.render(g, mx, my, pt);
        swatches(g, 14, 70, color, i -> { color = i; dirty = true; });
        g.fill(10, 95, W - 10, 96, Ui.LINE);
        int n = st.lines().size();
        Ui.txt(g, n == 0 ? Ui.tr("gui.city_vehicles.stop.noroutes") : Ui.tr("gui.city_vehicles.stop.routes"), 10, 101, Ui.SUB, 0, W - 20);
        if (n == 0) Ui.wrap(g, Ui.tr("gui.city_vehicles.stop.how"), 10, 114, W - 20, Ui.INK, 0, 4);
        top = Mth.clamp(top, 0, Math.max(0, n - ROWS));
        for (int i = top; i < Math.min(n, top + ROWS); i++) {
            Net.Line l = st.lines().get(i);
            int y = 112 + (i - top) * 17;
            Ui.rr(g, 10, y, W - 20, 15, 5, Ui.KEY);
            int cw = Ui.chip(g, 12, y + 1, l.number(), CityVehicles.color(l.color()));
            boolean sure = ask == l.id();
            String far = sure ? "" : Ui.tr("gui.city_vehicles.blocks", l.blocks()), del = sure ? Ui.tr("gui.city_vehicles.stop.sure") : "\u00d7";
            int dw = sure ? Math.min(90, font.width(del) + 8) : 13, fw = font.width(far);
            Ui.squeeze(g, l.to(), 16 + cw, y + 4, Ui.INK, 0, W - 44 - cw - dw - fw);
            Ui.txt(g, far, W - 16 - dw, y + 4, Ui.SUB, 2, 60);
            boolean hv = over(W - 12 - dw, y + 1, dw, 13);
            Ui.rr(g, W - 12 - dw, y + 1, dw, 13, 5, sure ? Ui.BAD : hv ? 0xFFFFC9C6 : 0xFFFFE3E1);
            Ui.txt(g, del, W - 12 - dw / 2, y + 4, sure ? Ui.WHITE : Ui.BAD, 1, dw - 2);
            hit(W - 12 - dw, y, dw, 15, () -> {
                tap(0.9F);
                if (ask == l.id()) PacketDistributor.sendToServer(new Net.StopEdit(st.pos(), name, color, l.id(), 0));
                else ask = l.id();
            });
        }
        if (n > ROWS) Ui.txt(g, Ui.tr("gui.city_vehicles.more", top + 1, Math.min(n, top + ROWS), n), W - 10, 101, Ui.SUB, 2, 80);
        button(g, W / 2 - 45, H - 21, 90, 15, Ui.tr("gui.city_vehicles.done"), true, true, () -> { tap(1.2F); onClose(); });
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        top -= (int) Math.signum(dy);
        return true;
    }

    @Override public boolean charTyped(char c, int mods) { return box.charTyped(c, mods); }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            onClose();
            return true;
        }
        return key != GLFW.GLFW_KEY_ESCAPE && box.keyPressed(key, scan, mods) || key != GLFW.GLFW_KEY_ESCAPE && box.canConsumeInput() || super.keyPressed(key, scan, mods);
    }
}
