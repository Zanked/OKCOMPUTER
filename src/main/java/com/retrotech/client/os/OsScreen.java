package com.retrotech.client.os;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.retrotech.block.ComputerBlock;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.client.CameraAnim;
import com.retrotech.client.music.Library;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.apps.DesktopApp;
import com.retrotech.client.os.apps.MusicApp;
import com.retrotech.client.os.apps.SettingsApp;
import com.retrotech.client.os.apps.ShopApp;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.os.gen.OsLayout;
import com.retrotech.config.OsConfig;
import com.retrotech.net.ModNetwork;
import com.retrotech.shop.Catalog;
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
 * Экран Lagoon OS. Холст 240x160 единиц ОС (480x320 px текстур) выводится с целым числом физических
 * пикселей на единицу ОС, поэтому шрифт и пиксель-арт всегда чёткие при любом масштабе интерфейса.
 */
public class OsScreen extends Screen {
    private static final ResourceLocation SCAN = OsDraw.tex("ov_scan");
    private static boolean scannedOnce;

    public final BlockPos pos;
    private final boolean boot;
    private final long openedAt = System.nanoTime();
    private long closingAt = -1;
    private final float delay;

    private double ox, oy, ps;
    private final DesktopApp desktop = new DesktopApp(this);
    private final MusicApp music = new MusicApp(this);
    private final ShopApp food = new ShopApp(this, Catalog.FOOD, OsAtlas.APP_FOOD);
    private final ShopApp tools = new ShopApp(this, Catalog.TOOLS, OsAtlas.APP_TOOLS);
    private final SettingsApp settings = new SettingsApp(this);
    private OsApp app = desktop;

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
    }

    // ------------------------------------------------------------------ layout
    @Override
    protected void init() {
        Window w = Minecraft.getInstance().getWindow();
        double gui = w.getGuiScale();
        int unit = Math.max(1, (int) Math.floor(Math.min(w.getWidth() / 240.0, w.getHeight() / 160.0) * 0.92));
        ps = unit / (2.0 * gui);
        ox = Math.floor((w.getWidth() - 240 * unit) / 2.0) / gui;
        oy = Math.floor((w.getHeight() - 160 * unit) / 2.0) / gui;
        CameraAnim.setScreenFraction(160.0 * unit / w.getHeight());
    }

    private int cx(double mouseX) {
        return (int) Math.floor((mouseX - ox) / ps);
    }

    private int cy(double mouseY) {
        return (int) Math.floor((mouseY - oy) / ps);
    }

    // ------------------------------------------------------------------ state
    public void open(OsApp next) {
        click();
        app = next;
        app.opened();
    }

    public void openDesktop() {
        open(desktop);
    }

    public void openApp(int index) {
        open(switch (index) {
            case 0 -> food;
            case 1 -> tools;
            case 2 -> music;
            default -> settings;
        });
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

    public void checkoutResult(boolean ok) {
        food.checkoutResult(ok);
        tools.checkoutResult(ok);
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
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        g.pose().scale((float) ps, (float) ps, 1);
        int mx = cx(mouseX), my = cy(mouseY);

        g.fill(-3, -3, 483, 323, 0xFF0A1824);
        OsDraw.full(g, OsDraw.tex("wall_" + OsLayout.WALLPAPERS[Mth.clamp(wallpaper(), 0, OsLayout.WALLPAPERS.length - 1)]));
        if (OsConfig.BUBBLES.get()) bubbles(g);
        OsDraw.full(g, app.overlay());
        app.render(g, mx, my, partialTick);

        g.pose().translate(0, 0, 400);   // поверх предметов (они рисуются с глубиной ~150-250)
        if (OsConfig.CRT.get()) OsDraw.full(g, SCAN);
        int dim = (int) ((100 - OsConfig.BRIGHTNESS.get()) * 0.0055F * 255);
        if (dim > 0) g.fill(0, 0, 480, 320, dim << 24);
        power(g, t);
        g.pose().popPose();
    }

    private void bubbles(GuiGraphics g) {
        float s = (System.nanoTime() % 600_000_000_000L) / 1e9F;
        int[][] b = {{40, 300, 7}, {120, 220, 11}, {205, 140, 5}, {300, 260, 9}, {395, 180, 6}, {450, 90, 8}, {80, 60, 5}};
        for (int[] e : b) {
            float y = e[1] - (s * e[2] * 1.4F) % 360;
            if (y < -24) y += 360;
            int x = e[0] + (int) (Math.sin(s * 0.6 + e[0]) * 6);
            OsDraw.sprite(g, OsAtlas.BUBBLE, x, (int) y);
        }
    }

    /** Включение (линия ЭЛТ раскрывается) и выключение (схлопывается в линию). */
    private void power(GuiGraphics g, float t) {
        boolean crt = OsConfig.CRT.get();
        if (closingAt >= 0) {
            float k = Mth.clamp((System.nanoTime() - closingAt) / 1e9F / 0.3F, 0, 1);
            int h = (int) (160 * (1 - k * k));
            g.fill(0, 0, 480, 160 - h, 0xFF000000);
            g.fill(0, 160 + h, 480, 320, 0xFF000000);
            if (k > 0.7F) g.fill(0, 158, 480, 162, 0xFFE8F8FF);
            return;
        }
        if (!boot) {
            if (t < 0.15F) g.fill(0, 0, 480, 320, (int) ((1 - t / 0.15F) * 255) << 24);
            return;
        }
        if (crt && t < 0.55F) {
            if (t < 0.25F) {
                float k = t / 0.25F;
                g.fill(0, 0, 480, 320, 0xFF000000);
                int w = (int) (240 * k);
                g.fill(240 - w, 159, 240 + w, 161, 0xFFE8F8FF);
            } else {
                float k = (t - 0.25F) / 0.3F;
                int h = (int) (160 * (1 - (1 - k) * (1 - k)));
                g.fill(0, 0, 480, 160 - h, 0xFF000000);
                g.fill(0, 160 + h, 480, 320, 0xFF000000);
                g.fill(0, 160 - h, 480, 160 + h, (int) ((1 - k) * 200) << 24 | 0xE8F8FF);
            }
            return;
        }
        float start = crt ? 0.55F : 0F;
        float a = t < start + 0.6F ? 1 : 1 - (t - start - 0.6F) / 0.35F;
        if (a <= 0) return;
        int alpha = (int) (Mth.clamp(a, 0, 1) * 255);
        g.fill(0, 0, 480, 320, alpha << 24 | 0x0A5FB8);
        if (alpha > 40) {
            OsDraw.spriteCentered(g, OsAtlas.COVER_DEFAULT, 240, 128);
            OsDraw.textCentered(g, OsDraw.tr("os.retrotech.name"), 240, 170, alpha << 24 | 0xFFFFFF, true, 400);
        }
    }

    // ------------------------------------------------------------------ input
    private boolean busy() {
        return closingAt >= 0 || (System.nanoTime() - openedAt) / 1e9F < delay + (boot ? 0.6F : 0.1F);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (busy() || button != 0) return true;
        app.click(cx(mouseX), cy(mouseY));
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && !busy()) app.drag(cx(mouseX), cy(mouseY));
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        app.release();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!busy()) app.scroll(cx(mouseX), cy(mouseY), scrollY);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE && app != desktop && closingAt < 0) {
            openDesktop();
            return true;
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
        app.release();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
