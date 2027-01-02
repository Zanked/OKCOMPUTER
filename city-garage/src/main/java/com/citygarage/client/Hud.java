package com.citygarage.client;

import com.citygarage.entity.CarEntity;
import com.citygarage.net.Net;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** Поверх игры — только нужное: кнопки сбоку, когда сел (и сами уезжают), скорость снаружи машины, название новой песни. */
final class Hud {
    private static final int PLATE = 0xB81B1A22;
    private static CarEntity last;
    /** Свободная колонка рядом, пока машина стоит. */
    private static com.citygarage.block.PumpBlockEntity pump;
    private static long sat;

    static void tick(CarEntity c) {
        if (c != last) {
            sat = Util.getMillis();
            Minecraft mc = Minecraft.getInstance();
            if (c != null && mc.player != null) {                            // сел — смотрит вперёд
                mc.player.setYRot(c.getYRot());
                mc.player.yRotO = mc.player.getYRot();
                float down = c.kind().bike == null ? 8 : 15;
                mc.player.setXRot(down);
                mc.player.xRotO = down;
                mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);      // подсказка про Shift уже есть в наших
            }
        }
        last = c;
        if (c == null || c.driver() != Minecraft.getInstance().player || !com.citygarage.block.Refuel.wants(c)) pump = null;
        else if (c.tickCount % 8 == 0) {
            pump = com.citygarage.block.Refuel.near(c);
            if (pump != null && pump.busy()) pump = null;
        }
    }

    /** Стоим у колонки: сколько войдёт и сколько стоит. */
    private static void petrol(GuiGraphics g, CarEntity c, int w, int h) {
        boolean usd = ClientHooks.dollars();
        float n = c.kind().tank() - c.litres();
        String key = name(ClientSetup.FUEL), s = Ui.tr("hud.city_garage.petrol", com.citygarage.block.PumpBlockEntity.number(n), com.citygarage.block.PumpBlockEntity.money(com.citygarage.block.Refuel.price(n, usd), usd).getString());
        int kw = Math.max(13, Ui.font().width(key) + 6), full = kw + Ui.font().width(s) + 11, x = (w - full) / 2, y = 34;
        g.fill(x, y, x + full, y + 14, PLATE);
        g.fill(x, y, x + kw, y + 14, 0xFFFFB648);
        g.drawString(Ui.font(), key, x + (kw - Ui.font().width(key) + 1) / 2, y + 3, 0xFF2A1A08, false);
        g.drawString(Ui.font(), s, x + kw + 5, y + 3, 0xFFFFFFFF, false);
    }

    static void draw(GuiGraphics g, float pt) {
        Minecraft mc = Minecraft.getInstance();
        CarEntity c = ClientSetup.car();
        if (c == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
        long t = Util.getMillis();
        int w = g.guiWidth(), h = g.guiHeight();
        boolean drives = c.driver() == mc.player, plate = drives && (!Cam.inside() || c.kind().bike != null);
        if (plate) speed(g, c, pt, w - 74, h - 34);
        if (mc.screen == null) keys(g, mc, c, drives, t - sat, h - 6);
        if (drives && mc.screen == null && c.kind().tank() > 0 && (plate || t - sat < 7000 || c.tank() < 0.25F)) fuel(g, c, t, plate ? w - 74 : 6, plate ? h - 48 : 6);
        if (mc.screen != null) return;
        if (pump != null && !pump.isRemoved()) petrol(g, c, w, h);
        if (t - Cam.shown < 1600) {
            String s = Ui.tr((c.kind().bike != null && (Cam.mode == Cam.INSIDE || Cam.mode == Cam.HOOD) ? "hud.city_garage.bike.cam" : "hud.city_garage.cam") + Cam.mode);
            float a = fade(t - Cam.shown, 1600);
            int tw = Ui.font().width(s) + 14;
            g.fill((w - tw) / 2, h - 74, (w + tw) / 2, h - 60, Ui.alpha(PLATE, a));
            g.drawString(Ui.font(), s, (w - tw) / 2 + 7, h - 71, Ui.alpha(0xFFFFFFFF, Math.max(a, 0.05F)), false);
        }
        song(g, c, t, w);
    }

    /** Кнопки столбиком у левого края (справа — магнитола и скорость): выезжают, когда сел, и через несколько секунд уезжают. */
    private static void keys(GuiGraphics g, Minecraft mc, CarEntity c, boolean drives, long age, int bottom) {
        int life = 7000;
        if (age < 0 || age > life + 900) return;
        List<String> k = new ArrayList<>();
        if (ClientSetup.radio(c)) {
            add(k, name(ClientSetup.RADIO), "radio");
            add(k, arrows(ClientSetup.PREV, ClientSetup.NEXT), "song");
            add(k, arrows(ClientSetup.QUIETER, ClientSetup.LOUDER), "volume");
        }
        add(k, name(mc.options.keyTogglePerspective), "view");
        add(k, name(ClientSetup.HORN), c.kind() == com.citygarage.Kind.BICYCLE ? "bell" : "horn");
        if (drives) {
            add(k, name(ClientSetup.LIGHTS), "lights");
            add(k, name(mc.options.keyJump), c.kind().bike == null ? "hand" : "brake");
        }
        add(k, name(mc.options.keyShift), "exit");
        int n = k.size() / 2;
        float s = Math.min(1, (bottom - 30) / (n * 13F));
        for (int i = 0; i < n; i++) {
            float in = Mth.clamp((age - i * 35) / 260F, 0, 1), out = Mth.clamp((age - life - i * 35) / 260F, 0, 1), a = in * in * (3 - 2 * in) * (1 - out * out);
            if (a <= 0.02F) continue;
            String key = k.get(i * 2), what = k.get(i * 2 + 1);
            int kw = Math.max(13, Ui.font().width(key) + 6), tw = Ui.font().width(what), full = kw + tw + 11;
            g.pose().pushPose();
            g.pose().translate(4 - (full + 8) * (1 - a) * s, bottom - (n - i) * 13 * s, 0);
            g.pose().scale(s, s, 1);
            g.fill(0, 0, full, 12, Ui.alpha(PLATE, a));
            g.fill(0, 0, kw, 12, Ui.alpha(0xFFFFB648, a));
            g.drawString(Ui.font(), key, (kw - Ui.font().width(key) + 1) / 2, 2, Ui.alpha(0xFF2A1A08, Math.max(a, 0.05F)), false);
            g.drawString(Ui.font(), what, kw + 5, 2, Ui.alpha(0xFFFFFFFF, Math.max(a, 0.05F)), false);
            g.pose().popPose();
        }
    }

    private static void add(List<String> l, String key, String what) {
        l.add(key);
        l.add(Ui.tr("hud.city_garage." + what));
    }

    /** Название новой песни или громкость — маленькой плашкой сверху. */
    private static void song(GuiGraphics g, CarEntity c, long t, int w) {
        Deck d = Deck.of(c);
        if (d == null || d.state == null) return;
        boolean loud = t - Dash.volumeAt < 1400;
        if (loud && d.state.on()) {
            String s = Ui.tr("gui.city_garage.volume", Dash.volume);
            int x = (w - 110) / 2;
            g.fill(x, 6, x + 110, 28, PLATE);
            g.drawString(Ui.font(), s, x + 6, 9, 0xFFFFFFFF, false);
            for (int i = 0; i < 20; i++) g.fill(x + 6 + i * 5, 20, x + 10 + i * 5, 24, i * 5 < Dash.volume ? 0xFFFFB648 : 0x40FFFFFF);
            return;
        }
        if (!d.playing()) return;
        float a = fade(t - d.changed, 4500);
        if (a <= 0.03F) return;
        Net.Item n = d.state.now();
        String title = Dash.title(n), sub = Dash.by(d, d.state);
        int tw = Math.min(190, Math.max(Ui.font().width(title), Ui.font().width(sub))), pw = tw + 33, x = (w - pw) / 2, y = 6;
        g.fill(x, y, x + pw, y + 24, Ui.alpha(PLATE, a));
        if (a > 0.98F) Covers.draw(g, n, x + 2, y + 2, 20);
        else g.fill(x + 2, y + 2, x + 22, y + 22, Ui.alpha(0xFFB5482E, a));
        Ui.squeeze(g, title, x + 28, y + 3, Ui.alpha(0xFFFFFFFF, Math.max(a, 0.05F)), 0, tw);
        Ui.squeeze(g, sub, x + 28, y + 13, Ui.alpha(0xFFFFC978, Math.max(a, 0.05F)), 0, tw);
    }

    private static void speed(GuiGraphics g, CarEntity c, float pt, int x, int y) {
        boolean pedals = c.kind() == com.citygarage.Kind.BICYCLE;
        float v = Math.abs(c.speed()), r = pedals ? v / (float) c.kind().ride.max() : Mth.lerp(pt, c.rpmO, c.rpm);
        g.fill(x, y, x + 68, y + 28, PLATE);
        String s = String.valueOf(pedals ? Math.round(v * 72) : kmh(v));
        g.pose().pushPose();
        g.pose().translate(x + 36, y + 5, 0);
        g.pose().scale(1.5F, 1.5F, 1);
        g.drawString(Ui.font(), s, -Ui.font().width(s), 0, 0xFFFFF4D6, false);
        g.pose().popPose();
        g.drawString(Ui.font(), Ui.tr("hud.city_garage.kmh"), x + 40, y + 9, 0xFFB9B4C4, false);
        for (int i = 0; i < 14; i++) g.fill(x + 6 + i * 4, y + 21, x + 9 + i * 4, y + 24, i < r * 14 ? i > 10 && !pedals ? 0xFFFF6B4A : 0xFFFFB648 : 0x40FFFFFF);
        if (c.flag(CarEntity.LIGHTS)) g.fill(x + 60, y + 4, x + 63, y + 7, 0xFF7FD6A8);
    }

    private static final String[] DROP = {"..#..", "..#..", ".###.", "#####", "#####", ".###."};

    /** Бак: капля и десять делений; когда мало — мигает. */
    private static void fuel(GuiGraphics g, CarEntity c, long t, int x, int y) {
        float k = c.tank();
        int col = k < 0.12F ? t / 350 % 2 == 0 ? 0xFFFF6B4A : 0xFF8C3A2C : k < 0.25F ? 0xFFFF9A4A : 0xFF7FD6A8;
        g.fill(x, y, x + 68, y + 12, PLATE);
        Ui.icon(g, DROP, x + 5, y + 2, col);
        for (int i = 0; i < 10; i++) g.fill(x + 14 + i * 5, y + 4, x + 18 + i * 5, y + 8, i < Math.ceil(k * 10 - 0.05F) ? col : 0x40FFFFFF);
    }

    static int kmh(float v) { return Math.round(Math.abs(v) * 115); }

    private static float fade(long age, int life) { return age < 0 || age > life ? 0 : Math.min(1, Math.min(age / 200F, (life - age) / 400F)); }

    static String name(KeyMapping k) { return arrow(k.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT), k.getKey().getValue()); }
    private static String arrows(KeyMapping a, KeyMapping b) { return name(a) + " " + name(b); }
    private static String arrow(String s, int key) { return key == 263 ? "\u2190" : key == 262 ? "\u2192" : key == 265 ? "\u2191" : key == 264 ? "\u2193" : s; }

    private Hud() {}
}
