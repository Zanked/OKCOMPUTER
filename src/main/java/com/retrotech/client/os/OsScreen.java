package com.retrotech.client.os;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.retrotech.block.ComputerBlock;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.client.CameraAnim;
import com.retrotech.client.music.Library;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.apps.MusicApp;
import com.retrotech.client.os.apps.SettingsApp;
import com.retrotech.client.os.apps.ShopApp;
import com.retrotech.client.os.apps.Widgets;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import com.retrotech.net.ModNetwork;
import com.retrotech.shop.Catalog;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Экран Lagoon OS. Холст 480x320 пикселей выводится с целым числом физических пикселей на пиксель холста,
 * поэтому шрифт и пиксель-арт всегда чёткие. Здесь — окна (одно на переднем плане, остальные свёрнуты в док),
 * загрузка и выключение, разбор ввода. Строка меню и док — в {@link Shell}.
 */
public class OsScreen extends Screen {
    private static final ResourceLocation SCAN = OsDraw.tex("scan");
    /** Отступ сверху (строка меню) и снизу (док), между ними живут окна. */
    public static final int TOP = 14, BOTTOM = 282;
    private static final float BOOT_S = 1.15F;
    private static boolean scannedOnce;
    /** Где стояли окна в прошлый раз (по номеру приложения), чтобы они открывались на том же месте. */
    private static final int[][] LAST_POS = new int[4][];

    public final BlockPos pos;
    private final boolean boot;
    private final long openedAt = System.nanoTime();
    private long closingAt = -1;
    private final float delay;

    private double ox, oy, ps;
    final Widgets widgets = new Widgets(this);
    private final ShopApp food = new ShopApp(this, Catalog.FOOD, ShopApp.Brand.FOOD);
    private final ShopApp tools = new ShopApp(this, Catalog.TOOLS, ShopApp.Brand.TOOLS);
    private final MusicApp music = new MusicApp(this);
    private final SettingsApp settings = new SettingsApp(this);
    final OsApp[] apps = {food, tools, music, settings};
    final Sprite[] icons = {OsAtlas.APP_FOOD, OsAtlas.APP_TOOLS, OsAtlas.APP_MUSIC, OsAtlas.APP_SETTINGS};
    final List<OsApp> running = new ArrayList<>();
    private final int[][] winPos = new int[4][];
    /** Окно на переднем плане; null — рабочий стол. */
    OsApp front;
    private long frontAt;
    private boolean draggingWindow;
    private int dragDX, dragDY;
    final Shell shell = new Shell(this);

    public OsScreen(BlockPos pos, boolean boot) {
        super(Component.translatable("os.retrotech.name"));
        this.pos = pos.immutable();
        this.boot = boot;
        boolean cam = OsConfig.CAMERA.get();
        this.delay = cam ? 0.45F : 0F;
        BlockState state = Minecraft.getInstance().level.getBlockState(pos);
        if (cam && state.getBlock() instanceof ComputerBlock) CameraAnim.open(pos, state.getValue(ComputerBlock.FACING));
        if (!scannedOnce) {
            scannedOnce = true;
            Library.rescan();
        }
        for (int k = 0; k < 4; k++) winPos[k] = LAST_POS[k] != null ? LAST_POS[k].clone() : defaultPos(apps[k]);
    }

    // ------------------------------------------------------------------ layout
    @Override
    protected void init() {
        Window w = Minecraft.getInstance().getWindow();
        double gui = w.getGuiScale();
        int unit = Math.max(1, (int) Math.floor(Math.min(w.getWidth() / (double) OsDraw.W, w.getHeight() / (double) OsDraw.H) * 0.94));
        ps = unit / gui;
        ox = Math.floor((w.getWidth() - OsDraw.W * unit) / 2.0) / gui;
        oy = Math.floor((w.getHeight() - OsDraw.H * unit) / 2.0) / gui;
        CameraAnim.setScreenFraction((double) OsDraw.H * unit / w.getHeight());
    }

    private int cx(double mouseX) {
        return (int) Math.floor((mouseX - ox) / ps);
    }

    private int cy(double mouseY) {
        return (int) Math.floor((mouseY - oy) / ps);
    }

    private static int[] defaultPos(OsApp app) {
        return new int[] {(OsDraw.W - app.width()) / 2, TOP + (BOTTOM - TOP - app.height()) / 2};
    }

    // ------------------------------------------------------------------ windows
    int index(OsApp app) {
        for (int k = 0; k < apps.length; k++) if (apps[k] == app) return k;
        return -1;
    }

    /** Открыть приложение (или вывести свёрнутое на передний план). */
    public void open(OsApp app) {
        click();
        shell.closePopover();
        if (!running.contains(app)) {
            running.add(app);
            shell.bounce(app);
        }
        if (front != app) frontAt = System.nanoTime();
        front = app;
        app.opened();
    }

    public void openApp(int index) {
        open(apps[index]);
    }

    public void openSettings(int page) {
        settings.page(page);
        open(settings);
    }

    public void minimize() {
        click();
        front = null;
    }

    public void close(OsApp app) {
        click();
        running.remove(app);
        if (front == app) front = null;
    }

    /** Уведомление от приложения (значок берётся из дока). */
    public void notify(OsApp app, String title, String body) {
        int k = index(app);
        shell.notify(k >= 0 ? icons[k] : OsAtlas.APP_SETTINGS, title, body);
    }

    public void click() {
        if (OsConfig.CLICKS.get()) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.8F, 0.18F));
        }
    }

    public int wallpaper() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(pos) instanceof ComputerBlockEntity be ? be.wallpaper() : 0;
    }

    public void setWallpaper(int index) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getBlockEntity(pos) instanceof ComputerBlockEntity be) be.setWallpaperClient(index);
        PacketDistributor.sendToServer(new ModNetwork.Wallpaper(pos, index));
    }

    public void shutdown() {
        if (closingAt >= 0) return;
        click();
        MusicPlayer.stop();
        PacketDistributor.sendToServer(new ModNetwork.Power(pos, false));
        closingAt = System.nanoTime();
    }

    public void checkoutResult(int code) {
        food.checkoutResult(code);
        tools.checkoutResult(code);
    }

    /** Уведомление о доставке от нужного магазина (0 — еда, 1 — инструменты). */
    public void notifyShop(int shop, String title, String body) {
        notify(shop == 1 ? tools : food, title, body);
    }

    private int[] winRect(OsApp app) {
        int[] p = winPos[index(app)];
        return new int[] {p[0], p[1], app.width(), app.height()};
    }

    /** Окно на переднем плане закрывает точку (x, y)? */
    boolean covered(int x, int y) {
        if (front == null) return false;
        int[] r = winRect(front);
        return OsDraw.in(r[0], r[1], r[2], r[3], x, y);
    }

    // ------------------------------------------------------------------ rendering
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!OsConfig.CAMERA.get()) g.fill(0, 0, width, height, 0x99000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        float t = (System.nanoTime() - openedAt) / 1e9F - delay;
        if (t < 0) return;
        if (closingAt >= 0 && (System.nanoTime() - closingAt) / 1e9F > 0.32F) {
            onClose();
            return;
        }
        Theme.update();
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        g.pose().scale((float) ps, (float) ps, 1);
        int mx = cx(mouseX), my = cy(mouseY);
        boolean popover = shell.popoverOpen();
        int hx = popover ? -999 : mx, hy = popover ? -999 : my;   // под открытым меню ничего не подсвечивается

        g.fill(-3, -3, OsDraw.W + 3, OsDraw.H + 3, 0xFF000000);
        int wall = Mth.clamp(wallpaper(), 0, OsAtlas.WALLPAPERS.length - 1);
        OsDraw.image(g, OsDraw.tex("wall_" + OsAtlas.WALLPAPERS[wall]), 0, 0, OsDraw.W, OsDraw.H);
        boolean overChrome = shell.overChrome(mx, my);
        widgets.render(g, covered(mx, my) || overChrome ? -999 : hx, hy, partialTick);
        if (front != null) window(g, front, overChrome ? -999 : hx, hy, partialTick);

        g.pose().pushPose();
        g.pose().translate(0, 0, 300);   // поверх предметов в окнах (они рисуются с глубиной ~150-250)
        shell.render(g, mx, my, partialTick);
        g.pose().popPose();

        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        if (OsConfig.CRT.get()) OsDraw.image(g, SCAN, 0, 0, OsDraw.W, OsDraw.H);
        int dim = (int) ((100 - OsConfig.BRIGHTNESS.get()) * 0.0055F * 255);
        if (dim > 0) g.fill(0, 0, OsDraw.W, OsDraw.H, dim << 24);
        power(g, t);
        g.pose().popPose();
        g.pose().popPose();
    }

    private void window(GuiGraphics g, OsApp app, int mx, int my, float pt) {
        int[] r = winRect(app);
        float age = (System.nanoTime() - frontAt) / 1e9F;
        int lift = age < 0.14F ? Math.round(6 * (1 - age / 0.14F) * (1 - age / 0.14F)) : 0;
        int x = r[0], y = r[1] + lift, w = r[2], h = r[3];
        OsDraw.shadow(g, x, y, w, h, 3, Theme.dark ? 0x70 : 0x2C);
        OsDraw.rect(g, x, y, w, h, 3, Theme.BG);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        app.render(g, mx - x, my - y, pt);
        lights(g, mx - x, my - y);
        g.pose().popPose();
        if (Theme.dark) OsDraw.outline(g, x + 1, y + 1, w - 2, h - 2, 2, 0x18FFFFFF);
        OsDraw.outline(g, x, y, w, h, 3, Theme.BORDER);
    }

    /** Кнопки окна: закрыть, свернуть, на место. Значки появляются при наведении на группу. */
    private void lights(GuiGraphics g, int mx, int my) {
        boolean over = OsDraw.in(5, 4, 34, 13, mx, my);
        int[] colors = {Theme.RED, Theme.YELLOW, Theme.GREEN};
        Sprite[] marks = {OsAtlas.G_TL_X, OsAtlas.G_TL_MIN, OsAtlas.G_TL_PLUS};
        for (int k = 0; k < 3; k++) {
            int x = 8 + 10 * k;
            OsDraw.disc(g, x, 7, 7, Theme.mix(colors[k], 0xFF000000, 0.18F));
            OsDraw.disc(g, x + 1, 8, 5, colors[k]);
            OsDraw.fill(g, x + 2, 8, 3, 1, Theme.mix(colors[k], 0xFFFFFFFF, 0.3F));
            if (over) OsDraw.glyph(g, marks[k], x + 2, 9, 0x99000000);
        }
    }

    /** Загрузка: полоса ЭЛТ раскрывается, затем логотип и полоса прогресса. Выключение: схлопывание в линию. */
    private void power(GuiGraphics g, float t) {
        int W = OsDraw.W, H = OsDraw.H;
        boolean crt = OsConfig.CRT.get();
        if (closingAt >= 0) {
            float k = Mth.clamp((System.nanoTime() - closingAt) / 1e9F / 0.3F, 0, 1);
            int h = (int) (H / 2 * (1 - k * k));
            g.fill(0, 0, W, H / 2 - h, 0xFF000000);
            g.fill(0, H / 2 + h, W, H, 0xFF000000);
            if (k > 0.7F) g.fill(0, H / 2 - 1, W, H / 2 + 1, 0xFFE8F8FF);
            return;
        }
        if (!boot) {
            if (t < 0.15F) g.fill(0, 0, W, H, (int) ((1 - t / 0.15F) * 255) << 24);
            return;
        }
        if (crt && t < 0.5F) {
            g.fill(0, 0, W, H, 0xFF000000);
            if (t < 0.22F) {
                int w = (int) (W / 2 * (t / 0.22F));
                g.fill(W / 2 - w, H / 2 - 1, W / 2 + w, H / 2 + 1, 0xFFE8F8FF);
            } else {
                float k = (t - 0.22F) / 0.28F;
                int h = (int) (H / 2 * (1 - (1 - k) * (1 - k)));
                g.fill(0, H / 2 - h, W, H / 2 + h, (int) ((1 - k) * 160) << 24 | 0xE8F8FF);
            }
            return;
        }
        float s = t - (crt ? 0.5F : 0F);
        float a = s < BOOT_S ? 1 : 1 - (s - BOOT_S) / 0.3F;
        if (a <= 0) return;
        int alpha = (int) (Mth.clamp(a, 0, 1) * 255);
        g.fill(0, 0, W, H, alpha << 24);
        int white = alpha << 24 | 0xFFFFFF;
        Sprite logo = OsAtlas.G_LOGO_BIG;
        OsDraw.glyph(g, logo, W / 2 - logo.w() * 2, 112, white, 4);
        float p = Mth.clamp(s / (BOOT_S - 0.15F), 0, 1);
        p = 1 - (1 - p) * (1 - p);
        OsDraw.pill(g, W / 2 - 40, 172, 80, 4, alpha / 4 << 24 | 0xFFFFFF);
        if (p > 0.05F) OsDraw.pill(g, W / 2 - 40, 172, Math.max(4, Math.round(80 * p)), 4, white);
    }

    // ------------------------------------------------------------------ input
    private boolean busy() {
        float t = (System.nanoTime() - openedAt) / 1e9F - delay;
        float bootLen = boot ? (OsConfig.CRT.get() ? 0.5F : 0F) + BOOT_S : 0.1F;
        return closingAt >= 0 || t < bootLen;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (busy() || button != 0) return true;
        int x = cx(mouseX), y = cy(mouseY);
        if (shell.click(x, y)) return true;
        if (front != null) {
            int[] r = winRect(front);
            if (OsDraw.in(r[0], r[1], r[2], r[3], x, y)) {
                int lx = x - r[0], ly = y - r[1];
                if (OsDraw.in(5, 4, 34, 13, lx, ly)) {
                    int k = Mth.clamp((lx - 5) / 10, 0, 2);
                    if (k == 0) close(front);
                    else if (k == 1) minimize();
                    else {
                        click();
                        winPos[index(front)] = defaultPos(front);
                        remember();
                    }
                    return true;
                }
                if (!front.click(lx, ly) && ly < 22) {
                    draggingWindow = true;
                    dragDX = lx;
                    dragDY = ly;
                }
                return true;
            }
        }
        widgets.click(x, y);
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button != 0 || busy()) return true;
        int x = cx(mouseX), y = cy(mouseY);
        if (shell.drag(x, y)) return true;
        if (draggingWindow && front != null) {
            int[] p = winPos[index(front)];
            p[0] = Mth.clamp(x - dragDX, 40 - front.width(), OsDraw.W - 40);
            p[1] = Mth.clamp(y - dragDY, TOP - 1, OsDraw.H - 40);
            return true;
        }
        if (front != null) {
            int[] r = winRect(front);
            front.drag(x - r[0], y - r[1]);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingWindow) remember();
        draggingWindow = false;
        shell.release();
        if (front != null) front.release();
        return true;
    }

    private void remember() {
        for (int k = 0; k < 4; k++) LAST_POS[k] = winPos[k].clone();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (busy() || shell.popoverOpen()) return true;
        int x = cx(mouseX), y = cy(mouseY);
        if (front != null && covered(x, y)) {
            int[] r = winRect(front);
            front.scroll(x - r[0], y - r[1], scrollY);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE && closingAt < 0) {
            if (shell.popoverOpen()) {
                shell.closePopover();
                return true;
            }
            if (front != null) {
                if (!front.back()) minimize();
                return true;
            }
        }
        if (keyCode == InputConstants.KEY_SPACE && !busy()) {
            MusicPlayer.toggle();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void tick() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null
                || mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 36
                || !(mc.level.getBlockState(pos).getBlock() instanceof ComputerBlock)) {
            onClose();
        }
    }

    @Override
    public void removed() {
        CameraAnim.close();
        if (front != null) front.release();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
