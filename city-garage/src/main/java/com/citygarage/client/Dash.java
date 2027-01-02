package com.citygarage.client;

import com.citygarage.Kind;
import com.citygarage.entity.CarEntity;
import com.citygarage.net.Net;
import com.citygarage.radio.Air;
import com.citygarage.radio.Clips;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Магнитола на приборке: что на экране, ручки громкости и станций, и перевод между точками экрана и местом в машине. */
final class Dash {
    static final int INK = 0xFFFFD08A, WHITE = 0xFFFFF1DC, DIM = 0xFFB07A3C, LINE = 0xFF4A3118, BACK = 0xFF17110B, SEL = 0xFF3A2612;
    /** LOW — низ приборки. */
    private static final float U = 1 / 32F, LOW = 23F;
    static int volume = -1;
    static long volumeAt = -100_000, stationAt = -100_000;
    static String station;
    private static int sent = -1;
    private static long sentAt, drawn;
    private static CarEntity last;
    /** Огоньки на кнопках: какие горят, и где они. */
    static int lit;
    static final int BAR = 172;
    static int barX(int i) { return Math.round(canvasX(30.4F + i * 1.64F)) + 5; }
    /** Точка под мышкой на лице магнитолы. */
    static float cx = -1, cy = -1;

    // ---------------------------------------------------------------- место на приборке (в чертеже она 54 на 12, магнитола справа от приборов)
    static Vector3f at(Kind k, float u, float v, float out) { return new Vector3f((27 - u) * U, (LOW + v * 11.9F / 12) * U + k.oy, (17.55F + 0.075F * v - out) * U + k.oz); }

    /** Куда тянется рука: 0 и 1 — ручки, 2..7 — кнопки, 8 — экран. */
    static Vector3f spot(Kind k, int i) { return i == 0 ? at(k, 28.6F, 2.7F, 1.2F) : i == 1 ? at(k, 42F, 2.7F, 1.2F) : i < 8 ? at(k, 31.15F + (i - 2) * 1.64F, 2.4F, 0.2F) : at(k, 38F, 2.6F, 0.2F); }

    static float canvasX(float u) { return (u - 26.85F) * 20; }
    static float canvasY(float v) { return (10.75F - v) * 20; }

    /** Мышь в точках окна — в точку магнитолы. */
    static void mouse(double x, double y, int w, int h) {
        Vector3f[] r = Cam.ray((float) (x / w * 2 - 1), (float) (1 - y / h * 2));
        Vector3f o = r[0], d = r[1];
        if (last != null) o.sub(0, last.kind().oy, last.kind().oz);
        float k = 0.075F * 12 / 11.9F, t = (17.55F - k * LOW + k * 32 * o.y - 32 * o.z) / (32 * d.z - k * 32 * d.y);
        cx = canvasX(27 - 32 * (o.x + t * d.x));
        cy = canvasY((32 * (o.y + t * d.y) - LOW) * 12 / 11.9F);
        if (!(t > 0)) cx = cy = -1;
    }

    // ---------------------------------------------------------------- такт: ручки отправляем не чаще нужного
    static void tick(CarEntity c) {
        if (c != last) {
            last = c;
            volume = sent = -1;
            station = null;
            if (c != null) Songs.load();
        }
        if (c == null) return;
        long t = Util.getMillis();
        Net.RadioState s = state(c);
        if (s == null) return;
        if (volume < 0 || t - volumeAt > 1500) volume = sent = s.volume();
        else if (volume != sent && t - sentAt > 90) {
            sent = volume;
            sentAt = t;
            ClientSetup.send(c, Net.VOLUME, volume, "");
        }
        if (station != null && t - stationAt > 450) {
            ClientSetup.send(c, Net.STATION, 0, station);
            if (!s.on()) ClientSetup.send(c, Net.POWER, 1, "");
            station = null;
        }
    }

    static Net.RadioState state(CarEntity c) {
        Deck d = c == null ? null : Deck.of(c);
        return d == null ? null : d.state;
    }

    /** Наша рука двигается сразу. */
    static void touch(CarEntity c, int what) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) c.touch(c.left(mc.player), what);
    }

    static void turnVolume(CarEntity c, int d) {
        if (volume < 0) return;
        volume = Mth.clamp((volume + d) / 5 * 5, 0, 100);
        volumeAt = Util.getMillis();
        touch(c, 0);
        ClientSetup.tap(1.3F);
    }

    static void turnStation(CarEntity c, int d) {
        Net.RadioState s = state(c);
        if (s == null) return;
        List<String> l = Songs.stations;
        String now = station != null ? station : s.station();
        station = l.get(Math.floorMod(Math.max(0, l.indexOf(now)) + d, l.size()));
        stationAt = Util.getMillis();
        touch(c, 1);
        ClientSetup.tap(1.1F);
        ClientSetup.tune();
    }

    static void power(CarEntity c) {
        Net.RadioState s = state(c);
        touch(c, 0);
        ClientSetup.send(c, Net.POWER, s != null && s.on() ? 0 : 1, "");
    }

    static void next(CarEntity c, boolean back) {
        Net.RadioState s = state(c);
        boolean live = s != null && s.on() && Air.is(s.station());
        touch(c, live ? 1 : 7);
        ClientSetup.tap(back ? 1F : 1.2F);
        if (live) ClientSetup.tune();
        if (s == null || !s.on()) ClientSetup.send(c, Net.POWER, 1, "");
        else ClientSetup.send(c, back ? Net.PREV : Net.NEXT, 0, "");
    }

    /** Мелодия самого мода, а не реклама. */
    static boolean melody(Net.Item i) {
        Clips.Clip k = i.kind() == 1 ? Clips.ALL.get(i.key()) : null;
        return k != null && k.music();
    }

    /** Название: у записей самого мода — на языке игрока. */
    static String title(Net.Item n) { return n.kind() == 1 && Clips.ALL.containsKey(n.key()) ? Ui.tr("radio.city_garage." + n.key()) : n.title(); }

    /** Вторая строка под названием. */
    static String by(Deck d, Net.RadioState s) {
        Net.Item n = s.now();
        if (d.loading()) return Ui.tr("gui.city_garage.loading");
        if (n.kind() == 3) return Ui.tr("gui.city_garage.ad");
        if (n.kind() == 1) {
            Clips.Clip k = Clips.ALL.get(n.key());
            return k == null || k.music() ? n.artist() : Ui.tr("radio.city_garage.kind." + k.kind());
        }
        return n.artist().isEmpty() ? Ui.tr("gui.city_garage.song") : n.artist();
    }

    static String clock(int ms) { return ms / 60000 + ":" + String.format(Locale.ROOT, "%02d", ms / 1000 % 60); }

    // ---------------------------------------------------------------- рисунок
    /** Живой ли экран у этой машины. */
    static boolean live(CarEntity c) { return c == last && c != null && Panel.ready() && Cam.inside(); }

    /** Перед кадром. Просто в пути экран обновляется двадцать раз в секунду, у магнитолы — каждый кадр. */
    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        CarEntity c = ClientSetup.car();
        if (c == null || c != last || !Cam.inside() || mc.noRender) return;
        RadioView v = mc.screen instanceof RadioView r ? r : null;
        Deck d = Deck.of(c);
        Net.RadioState s = d == null ? null : d.state;
        long t = Util.getMillis();
        if (v == null && t - drawn < (s != null && s.on() ? 50 : 250)) return;
        drawn = t;
        GuiGraphics g = Panel.begin();
        g.fill(Panel.SX - 5, Panel.SY - 5, Panel.SX + Panel.SW + 5, Panel.SY + Panel.SH + 5, BACK);
        try {
            if (v != null) v.paint(g, d, s);
            else idle(g, d, s);
        } finally {
            Panel.end(g);
        }
    }

    private static void idle(GuiGraphics g, Deck d, Net.RadioState s) {
        int x = Panel.SX, y = Panel.SY, w = Panel.SW;
        if (s == null || !s.on()) {
            Ui.icon(g, Ui.NOTE, x + w / 2 - 4, y + 48, LINE);
            return;
        }
        Net.Item n = s.now();
        long t = Util.getMillis();
        int tx = x + 112, tw = w - 120;
        if (n.kind() == 0) {
            Covers.draw(g, null, "", false, x + 8, y + 10, 96);
            label(g, Ui.tr("gui.city_garage.tuning"), tx, y + 50, tw, 1.5F, DIM);
        } else {
            Covers.draw(g, n, x + 8, y + 10, 96);
            slide(g, title(n), tx, y + 10, tw, 2.4F, WHITE);
            Clips.Clip k = n.kind() == 1 ? Clips.ALL.get(n.key()) : null;
            float f = Math.min(1, d.at() / (float) Math.max(1, n.ms()));
            if (k != null && !melody(n)) {
                talk(g, Ui.tr("radio.city_garage." + k.id() + ".cat"), tx, y + 36, tw, 1.3F, f, INK);
                talk(g, Ui.tr("radio.city_garage." + k.id() + ".text"), tx, y + 61, tw, 1.3F, f, DIM);
            } else {
                slide(g, by(d, s), tx, y + 36, tw, 1.7F, INK);
                label(g, Songs.label(s.station()), tx, y + 58, tw, 1.2F, DIM);
            }
            g.fill(tx, y + 87, tx + tw, y + 90, LINE);
            g.fill(tx, y + 87, tx + Math.round(tw * f), y + 90, INK);
            label(g, clock(Math.min(d.at(), n.ms())), tx, y + 95, 60, 1.3F, DIM);
            String all = clock(n.ms());
            label(g, all, tx + tw - Math.round(Ui.font().width(all) * 1.3F), y + 95, 60, 1.3F, DIM);
        }
        if (t - volumeAt < 1500 || station != null) popup(g, s);
    }

    /** Крутят ручку: крупно поверх низа экрана. */
    static void popup(GuiGraphics g, Net.RadioState s) {
        int x = Panel.SX, y = Panel.SY + 82, w = Panel.SW;
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        g.fill(x, y, x + w, y + 34, BACK);
        g.fill(x, y, x + w, y + 1, DIM);
        if (station != null) {
            List<String> l = Songs.stations;
            int i = Math.max(0, l.indexOf(station)), n = l.size();
            for (int k = 0; k <= 48; k++) g.fill(x + 8 + k * (w - 17) / 48, y + 5, x + 9 + k * (w - 17) / 48, y + (k % 6 == 0 ? 12 : 9), DIM);
            int at = x + 8 + (n < 2 ? 0 : i * (w - 18) / (n - 1));
            g.fill(at, y + 3, at + 2, y + 14, 0xFFFF6A3C);
            float k = 1.5F;
            String name = Songs.label(station);
            int width = Math.min(w - 16, Math.round(Ui.font().width(name) * k));
            label(g, name, x + (w - width) / 2, y + 18, w - 16, k, WHITE);
        } else {
            label(g, Ui.tr("gui.city_garage.volume", volume), x + 8, y + 5, w - 16, 1.3F, WHITE);
            for (int i = 0; i < 20; i++) g.fill(x + 8 + i * 14, y + 20, x + 19 + i * 14, y + 28, i * 5 < volume ? INK : LINE);
        }
        g.pose().popPose();
    }

    /** Строка нужного размера; не влезла — ужимается, а потом многоточие. */
    static void label(GuiGraphics g, String s, int x, int y, int w, float k, int c) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        Ui.squeeze(g, s, 0, 0, c, 0, Math.max(1, (int) (w / k)));
        g.pose().popPose();
    }

    /** Длинное название ездит туда-сюда, короткое стоит. */
    static void slide(GuiGraphics g, String s, int x, int y, int w, float k, int c) {
        int full = Math.round(Ui.font().width(s) * k);
        if (full > w && full * 0.72F <= w) {                                 // чуть длиннее — просто мельче
            float q = w / (float) full;
            y += Math.round(4 * k * (1 - q));
            k *= q;
            full = w;
        }
        float dx = 0;
        if (full > w) {
            float way = full - w + 4, go = way / 28F, t = Util.getMillis() / 1000F % (go * 2 + 4);
            dx = t < 2 ? 0 : t < 2 + go ? (t - 2) * 28 : t < 4 + go ? way : way - (t - 4 - go) * 28;
            Panel.clip(g, x, y - 2, w, Math.round(11 * k) + 2);
        }
        g.pose().pushPose();
        g.pose().translate(x - dx, y, 0);
        g.pose().scale(k, k, 1);
        g.drawString(Ui.font(), s, 0, 0, c, false);
        g.pose().popPose();
        if (full > w) Panel.unclip(g);
    }

    /** Две строки длинного текста, которые листаются вслед за голосом. */
    static void talk(GuiGraphics g, String s, int x, int y, int w, float k, float f, int c) {
        List<FormattedCharSequence> l = Ui.font().split(Component.literal(s), (int) (w / k));
        int from = Math.max(0, Math.min(l.size() - 2, (int) (f * l.size() / 2) * 2));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        for (int i = 0; i < 2 && from + i < l.size(); i++) g.drawString(Ui.font(), l.get(from + i), 0, i * 9, c, false);
        g.pose().popPose();
    }

    private Dash() {}
}
