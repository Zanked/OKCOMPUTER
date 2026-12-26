package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Glass;
import com.retrotech.client.os.Notifs;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * «Настройки» телефона, как в iOS: список групп со стрелками и страницы — «Экран и яркость» (светлая, тёмная,
 * авто и яркость), «Обои», «Оформление» (акцент, Liquid Glass и его цвет), «Звуки». Всё своё, не как на компьютере.
 */
final class PhoneSettings implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13;
    private static final int BLUE = 0xFF0A84FF;

    private enum Page { MAIN, DISPLAY, WALLPAPER, STYLE, SOUNDS }

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();
    private final String color;
    private final PhoneOs os;
    private Page page = Page.MAIN;
    private long pageAt;
    private boolean forward = true;
    private float scroll, target, max;
    private int pressX, pressY;
    private float scrollStart;
    private boolean pressed, moved;
    /** Тянем ползунок: 0 — нет, 1 — яркость, 2 — громкость; его рамка. */
    private int slider;
    private final int[][] sliderBox = new int[3][];

    PhoneSettings(String color, PhoneOs os) {
        this.color = color;
        this.os = os;
    }

    private PhonePrefs.P prefs() {
        return PhonePrefs.get(color);
    }

    void showWallpapers() {
        page = Page.WALLPAPER;
        pageAt = System.nanoTime() - 1_000_000_000L;
        scroll = target = 0;
    }

    private void go(Page p) {
        forward = p != Page.MAIN;
        page = p;
        pageAt = System.nanoTime();
        scroll = target = 0;
        PhoneOs.click(1.3F);
    }

    @Override
    public boolean back() {
        if (page == Page.MAIN) return false;
        go(Page.MAIN);
        return true;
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
        float in = Anim.easeOut(Math.min(1, (System.nanoTime() - pageAt) / 2.2e8F));
        int y0 = TOP + (page == Page.MAIN ? 1 : 12), y = y0 - Math.round(scroll), start = y;
        g.pose().pushPose();
        g.pose().translate(Math.round((forward ? 16 : -16) * (1 - in)), 0, 0);
        try {
            y = switch (page) {
                case MAIN -> main(g, y, mx, my);
                case DISPLAY -> display(g, y, mx, my);
                case WALLPAPER -> wallpapers(g, y, mx, my);
                case STYLE -> style(g, y, mx, my);
                case SOUNDS -> sounds(g, y, mx, my);
            };
        } finally {
            g.pose().popPose();
        }
        max = Math.max(0, y - start - (H - 8 - y0));
        target = Math.max(0, Math.min(max, target));
        fill(g, 0, 0, W, TOP, Theme.BG2);
        if (page != Page.MAIN) {
            fill(g, 0, TOP, W, 11, Theme.BG2);
            boolean ob = in(0, TOP, 70, 11, mx, my);
            int c = ob ? Theme.mix(Theme.ACCENT, Theme.BG2, 0.35F) : Theme.ACCENT;
            glyph(g, OsAtlas.G_CHEV_L, 5, TOP + 2, c);
            text(g, tr("os.retrotech.phone.settings"), 12, TOP + 2, c, false, 60);
            hits.add(new Hit(0, TOP, 70, 11, this::back));
            if (scroll > 2) fill(g, 0, TOP + 11, W, 1, Theme.SEP);
        } else if (scroll > 2) fill(g, 0, TOP, W, 1, Theme.SEP);
    }

    private int title(GuiGraphics g, String s, int y) {
        text(g, s, 7, y + 3, Theme.TEXT, true, W - 14);
        return y + 18;
    }

    private int header(GuiGraphics g, String s, int y) {
        text(g, s, 9, y, Theme.TEXT2, false, W - 18);
        return y + 10;
    }

    // ------------------------------------------------------------------ главная
    private int main(GuiGraphics g, int y, int mx, int my) {
        PhonePrefs.P p = prefs();
        y = title(g, tr("os.retrotech.phone.settings"), y);
        var player = Minecraft.getInstance().player;
        rect(g, 6, y, W - 12, 26, 6, Theme.CARD);
        if (player != null) {
            playerFace(g, player.getSkin(), 11, y + 5, 16);
            text(g, player.getGameProfile().getName(), 32, y + 5, Theme.TEXT, true, W - 44);
        }
        int at = color.indexOf('@');                                     // ключ данных — «цвет@номер», а название есть у цвета
        text(g, tr("os.retrotech.phone.model." + (at < 0 ? color : color.substring(0, at))), 32, y + 14, Theme.TEXT2, false, W - 44);
        y += 32;
        rect(g, 6, y, W - 12, 2 * 16, 6, Theme.CARD);
        y = toggle(g, y, OsAtlas.G_WIFI, BLUE, tr("os.retrotech.phone.s.wifi"), p.wifi, mx, my, () -> {
            p.wifi = !p.wifi;
            PhonePrefs.save();
        }, true);
        y = toggle(g, y, OsAtlas.G_MOON, 0xFF5E5CE6, tr("os.retrotech.phone.s.dnd"), Notifs.PHONE.dnd(), mx, my,
                () -> Notifs.PHONE.setDnd(Notifs.PHONE.dnd() ? 0 : 3), false);
        y += 6;
        rect(g, 6, y, W - 12, 4 * 16, 6, Theme.CARD);
        y = row(g, y, OsAtlas.G_SUN, BLUE, tr("os.retrotech.phone.s.display"), mx, my, () -> go(Page.DISPLAY), true);
        y = row(g, y, OsAtlas.G_IMAGE, 0xFF32ADE6, tr("os.retrotech.phone.wallpaper"), mx, my, () -> go(Page.WALLPAPER), true);
        y = row(g, y, OsAtlas.G_APPEARANCE, 0xFFAF52DE, tr("os.retrotech.phone.s.style"), mx, my, () -> go(Page.STYLE), true);
        y = row(g, y, OsAtlas.G_GRID, 0xFF34C759, tr("os.retrotech.phone.s.home"), mx, my, () -> {
            PhoneOs.click(1.3F);
            os.editHome();
        }, false);
        y += 6;
        rect(g, 6, y, W - 12, 2 * 16, 6, Theme.CARD);
        y = row(g, y, OsAtlas.G_SPEAKER, 0xFFFF2D55, tr("os.retrotech.phone.s.sounds"), mx, my, () -> go(Page.SOUNDS), true);
        y = toggle(g, y, OsAtlas.G_BELL, 0xFFFF3B30, tr("os.retrotech.phone.s.notes"), p.lockNotes, mx, my, () -> {
            p.lockNotes = !p.lockNotes;
            PhonePrefs.save();
        }, false);
        y += 8;
        textCentered(g, "ParanoidOS Mobile", W / 2, y, Theme.TEXT3, false, W - 12);
        return y + 14;
    }

    // ------------------------------------------------------------------ экран и яркость
    private int display(GuiGraphics g, int y, int mx, int my) {
        PhonePrefs.P p = prefs();
        y = title(g, tr("os.retrotech.phone.s.display"), y);
        y = header(g, tr("os.retrotech.set.mode"), y);
        int ch = 66;
        rect(g, 6, y, W - 12, ch, 6, Theme.CARD);
        textCentered(g, tr("os.retrotech.set.appearance" + p.appearance), W / 2, y + ch - 12, Theme.TEXT2, false, W - 20);
        int pw = 22, ph = 34, gap = (W - 12 - 3 * pw) / 4;
        for (int i = 0; i < 3; i++) {
            int x = 6 + gap + i * (pw + gap), py = y + 5;
            boolean sel = p.appearance == i;
            phoneThumb(g, x, py, pw, ph, i);
            if (sel) outline(g, x - 2, py - 2, pw + 4, ph + 4, 5, Theme.ACCENT);
            int rx = x + pw / 2 - 4, ry = py + ph + 5;
            if (sel) {
                disc(g, rx, ry, 8, Theme.ACCENT);
                glyphCentered(g, OsAtlas.G_CHECK, rx + 4, ry + 4, Theme.WHITE);
            } else outline(g, rx, ry, 8, 8, 4, Theme.TEXT3);
            int k = i;
            hits.add(new Hit(x - gap / 2, y, pw + gap, ch, () -> {
                p.appearance = k;
                PhonePrefs.save();
                PhoneOs.click(1.3F);
            }));
        }
        y += ch + 4;
        text(g, tr("os.retrotech.phone.s.auto_note"), 9, y, Theme.TEXT3, false, W - 18);
        y += 14;
        y = header(g, tr("os.retrotech.set.brightness"), y);
        rect(g, 6, y, W - 12, 20, 6, Theme.CARD);
        y = slider(g, y, 1, (p.brightness - 40) / 60F, OsAtlas.G_SUN_S, OsAtlas.G_SUN);
        return y + 8;
    }

    /** Маленький телефон: светлый, тёмный или пополам (авто). */
    private static void phoneThumb(GuiGraphics g, int x, int y, int w, int h, int mode) {
        int light = 0xFFF2F2F6, dark = 0xFF1C1C1E;
        rect(g, x, y, w, h, 4, mode == 1 ? dark : light);
        if (mode == 2) rect(g, x + w / 2, y, w - w / 2, h, 4, dark, TR | BR);
        outline(g, x, y, w, h, 4, 0x33000000);
        for (int i = 0; i < 3; i++) {
            int ry = y + 7 + i * 7;
            fill(g, x + 3, ry, w / 2 - 3, 4, mode == 1 ? 0xFF2C2C2F : 0xFFFFFFFF);
            fill(g, x + w / 2, ry, w / 2 - 3, 4, mode == 0 ? 0xFFFFFFFF : 0xFF2C2C2F);
        }
        fill(g, x + w / 2 - 4, y + 2, 8, 1, mode == 0 ? 0x33000000 : 0x55FFFFFF);
    }

    // ------------------------------------------------------------------ обои
    private int wallpapers(GuiGraphics g, int y, int mx, int my) {
        y = title(g, tr("os.retrotech.phone.wallpaper"), y);
        String cur = prefs().wall;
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
        return y + gh + 10;
    }

    // ------------------------------------------------------------------ оформление
    private int style(GuiGraphics g, int y, int mx, int my) {
        PhonePrefs.P p = prefs();
        y = title(g, tr("os.retrotech.phone.s.style"), y);
        y = header(g, tr("os.retrotech.phone.s.accent"), y);
        rect(g, 6, y, W - 12, 30, 6, Theme.CARD);
        y = swatches(g, y, Theme.ACCENTS, p.accent, mx, my, k -> {
            p.accent = k;
            PhonePrefs.save();
        });
        textCentered(g, tr("os.retrotech.accent." + Theme.ACCENT_KEYS[p.accent]), W / 2, y - 11, Theme.TEXT2, false, W - 20);
        y += 6;
        rect(g, 6, y, W - 12, 16, 6, Theme.CARD);
        y = toggle(g, y, OsAtlas.G_DROP, 0xFF32ADE6, tr("os.retrotech.set.glass"), p.glass, mx, my, () -> {
            p.glass = !p.glass;
            PhonePrefs.save();
        }, false);
        y += 3;
        text(g, tr("os.retrotech.phone.s.glass_sub"), 9, y, Theme.TEXT3, false, W - 18);
        y += 13;
        y = header(g, tr("os.retrotech.phone.s.tint"), y);
        rect(g, 6, y, W - 12, 30, 6, Theme.CARD);
        float was = fade;
        if (!p.glass) fade = was * 0.4F;
        try {
            y = swatches(g, y, Glass.TINTS, p.tint, p.glass ? mx : -999, my, k -> {
                if (!p.glass) return;                               // без стекла цвет не выбирается
                p.tint = k;
                PhonePrefs.save();
            });
            textCentered(g, tr("os.retrotech.glass." + Glass.TINT_KEYS[p.tint]), W / 2, y - 11, Theme.TEXT2, false, W - 20);
        } finally {
            fade = was;
        }
        return y + 8;
    }

    /** Ряд из восьми цветных кружков; выбранный — с кольцом. Возвращает низ карточки (30 px). */
    private int swatches(GuiGraphics g, int y, int[] colors, int sel, int mx, int my, java.util.function.IntConsumer pick) {
        int d = 10, gap = 3, total = colors.length * d + (colors.length - 1) * gap, x0 = W / 2 - total / 2;
        for (int i = 0; i < colors.length; i++) {
            int x = x0 + i * (d + gap), cy = y + 4;
            boolean over = in(x - 1, cy - 1, d + 2, d + 2, mx, my);
            if (i == sel) outline(g, x - 2, cy - 2, d + 4, d + 4, 6, Theme.TEXT2);
            else if (over) outline(g, x - 1, cy - 1, d + 2, d + 2, 5, Theme.TEXT3);
            disc(g, x, cy, d, colors[i] == 0xFFFFFFFF ? 0xFFE5E5EA : colors[i]);
            if (colors[i] == 0xFFFFFFFF) outline(g, x, cy, d, d, 5, 0x33000000);
            int k = i;
            hits.add(new Hit(x - 1, cy - 2, d + 3, d + 4, () -> {
                pick.accept(k);
                PhoneOs.click(1.3F);
            }));
        }
        return y + 30;
    }

    // ------------------------------------------------------------------ звуки
    private int sounds(GuiGraphics g, int y, int mx, int my) {
        PhonePrefs.P p = prefs();
        y = title(g, tr("os.retrotech.phone.s.sounds"), y);
        y = header(g, tr("os.retrotech.phone.s.volume"), y);
        rect(g, 6, y, W - 12, 20, 6, Theme.CARD);
        y = slider(g, y, 2, PhonePrefs.volume() / 100F, OsAtlas.G_SPEAKER_1, OsAtlas.G_SPEAKER);
        y += 6;
        rect(g, 6, y, W - 12, 16, 6, Theme.CARD);
        y = toggle(g, y, OsAtlas.G_SPEAKER_S, 0xFFFF9F0A, tr("os.retrotech.phone.s.clicks"), p.clicks, mx, my, () -> {
            p.clicks = !p.clicks;
            PhonePrefs.save();
        }, false);
        return y + 8;
    }

    // ------------------------------------------------------------------ строки
    private int slider(GuiGraphics g, int y, int id, float v, Sprite lo, Sprite hi) {
        v = Math.max(0, Math.min(1, v));
        glyphCentered(g, lo, 15, y + 10, Theme.TEXT2);
        glyphCentered(g, hi, W - 15, y + 10, Theme.TEXT2);
        int sx = 24, sw = W - 48, sy = y + 9;
        pill(g, sx, sy, sw, 3, Theme.CONTROL2);
        int fw = Math.round(sw * v);
        if (fw > 0) pill(g, sx, sy, Math.max(3, fw), 3, Theme.ACCENT);
        int kx = sx + fw - 4;
        disc(g, kx, sy - 3, 9, 0x26000000);
        disc(g, kx, sy - 4, 9, Theme.WHITE);
        outline(g, kx, sy - 4, 9, 9, 4, 0x1A000000);
        sliderBox[id] = new int[] {sx, y, sw, 20};
        hits.add(new Hit(sx - 6, y, sw + 12, 20, () -> {}));
        return y + 20;
    }

    private int row(GuiGraphics g, int y, Sprite icon, int color, String label, int mx, int my, Runnable r, boolean sep) {
        int rh = 16;
        if (in(6, y, W - 12, rh, mx, my)) fill(g, 6, y, W - 12, rh, Theme.HOVER);
        rect(g, 10, y + 3, 10, 10, 3, color);
        glyphCentered(g, icon, 15, y + 8, Theme.WHITE);
        text(g, label, 25, y + 4, Theme.TEXT, false, W - 46);
        glyph(g, OsAtlas.G_CHEV_R, W - 14, y + 4, Theme.TEXT3);
        if (sep) fill(g, 25, y + rh - 1, W - 31, 1, Theme.SEP);
        hits.add(new Hit(6, y, W - 12, rh, r));
        return y + rh;
    }

    private int toggle(GuiGraphics g, int y, Sprite icon, int color, String label, boolean on, int mx, int my, Runnable r, boolean sep) {
        int rh = 16;
        rect(g, 10, y + 3, 10, 10, 3, color);
        glyphCentered(g, icon, 15, y + 8, Theme.WHITE);
        text(g, label, 25, y + 4, Theme.TEXT, false, W - 57);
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

    // ------------------------------------------------------------------ касания
    private void setSlider(int x) {
        int[] b = sliderBox[slider];
        if (b == null) return;
        float v = Math.max(0, Math.min(1, (x - b[0]) / (float) b[2]));
        if (slider == 1) prefs().brightness = Math.round(40 + v * 60);
        else {
            PhonePrefs.setVolume(Math.round(v * 100));
            com.retrotech.client.music.MusicPlayer.phoneVolume = PhonePrefs.volume();
        }
    }

    @Override
    public void press(int x, int y) {
        pressX = x;
        pressY = y;
        pressed = true;
        moved = false;
        scrollStart = target;
        slider = 0;
        for (int i = 1; i < sliderBox.length; i++) {
            int[] b = sliderBox[i];
            if (b != null && (page == Page.DISPLAY ? i == 1 : page == Page.SOUNDS && i == 2) && in(b[0] - 6, b[1], b[2] + 12, b[3], x, y)) {
                slider = i;
                setSlider(x);
            }
        }
    }

    @Override
    public void drag(int x, int y) {
        if (!pressed) return;
        if (slider != 0) {
            setSlider(x);
            return;
        }
        if (Math.abs(y - pressY) > 3) moved = true;
        if (moved) target = Math.max(0, Math.min(max, scrollStart - (y - pressY)));
    }

    @Override
    public void release(int x, int y) {
        if (slider != 0) {
            slider = 0;
            PhonePrefs.save();
        } else if (pressed && !moved && y >= TOP) {
            if (y < TOP + 11 && page != Page.MAIN) back();
            else for (int i = hits.size() - 1; i >= 0; i--) {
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
