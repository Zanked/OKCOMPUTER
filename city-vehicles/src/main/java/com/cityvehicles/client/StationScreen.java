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

/** Станция метро: название, номер и цвет линии (общие для всех её станций) и что рядом по рельсам. */
public final class StationScreen extends UiScreen {
    private static final int W = 226, H = 186, ROWS = 3;
    private Net.StopInfo st;
    private EditBox box;
    private String name;
    private int color, number, top;
    private boolean dirty;

    public StationScreen(Net.StopInfo v) {
        super(Component.translatable("gui.city_vehicles.station"), W, H);
        st = v;
        name = v.name();
        color = v.color();
        number = v.number();
    }

    public boolean at(BlockPos p) { return st.pos().equals(p); }
    public void update(Net.StopInfo v) { st = v; }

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
        if (dirty) PacketDistributor.sendToServer(new Net.StopEdit(st.pos(), name, color, 0, number));
        dirty = false;
    }

    private void number(int d) {
        number = Mth.clamp(number + (hasShiftDown() ? d * 10 : d), 1, 99);
        dirty = true;
        tap(1.4F);
    }

    @Override protected boolean hasEmblem() { return true; }
    @Override protected void emblem(GuiGraphics g, int x, int y) { Ui.train(g, x, y, CityVehicles.color(color), 1); }

    @Override
    protected void body(GuiGraphics g, float pt) {
        Ui.txt(g, Ui.tr("gui.city_vehicles.stop.name"), 10, 31, Ui.SUB, 0, W - 20);
        Ui.rr(g, 10, 42, W - 20, 20, 6, Ui.BLUE);
        Ui.rr(g, 11, 43, W - 22, 18, 5, Ui.WHITE);
        box.render(g, mx, my, pt);
        swatches(g, 12, 74, color, i -> { color = i; dirty = true; });
        int nx = W - 66;                                                     // номер линии
        Ui.squeeze(g, Ui.tr("gui.city_vehicles.station.line"), nx + 28, 64, Ui.SUB, 1, 60);
        button(g, nx, 74, 15, 15, "-", number > 1, false, () -> number(-1));
        Ui.rr(g, nx + 17, 74, 22, 15, 5, 0xFF000000 | CityVehicles.color(color));
        Ui.txt(g, String.valueOf(number), nx + 28, 78, Ui.INK, 1, 20);
        button(g, nx + 41, 74, 15, 15, "+", number < 99, false, () -> number(1));
        g.fill(10, 96, W - 10, 97, Ui.LINE);
        int n = st.lines().size();
        if (n == 0) {
            boolean rails = st.count() > 0;
            Ui.squeeze(g, Ui.tr(rails ? "gui.city_vehicles.station.alone" : "gui.city_vehicles.station.norails"), 10, 102, rails ? Ui.INK : Ui.BAD, 0, W - 20);
            Ui.wrap(g, Ui.tr(rails ? "gui.city_vehicles.station.alone.how" : "gui.city_vehicles.station.norails.how"), 10, 115, W - 20, Ui.SUB, 0, 4);
        } else {
            Ui.squeeze(g, Ui.tr("gui.city_vehicles.station.near", st.count()), 10, 102, Ui.SUB, 0, W - (n > ROWS ? 90 : 20));
            if (n > ROWS) Ui.txt(g, Ui.tr("gui.city_vehicles.more", top + 1, Math.min(n, top + ROWS), n), W - 10, 102, Ui.SUB, 2, 66);
        }
        top = Mth.clamp(top, 0, Math.max(0, n - ROWS));
        for (int i = top; i < Math.min(n, top + ROWS); i++) {
            Net.Line l = st.lines().get(i);
            int y = 113 + (i - top) * 17;
            Ui.rr(g, 10, y, W - 20, 15, 5, Ui.KEY);
            int cw = Ui.chip(g, 12, y + 1, number, CityVehicles.color(color));
            String far = Ui.tr("gui.city_vehicles.blocks", l.blocks());
            Ui.squeeze(g, l.to(), 16 + cw, y + 4, Ui.INK, 0, W - 38 - cw - font.width(far));
            Ui.txt(g, far, W - 14, y + 4, Ui.SUB, 2, 60);
        }
        button(g, W / 2 - 45, H - 20, 90, 15, Ui.tr("gui.city_vehicles.done"), true, true, () -> { tap(1.2F); onClose(); });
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
        return key != GLFW.GLFW_KEY_ESCAPE && (box.keyPressed(key, scan, mods) || box.canConsumeInput()) || super.keyPressed(key, scan, mods);
    }
}
