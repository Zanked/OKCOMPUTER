package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Desk;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** «Настройки» телефона: обои (свои для каждой расцветки), Wi-Fi, тема, звук щелчков, уведомления на блокировке. */
final class PhoneSettings implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();
    private final String color;
    private float scroll, target, max;
    private int pressX, pressY;
    private float scrollStart;
    private boolean pressed, moved;

    PhoneSettings(String color) {
        this.color = color;
    }

    @Override
    public boolean lightStatus() {
        return !Theme.dark;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        fill(g, 0, 0, W, H, Theme.BG2);
        scroll += (target - scroll) * 0.35F;
        if (Math.abs(target - scroll) < 0.05F) scroll = target;
        int y = TOP + 1 - Math.round(scroll), start = y;
        String title = tr("os.retrotech.phone.settings");
        text(g, title, 7, y + 3, Theme.TEXT, true, W - 14);
        y += 18;
        // профиль
        var player = Minecraft.getInstance().player;
        rect(g, 6, y, W - 12, 26, 6, Theme.CARD);
        if (player != null) {
            playerFace(g, player.getSkin(), 11, y + 5, 16);
            text(g, player.getGameProfile().getName(), 32, y + 5, Theme.TEXT, true, W - 44);
        }
        text(g, tr("os.retrotech.phone.model." + color), 32, y + 14, Theme.TEXT2, false, W - 44);
        y += 32;
        // обои
        text(g, tr("os.retrotech.phone.wallpaper"), 9, y, Theme.TEXT2, false, W - 18);
        y += 10;
        String cur = PhonePrefs.wallpaper(color);
        int cols = 3, gap = 5, cw = (W - 12 - 8 - gap * (cols - 1)) / cols, ch = Math.round(cw * 1.29F);
        int rows = (OsAtlas.WALLPAPERS.length + cols - 1) / cols;
        int gh = rows * (ch + gap) + 4;
        rect(g, 6, y, W - 12, gh + 4, 6, Theme.CARD);
        for (int i = 0; i < OsAtlas.WALLPAPERS.length; i++) {
            String n = OsAtlas.WALLPAPERS[i];
            int x = 10 + (i % cols) * (cw + gap), yy = y + 4 + (i / cols) * (ch + gap);
            if (yy + ch < TOP || yy > H) continue;
            blit(g, tex("wall_" + n), x, yy, cw, ch, 116, 0, 248, 320, 480, 320);
            roundCorners(g, x, yy, cw, ch, Theme.CARD);
            boolean sel = n.equals(cur), over = in(x, yy, cw, ch, mx, my);
            if (sel) {
                outline(g, x - 2, yy - 2, cw + 4, ch + 4, 4, Theme.ACCENT);
                disc(g, x + cw - 9, yy + ch - 9, 7, Theme.ACCENT);
                glyph(g, OsAtlas.G_CHECK, x + cw - 9 + (7 - OsAtlas.G_CHECK.w()) / 2, yy + ch - 9 + (7 - OsAtlas.G_CHECK.h()) / 2, Theme.WHITE);
            } else if (over) outline(g, x - 1, yy - 1, cw + 2, ch + 2, 3, Theme.alpha(Theme.ACCENT, 0x80));
            hits.add(new Hit(x, yy, cw, ch, () -> {
                PhonePrefs.setWallpaper(color, n);
                PhoneOs.click(1.3F);
            }));
        }
        y += gh + 10;
        // переключатели
        rect(g, 6, y, W - 12, 4 * 16, 6, Theme.CARD);
        y = toggle(g, y, OsAtlas.G_WIFI, 0xFF0A84FF, tr("os.retrotech.phone.s.wifi"), !Desk.wifiOff(), mx, my, () -> Desk.wifi(Desk.wifiOff()), true);
        y = toggle(g, y, OsAtlas.G_APPEARANCE, 0xFF3A3A44, tr("os.retrotech.phone.s.dark"), Theme.dark, mx, my,
                () -> set(OsConfig.APPEARANCE, Theme.dark ? 0 : 1), true);
        y = toggle(g, y, OsAtlas.G_SPEAKER, 0xFFFF9F0A, tr("os.retrotech.phone.s.clicks"), OsConfig.CLICKS.get(), mx, my,
                () -> set(OsConfig.CLICKS, !OsConfig.CLICKS.get()), true);
        y = toggle(g, y, OsAtlas.G_BELL, 0xFFFF3B30, tr("os.retrotech.phone.s.notes"), OsConfig.LOCK_NOTES.get(), mx, my,
                () -> set(OsConfig.LOCK_NOTES, !OsConfig.LOCK_NOTES.get()), false);
        y += 8;
        textCentered(g, "ParanoidOS Mobile", W / 2, y, Theme.TEXT3, false, W - 12);
        y += 14;
        max = Math.max(0, y + Math.round(scroll) - start - (H - 8 - TOP));
        target = Math.max(0, Math.min(max, target));
        fill(g, 0, 0, W, TOP, Theme.BG2);
        if (scroll > 2) fill(g, 0, TOP, W, 1, Theme.SEP);
    }

    private int toggle(GuiGraphics g, int y, com.retrotech.client.os.Sprite icon, int color, String label, boolean on, int mx, int my, Runnable r, boolean sep) {
        int rh = 16;
        rect(g, 10, y + 3, 10, 10, 3, color);
        glyphCentered(g, icon, 15, y + 8, Theme.WHITE);
        text(g, label, 25, y + 4, Theme.TEXT, false, W - 57);
        // переключатель
        int sx = W - 30, sy = y + 3;
        pill(g, sx, sy, 18, 10, on ? 0xFF34C759 : Theme.CONTROL2);
        disc(g, on ? sx + 9 : sx + 1, sy + 1, 8, Theme.WHITE);
        if (sep) fill(g, 25, y + rh - 1, W - 31, 1, Theme.SEP);
        hits.add(new Hit(6, y, W - 12, rh, () -> {
            PhoneOs.click(on ? 1.1F : 1.4F);
            r.run();
        }));
        return y + rh;
    }

    private static <T> void set(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<T> v, T value) {
        v.set(value);
        OsConfig.saveSoon();
    }

    @Override
    public void press(int x, int y) {
        pressX = x;
        pressY = y;
        pressed = true;
        moved = false;
        scrollStart = target;
    }

    @Override
    public void drag(int x, int y) {
        if (!pressed) return;
        if (Math.abs(y - pressY) > 3) moved = true;
        if (moved) target = Math.max(0, Math.min(max, scrollStart - (y - pressY)));
    }

    @Override
    public void release(int x, int y) {
        if (pressed && !moved) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (in(h.x, h.y, h.w, h.h, x, y)) {
                    h.run.run();
                    break;
                }
            }
        }
        pressed = false;
    }

    @Override
    public void scroll(double delta) {
        target = Math.max(0, Math.min(max, target - (float) delta * 14));
    }
}
