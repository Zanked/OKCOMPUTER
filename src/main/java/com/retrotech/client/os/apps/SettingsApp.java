package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.WorldInfo;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.neoforged.neoforge.common.ModConfigSpec;

/** «Настройки» в духе системных настроек: боковая панель с цветными значками, справа — сгруппированные строки. */
public class SettingsApp implements OsApp {
    private static final int SIDE = 116, X0 = 128, ROW_H = 22;
    private int w = 372, h = 248, CW = 232;
    private long pageAt;
    private static final Sprite[] ICONS = {OsAtlas.G_IMAGE, OsAtlas.G_APPEARANCE, OsAtlas.G_SUN, OsAtlas.G_SPEAKER, OsAtlas.G_GEAR, OsAtlas.G_LOCK};
    private static final int[] COLORS = {0xFF32ADE6, 0xFF3A3A3F, 0xFF007AFF, 0xFFFF2D55, 0xFF8E8E93, 0xFF5E5CE6};
    private static final int SLIDER_W = 100;

    private final OsScreen os;
    private int page;
    /** Слайдер, который тянут: 0 — яркость, 1 — громкость, -1 — нет. */
    private int dragging = -1;

    public SettingsApp(OsScreen os) {
        this.os = os;
    }

    public void page(int p) {
        page = p;
    }

    @Override
    public String title() {
        return tr("os.retrotech.settings");
    }

    @Override
    public int width() {
        return w;
    }

    @Override
    public void setSize(int w, int h) {
        this.w = w;
        this.h = h;
        CW = w - X0 - 12;
    }

    @Override
    public int defaultWidth() {
        return 372;
    }

    @Override
    public int defaultHeight() {
        return 248;
    }

    @Override
    public int minWidth() {
        return 340;
    }

    @Override
    public int minHeight() {
        return 200;
    }

    @Override
    public int height() {
        return h;
    }

    // ------------------------------------------------------------------ render
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        rect(g, 0, 0, SIDE, h, OsDraw.winR, Theme.SIDEBAR, TL | BL);
        fill(g, SIDE - 1, 0, 1, h, Theme.dark ? 0xFF000000 : 0x1A000000);
        rect(g, SIDE, 0, w - SIDE, h, OsDraw.winR, Theme.BG2, TR | BR);

        var player = Minecraft.getInstance().player;
        if (player != null) {
            OsDraw.playerFace(g, player.getSkin(), 9, 24, 16);
            text(g, player.getGameProfile().getName(), 30, 25, Theme.TEXT, true, SIDE - 36);
        }
        text(g, tr("os.retrotech.set.account"), 30, 34, Theme.TEXT2, false, SIDE - 36);
        fill(g, 8, 47, SIDE - 16, 1, Theme.dark ? 0x1AFFFFFF : 0x14000000);
        for (int k = 0; k < ICONS.length; k++) {
            int y = 52 + k * 16;
            boolean sel = k == page, over = in(5, y, SIDE - 10, 14, mx, my);
            if (sel) rect(g, 5, y, SIDE - 10, 14, 2, Theme.ACCENT);
            else if (over) rect(g, 5, y, SIDE - 10, 14, 2, Theme.HOVER);
            Ui.badgeIcon(g, ICONS[k], 8, y + 1, COLORS[k]);
            text(g, tr("os.retrotech.set.nav" + k), 25, y + 3, sel ? Theme.WHITE : Theme.TEXT, false, SIDE - 32);
        }

        text(g, tr("os.retrotech.set.nav" + page), X0, 9, Theme.TEXT, true, CW);
        switch (page) {
            case 0 -> wallpapers(g, mx, my);
            case 1 -> appearance(g, mx, my);
            case 2 -> display(g, mx, my);
            case 3 -> sound(g, mx, my);
            case 5 -> lockPage(g, mx, my);
            default -> general(g, mx, my);
        }
        Ui.fadeIn(g, SIDE, 0, w - SIDE, h, pageAt, Theme.BG2);
    }

    // ---- wallpapers
    /** Обоев «как были» (дальше — «жидкое стекло», отдельным разделом). */
    private static final int CLASSIC = 6, GRID_TOP = 112;
    private float wallScroll, wallScrollTarget;

    private int cols() {
        return Math.max(1, (CW + 8) / 80);
    }

    /** Строка раздела «Liquid Glass» (заголовок) — после всех строк классических обоев. */
    private int glassHeaderY() {
        int rows = (CLASSIC + cols() - 1) / cols();
        return GRID_TOP + 14 + rows * 64 + 2 - Math.round(wallScroll);
    }

    private int[] thumb(int k) {
        int c = cols();
        if (k < CLASSIC) return new int[] {X0 + (k % c) * 80, GRID_TOP + 14 + (k / c) * 64 - Math.round(wallScroll), 72, 48};
        int j = k - CLASSIC;
        return new int[] {X0 + (j % c) * 80, glassHeaderY() + 14 + (j / c) * 64, 72, 48};
    }

    private int wallContentH() {
        int n = OsAtlas.WALLPAPERS.length - CLASSIC;
        return glassHeaderY() + Math.round(wallScroll) + 14 + ((n + cols() - 1) / cols()) * 64;
    }

    private void wallpapers(GuiGraphics g, int mx, int my) {
        int sel = Math.max(0, Math.min(os.wallpaper(), OsAtlas.WALLPAPERS.length - 1));
        String name = OsAtlas.WALLPAPERS[sel];
        blit(g, tex("wall_" + name), X0, 26, 120, 80, 0, 0, 480, 320, 480, 320);
        roundCorners(g, X0, 26, 120, 80, Theme.BG2);
        outline(g, X0, 26, 120, 80, 3, Theme.dark ? 0x26FFFFFF : 0x1F000000);
        text(g, tr("os.retrotech.wall." + name), X0 + 130, 30, Theme.TEXT, true, CW - 130);
        text(g, tr("os.retrotech.set.wall1"), X0 + 130, 42, Theme.TEXT2, false, CW - 130);
        text(g, tr("os.retrotech.set.wall2"), X0 + 130, 52, Theme.TEXT2, false, CW - 130);
        int[] b = randomButton();
        Ui.button(g, b[0], b[1], tr("os.retrotech.set.random"), OsAtlas.G_SHUFFLE, false, 0, in(b[0], b[1], b[2], b[3], mx, my));
        // сетка прокручивается под превью; что уехало выше — прячется
        float max = Math.max(0, wallContentH() - h + 6);
        wallScrollTarget = Math.max(0, Math.min(max, wallScrollTarget));
        wallScroll += (wallScrollTarget - wallScroll) * 0.35F;
        if (Math.abs(wallScroll - wallScrollTarget) < 0.5F) wallScroll = wallScrollTarget;
        int hy0 = GRID_TOP - Math.round(wallScroll), hy1 = glassHeaderY();
        if (hy0 >= GRID_TOP) Ui.sideHeader(g, tr("os.retrotech.set.walls_classic"), X0, hy0 + 2);
        if (hy1 >= GRID_TOP) Ui.sideHeader(g, tr("os.retrotech.set.walls_glass"), X0, hy1 + 2);
        if (max > 0) {
            int vh = h - GRID_TOP, barH = Math.max(14, vh * vh / (int) (vh + max));
            pill(g, w - 4, GRID_TOP + Math.round((vh - barH) * (wallScroll / max)), 2, barH, Theme.dark ? 0x40FFFFFF : 0x30000000);
        }
        // миниатюры, уехавшие под превью, обрезаются по краю сетки, а не пропадают целиком
        for (int k = 0; k < OsAtlas.WALLPAPERS.length; k++) {
            int[] r = thumb(k);
            if (r[1] + r[3] + 12 <= GRID_TOP || r[1] > h) continue;
            String n = OsAtlas.WALLPAPERS[k];
            boolean over = my >= GRID_TOP && in(r[0], r[1], r[2], r[3] + 11, mx, my);
            int cut = Math.max(0, GRID_TOP - r[1]);
            int bx = r[0], by = r[1], bw = r[2], bh = r[3];
            int edge = k == sel ? Theme.ACCENT : over ? Theme.alpha(Theme.ACCENT, 0x99) : Theme.dark ? 0x26FFFFFF : 0x1F000000;
            if (cut == 0) {
                image(g, tex("thumb_" + n), bx, by, bw, bh);
                roundCorners(g, bx, by, bw, bh, Theme.BG2);
                if (k == sel) {
                    outline(g, bx - 2, by - 2, bw + 4, bh + 4, 4, Theme.ACCENT);
                    outline(g, bx - 1, by - 1, bw + 2, bh + 2, 3, Theme.ACCENT);
                } else outline(g, bx, by, bw, bh, 3, edge);
            } else if (cut < bh) {
                blit(g, tex("thumb_" + n), bx, GRID_TOP, bw, bh - cut, 0, cut, bw, bh - cut, bw, bh);
                glyph(g, OsAtlas.G_CORNER_BL, bx, by + bh - 3, Theme.BG2);
                glyph(g, OsAtlas.G_CORNER_BR, bx + bw - 3, by + bh - 3, Theme.BG2);
                int t = k == sel ? 2 : 1, vis = bh - cut;
                fill(g, bx - t + 1 - (k == sel ? 1 : 0), GRID_TOP, t, vis - 2, edge);
                fill(g, bx + bw - 1 + (k == sel ? 1 : 0), GRID_TOP, t, vis - 2, edge);
                if (vis > 2) fill(g, bx + 3, by + bh - 1 + (k == sel ? 1 : 0), bw - 6, t, edge);
            }
            int ly = by + bh + 4;
            if (ly >= GRID_TOP) textCentered(g, tr("os.retrotech.wall." + n), bx + bw / 2, ly, k == sel ? Theme.TEXT : Theme.TEXT2, k == sel, bw + 6);
        }
        // мягкая кромка сверху сетки: уезжающие миниатюры растворяются
        for (int i = 0; i < 6; i++) fill(g, SIDE, GRID_TOP + i, w - SIDE - 6, 1, Theme.alpha(Theme.BG2, (int) (0xFF * (1 - (i + 1) / 7F) * 0.9F)));
    }

    private int[] randomButton() {
        int w = Ui.buttonWidth(tr("os.retrotech.set.random"), OsAtlas.G_SHUFFLE);
        return new int[] {X0 + 130, 91, w, Ui.BTN_H};
    }

    /** Плитки «Светлое / Тёмное / Авто» — поровну по ширине группы (в узком окне не вылезают). */
    private int modeX(int k) {
        int step = Math.min(74, (CW - 20 - 56) / 2);
        return X0 + 10 + k * step;
    }

    // ---- appearance
    private void appearance(GuiGraphics g, int mx, int my) {
        Ui.group(g, X0, 26, CW, 86);
        text(g, tr("os.retrotech.set.mode"), X0 + 10, 34, Theme.TEXT, true, CW - 20);
        int mode = OsConfig.APPEARANCE.get();
        for (int k = 0; k < 3; k++) {
            int x = modeX(k), y = 47;
            miniWindow(g, x, y, k);
            if (k == mode) {
                outline(g, x - 2, y - 2, 60, 40, 4, Theme.ACCENT);
                outline(g, x - 1, y - 1, 58, 38, 3, Theme.ACCENT);
            } else if (in(x, y, 56, 47, mx, my)) outline(g, x - 1, y - 1, 58, 38, 3, Theme.alpha(Theme.ACCENT, 0x80));
            textCentered(g, tr("os.retrotech.set.appearance" + k), x + 28, y + 41, k == mode ? Theme.TEXT : Theme.TEXT2, k == mode, 70);
        }

        Ui.group(g, X0, 120, CW, 34);
        text(g, tr("os.retrotech.set.accent"), X0 + 10, 128, Theme.TEXT, true, 120);
        int acc = OsConfig.ACCENT.get();
        textRight(g, tr("os.retrotech.accent." + Theme.ACCENT_KEYS[acc]), X0 + CW - 10, 128, Theme.TEXT2, false, 90);
        for (int k = 0; k < Theme.ACCENTS.length; k++) {
            int x = X0 + 10 + k * 17, y = 139;
            if (k == acc) disc(g, x - 2, y - 2, 15, Theme.alpha(Theme.ACCENTS[k], 0x66));
            disc(g, x, y, 11, Theme.ACCENTS[k]);
            if (k == acc) disc(g, x + 4, y + 4, 3, Theme.WHITE);
            else if (in(x - 1, y - 1, 13, 13, mx, my)) disc(g, x + 3, y + 3, 5, 0x66FFFFFF);
        }
        // жидкое стекло: включатель и оттенок
        boolean glass = OsConfig.GLASS.get();
        Ui.group(g, X0, 160, CW, 48);
        text(g, tr("os.retrotech.set.glass"), X0 + 10, 167, Theme.TEXT, true, CW - 50);
        text(g, tr("os.retrotech.set.glass_sub"), X0 + 10, 177, Theme.TEXT2, false, CW - 50);
        Ui.toggle(g, X0 + CW - 28, 168, glass);
        int tint = OsConfig.GLASS_TINT.get();
        for (int k = 0; k < com.retrotech.client.os.Glass.TINTS.length; k++) {
            int x = X0 + 10 + k * 17, y = 190;
            int c = k == 0 ? (Theme.dark ? 0xFFD8D8DE : 0xFFE2E2E8) : com.retrotech.client.os.Glass.TINTS[k];
            if (k == tint && glass) disc(g, x - 2, y - 2, 15, Theme.alpha(k == 0 ? 0xFF8E8E93 : c, 0x66));
            disc(g, x, y, 11, glass ? c : Theme.alpha(c, 0x55));
            if (k == 0) {                                     // «прозрачное» — белый кружок с серым ободком
                outline(g, x, y, 11, 11, 5, glass ? 0xFF9A9AA2 : 0x559A9AA2);
                fill(g, x + 3, y + 2, 3, 1, 0xCCFFFFFF);
            }
            if (k == tint && glass) disc(g, x + 4, y + 4, 3, k == 0 || k == 5 ? 0xFF1D1D1F : Theme.WHITE);
            else if (glass && in(x - 1, y - 1, 13, 13, mx, my)) disc(g, x + 3, y + 3, 5, 0x66FFFFFF);
        }
        if (glass) textRight(g, tr("os.retrotech.glass." + com.retrotech.client.os.Glass.TINT_KEYS[tint]), X0 + CW - 10, 192, Theme.TEXT2, false, CW - 150);
        text(g, tr("os.retrotech.set.auto_note"), X0 + 2, 214, Theme.TEXT3, false, CW);
    }

    /** Мини-превью темы 56x36: обои, окно с боковой панелью и светофором. k: 0 светлая, 1 тёмная, 2 авто. */
    private static void miniWindow(GuiGraphics g, int x, int y, int k) {
        blit(g, tex("thumb_" + OsAtlas.WALLPAPERS[k == 1 ? 4 : 0]), x, y, 56, 36, 0, 0, 72, 48, 72, 48);
        roundCorners(g, x, y, 56, 36, Theme.CARD);
        int wx = x + 8, wy = y + 7, w = 40, h = 24;
        for (int col = 0; col < w; col++) {
            boolean dark = k == 1 || (k == 2 && col >= w / 2);
            int bg = dark ? 0xFF2A2A2E : 0xFFFBFBFD, side = dark ? 0xFF3A3A3F : 0xFFE6E6EC;
            fill(g, wx + col, wy, 1, h, col < 12 ? side : bg);
            if (col >= 15 && col < 36) {
                fill(g, wx + col, wy + 7, 1, 2, dark ? 0xFF5A5A60 : 0xFFD8D8DE);
                fill(g, wx + col, wy + 12, 1, 2, dark ? 0xFF4A4A50 : 0xFFE4E4EA);
                if (col < 28) fill(g, wx + col, wy + 17, 1, 2, dark ? 0xFF4A4A50 : 0xFFE4E4EA);
            }
            if (col >= 2 && col < 10) fill(g, wx + col, wy + 8, 1, 2, Theme.ACCENT);
            if (col >= 2 && col < 8) fill(g, wx + col, wy + 13, 1, 1, dark ? 0xFF6A6A70 : 0xFFB8B8C0);
        }
        fill(g, x + 10, y + 9, 2, 2, Theme.RED);
        fill(g, x + 13, y + 9, 2, 2, Theme.YELLOW);
        fill(g, x + 16, y + 9, 2, 2, Theme.GREEN);
        outline(g, x + 8, y + 7, 40, 24, 1, 0x33000000);
    }

    // ---- rows
    private void rowLabel(GuiGraphics g, int i, String label, int color) {
        text(g, label, X0 + 10, 26 + i * ROW_H + 8, color, false, 120);
        if (i > 0) Ui.separator(g, X0 + 10, 26 + i * ROW_H, CW - 20);
    }

    private int sliderX() {
        return X0 + CW - 10 - SLIDER_W;
    }

    private void display(GuiGraphics g, int mx, int my) {
        Ui.group(g, X0, 26, CW, 3 * ROW_H);
        rowLabel(g, 0, tr("os.retrotech.set.brightness"), Theme.TEXT);
        glyph(g, OsAtlas.G_SUN_S, sliderX() - 11, 26 + 8, Theme.TEXT2);
        Ui.slider(g, sliderX(), 26 + 7, SLIDER_W, (OsConfig.BRIGHTNESS.get() - 40) / 60F);
        rowLabel(g, 1, tr("os.retrotech.set.crt"), Theme.TEXT);
        Ui.toggle(g, X0 + CW - 28, 26 + ROW_H + 6, OsConfig.CRT.get());
        rowLabel(g, 2, tr("os.retrotech.set.camera"), Theme.TEXT);
        Ui.toggle(g, X0 + CW - 28, 26 + 2 * ROW_H + 6, OsConfig.CAMERA.get());
        text(g, tr("os.retrotech.set.crt_note"), X0 + 2, 26 + 3 * ROW_H + 6, Theme.TEXT3, false, CW);
    }

    private void sound(GuiGraphics g, int mx, int my) {
        Ui.group(g, X0, 26, CW, 2 * ROW_H);
        rowLabel(g, 0, tr("os.retrotech.set.volume"), Theme.TEXT);
        glyph(g, OsAtlas.G_SPEAKER_S, sliderX() - 9, 26 + 7, Theme.TEXT2);
        Ui.slider(g, sliderX(), 26 + 7, SLIDER_W, OsConfig.VOLUME.get() / 100F);
        rowLabel(g, 1, tr("os.retrotech.set.clicks"), Theme.TEXT);
        Ui.toggle(g, X0 + CW - 28, 26 + ROW_H + 6, OsConfig.CLICKS.get());
        text(g, tr("os.retrotech.set.music_note"), X0 + 2, 26 + 2 * ROW_H + 6, Theme.TEXT3, false, CW);
        int[] b = folderButton();
        Ui.button(g, b[0], b[1], tr("os.retrotech.music.open"), OsAtlas.G_FOLDER, false, 0, in(b[0], b[1], b[2], b[3], mx, my));
    }

    private int[] folderButton() {
        int w = Ui.buttonWidth(tr("os.retrotech.music.open"), OsAtlas.G_FOLDER);
        return new int[] {X0, 26 + 2 * ROW_H + 18, w, Ui.BTN_H};
    }

    private void general(GuiGraphics g, int mx, int my) {
        Ui.group(g, X0, 26, CW, 92);
        sprite(g, OsAtlas.BRAND, X0 + 17, 40);
        textBig(g, tr("os.retrotech.name"), X0 + 56, 36, Theme.TEXT, 2, true, CW - 62);
        text(g, tr("os.retrotech.version"), X0 + 56, 54, Theme.TEXT2, false, CW - 62);
        var level = Minecraft.getInstance().level;
        String[][] spec = {
                {tr("os.retrotech.about.computer"), tr("os.retrotech.about.computer_v")},
                {tr("os.retrotech.about.cpu"), tr("os.retrotech.about.cpu_v")},
                {tr("os.retrotech.about.memory"), tr("os.retrotech.about.memory_v")},
                {tr("os.retrotech.about.world"), level != null ? tr("os.retrotech.shell.day", WorldInfo.time(level)[2]) : "—"}};
        for (int i = 0; i < spec.length; i++) {
            text(g, spec[i][0], X0 + 56, 68 + i * 10, Theme.TEXT2, false, 60);
            text(g, spec[i][1], X0 + 124, 68 + i * 10, Theme.TEXT, false, CW - 130);
        }
        int y0 = 126;
        Ui.group(g, X0, y0, CW, 2 * ROW_H);
        text(g, tr("os.retrotech.set.clock"), X0 + 10, y0 + 8, Theme.TEXT, false, 120);
        String[] seg = {tr("os.retrotech.set.h12"), tr("os.retrotech.set.h24")};
        Ui.segmented(g, X0 + CW - 80, y0 + 4, 70, 14, seg, OsConfig.CLOCK_24H.get() ? 1 : 0, mx, my);
        Ui.separator(g, X0 + 10, y0 + ROW_H, CW - 20);
        float over = com.retrotech.client.os.Anim.hover(X0, y0 + ROW_H, 30, in(X0, y0 + ROW_H, CW, ROW_H, mx, my));
        if (over > 0.02F) rect(g, X0 + 1, y0 + ROW_H + 1, CW - 2, ROW_H - 2, 2, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * over)));
        glyph(g, OsAtlas.G_POWER, X0 + 10, y0 + ROW_H + 6, Theme.BAD);
        text(g, tr("os.retrotech.set.power"), X0 + 24, y0 + ROW_H + 8, Theme.BAD, false, 150);
        glyph(g, OsAtlas.G_CHEV_R, X0 + CW - 14, y0 + ROW_H + 7, Theme.TEXT3);
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean click(int mx, int my) {
        for (int k = 0; k < ICONS.length; k++) {
            if (in(5, 52 + k * 16, SIDE - 10, 14, mx, my)) {
                os.click();
                if (page != k) pageAt = System.nanoTime();
                page = k;
                return true;
            }
        }
        switch (page) {
            case 0 -> {
                for (int k = 0; k < OsAtlas.WALLPAPERS.length; k++) {
                    int[] r = thumb(k);
                    if (my < GRID_TOP) break;
                    if (in(r[0], r[1], r[2], r[3] + 11, mx, my)) { os.click(); os.setWallpaper(k); return true; }
                }
                int[] b = randomButton();
                if (in(b[0], b[1], b[2], b[3], mx, my)) {
                    os.click();
                    int n = OsAtlas.WALLPAPERS.length, cur = os.wallpaper();
                    os.setWallpaper((cur + 1 + (int) (Math.random() * (n - 1))) % n);
                    return true;
                }
            }
            case 1 -> {
                for (int k = 0; k < 3; k++) {
                    if (in(modeX(k), 47, 56, 47, mx, my)) { os.click(); set(OsConfig.APPEARANCE, k); return true; }
                }
                for (int k = 0; k < Theme.ACCENTS.length; k++) {
                    if (in(X0 + 9 + k * 17, 138, 13, 13, mx, my)) { os.click(); set(OsConfig.ACCENT, k); return true; }
                }
                if (in(X0, 160, CW, 26, mx, my)) { os.click(); set(OsConfig.GLASS, !OsConfig.GLASS.get()); return true; }
                if (OsConfig.GLASS.get()) {
                    for (int k = 0; k < com.retrotech.client.os.Glass.TINTS.length; k++) {
                        if (in(X0 + 9 + k * 17, 189, 13, 13, mx, my)) { os.click(); set(OsConfig.GLASS_TINT, k); return true; }
                    }
                }
            }
            case 2 -> {
                if (in(sliderX() - 4, 26, SLIDER_W + 8, ROW_H, mx, my)) { dragging = 0; drag(mx, my); return true; }
                if (in(X0, 26 + ROW_H, CW, ROW_H, mx, my)) { os.click(); set(OsConfig.CRT, !OsConfig.CRT.get()); return true; }
                if (in(X0, 26 + 2 * ROW_H, CW, ROW_H, mx, my)) { os.click(); set(OsConfig.CAMERA, !OsConfig.CAMERA.get()); return true; }
            }
            case 3 -> {
                if (in(sliderX() - 4, 26, SLIDER_W + 8, ROW_H, mx, my)) { dragging = 1; drag(mx, my); return true; }
                if (in(X0, 26 + ROW_H, CW, ROW_H, mx, my)) { os.click(); set(OsConfig.CLICKS, !OsConfig.CLICKS.get()); return true; }
                int[] b = folderButton();
                if (in(b[0], b[1], b[2], b[3], mx, my)) {
                    os.click();
                    com.retrotech.client.music.Library.rescan();
                    net.minecraft.Util.getPlatform().openFile(com.retrotech.client.music.Library.folder().toFile());
                    return true;
                }
            }
            case 5 -> {
                return lockClick(mx, my);
            }
            default -> {
                int seg = Ui.segmentAt(X0 + CW - 80, 130, 70, 14, 2, mx, my);
                if (seg >= 0) { os.click(); set(OsConfig.CLOCK_24H, seg == 1); return true; }
                if (in(X0, 126 + ROW_H, CW, ROW_H, mx, my)) { os.shutdown(); return true; }
            }
        }
        return false;
    }

    // ---- экран блокировки
    private static final int[] IDLE = {0, 1, 5, 15};
    /** Ввод пароля: 0 — нет, 1 — новый, 2 — повтор. */
    private int pinStep;
    private final StringBuilder pinBuf = new StringBuilder();
    private String pinFirst, pinMsg;

    private static final int LA = 26, LB = LA + 2 * ROW_H + 10, LC = LB + 2 * ROW_H + 10;

    private void lockPage(GuiGraphics g, int mx, int my) {
        // при входе и автоблокировка
        Ui.group(g, X0, LA, CW, 2 * ROW_H);
        text(g, tr("os.retrotech.lock.on_open"), X0 + 10, LA + 8, Theme.TEXT, false, CW - 50);
        Ui.toggle(g, X0 + CW - 28, LA + 6, OsConfig.LOCK_ON_OPEN.get());
        Ui.separator(g, X0 + 10, LA + ROW_H, CW - 20);
        text(g, tr("os.retrotech.lock.idle"), X0 + 10, LA + ROW_H + 8, Theme.TEXT, false, CW - 128);
        String[] seg = {tr("os.retrotech.lock.never"), "1 " + tr("os.retrotech.lock.m"), "5 " + tr("os.retrotech.lock.m"), "15 " + tr("os.retrotech.lock.m")};
        int cur = 0;
        for (int i = 0; i < IDLE.length; i++) if (IDLE[i] == OsConfig.LOCK_IDLE.get()) cur = i;
        Ui.segmented(g, X0 + CW - 118, LA + ROW_H + 4, 110, 14, seg, cur, mx, my);
        // пароль
        Ui.group(g, X0, LB, CW, 2 * ROW_H);
        boolean has = !OsConfig.LOCK_PIN.get().isEmpty();
        if (pinStep == 0) {
            text(g, tr("os.retrotech.lock.password"), X0 + 10, LB + 8, Theme.TEXT, false, 90);
            String state = tr(has ? "os.retrotech.lock.pin_set" : "os.retrotech.lock.pin_none");
            String btn = tr(has ? "os.retrotech.lock.change" : "os.retrotech.lock.set");
            int bw = Ui.buttonWidth(btn, null);
            text(g, state, X0 + 100, LB + 8, Theme.TEXT2, false, CW - 116 - bw);
            Ui.button(g, X0 + CW - 8 - bw, LB + 4, btn, null, false, 0, in(X0 + CW - 8 - bw, LB + 4, bw, Ui.BTN_H, mx, my));
        } else {
            String label = tr(pinStep == 1 ? "os.retrotech.lock.new_pin" : "os.retrotech.lock.repeat_pin");
            text(g, label, X0 + 10, LB + 8, Theme.TEXT, false, CW - 120);
            int fx = X0 + CW - 104;
            rect(g, fx, LB + 4, 96, 14, 3, Theme.CONTROL);
            outline(g, fx, LB + 4, 96, 14, 3, Theme.ACCENT);
            for (int i = 0; i < pinBuf.length(); i++) disc(g, fx + 6 + i * 9, LB + 8, 6, Theme.TEXT);
            if (pinBuf.isEmpty() && (System.nanoTime() / 530_000_000L) % 2 == 0) fill(g, fx + 5, LB + 7, 1, 8, Theme.ACCENT);
        }
        Ui.separator(g, X0 + 10, LB + ROW_H, CW - 20);
        if (pinStep != 0) {
            String hint = pinMsg != null ? tr(pinMsg) : tr("os.retrotech.lock.pin_hint");
            text(g, hint, X0 + 10, LB + ROW_H + 8, pinMsg != null ? Theme.BAD : Theme.TEXT3, false, CW - 20);
        } else if (has) {
            boolean ov = in(X0, LB + ROW_H, CW, ROW_H, mx, my);
            if (ov) rect(g, X0 + 1, LB + ROW_H + 1, CW - 2, ROW_H - 2, 2, Theme.HOVER);
            text(g, tr("os.retrotech.lock.remove_pin"), X0 + 10, LB + ROW_H + 8, Theme.BAD, false, CW - 20);
        } else {
            text(g, tr("os.retrotech.lock.no_pin_hint"), X0 + 10, LB + ROW_H + 8, Theme.TEXT3, false, CW - 20);
        }
        // уведомления на экране блокировки
        Ui.group(g, X0, LC, CW, ROW_H);
        text(g, tr("os.retrotech.lock.show_notes"), X0 + 10, LC + 8, Theme.TEXT, false, CW - 50);
        Ui.toggle(g, X0 + CW - 28, LC + 6, OsConfig.LOCK_NOTES.get());
        // заблокировать сейчас
        String now = tr("os.retrotech.lock.lock");
        int bw = Ui.buttonWidth(now, OsAtlas.G_LOCK);
        int by = LC + ROW_H + 10;
        Ui.button(g, X0, by, now, OsAtlas.G_LOCK, true, 0xFF5E5CE6, in(X0, by, bw, Ui.BTN_H, mx, my));
        text(g, "Ctrl+Shift+Q", X0 + bw + 8, by + 3, Theme.TEXT3, false, CW - bw - 10);
    }

    private boolean lockClick(int mx, int my) {
        if (in(X0, LA, CW, ROW_H, mx, my)) { os.click(); set(OsConfig.LOCK_ON_OPEN, !OsConfig.LOCK_ON_OPEN.get()); return true; }
        int k = Ui.segmentAt(X0 + CW - 118, LA + ROW_H + 4, 110, 14, IDLE.length, mx, my);
        if (k >= 0) { os.click(); set(OsConfig.LOCK_IDLE, IDLE[k]); return true; }
        boolean has = !OsConfig.LOCK_PIN.get().isEmpty();
        if (pinStep == 0) {
            String btn = tr(has ? "os.retrotech.lock.change" : "os.retrotech.lock.set");
            int bw = Ui.buttonWidth(btn, null);
            if (in(X0 + CW - 8 - bw, LB + 4, bw, Ui.BTN_H, mx, my)) {
                os.click();
                pinStep = 1;
                pinBuf.setLength(0);
                pinMsg = null;
                return true;
            }
            if (has && in(X0, LB + ROW_H, CW, ROW_H, mx, my)) { os.click(); set(OsConfig.LOCK_PIN, ""); return true; }
        }
        if (in(X0, LC, CW, ROW_H, mx, my)) { os.click(); set(OsConfig.LOCK_NOTES, !OsConfig.LOCK_NOTES.get()); return true; }
        String now = tr("os.retrotech.lock.lock");
        int bw = Ui.buttonWidth(now, OsAtlas.G_LOCK);
        if (in(X0, LC + ROW_H + 10, bw, Ui.BTN_H, mx, my)) { os.lockNow(); return true; }
        return false;
    }

    @Override
    public boolean key(int key, int mods) {
        if (page != 5 || pinStep == 0) return false;
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE) {
            if (!pinBuf.isEmpty()) pinBuf.setLength(pinBuf.length() - 1);
            return true;
        }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            if (pinBuf.length() < 4) {
                pinMsg = "os.retrotech.lock.pin_short";
                return true;
            }
            if (pinStep == 1) {
                pinFirst = pinBuf.toString();
                pinBuf.setLength(0);
                pinStep = 2;
                pinMsg = null;
            } else if (pinBuf.toString().equals(pinFirst)) {
                set(OsConfig.LOCK_PIN, com.retrotech.client.os.OsScreen.hashPin(pinFirst));
                pinStep = 0;
                pinBuf.setLength(0);
                pinFirst = null;
                pinMsg = null;
                os.click();
            } else {
                pinBuf.setLength(0);
                pinStep = 1;
                pinMsg = "os.retrotech.lock.pin_mismatch";
            }
            return true;
        }
        return true;
    }

    @Override
    public boolean typed(char c) {
        if (page != 5 || pinStep == 0) return false;
        if (c >= '0' && c <= '9' && pinBuf.length() < 8) {
            pinBuf.append(c);
            if (pinMsg != null && pinMsg.equals("os.retrotech.lock.pin_short")) pinMsg = null;
        }
        return true;
    }

    @Override
    public boolean back() {
        if (pinStep != 0) {
            pinStep = 0;
            pinBuf.setLength(0);
            pinMsg = null;
            return true;
        }
        return false;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (page != 0) return false;
        wallScrollTarget -= (float) delta * 30;
        return true;
    }

    @Override
    public void drag(int mx, int my) {
        if (dragging < 0) return;
        float f = Ui.sliderValue(sliderX(), SLIDER_W, mx);
        if (dragging == 0) OsConfig.BRIGHTNESS.set(Math.round(40 + f * 60));
        else OsConfig.VOLUME.set(Math.round(f * 100));
    }

    @Override
    public void release() {
        if (dragging >= 0) {
            dragging = -1;
            OsConfig.SPEC.save();
        }
    }

    private static <T> void set(ModConfigSpec.ConfigValue<T> v, T value) {
        v.set(value);
        OsConfig.SPEC.save();
    }
}
