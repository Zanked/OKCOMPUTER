package com.retrotech.client.os.apps;

import static com.retrotech.client.os.gen.OsLayout.*;

import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.os.gen.OsLayout;
import com.retrotech.config.OsConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/** «Настройки»: обои, экран, звук, система. Значения хранятся в клиентском конфиге. */
public class SettingsApp implements OsApp {
    private static final ResourceLocation OVERLAY = OsDraw.tex("ov_settings");
    private static final int[][] NAV = {G_NAV_0, G_NAV_1, G_NAV_2, G_NAV_3};
    private static final int[][] NAV_T = {G_NAV_T_0, G_NAV_T_1, G_NAV_T_2, G_NAV_T_3};
    private static final int[][] WALLS = {G_WALL_0, G_WALL_1, G_WALL_2, G_WALL_3, G_WALL_4, G_WALL_5};
    private static final int SLIDER_X0 = 344, SLIDER_X1 = 448;

    private enum Kind { SWITCH, SLIDER, CLOCK, POWER }
    private record Row(String key, Kind kind, ModConfigSpec.ConfigValue<?> value, int min, int max) {}

    private static final Row[][] PAGES = {
            {},
            {new Row("crt", Kind.SWITCH, OsConfig.CRT, 0, 0), new Row("brightness", Kind.SLIDER, OsConfig.BRIGHTNESS, 40, 100),
                    new Row("camera", Kind.SWITCH, OsConfig.CAMERA, 0, 0)},
            {new Row("volume", Kind.SLIDER, OsConfig.VOLUME, 0, 100), new Row("clicks", Kind.SWITCH, OsConfig.CLICKS, 0, 0)},
            {new Row("clock", Kind.CLOCK, OsConfig.CLOCK_24H, 0, 0), new Row("power", Kind.POWER, null, 0, 0)}};

    private final OsScreen os;
    private int page;
    private Row dragging;

    public SettingsApp(OsScreen os) {
        this.os = os;
    }

    @Override
    public ResourceLocation overlay() {
        return OVERLAY;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        TitleBar.render(g, OsAtlas.APP_SETTINGS, OsDraw.tr("os.retrotech.settings"), mx, my);
        for (int k = 0; k < 4; k++) {
            if (k == page) OsDraw.nine(g, OsAtlas.PILL_HL, NAV[k]);
            else if (OsDraw.in(NAV[k], mx, my)) OsDraw.nine(g, OsAtlas.HOVER, NAV[k]);
            OsDraw.text(g, OsDraw.tr("os.retrotech.set.nav" + k), NAV_T[k][0], NAV_T[k][1], OsDraw.WHITE, false, 98);
        }
        OsDraw.text(g, OsDraw.tr("os.retrotech.name"), G_ABOUT_1[0], G_ABOUT_1[1], OsDraw.WHITE, true, 120);
        OsDraw.text(g, OsDraw.tr("os.retrotech.version"), G_ABOUT_2[0], G_ABOUT_2[1], OsDraw.LIGHT, false, 116);
        OsDraw.text(g, OsDraw.tr("os.retrotech.set.head" + page), G_HEAD[0], G_HEAD[1], OsDraw.WHITE, true, 286);

        if (page == 0) {
            int sel = os.wallpaper();
            for (int k = 0; k < WALLS.length; k++) {
                int[] r = WALLS[k];
                String name = OsLayout.WALLPAPERS[k];
                // кадрирование 480x320 под 92x56: по ширине целиком, по высоте середина
                int vh = 480 * r[3] / r[2];
                OsDraw.blit(g, OsDraw.tex("wall_" + name), r[0], r[1], r[2], r[3], 0, (320 - vh) / 2, 480, vh, 480, 320);
                OsDraw.nine(g, k == sel ? OsAtlas.FRAME_SEL : OsAtlas.FRAME, r);
                if (k != sel && OsDraw.in(r, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, r);
                OsDraw.textCentered(g, OsDraw.tr("os.retrotech.wall." + name), r[0] + r[2] / 2, r[1] + r[3] + 4,
                        k == sel ? OsDraw.WHITE : OsDraw.LIGHT, false, r[2]);
            }
            OsDraw.text(g, OsDraw.tr("os.retrotech.set.bubbles"), G_BUBBLES_T[0], G_BUBBLES_T[1], OsDraw.WHITE, false, 240);
            OsDraw.sprite(g, OsConfig.BUBBLES.get() ? OsAtlas.SWITCH_ON : OsAtlas.SWITCH_OFF, G_BUBBLES_SW[0], G_BUBBLES_SW[1]);
            return;
        }
        Row[] rows = PAGES[page];
        for (int i = 0; i < rows.length; i++) {
            Row row = rows[i];
            int y = G_ROW_Y0 + i * G_ROW_STEP;
            boolean hot = OsDraw.in(G_ROW_X, y, G_ROW_W, 28, mx, my);
            OsDraw.nine(g, hot && row.kind != Kind.SLIDER ? OsAtlas.ROW_HL : OsAtlas.ROW, G_ROW_X, y, G_ROW_W, 28);
            int room = switch (row.kind) {
                case SWITCH -> G_LABEL_MAX_SWITCH;
                case SLIDER -> G_LABEL_MAX_SLIDER;
                default -> G_LABEL_MAX_VALUE;
            };
            OsDraw.text(g, OsDraw.tr("os.retrotech.set." + row.key), G_ROW_X + 12, y + 6, OsDraw.WHITE, false, room);
            int right = G_ROW_X + G_ROW_W - 12;
            switch (row.kind) {
                case SWITCH -> OsDraw.sprite(g, (Boolean) row.value.get() ? OsAtlas.SWITCH_ON : OsAtlas.SWITCH_OFF, right - 36, y + 5);
                case SLIDER -> {
                    int v = (Integer) row.value.get();
                    float f = (v - row.min) / (float) (row.max - row.min);
                    DesktopApp.progress(g, SLIDER_X0, y + 12, SLIDER_X1 - SLIDER_X0, f, true);
                }
                case CLOCK -> {
                    String s = OsDraw.tr((Boolean) row.value.get() ? "os.retrotech.set.h24" : "os.retrotech.set.h12");
                    OsDraw.nine(g, OsAtlas.QTY, right - 64, y + 5, 64, 18);
                    OsDraw.textCentered(g, s, right - 32, y + 6, OsDraw.WHITE, false, 60);
                }
                case POWER -> OsDraw.sprite(g, OsAtlas.I_CHEVRON, right - 8, y + 8);
            }
        }
    }

    @Override
    public boolean click(int mx, int my) {
        if (TitleBar.click(os, mx, my)) return true;
        for (int k = 0; k < 4; k++) {
            if (OsDraw.in(NAV[k], mx, my)) {
                os.click();
                page = k;
                return true;
            }
        }
        if (page == 0) {
            for (int k = 0; k < WALLS.length; k++) {
                if (OsDraw.in(WALLS[k], mx, my)) {
                    os.click();
                    os.setWallpaper(k);
                    return true;
                }
            }
            if (OsDraw.in(G_ROW_X, G_BUBBLES_SW[1] - 6, G_ROW_W, 30, mx, my)) {
                os.click();
                set(OsConfig.BUBBLES, !OsConfig.BUBBLES.get());
                return true;
            }
            return false;
        }
        Row[] rows = PAGES[page];
        for (int i = 0; i < rows.length; i++) {
            Row row = rows[i];
            int y = G_ROW_Y0 + i * G_ROW_STEP;
            if (!OsDraw.in(G_ROW_X, y, G_ROW_W, 28, mx, my)) continue;
            switch (row.kind) {
                case SWITCH, CLOCK -> {
                    os.click();
                    @SuppressWarnings("unchecked")
                    ModConfigSpec.ConfigValue<Boolean> b = (ModConfigSpec.ConfigValue<Boolean>) row.value;
                    set(b, !b.get());
                }
                case SLIDER -> {
                    if (mx >= SLIDER_X0 - 8) {
                        dragging = row;
                        drag(mx, my);
                    }
                }
                case POWER -> os.shutdown();
            }
            return true;
        }
        return false;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void drag(int mx, int my) {
        if (dragging == null) return;
        float f = Math.max(0, Math.min(1, (mx - SLIDER_X0) / (float) (SLIDER_X1 - SLIDER_X0)));
        int v = Math.round(dragging.min + f * (dragging.max - dragging.min));
        ((ModConfigSpec.ConfigValue<Integer>) dragging.value).set(v);
    }

    @Override
    public void release() {
        if (dragging != null) {
            dragging = null;
            OsConfig.SPEC.save();
        }
    }

    private static <T> void set(ModConfigSpec.ConfigValue<T> v, T value) {
        v.set(value);
        OsConfig.SPEC.save();
    }
}
