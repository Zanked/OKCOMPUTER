package com.cityvehicles.client;

import com.cityvehicles.net.Net;
import com.cityvehicles.world.Network;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Табличка места: название и значок. Сохраняется при закрытии. */
public final class PlaceScreen extends UiScreen {
    private static final int W = 207, H = 128;
    private static final int[] TINT = {0xFF74B0DE, 0xFFF6B25C, 0xFF7CC47A, 0xFFA59A94, 0xFFEE8070, 0xFFAC96DE};
    /** Значки 9x9: дом, магазин, ферма, шахта, друзья, звезда. */
    private static final String[][] ICON = {
            {"....#....", "...###...", "..#####..", ".#######.", "#########", ".#######.", ".###.###.", ".###.###.", ".###.###."},
            {".#######.", "#########", "#.#.#.#.#", "#########", ".#######.", ".#..#..#.", ".#..#..#.", ".#..####.", ".#######."},
            {"....#....", "..#.#.#..", "..#####..", "....#....", ".#..#..#.", ".#######.", "...###...", "....#....", "#########"},
            {".#####...", "#...###..", "......##.", ".....####", "....##.##", "...##...#", "..##....#", ".##......", "##......."},
            {"..#...#..", ".###.###.", ".###.###.", "..#...#..", ".........", "####.####", "#########", "#########", "#########"},
            {"....#....", "....#....", "...###...", "#########", ".#######.", "..#####..", "..#####..", ".###.###.", ".#.....#."}};
    private final BlockPos pos;
    private EditBox box;
    private String name;
    private int icon;
    private boolean dirty;

    public PlaceScreen(CompoundTag t) {
        super(Component.translatable("block.city_vehicles.taxi_place"), W, H);
        pos = BlockPos.of(t.getLong("pos"));
        name = t.getString("name");
        icon = t.getInt("icon");
    }

    static void icon(GuiGraphics g, int i, int x, int y, int color) {
        String[] m = ICON[Math.floorMod(i, ICON.length)];
        for (int r = 0; r < 9; r++) for (int c = 0, n; c < 9; c += n) {
            n = 1;
            boolean on = m[r].charAt(c) == '#';
            while (c + n < 9 && (m[r].charAt(c + n) == '#') == on) n++;
            if (on) g.fill(x + c, y + r, x + c + n, y + r + 1, color);
        }
    }

    @Override
    protected void init() {
        box = new EditBox(font, 16, 44, W - 32, 12, Component.translatable("gui.city_vehicles.stop.name"));
        box.setMaxLength(Network.NAME_MAX);
        box.setBordered(false);
        box.setTextColor(Ui.INK & 0xFFFFFF);
        box.setTextShadow(false);
        box.setValue(name);
        box.setFocused(true);
        box.setResponder(s -> { name = s; dirty = true; });
    }

    @Override public void tick() { if (minecraft.player == null || minecraft.player.distanceToSqr(Vec3.atCenterOf(pos)) > 100) onClose(); }

    @Override
    public void removed() {
        if (dirty) {
            CompoundTag t = new CompoundTag();
            t.putString("a", "sign");
            t.putLong("pos", pos.asLong());
            t.putString("name", name);
            t.putInt("icon", icon);
            PacketDistributor.sendToServer(new Net.TaxiUp(t));
        }
        dirty = false;
    }

    @Override
    protected void body(GuiGraphics g, float pt) {
        Ui.squeeze(g, Ui.tr("gui.city_vehicles.place.how"), 10, 25, Ui.SUB, 0, W - 20);
        Ui.rr(g, 10, 37, W - 20, 20, 6, Ui.BLUE);
        Ui.rr(g, 11, 38, W - 22, 18, 5, Ui.WHITE);
        box.render(g, mx, my, pt);
        for (int i = 0; i < ICON.length; i++) {
            int x = 13 + i * 31, y = 66, n = i;
            if (i == icon) {
                Ui.rr(g, x - 3, y - 3, 32, 32, 8, Ui.BLUE);
                Ui.rr(g, x - 1, y - 1, 28, 28, 7, Ui.BG);
            }
            Ui.rr(g, x, y, 26, 26, 6, over(x, y, 26, 26) ? Ui.shade(TINT[i], 0.1F) : TINT[i]);
            icon(g, i, x + 8, y + 8, Ui.WHITE);
            hit(x - 2, y - 2, 30, 30, () -> { tap(1.1F + n * 0.05F); icon = n; dirty = true; });
        }
        button(g, W / 2 - 45, H - 21, 90, 15, Ui.tr("gui.city_vehicles.done"), true, true, () -> { tap(1.2F); onClose(); });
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
